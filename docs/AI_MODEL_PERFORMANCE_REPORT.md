# VoxAegis — AI Model Performance & Multilingual Evaluation Report (Phase 5.1)

**Acoustic Spoof Detection Model:** `clovaai/aasist` (NAVER Corp., MIT License)  
**Bundled APK Asset Path:** `assets/models/aasist.onnx` (verified inside `app-debug.apk`: `Length=1,586,664`, `CompressedLength=1,586,664` — stored uncompressed)  
**Workstation Reference Measured:** ONNX Runtime `1.32.0` (`CPUExecutionProvider`, Windows x86_64)

---

## 1. Benchmark & Parity Status Summary

| Benchmark / Evaluation Item | Status | Observed Result |
|---|---|---|
| Uncompressed ONNX asset packaging inside APK | **PASS** | `assets/models/aasist.onnx` (`1,586,664` bytes, uncompressed) verified in `app-debug.apk` |
| Input/output tensor contract check (`waveform_16k` `[batch, 64600]` -> `logits` `[batch, 2]`) | **PASS** | Verified against `ml/checkpoints/aasist.onnx` & `OnnxAasistInferenceEngine.kt` |
| PyTorch `AASIST.pth` vs ONNX Runtime parity (workstation CPU) | **PASS** | PyTorch `[7.40415287, -8.32859421]` vs ORT `[7.40415287, -8.32859325]`; max abs diff `9.54e-07` |
| Workstation x86_64 ONNX CPU latency & memory sweep | **PASS** | Load `958.57 ms`, cold `482.61 ms`, warm mean `585.89 ms` (min `462.06`, p95 `804.18`); post-load RSS `+19.67 MB` |
| Physical ARM64 device `AasistOnnxInstrumentationTest` execution | **BLOCKED** | APK compiles (`app-debug-androidTest.apk`, `960,226` bytes), runtime failed with `No connected devices!` |
| ARM64 model load time / cold & warm inference latency / peak PSS | **NOT TESTED** | Workstation x86_64 numbers are **not** reused as Android hardware metrics |
| Multilingual keyword & intent unit suite (`ta`, `en`, `hi`, `te`, `ml` + code-switch + false positives) | **PASS** | Verified in `Phase3CallScreeningAndKeywordTest` (5 tests) & `Phase4FamilyAndMultilingualTest` (5 tests) |
| Live noisy telephony / Indian corpus EER, precision, recall, F1 | **NOT TESTED** | No unverified accuracy figures reported |

---

## 2. Workstation x86_64 CPU Baseline (Reference Only — Not Android ARM64)

Measured on Windows x86_64 Python + `onnxruntime 1.32.0` (`CPUExecutionProvider`) matching `ml/preprocessing/audio_pipeline.py` & `AasistAudioPreprocessor.kt` (`16 kHz` mono float32, `64,600`-sample window, `16,000`-sample hop):

| Duration (16 kHz) | Windows Evaluated | Preprocessing Time | ONNX Inference Time | Total Time |
|---|---|---|---|---|
| `1.0s` (`16,000` samples) | `1` (repeat-padded) | `1.543 ms` | `642.03 ms` | `643.57 ms` |
| `2.0s` (`32,000` samples) | `1` (repeat-padded) | `0.489 ms` | `591.21 ms` | `591.70 ms` |
| `4.0375s` (`64,600` samples) | `1` | `0.314 ms` | `1303.17 ms` | `1303.48 ms` |
| `8.0s` (`128,000` samples) | `5` | `0.812 ms` | `3707.24 ms` | `3708.05 ms` |
| `15.0s` (`240,000` samples) | `12` | `1.147 ms` | `6460.70 ms` | `6461.84 ms` |

---

## 3. Pending ARM64 Hardware Benchmarking

- `AasistOnnxInstrumentationTest.kt` must be run via `.\gradlew.bat connectedDebugAndroidTest` on a physical ARM64 Android phone to capture genuine on-device load latency, cold vs. warm per-window timing, heap/native memory RSS, and thermal throttling characteristics before any mobile performance SLA is claimed.
