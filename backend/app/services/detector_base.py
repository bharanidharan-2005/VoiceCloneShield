"""
Pluggable Anti-Spoofing Detector Interface.

Designed so the Phase 1 PyTorch AASIST model can later be swapped with an
ONNX Runtime detector for Android/edge inference without touching downstream
services or API contracts.
"""

from __future__ import annotations

from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from typing import List

from ml.preprocessing.audio_pipeline import AudioSegment


@dataclass
class SegmentInferenceResult:
    segment_index: int
    start_sec: float
    end_sec: float
    bonafide_logit: float
    spoof_logit: float
    logit_margin: float  # bonafide_logit - spoof_logit (higher => more bona fide)
    verdict: str         # "bona_fide" | "spoof_suspicious" | "inconclusive"
    is_padded: bool


@dataclass
class DeepfakeDetectionResult:
    model_name: str
    model_version: str
    architecture: str
    checkpoint_loaded: bool
    demo_mode: bool
    score_description: str
    aggregate_bonafide_logit: float
    aggregate_spoof_logit: float
    aggregate_logit_margin: float
    min_segment_logit_margin: float
    verdict: str  # "bona_fide" | "spoof_suspicious" | "inconclusive"
    segments: List[SegmentInferenceResult] = field(default_factory=list)
    notes: List[str] = field(default_factory=list)


class AntiSpoofingDetector(ABC):
    """Abstract base class for voice anti-spoofing detectors."""

    @abstractmethod
    def is_ready(self) -> bool:
        """Return True if the model weights are loaded and ready for inference."""

    @abstractmethod
    def get_model_info(self) -> dict:
        """Return model metadata, checkpoint status, and score semantics."""

    @abstractmethod
    def predict_segments(
        self,
        segments: List[AudioSegment],
        bonafide_margin_high: float = 1.5,
        spoof_margin_low: float = -1.5,
    ) -> DeepfakeDetectionResult:
        """Run anti-spoofing inference on preprocessed 16 kHz mono windows."""

