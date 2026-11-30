# VoiceClone Shield — Phase 1 Architecture & Android Edge Roadmap

## 1. System Overview

VoiceClone Shield is a privacy-first, multi-signal voice authenticity and scam-context evaluation prototype.

```
[WAV / MP3 / OGG Upload]
        │
        ▼ (1. Magic-byte validation + size/duration gates + UUID temp file)
[Audio Preprocessing Pipeline] (16 kHz mono float32, SNR/clipping/silence checks, 4.04s/1s windows)
        │
        ├───────────────────────────────────────┐
        ▼                                       ▼
[AASIST Anti-Spoofing Adapter]        [Multilingual ASR Adapter (faster-whisper)]
  - clovaai/aasist (297,866 params)     - Targets: ta, hi, te, ml, en (+ Tanglish/Hinglish)
  - Raw logits: 0=spoof, 1=bonafide     - Logs language support & logprob confidence
  - Never treats logits as fraud prob           │
        │                                       ▼
        │                             [Multilingual Scam-Intent Detector]
        │                               - 7 contextual coercion categories
        │                               - TF-IDF + LogisticRegression + phrase rules
        │                               - Isolated keywords never trigger fraud alone
        │                                       │
        └───────────────────┬───────────────────┘
                            ▼
                 [Adaptive Risk Engine]
                   - Signal A: Anti-spoofing
                   - Signal B: Scam intent
                   - Signal C: Audio quality & reliability
                   - Signal D: Caller context (optional)
                   - Output: likely_genuine | suspicious | inconclusive
                            │
                            ▼
                 [Database + Report Generator]
                   - Metadata + SHA-256 tamper-evident hash
                   - Temporary raw audio deleted immediately by default
                   - Downloadable PDF via ReportLab
```

## 2. Verified AASIST Model Integration

- **Repository**: `https://github.com/clovaai/aasist` (NAVER Corp., MIT License)
- **Config (`config/AASIST.conf`)**: `nb_samp = 64600` (4.0375s at 16 kHz), `first_conv = 128`, `filts = [70, [1, 32], [32, 32], [32, 64], [64, 64]]`, `gat_dims = [64, 32]`.
- **Verified Output Semantics (`main.py` line 307)**:
  - `logits[:, 0]` = spoof logit
  - `logits[:, 1]` = bona fide logit
  - `logit_margin = bonafide_logit - spoof_logit` (positive favors bona fide; negative favors spoof).

## 3. Future Android & ONNX Runtime Mobile Architecture (Phase 2+)

Phase 1 explicitly avoids browser/desktop claims of SIM call interception, overlays, SMS automation, or UPI interception. To enable Phase 2+ Android deployment without rewriting business logic:

1. **`AntiSpoofingDetector` Interface (`backend/app/services/detector_base.py`)**:
   - The `predict_segments()` contract isolates PyTorch tensors from the risk engine.
   - `ml/experiments/export_aasist_onnx.py` exports `AASIST.pth` to `aasist.onnx` (opset 17) and verifies numerical parity via `onnxruntime`.
   - On Android, `onnxruntime-android` can load `aasist.onnx` directly on-device over 16 kHz mono PCM buffers captured via sanctioned Android `AudioRecord` / VoIP screening APIs.
2. **`ASRAdapter` Interface (`backend/app/services/asr_service.py`)**:
   - Can be backed on Android by Whisper-tiny/small TFLite/ONNX or Android on-device `SpeechRecognizer`.
3. **Privacy-First Edge Inference**:
   - Inference executes locally; no raw call audio leaves the device and no speaker voiceprints are extracted or stored.

