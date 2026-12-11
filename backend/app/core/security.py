"""Security, sanitization, rate-limiting, API key auth, and report hashing utilities."""

from __future__ import annotations

import hashlib
import hmac
import json
import threading
import time
import uuid
from collections import defaultdict, deque
from pathlib import Path
from typing import Any, Deque, Dict

from app.core.config import get_settings


class RateLimitExceededError(Exception):
    """Raised when a client exceeds the configured sliding-window rate limit."""


class SlidingWindowRateLimiter:
    """Thread-safe per-client sliding-window rate limiter."""

    def __init__(self, max_requests: int = 60, window_seconds: int = 60):
        self.max_requests = max_requests
        self.window_seconds = window_seconds
        self._hits: Dict[str, Deque[float]] = defaultdict(deque)
        self._lock = threading.Lock()

    def check(self, client_key: str) -> None:
        now = time.monotonic()
        cutoff = now - self.window_seconds
        with self._lock:
            bucket = self._hits[client_key]
            while bucket and bucket[0] < cutoff:
                bucket.popleft()
            if len(bucket) >= self.max_requests:
                raise RateLimitExceededError(
                    f"Rate limit exceeded ({self.max_requests} requests per {self.window_seconds}s)."
                )
            bucket.append(now)

    def reset(self) -> None:
        with self._lock:
            self._hits.clear()


_rate_limiter_instance: SlidingWindowRateLimiter | None = None


def get_rate_limiter() -> SlidingWindowRateLimiter:
    global _rate_limiter_instance
    if _rate_limiter_instance is None:
        s = get_settings()
        _rate_limiter_instance = SlidingWindowRateLimiter(
            max_requests=s.RATE_LIMIT_REQUESTS,
            window_seconds=s.RATE_LIMIT_WINDOW_SECONDS,
        )
    return _rate_limiter_instance


def is_valid_api_key(provided_key: str | None) -> bool:
    """Verify optional X-API-Key header when API_AUTH_ENABLED=true."""
    settings = get_settings()
    if not settings.API_AUTH_ENABLED:
        return True
    if not provided_key:
        return False
    return hmac.compare_digest(provided_key, settings.API_KEY)


def safe_temp_audio_path(base_dir: Path, suffix: str = ".bin") -> Path:
    """
    Generate an isolated, non-traversable temporary file path using UUID4.
    User-supplied filenames are never used on disk.
    """
    base_dir.mkdir(parents=True, exist_ok=True)
    clean_suffix = suffix if suffix in {".wav", ".mp3", ".ogg", ".bin"} else ".bin"
    candidate = (base_dir / f"{uuid.uuid4().hex}{clean_suffix}").resolve()
    if candidate.parent != base_dir.resolve():
        raise ValueError("Path traversal check failed.")
    return candidate


def sanitize_display_filename(raw_name: str | None) -> str:
    """Return a safe display-only basename (never used as a filesystem path)."""
    if not raw_name:
        return "untitled_audio"
    base = Path(raw_name).name
    cleaned = "".join(ch if ch.isalnum() or ch in {".", "-", "_", " "} else "_" for ch in base)
    return cleaned[:120] or "untitled_audio"


def compute_report_hash(report_payload: Dict[str, Any]) -> str:
    """
    Compute a deterministic SHA-256 tamper-evident integrity digest over
    serialized report contents. Note: integrity check only, NOT cryptographic
    proof of audio authenticity.
    """
    canonical = json.dumps(report_payload, sort_keys=True, separators=(",", ":"), default=str)
    return hashlib.sha256(canonical.encode("utf-8")).hexdigest()
