"""
Pretrained AASIST Anti-Spoofing Detector Adapter (clovaai/aasist, MIT License).

Verified checkpoint semantics from `clovaai/aasist/main.py`:
- Expected input: raw mono 16 kHz waveform tensor of shape (batch, 64600)
- Output tuple: (last_hidden, logits) where logits has shape (batch, 2)
- Class index 0 (`logits[:, 0]`): spoof logit
- Class index 1 (`logits[:, 1]`): bona fide logit
- Higher `bonafide_logit` and higher `logit_margin = bonafide_logit - spoof_logit`
  indicate genuine human speech; negative values indicate spoofed/synthetic speech.
- These are raw uncalibrated neural logits, NOT calibrated probabilities of fraud.
"""

from __future__ import annotations

import importlib.util
import json
import logging
from pathlib import Path
from typing import List, Optional

import numpy as np
import torch

from app.services.detector_base import (
    AntiSpoofingDetector,
    DeepfakeDetectionResult,
    SegmentInferenceResult,
)
from ml.preprocessing.audio_pipeline import AudioSegment

logger = logging.getLogger(__name__)


class CheckpointUnavailableError(RuntimeError):
    """Raised when the real AASIST checkpoint is missing and demo mode is disabled."""


class AASISTDetector(AntiSpoofingDetector):
    """Real PyTorch AASIST detector with explicit checkpoint verification."""

    MODEL_NAME = "AASIST (NAVER Corp. clovaai/aasist)"
    MODEL_VERSION = "aasist-asvspoof2019-la-v1"
    ARCHITECTURE = "AASIST (SincNet + RawNet2 + Heterogeneous Spectro-Temporal GAT)"
    SCORE_DESCRIPTION = (
        "Raw uncalibrated AASIST logit margin (bonafide_logit - spoof_logit). "
        "Positive values favor bona fide speech; negative values indicate spoofing artifacts. "
        "Not a probability of fraud."
    )

    def __init__(
        self,
        repo_dir: Path,
        config_path: Path,
        checkpoint_path: Path,
        device: str = "cpu",
        allow_demo_mode: bool = False,
    ):
        self.repo_dir = Path(repo_dir)
        self.config_path = Path(config_path)
        self.checkpoint_path = Path(checkpoint_path)
        self.device = torch.device(device)
        self.allow_demo_mode = allow_demo_mode

        self._model = None
        self._model_config: dict = {}
        self._param_count: int = 0
        self._load_error: Optional[str] = None
        self._demo_mode: bool = False

        self._load_model()

    def _load_model(self) -> None:
        aasist_py = self.repo_dir / "models" / "AASIST.py"
        if not aasist_py.exists() or not self.config_path.exists() or not self.checkpoint_path.exists():
            setup_msg = (
                "AASIST checkpoint or architecture files not found. Expected:\n"
                f"  - {aasist_py}\n"
                f"  - {self.config_path}\n"
                f"  - {self.checkpoint_path}\n"
                "Run: git clone --depth 1 https://github.com/clovaai/aasist.git ml/checkpoints/aasist_upstream"
            )
            self._load_error = setup_msg
            if self.allow_demo_mode:
                self._demo_mode = True
                logger.warning("AASIST checkpoint missing; ALLOW_DEMO_MODE=true so demo mode is active.")
            else:
                logger.error(setup_msg)
            return

        try:
            with open(self.config_path, "r", encoding="utf-8") as fh:
                cfg = json.load(fh)
            self._model_config = cfg["model_config"]

            spec = importlib.util.spec_from_file_location("clovaai_aasist_model", str(aasist_py))
            if spec is None or spec.loader is None:
                raise ImportError(f"Could not load AASIST module spec from {aasist_py}")
            module = importlib.util.module_from_spec(spec)
            spec.loader.exec_module(module)

            model = module.Model(self._model_config)
            state_dict = torch.load(
                str(self.checkpoint_path),
                map_location=self.device,
                weights_only=True,
            )
            model.load_state_dict(state_dict)
            model.to(self.device)
            model.eval()

            self._model = model
            self._param_count = sum(p.numel() for p in model.parameters())
            self._demo_mode = False
            self._load_error = None
            logger.info(
                "Loaded real AASIST checkpoint (%s params) from %s",
                self._param_count,
                self.checkpoint_path,
            )
        except Exception as exc:
            self._model = None
            self._load_error = f"Failed to load AASIST checkpoint: {exc}"
            if self.allow_demo_mode:
                self._demo_mode = True
            logger.exception("Error loading AASIST checkpoint")

    def is_ready(self) -> bool:
        return self._model is not None

    def get_model_info(self) -> dict:
        return {
            "id": "aasist-v1",
            "name": self.MODEL_NAME,
            "version": self.MODEL_VERSION,
            "architecture": self.ARCHITECTURE,
            "checkpoint_loaded": self.is_ready(),
            "checkpoint_path": str(self.checkpoint_path),
            "demo_mode": self._demo_mode,
            "parameter_count": self._param_count,
            "expected_sample_rate": 16000,
            "expected_window_samples": self._model_config.get("nb_samp", 64600),
            "output_labels": {"0": "spoof", "1": "bonafide"},
            "score_direction": "Higher bonafide_logit / positive logit_margin indicates bona fide speech.",
            "load_error": self._load_error,
            "onnx_export_ready": True,
        }

    @staticmethod
    def _classify_margin(margin: float, high: float, low: float) -> str:
        if margin >= high:
            return "bona_fide"
        if margin <= low:
            return "spoof_suspicious"
        return "inconclusive"

    def predict_segments(
        self,
        segments: List[AudioSegment],
        bonafide_margin_high: float = 1.5,
        spoof_margin_low: float = -1.5,
    ) -> DeepfakeDetectionResult:
        if not segments:
            raise ValueError("At least one preprocessed audio segment is required for inference.")

        if not self.is_ready():
            if not self._demo_mode:
                raise CheckpointUnavailableError(
                    self._load_error or "AASIST checkpoint is not loaded."
                )
            # Explicit, deterministic, clearly labelled Demo Mode (never silent fake production scores)
            demo_segments = [
                SegmentInferenceResult(
                    segment_index=seg.segment_index,
                    start_sec=seg.start_sec,
                    end_sec=seg.end_sec,
                    bonafide_logit=0.0,
                    spoof_logit=0.0,
                    logit_margin=0.0,
                    verdict="inconclusive",
                    is_padded=seg.is_padded,
                )
                for seg in segments
            ]
            return DeepfakeDetectionResult(
                model_name=f"{self.MODEL_NAME} [DEMO MODE]",
                model_version=self.MODEL_VERSION,
                architecture=self.ARCHITECTURE,
                checkpoint_loaded=False,
                demo_mode=True,
                score_description="DEMO MODE ACTIVE (checkpoint missing): returning neutral 0.0 logits and inconclusive verdict.",
                aggregate_bonafide_logit=0.0,
                aggregate_spoof_logit=0.0,
                aggregate_logit_margin=0.0,
                min_segment_logit_margin=0.0,
                verdict="inconclusive",
                segments=demo_segments,
                notes=[self._load_error or "Checkpoint missing; demo mode forced inconclusive output."],
            )

        batch_np = np.stack([seg.waveform for seg in segments], axis=0).astype(np.float32)
        batch_tensor = torch.from_numpy(batch_np).to(self.device)

        with torch.no_grad():
            _, logits = self._model(batch_tensor, Freq_aug=False)
            logits_np = logits.detach().cpu().numpy()

        seg_results: List[SegmentInferenceResult] = []
        margins: List[float] = []
        bf_logits: List[float] = []
        sp_logits: List[float] = []

        for idx, seg in enumerate(segments):
            spoof_logit = float(logits_np[idx, 0])
            bonafide_logit = float(logits_np[idx, 1])
            margin = bonafide_logit - spoof_logit
            verdict = self._classify_margin(margin, bonafide_margin_high, spoof_margin_low)
            seg_results.append(
                SegmentInferenceResult(
                    segment_index=seg.segment_index,
                    start_sec=seg.start_sec,
                    end_sec=seg.end_sec,
                    bonafide_logit=round(bonafide_logit, 4),
                    spoof_logit=round(spoof_logit, 4),
                    logit_margin=round(margin, 4),
                    verdict=verdict,
                    is_padded=seg.is_padded,
                )
            )
            margins.append(margin)
            bf_logits.append(bonafide_logit)
            sp_logits.append(spoof_logit)

        # Conservative aggregation: check both mean margin and worst-case (minimum) segment margin
        # so spliced deepfake segments inside longer genuine recordings are not averaged away.
        mean_margin = float(np.mean(margins))
        min_margin = float(np.min(margins))
        mean_bf = float(np.mean(bf_logits))
        mean_sp = float(np.mean(sp_logits))

        notes: List[str] = []
        if min_margin <= spoof_margin_low and mean_margin > spoof_margin_low:
            # Spliced or partial segment spoofing signal
            overall_verdict = "spoof_suspicious"
            notes.append(
                f"Localized synthetic artifacts detected in segment(s) (min margin={min_margin:.2f}, mean={mean_margin:.2f})."
            )
        else:
            overall_verdict = self._classify_margin(mean_margin, bonafide_margin_high, spoof_margin_low)

        if any(s.is_padded for s in segments):
            notes.append(
                "Short audio/tail segments were repeat-padded to 64,600 samples per official AASIST evaluation protocol."
            )

        return DeepfakeDetectionResult(
            model_name=self.MODEL_NAME,
            model_version=self.MODEL_VERSION,
            architecture=self.ARCHITECTURE,
            checkpoint_loaded=True,
            demo_mode=False,
            score_description=self.SCORE_DESCRIPTION,
            aggregate_bonafide_logit=round(mean_bf, 4),
            aggregate_spoof_logit=round(mean_sp, 4),
            aggregate_logit_margin=round(mean_margin, 4),
            min_segment_logit_margin=round(min_margin, 4),
            verdict=overall_verdict,
            segments=seg_results,
            notes=notes,
        )

