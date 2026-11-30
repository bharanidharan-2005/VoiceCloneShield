"""DRF Permission classes for API key verification and sliding-window rate limiting."""

from __future__ import annotations

from rest_framework.exceptions import AuthenticationFailed, Throttled
from rest_framework.permissions import BasePermission

from app.core.security import RateLimitExceededError, get_rate_limiter, is_valid_api_key


class HasValidAPIKey(BasePermission):
    """Validates X-API-Key header when API_AUTH_ENABLED=true."""

    def has_permission(self, request, view) -> bool:
        provided = request.headers.get("X-API-Key")
        if not is_valid_api_key(provided):
            raise AuthenticationFailed(detail="Invalid or missing X-API-Key header.")
        return True


class SlidingWindowRateLimitPermission(BasePermission):
    """Enforces sliding-window per-IP rate limiting across DRF endpoints."""

    def has_permission(self, request, view) -> bool:
        client_ip = (
            request.META.get("HTTP_X_FORWARDED_FOR", "").split(",")[0].strip()
            or request.META.get("REMOTE_ADDR")
            or "unknown"
        )
        try:
            get_rate_limiter().check(client_ip)
        except RateLimitExceededError as exc:
            raise Throttled(detail=str(exc)) from exc
        return True
