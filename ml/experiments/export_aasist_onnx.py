"""
Export pretrained AASIST PyTorch model to ONNX for future Android / ONNX Runtime
on-device inference (Phase 2+ edge integration).
"""

from __future__ import annotations

import argparse
import sys
from pathlib import Path

import numpy as np
import onnxruntime as ort
import torch

PROJECT_ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(PROJECT_ROOT))
sys.path.insert(0, str(PROJECT_ROOT / "backend"))

from app.core.config import get_settings
from app.services.aasist_detector import AASISTDetector


def export_aasist_to_onnx(output_path: Path) -> None:
    settings = get_settings()
    detector = AASISTDetector(
        repo_dir=Path(settings.AASIST_REPO_DIR),
        config_path=Path(settings.AASIST_CONFIG_PATH),
        checkpoint_path=Path(settings.AASIST_CHECKPOINT_PATH),
    )
    if not detector.is_ready() or detector._model is None:
        raise RuntimeError("AASIST checkpoint must be loaded before ONNX export.")

    model = detector._model
    model.eval()
    dummy_input = torch.randn(1, 64600, dtype=torch.float32)

    output_path.parent.mkdir(parents=True, exist_ok=True)
    torch.onnx.export(
        model,
        dummy_input,
        str(output_path),
        export_params=True,
        opset_version=17,
        do_constant_folding=True,
        input_names=["waveform_16k"],
        output_names=["last_hidden", "logits"],
        dynamic_axes={"waveform_16k": {0: "batch_size"}, "last_hidden": {0: "batch_size"}, "logits": {0: "batch_size"}},
    )

    # Verify numerical parity between PyTorch and ONNX Runtime
    with torch.no_grad():
        _, pt_logits = model(dummy_input)
    sess = ort.InferenceSession(str(output_path), providers=["CPUExecutionProvider"])
    _, ort_logits = sess.run(None, {"waveform_16k": dummy_input.numpy()})
    max_diff = float(np.max(np.abs(pt_logits.numpy() - ort_logits)))
    print(f"Exported AASIST ONNX to {output_path} | Max PyTorch vs ORT diff: {max_diff:.6e}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", type=Path, default=PROJECT_ROOT / "ml" / "checkpoints" / "aasist.onnx")
    args = parser.parse_args()
    export_aasist_to_onnx(args.out)

