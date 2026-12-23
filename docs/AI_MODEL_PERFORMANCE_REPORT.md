# VoxAegis — AI Model Performance & Multilingual Evaluation Report

**Primary Acoustic Model:** `clovaai/aasist` (NAVER Corp., MIT License)  
**Mobile Export Artifact:** `ml/checkpoints/aasist.onnx` (bundled in Android `assets/` at `app/src/main/assets/aasist.onnx`)  
**Model File Size:** `1,586,664` bytes (~1.51 MB)  
**Workstation Runtime Measured:** ONNX Runtime `1.32.0` (`CPUExecutionProvider`, Windows x86_64)

> [!IMPORTANT]
> **Hardware Disclosure:** The timing and memory figures below were measured directly on this **Windows x86_64 workstation CPU**. On-device **ARM64 Android phone** latencies (`AasistOnnxInstrumentationTest`) remain **unmeasured (`BLOCKED`)** because no physical handset or AVD was attached. Peak runtime accuracy percentages (EER, precision, recall, F1) are **not** fabricated for unbenchmarked datasets.

---

## 1. Model Contract & PyTorch-to-ONNX Parity Verification

Verified directly against reference weights at `ml/checkpoints/aasist_upstream/models/weights/AASIST.pth`:

- **Input Tensor:** `waveform_16k` with shape `[batch_size, 64600]` (`tensor(float)`, 16,000 Hz mono PCM clamped to `[-1.0, 1.0]`, representing 4.0375s windows with 1.0s / 16,000-sample hop and repeat-tile tail padding).
- **Output Tensors:**
  - `last_hidden`: `[batch_size, Concatlast_hidden_dim_1]` (`tensor(float)`)
  - `logits`: `[batch_size, 2]` (`tensor(float)`), where index `0` = spoof logit and index `1` = bona fide logit; `logit_margin = bonafide_logit - spoof_logit`.
- **Direct Numerical Parity (Same 64,600-sample modulated test waveform):**
  - PyTorch `AASIST.pth` logits: `[7.404152870178223, -8.328594207763672]`
  - ONNX Runtime `aasist.onnx` logits: `[7.404152870178223, -8.328593254089355]`
  - **Max absolute difference:** `9.54e-07` (`9.5367431640625e-07`)

---

## 2. Measured Workstation Inference Latency & Memory (x86_64 CPU)

Measured on `onnxruntime 1.32.0` (`CPUExecutionProvider`):

| Metric | Observed Measurement | Notes |
|---|---|---|
| Session load time (`aasist.onnx`) | `958.57 ms` | One-time model initialization (`1,586,664` bytes) |
| First (cold) single-window inference (`1 x 64600`) | `482.61 ms` | Initial execution buffer allocation |
| Warm single-window mean latency (15 iterations) | `585.89 ms` | Min `462.06 ms`, Max `814.24 ms`, P95 `804.18 ms` |
| Process RSS before model load | `197.31 MB` | Baseline Python + Torch + ORT process |
| Process RSS right after ONNX load | `216.98 MB` | **+19.67 MB** static model/session footprint |
| Process RSS after warmup sweep | `386.33 MB` | Peak working set during active allocations (`250.77 MB` settled post-sweep) |

### Duration Sweep (Preprocessing + Sequential Window Inference)

Matched to `ml/preprocessing/audio_pipeline.py` & `AasistAudioPreprocessor.kt` (`window = 64,600`, `hop = 16,000`):

| Audio Duration | Samples (16 kHz) | Windows Evaluated | Preprocessing Time | ONNX Inference Time | Total Time |
|---|---|---|---|---|---|
| `1.0s` | `16,000` | `1` (repeat-padded) | `1.543 ms` | `642.03 ms` | `643.57 ms` |
| `2.0s` | `32,000` | `1` (repeat-padded) | `0.489 ms` | `591.21 ms` | `591.70 ms` |
| `4.0375s` | `64,600` | `1` (exact window) | `0.314 ms` | `1303.17 ms` | `1303.48 ms` |
| `8.0s` | `128,000` | `5` | `0.812 ms` | `3707.24 ms` | `3708.05 ms` |
| `15.0s` | `240,000` | `12` | `1.147 ms` | `6460.70 ms` | `6461.84 ms` |

*ARM64 Mobile Note:* Workstation CPU execution scales linearly (~540–650 ms/window) with the number of 4.04s overlapping windows; multi-window analysis should keep progress feedback visible and run asynchronously on background dispatchers (as implemented in `OnnxAasistInferenceEngine.kt` with `Dispatchers.Default` and `setIntraOpNumThreads(2)`).

---

## 3. Multilingual Scam-Intent & Audio Quality Safeguards

Verified via automated unit suites (`Phase3CallScreeningAndKeywordTest` and `Phase4FamilyAndMultilingualTest`, plus backend `test_scam_and_risk.py`):

- **Supported Language Coverage Verified in Deterministic Unit Cases:**
  - Tamil (`ta`) and Tanglish (`ta-en`)
  - English (`en`)
  - Hindi (`hi`) and Hinglish (`hi-en`)
  - Telugu (`te`) and Tenglish (`te-en`)
  - Malayalam (`ml`) and Manglish (`ml-en`)
- **False-Positive & Reliability Protections Verified:**
  - Isolated single keyword checks (e.g., `"OTP"` alone) map to `ISOLATED_KEYWORD_ONLY` and never trigger definitive scam alerts without multi-category/urgency context.
  - Benign conversational utterances (e.g., casual Hindi homecoming phrase) do not trigger `SCAM_INDICATORS_DETECTED`.
  - `LocalRiskInterpreter` enforces audio-quality gates matching `backend/app/services/risk_engine.py`: near-silent (`isSilent`) or degraded (`isLowQuality`, low SNR/clipping) recordings yield `INCONCLUSIVE` rather than high-confidence spoof claims.
  - Raw logits and similarity metrics are explicitly labeled as acoustic risk indicators rather than calibrated fraud probabilities or legal proof.

---

## 4. Remaining Evaluation Gaps Before Production Claims

1. **On-Device ARM64 Benchmark:** Capture `OnnxAasistInferenceEngine` load time, first/warm window latency, heap/native PSS, and battery drain across low/mid/flagship Android handsets using `AasistOnnxInstrumentationTest`.
2. **Real-World Corpus Metrics (EER / FPR / SNR Curves):** Evaluate `aasist.onnx` separately on ASVspoof 2019 LA, ASVspoof 2021 DF/LA (codec compression), and a consented Indian multilingual speech/telephony noise corpus before publishing classification error rates.
3. **Speaker Similarity Calibration:** `FamilyVoiceVerifier` (16-band DFT spectral cosine similarity) is strictly marked as an auxiliary non-proof signal paired with `OfflineSafeWordProtocol`; false acceptance / false rejection curves on synthetic voice clones have not been measured.
