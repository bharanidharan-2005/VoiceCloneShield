"""Lazily initialized ML singletons shared across Django REST Framework views."""

from __future__ import annotations

import threading
from pathlib import Path
from typing import Optional

from app.core.config import get_settings
from app.services.aasist_detector import AASISTDetector
from app.services.analysis_orchestrator import AnalysisOrchestrator
from app.services.asr_service import ASRAdapter, FasterWhisperASRAdapter
from app.services.scam_intent_service import ScamIntentDetector

_lock = threading.Lock()
_detector: Optional[AASISTDetector] = None
_asr_adapter: Optional[ASRAdapter] = None
_scam_detector: Optional[ScamIntentDetector] = None


def get_detector() -> AASISTDetector:
    global _detector
    if _detector is None:
        with _lock:
            if _detector is None:
                settings = get_settings()
                _detector = AASISTDetector(
                    repo_dir=Path(settings.AASIST_REPO_DIR),
                    config_path=Path(settings.AASIST_CONFIG_PATH),
                    checkpoint_path=Path(settings.AASIST_CHECKPOINT_PATH),
                    device="cpu",
                    allow_demo_mode=settings.ALLOW_DEMO_MODE,
                )
    return _detector


def get_asr_adapter() -> ASRAdapter:
    global _asr_adapter
    if _asr_adapter is None:
        with _lock:
            if _asr_adapter is None:
                settings = get_settings()
                _asr_adapter = FasterWhisperASRAdapter(
                    model_size=settings.WHISPER_MODEL_SIZE,
                    device=settings.WHISPER_DEVICE,
                    compute_type=settings.WHISPER_COMPUTE_TYPE,
                    download_root=Path(settings.WHISPER_DOWNLOAD_ROOT),
                    local_files_only=settings.WHISPER_LOCAL_FILES_ONLY,
                )
    return _asr_adapter


def set_asr_adapter_for_testing(adapter: Optional[ASRAdapter]) -> None:
    """Allow tests to inject a deterministic offline ASR adapter."""
    global _asr_adapter
    _asr_adapter = adapter


def get_scam_detector() -> ScamIntentDetector:
    global _scam_detector
    if _scam_detector is None:
        with _lock:
            if _scam_detector is None:
                _scam_detector = ScamIntentDetector()
    return _scam_detector


def get_orchestrator() -> AnalysisOrchestrator:
    return AnalysisOrchestrator(
        settings=get_settings(),
        detector=get_detector(),
        asr_adapter=get_asr_adapter(),
        scam_detector=get_scam_detector(),
    )
