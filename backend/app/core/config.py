"""Application configuration using Pydantic Settings."""

from __future__ import annotations

from functools import lru_cache
from pathlib import Path
from typing import List

from pydantic_settings import BaseSettings, SettingsConfigDict

# voiceclone-shield/backend/app/core/config.py -> voiceclone-shield/
PROJECT_ROOT = Path(__file__).resolve().parents[3]
BACKEND_ROOT = Path(__file__).resolve().parents[2]


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=str(PROJECT_ROOT / ".env"),
        env_file_encoding="utf-8",
        extra="ignore",
    )

    APP_NAME: str = "VoiceClone Shield"
    APP_VERSION: str = "0.1.0-phase1"
    APP_ENV: str = "development"
    DEBUG: bool = False

    # Security & Privacy
    API_AUTH_ENABLED: bool = False
    API_KEY: str = "change-me-in-production"
    RATE_LIMIT_REQUESTS: int = 60
    RATE_LIMIT_WINDOW_SECONDS: int = 60
    CORS_ORIGINS: str = "http://localhost:5173,http://127.0.0.1:5173"

    # Database (PostgreSQL in Docker/prod, SQLite fallback in local dev)
    DATABASE_URL: str = f"sqlite:///{(BACKEND_ROOT / 'voiceclone_shield.db').as_posix()}"

    # Audio Limits & Storage
    MAX_UPLOAD_SIZE_MB: int = 25
    MIN_AUDIO_DURATION_SEC: float = 1.0
    MAX_AUDIO_DURATION_SEC: float = 300.0
    TEMP_UPLOAD_DIR: str = str(BACKEND_ROOT / "tmp_uploads")
    RETENTION_STORAGE_DIR: str = str(BACKEND_ROOT / "retained_uploads")
    ALLOW_AUDIO_RETENTION: bool = False

    # Anti-Spoofing (AASIST)
    AASIST_REPO_DIR: str = str(PROJECT_ROOT / "ml" / "checkpoints" / "aasist_upstream")
    AASIST_CONFIG_PATH: str = str(PROJECT_ROOT / "ml" / "checkpoints" / "aasist_upstream" / "config" / "AASIST.conf")
    AASIST_CHECKPOINT_PATH: str = str(PROJECT_ROOT / "ml" / "checkpoints" / "aasist_upstream" / "models" / "weights" / "AASIST.pth")
    AASIST_WINDOW_SAMPLES: int = 64600
    AASIST_HOP_SAMPLES: int = 16000
    ALLOW_DEMO_MODE: bool = False

    # Multilingual ASR (faster-whisper offline)
    ASR_BACKEND: str = "faster_whisper"
    WHISPER_MODEL_SIZE: str = "small"
    WHISPER_DEVICE: str = "cpu"
    WHISPER_COMPUTE_TYPE: str = "int8"
    WHISPER_DOWNLOAD_ROOT: str = str(PROJECT_ROOT / "ml" / "checkpoints" / "whisper")
    WHISPER_LOCAL_FILES_ONLY: bool = False

    # Configurable Validation Thresholds
    AASIST_BONAFIDE_MARGIN_HIGH: float = 1.5
    AASIST_SPOOF_MARGIN_LOW: float = -1.5
    MIN_SPEECH_DURATION_FOR_RELIABLE_SEC: float = 1.5
    MIN_SNR_DB_RELIABLE: float = 8.0
    MAX_CLIPPING_RATIO_RELIABLE: float = 0.05

    @property
    def cors_origin_list(self) -> List[str]:
        return [o.strip() for o in self.CORS_ORIGINS.split(",") if o.strip()]

    @property
    def max_upload_bytes(self) -> int:
        return self.MAX_UPLOAD_SIZE_MB * 1024 * 1024


@lru_cache
def get_settings() -> Settings:
    return Settings()

