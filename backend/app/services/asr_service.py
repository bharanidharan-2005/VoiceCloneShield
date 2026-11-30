"""
Pluggable Multilingual ASR Service (Phase 1: Offline faster-whisper + Vosk/Null adapters).

Targets:
- Tamil (ta)
- Hindi (hi)
- Telugu (te)
- Malayalam (ml)
- Indian English (en)
Also supports Tanglish and Hinglish code-switched speech via Whisper multilingual decoding.
"""

from __future__ import annotations

import logging
from abc import ABC, abstractmethod
from dataclasses import dataclass, field
from pathlib import Path
from typing import Dict, List, Optional

import numpy as np

logger = logging.getLogger(__name__)

SUPPORTED_LANGUAGES: Dict[str, Dict[str, str]] = {
    "en": {"name": "Indian English / English", "support_level": "high", "notes": "Full Whisper multilingual support; accents well covered on small+."},
    "hi": {"name": "Hindi", "support_level": "high", "notes": "Supported in Devanagari and Romanized Hinglish context matching."},
    "ta": {"name": "Tamil", "support_level": "moderate", "notes": "Supported in Whisper small+; Tanglish code-switching may mix scripts."},
    "te": {"name": "Telugu", "support_level": "moderate", "notes": "Supported in Whisper small+; noisy telephony audio may reduce accuracy."},
    "ml": {"name": "Malayalam", "support_level": "moderate", "notes": "Supported in Whisper small+; noisy telephony audio may reduce accuracy."},
}


@dataclass
class TranscriptSegment:
    segment_index: int
    start_sec: float
    end_sec: float
    text: str
    avg_logprob: Optional[float] = None
    no_speech_prob: Optional[float] = None


@dataclass
class ASRResult:
    backend: str
    status: str  # "completed" | "low_confidence" | "unsupported_language" | "unavailable" | "empty_speech"
    transcript: str
    language_code: Optional[str]
    language_name: Optional[str]
    language_supported: bool
    confidence_level: str  # "high" | "medium" | "low" | "unavailable"
    mean_logprob: Optional[float] = None
    segments: List[TranscriptSegment] = field(default_factory=list)
    warnings: List[str] = field(default_factory=list)


class ASRAdapter(ABC):
    """Abstract ASR adapter so mobile/edge engines can be swapped cleanly."""

    @abstractmethod
    def get_status(self) -> dict:
        """Return adapter availability and supported language metadata."""

    @abstractmethod
    def transcribe(
        self,
        waveform_16k: np.ndarray,
        language_hint: Optional[str] = None,
    ) -> ASRResult:
        """Transcribe a 16 kHz mono float32 waveform."""


