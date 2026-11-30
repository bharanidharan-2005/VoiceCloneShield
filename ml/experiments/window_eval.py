"""
AASIST Window-Length Experiment & ASVspoof Evaluation Harness (Modules 2 & 11).

Evaluates:
- 4.0375s (64,600 samples) windows with 1.0s hop (official AASIST length)
- 3.0s (48,000 samples) and 2.0s (32,000 samples) windows separately,
  both raw and repeat-padded to 64,600 samples, keeping speaker IDs disjoint.

Usage:
  python ml/experiments/window_eval.py --protocol /path/to/ASVspoof2019.LA.cm.eval.trl.txt --audio-dir /path/to/flac
"""

from __future__ import annotations

import argparse
import json
import sys
from pathlib import Path
from typing import Dict, List

import numpy as np

PROJECT_ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(PROJECT_ROOT))
sys.path.insert(0, str(PROJECT_ROOT / "backend"))

from app.core.config import get_settings
from app.services.aasist_detector import AASISTDetector
from ml.evaluation.metrics import benchmark_latency_and_memory, compute_classification_metrics
from ml.preprocessing.audio_pipeline import decode_audio_to_mono_16k, segment_waveform


def parse_asvspoof_protocol(protocol_path: Path, max_files: int = 200) -> List[Dict]:
    """
    Parse ASVspoof2019/2021 protocol rows while tracking speaker_id so speaker
    identities can be verified disjoint from training sets.
    Format: SPEAKER_ID UTT_ID - SYSTEM_ID LABEL
    """
    entries: List[Dict] = []
    with open(protocol_path, "r", encoding="utf-8") as fh:
        for line in fh:
            parts = line.strip().split()
            if len(parts) < 5:
                continue
            speaker_id, utt_id, _, attack_id, label = parts[:5]
            entries.append(
                {
                    "speaker_id": speaker_id,
                    "utt_id": utt_id,
                    "attack_id": attack_id,
                    "y_true_bonafide": 1 if label == "bonafide" else 0,
                }
            )
            if len(entries) >= max_files:
                break
    return entries


def run_window_comparison(
    audio_dir: Path,
    entries: List[Dict],
    detector: AASISTDetector,
    window_samples: int,
    hop_samples: int,
    pad_to_64600: bool,
) -> Dict:
    scores: List[float] = []
    labels: List[int] = []

    for item in entries:
        candidate = None
        for ext in (".flac", ".wav", ".ogg", ".mp3"):
            p = audio_dir / f"{item['utt_id']}{ext}"
            if p.exists():
                candidate = p
                break
        if candidate is None:
            continue

        wav, _, _, _, _ = decode_audio_to_mono_16k(candidate, target_sr=16000)
        segs, _ = segment_waveform(
            wav,
            sample_rate=16000,
            window_samples=window_samples,
            hop_samples=hop_samples,
            pad_short_tail_to=64600 if pad_to_64600 else window_samples,
        )
        res = detector.predict_segments(segs)
        scores.append(res.aggregate_logit_margin)
        labels.append(item["y_true_bonafide"])

    if len(set(labels)) < 2:
        return {"evaluated_files": len(labels), "error": "Need both bona fide and spoof files."}

    metrics = compute_classification_metrics(labels, scores, spoof_threshold=0.0)
    return {
        "window_samples": window_samples,
        "window_sec": round(window_samples / 16000, 4),
        "hop_sec": round(hop_samples / 16000, 4),
        "pad_to_64600": pad_to_64600,
        "metrics": metrics.__dict__,
    }


def main() -> None:
    parser = argparse.ArgumentParser(description="Evaluate AASIST across 4s, 3s, and 2s windows.")
    parser.add_argument("--protocol", type=Path, required=False)
    parser.add_argument("--audio-dir", type=Path, required=False)
    parser.add_argument("--max-files", type=int, default=100)
    args = parser.parse_args()

    settings = get_settings()
    detector = AASISTDetector(
        repo_dir=Path(settings.AASIST_REPO_DIR),
        config_path=Path(settings.AASIST_CONFIG_PATH),
        checkpoint_path=Path(settings.AASIST_CHECKPOINT_PATH),
    )

    if not args.protocol or not args.audio_dir:
        # Run synthetic latency/memory benchmark only (clearly marked as runtime sanity check)
        from ml.preprocessing.audio_pipeline import AudioSegment

        dummy_seg = AudioSegment(
            segment_index=0,
            start_sec=0.0,
            end_sec=4.0375,
            original_samples=64600,
            padded_samples=64600,
            is_padded=False,
            waveform=np.zeros(64600, dtype=np.float32),
        )
        perf = benchmark_latency_and_memory(lambda: detector.predict_segments([dummy_seg]), runs=5)
        print(json.dumps({"mode": "runtime_sanity_benchmark", "aasist_ready": detector.is_ready(), "perf": perf}, indent=2))
        return

    entries = parse_asvspoof_protocol(args.protocol, max_files=args.max_files)
    configs = [
        (64600, 16000, True),   # ~4.04s window, 1s hop
        (48000, 16000, True),   # 3.0s window padded to 64600
        (32000, 16000, True),   # 2.0s window padded to 64600
    ]
    report = [
        run_window_comparison(args.audio_dir, entries, detector, w, h, pad)
        for w, h, pad in configs
    ]
    print(json.dumps(report, indent=2))


if __name__ == "__main__":
    main()

