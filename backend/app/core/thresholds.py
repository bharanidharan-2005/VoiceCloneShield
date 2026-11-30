"""
Configurable, validation-based thresholds for the Adaptive Risk Engine.

These thresholds are explicitly separated from code logic so they can be
calibrated on ASVspoof 2019 LA, ASVspoof 2021 DF/LA, and the consent-based
Indian language corpus without modifying engine code.
"""

from __future__ import annotations

from dataclasses import dataclass

from app.core.config import Settings


@dataclass(frozen=True)
class RiskThresholds:
    # AASIST raw logit margin = (bonafide_logit - spoof_logit).
    # Positive margins support bona fide; negative margins indicate spoof characteristics.
    # Margins inside [spoof_margin_low, bonafide_margin_high] fall in the uncertain band.
    bonafide_margin_high: float = 1.5
    spoof_margin_low: float = -1.5

    # Audio quality & reliability gates
    min_speech_duration_sec: float = 1.5
    min_snr_db: float = 8.0
    max_clipping_ratio: float = 0.05
    max_silence_ratio: float = 0.85

    # Scam intent rules: isolated keyword alone NEVER triggers suspicious classification.
    min_distinct_intent_categories_for_high: int = 2
    min_intent_score_for_moderate: float = 0.35
    min_intent_score_for_high: float = 0.65

    @classmethod
    def from_settings(cls, settings: Settings) -> "RiskThresholds":
        return cls(
            bonafide_margin_high=settings.AASIST_BONAFIDE_MARGIN_HIGH,
            spoof_margin_low=settings.AASIST_SPOOF_MARGIN_LOW,
            min_speech_duration_sec=settings.MIN_SPEECH_DURATION_FOR_RELIABLE_SEC,
            min_snr_db=settings.MIN_SNR_DB_RELIABLE,
            max_clipping_ratio=settings.MAX_CLIPPING_RATIO_RELIABLE,
        )