class FasterWhisperASRAdapter(ASRAdapter):
    """Offline CTranslate2 Whisper adapter using `faster-whisper`."""

    def __init__(
        self,
        model_size: str = "small",
        device: str = "cpu",
        compute_type: str = "int8",
        download_root: Optional[Path] = None,
        local_files_only: bool = False,
    ):
        self.model_size = model_size
        self.device = device
        self.compute_type = compute_type
        self.download_root = Path(download_root) if download_root else None
        self.local_files_only = local_files_only
        self._model = None
        self._load_error: Optional[str] = None

    def _ensure_loaded(self) -> bool:
        if self._model is not None:
            return True
        if self._load_error is not None and self.local_files_only:
            return False
        try:
            from faster_whisper import WhisperModel

            if self.download_root:
                self.download_root.mkdir(parents=True, exist_ok=True)
            self._model = WhisperModel(
                self.model_size,
                device=self.device,
                compute_type=self.compute_type,
                download_root=str(self.download_root) if self.download_root else None,
                local_files_only=self.local_files_only,
            )
            self._load_error = None
            return True
        except Exception as exc:
            self._load_error = str(exc)
            logger.warning("faster-whisper model unavailable: %s", exc)
            return False

    def get_status(self) -> dict:
        return {
            "backend": "faster_whisper",
            "model_size": self.model_size,
            "device": self.device,
            "compute_type": self.compute_type,
            "loaded": self._model is not None,
            "local_files_only": self.local_files_only,
            "download_root": str(self.download_root) if self.download_root else None,
            "supported_languages": SUPPORTED_LANGUAGES,
            "load_error": self._load_error,
        }

    def transcribe(
        self,
        waveform_16k: np.ndarray,
        language_hint: Optional[str] = None,
    ) -> ASRResult:
        if not self._ensure_loaded():
            return ASRResult(
                backend="faster_whisper",
                status="unavailable",
                transcript="",
                language_code=None,
                language_name=None,
                language_supported=False,
                confidence_level="unavailable",
                warnings=[
                    "Offline Whisper ASR model is not loaded. "
                    f"Reason: {self._load_error or 'weights missing'}. "
                    "Anti-spoofing inference remains fully operational; speech intent analysis skipped unless a transcript is provided."
                ],
            )

        lang_arg = language_hint if language_hint in SUPPORTED_LANGUAGES else None

        try:
            seg_iter, info = self._model.transcribe(
                waveform_16k.astype(np.float32, copy=False),
                language=lang_arg,
                task="transcribe",
                vad_filter=True,
                beam_size=3,
            )
            raw_segments = list(seg_iter)
        except Exception as exc:
            logger.exception("ASR transcription failed")
            return ASRResult(
                backend="faster_whisper",
                status="unavailable",
                transcript="",
                language_code=None,
                language_name=None,
                language_supported=False,
                confidence_level="unavailable",
                warnings=[f"ASR transcription error: {exc}"],
            )

        detected_lang = getattr(info, "language", None)
        lang_prob = float(getattr(info, "language_probability", 0.0) or 0.0)
        lang_supported = detected_lang in SUPPORTED_LANGUAGES
        lang_name = (
            SUPPORTED_LANGUAGES[detected_lang]["name"]
            if detected_lang in SUPPORTED_LANGUAGES
            else (detected_lang or "unknown")
        )

        segments: List[TranscriptSegment] = []
        texts: List[str] = []
        logprobs: List[float] = []
        no_speech_probs: List[float] = []

        for idx, seg in enumerate(raw_segments):
            txt = (seg.text or "").strip()
            if not txt:
                continue
            avg_lp = float(getattr(seg, "avg_logprob", -0.5))
            nsp = float(getattr(seg, "no_speech_prob", 0.0))
            segments.append(
                TranscriptSegment(
                    segment_index=idx,
                    start_sec=round(float(seg.start), 3),
                    end_sec=round(float(seg.end), 3),
                    text=txt,
                    avg_logprob=round(avg_lp, 4),
                    no_speech_prob=round(nsp, 4),
                )
            )
            texts.append(txt)
            logprobs.append(avg_lp)
            no_speech_probs.append(nsp)

        full_transcript = " ".join(texts).strip()
        mean_lp = float(np.mean(logprobs)) if logprobs else None
        mean_nsp = float(np.mean(no_speech_probs)) if no_speech_probs else 1.0

        warnings: List[str] = []
        if not full_transcript:
            return ASRResult(
                backend="faster_whisper",
                status="empty_speech",
                transcript="",
                language_code=detected_lang,
                language_name=lang_name,
                language_supported=lang_supported,
                confidence_level="low",
                mean_logprob=mean_lp,
                segments=[],
                warnings=["No intelligible speech was transcribed by the ASR engine."],
            )

        if not lang_supported:
            warnings.append(
                f"Detected language '{detected_lang}' is outside the Phase 1 target set (ta, hi, te, ml, en)."
            )

        confidence_level = "high"
        status = "completed"
        if not lang_supported:
            status = "unsupported_language"
            confidence_level = "low"
        elif (mean_lp is not None and mean_lp < -1.1) or mean_nsp > 0.7 or lang_prob < 0.45:
            status = "low_confidence"
            confidence_level = "low"
            warnings.append(
                f"Low ASR transcription confidence (mean_logprob={mean_lp}, lang_prob={lang_prob:.2f})."
            )
        elif mean_lp is not None and mean_lp < -0.65:
            confidence_level = "medium"

        return ASRResult(
            backend="faster_whisper",
            status=status,
            transcript=full_transcript,
            language_code=detected_lang,
            language_name=lang_name,
            language_supported=lang_supported,
            confidence_level=confidence_level,
            mean_logprob=round(mean_lp, 4) if mean_lp is not None else None,
            segments=segments,
            warnings=warnings,
        )

