# VoiceClone Shield — Phase 0 Repository & Architecture Audit

**Audit Date:** 2026-12-10  
**Git Branch:** `main` (`origin/main` at `88ec60a`, with local uncommitted Phase 1 frontend UI/UX updates and `start_backend.ps1`)  
**Phase Status:** COMPLETED (Audit & Roadmap ready for approval before Phase 1 stabilization / Phase 2+ execution)

---

## 1. Executive Summary

The repository currently contains a working **Phase 1 Web Application** (`voiceclone-shield/`) built with **React + Vite + Tailwind CSS + Recharts** and **Django 5.0.14 + Django REST Framework 3.17.1**, backed by real pretrained **PyTorch AASIST** (`AASIST.pth`), **faster-whisper**, **Librosa/SoundFile/FFmpeg**, **TF-IDF + LogisticRegression** scam-context detection, an **Adaptive Risk Engine**, and **ReportLab** PDF export.

There is **no** native Android application (`VoiceClone Shield Android`) yet, and multi-user authentication, trusted contacts, family safe words, guardian settings, and trusted business whitelists are **not yet implemented**.

---

## 2. Inventory of Existing Implementation

### A. What Is Already Working

1. **Django REST Framework Backend (`backend/voiceclone_backend/`, `backend/shield_api/`, `backend/app/`)**
   - `AnalysisRecord` Django ORM model (`shield_api/models.py`) + initial migration (`shield_api/migrations/0001_initial.py`) + Django Admin (`shield_api/admin.py`).
   - Database configuration via `dj-database-url` supporting PostgreSQL (`postgresql://`) and SQLite fallback (`voiceclone_shield.db`).
   - 8 working REST endpoints (`shield_api/urls.py`, `shield_api/views.py`):
     - `POST /api/v1/audio/upload` — Container/size/duration validation.
     - `POST /api/v1/audio/analyze` — End-to-end analysis, persistence, SHA-256 report hash.
     - `GET /api/v1/analysis/history` — Paginated history (`limit`, `offset`, `assessment`) and aggregate counters.
     - `GET /api/v1/analysis/{analysis_id}` & `DELETE /api/v1/analysis/{analysis_id}` — Detail lookup and deletion (including any retained audio file).
     - `GET /api/v1/reports/{analysis_id}?format=json|pdf` — Structured JSON report or ReportLab PDF binary with `X-Report-SHA256`.
     - `GET /api/v1/system/health` — DB connectivity, AASIST checkpoint status, ASR status, privacy posture, latency metrics.
     - `GET /api/v1/models` — Model specs, supported ASR languages, and active risk thresholds.
   - OpenAPI / Swagger UI at `/docs` (`drf-spectacular`) and `/admin/`.
   - Security & privacy controls (`app/core/security.py`, `shield_api/permissions.py`):
     - Magic-byte container verification (WAV, MP3, OGG).
     - UUID temporary file isolation and automatic post-inference cleanup unless explicit retention consent + `ALLOW_AUDIO_RETENTION=true`.
     - Optional global `X-API-Key` gate (`HasValidAPIKey`) and per-IP sliding-window rate limiter (`SlidingWindowRateLimitPermission`).

2. **AI & Audio Pipeline (`ml/`, `backend/app/services/`)**
   - `ml/preprocessing/audio_pipeline.py`: Decodes WAV/MP3/OGG to 16 kHz mono `float32`, assesses RMS dBFS, peak, clipping, silence, active speech, and SNR, and creates `64,600`-sample (`4.0375s`) overlapping windows with `16,000`-sample (`1.0s`) hops.
   - `app/services/aasist_detector.py`: Loads official `clovaai/aasist` (`297,866` params, `AASIST.pth`), computes raw `bonafide_logit`, `spoof_logit`, and `logit_margin = bonafide_logit - spoof_logit`, aggregates mean and worst-segment scores, and handles strict vs. `ALLOW_DEMO_MODE`.
   - `ml/experiments/export_aasist_onnx.py` + `ml/checkpoints/aasist.onnx`: ONNX opset 17 export verified (`3.814697e-06` max PyTorch vs. ONNX Runtime diff).
   - `app/services/asr_service.py`: Pluggable `FasterWhisperASRAdapter` targeting `en`, `hi`, `ta`, `te`, `ml` with `low_confidence`, `unsupported_language`, and `unavailable` states.
   - `app/services/scam_intent_service.py`: 7 contextual scam categories across English, Tanglish, Hinglish, Hindi, Tamil, Telugu, and Malayalam + TF-IDF/LogisticRegression classifier + isolated-keyword anti-false-positive guardrail.
   - `app/services/risk_engine.py`: Combines Signals A–D with configurable `RiskThresholds` into `likely_genuine`, `suspicious`, or `inconclusive`.
   - `ml/evaluation/metrics.py` & `ml/experiments/window_eval.py`: EER, ROC-AUC, precision, recall, F1, FPR, stratified evaluation, and runtime memory/latency benchmarking.

3. **React + Vite + Tailwind Frontend (`frontend/`)**
   - Dark SOC UI shell with 6 views (`Overview`, `Audio Scanner`, `Analysis History`, `Reports`, `Model Performance`, `Settings`), reusable `ui/` and `audio/` components, waveform visualization with click-to-seek, transcript highlighting, segment timeline table, search/filter/pagination, delete confirmation modal, and PDF export.

4. **Test Coverage**
   - Backend: 11 passing `pytest` tests (`test_preprocessing.py`, `test_scam_and_risk.py`, `test_api_integration.py`) + 2 passing Django `manage.py test` integration tests (using `MockOfflineASR`).
   - Frontend: 5 passing Vitest tests (`App.test.jsx`) + clean Vite production build (`npm run build`).

---

### B. What Is Incomplete or Missing

| Area | Current State | Gap Against Master Ecosystem Requirements |
| :--- | :--- | :--- |
| **User Auth & Multi-Tenancy** | Global `X-API-Key` only (`UNAUTHENTICATED_USER: None`) | No user registration, login, JWT/token auth (`djangorestframework_simplejwt` is installed but unused), or per-user ownership on `AnalysisRecord`. |
| **Trusted Contacts & Safe Word** | Not implemented | No models, APIs, or Web/Android UI for trusted contacts, family verification questions/safe words, or guardian contacts. |
| **Trusted Business Whitelist** | Not implemented | No models, APIs, or Web/Android UI for verified customer-service/business numbers. |
| **User Settings Sync** | `.env` + browser `sessionStorage` only | No backend `UserSafetySettings` model/endpoint to sync preferences across Web and Android. |
| **Cybercrime Shortcuts in UI** | Text only inside backend `safety_recommendations` | Web UI (and future Android) lacks direct clickable links/actions for `1930`, `https://cybercrime.gov.in/`, and `https://sancharsaathi.gov.in/`. |
| **Model Benchmarks & FAR/FRR** | `ModelsPage` shows `Not evaluated` | `metrics.py` computes EER/FPR/Precision/Recall/F1/ROC-AUC; needs explicit FAR/FRR fields and real dataset runs on ASVspoof 2019 LA, ASVspoof 2021 LA/DF, and Indian language corpus. |
| **Production Infra Verification** | `docker-compose.yml` exists | Not yet tested against live PostgreSQL on this host (`docker`/`psql` absent); live Chrome DevTools responsive screenshots not yet captured. |
| **Android Native App** | Not started | Separate Kotlin/Jetpack Compose Android project, local ONNX/TFLite inference, on-device keyword spotting/ASR, `CallScreeningService`, overlays, and sync client do not exist yet. |

---

## 3. API Reuse & Backend Modification Plan for Android

### Existing APIs Reusable Directly (with Auth Scoping)
- `GET /api/v1/system/health`
- `GET /api/v1/models`
- `POST /api/v1/audio/upload` & `POST /api/v1/audio/analyze` (used by Web scanner and **optional user-initiated** Android voice-note scanner when user chooses cloud analysis)
- `GET /api/v1/analysis/history`, `GET /api/v1/analysis/{id}`, `DELETE /api/v1/analysis/{id}`
- `GET /api/v1/reports/{id}?format=json|pdf`

### New Shared Django Endpoints Needed (Phase 2+)
1. **Authentication (`/api/v1/auth/`):** Register, Login (JWT access/refresh via `djangorestframework_simplejwt`), Refresh, Logout, Profile (`GET`/`PATCH`). Maintain backward compatibility with optional `X-API-Key` for service/dev tooling.
2. **User Safety Settings (`/api/v1/settings/`):** Sync safe word / verification question metadata (stored securely, never exposed to untrusted callers), guardian mode toggle, privacy/sync preferences.
3. **Trusted Contacts (`/api/v1/contacts/`):** CRUD for family/trusted callback contacts and guardian alert contacts.
4. **Trusted Business Whitelist (`/api/v1/whitelist/`):** CRUD for verified business / customer-care numbers.
5. **Privacy-Safe Metadata Sync (`/api/v1/analysis/sync`):** Allow Android to optionally sync **post-analysis risk metadata summaries** (verdicts, timestamps, anonymized/hashed caller category, report hash) WITHOUT uploading live-call audio or private conversation transcripts.
6. **Optional Device Registration (`/api/v1/devices/`):** Register Android client instance for FCM guardian alert push workflows (optional, user-consented).

---

## 4. On-Device AI Assessment for Android

| Component | Current Phase 1 (Server) | Android Feasibility & Plan (Phases 3–6) |
| :--- | :--- | :--- |
| **AASIST Anti-Spoofing** | PyTorch `AASIST.pth` (`297,866` params, `64,600` samples @ 16 kHz) | **High feasibility.** Already exports to `aasist.onnx` (`1.28 MB` weights) with `3.81e-06` numerical parity. Must benchmark `onnxruntime-android` latency/RAM/battery on 2s (`32,000`), 3s (`48,000`), and padded 4.04s (`64,600`) chunks, and verify dynamic vs. fixed input shapes because PyTorch ONNX trace emitted `TracerWarning` on `if mask:` and `int(n_nodes * k)`. |
| **Multilingual Scam Keyword/Intent** | Regex + TF-IDF + LogisticRegression | **High feasibility locally.** Phrase patterns and TF-IDF linear weights can run 100% on-device in Kotlin (or lightweight exported JSON/TFLite text classifier) with sub-millisecond latency and zero network calls. |
| **Multilingual ASR (`ta`, `hi`, `te`, `ml`, `en`)** | `faster-whisper` (`small`, CTranslate2) | **Moderate feasibility / requires careful tradeoff.** `faster-whisper` does not run natively on Android. Options to benchmark in Phase 6: (a) Android `SpeechRecognizer` (device/OS-dependent offline packs), (b) `whisper.cpp` / ONNX / TFLite `whisper-tiny`/`base` (check accuracy on Tamil/Telugu/Malayalam & Tanglish/Hinglish), or (c) lightweight acoustic + keyword spotting on-device, with optional user-initiated file upload to backend `faster-whisper` for deep offline-file transcription. |
| **Adaptive Risk Engine** | Python rule fusion (`RiskThresholds`) | **High feasibility.** Threshold logic can be mirrored identically in Kotlin for offline live-call/local-file evaluation using synced `RiskThresholds` from `/api/v1/models`. |

---

## 5. Android Technical Limitations, Play Policy & Privacy Analysis

1. **Cellular Call Audio Capture (`VOICE_CALL` / `VOICE_DOWNLINK`):**
   - Standard third-party Android apps **cannot** access raw cellular call audio streams (`CAPTURE_AUDIO_OUTPUT` is `signature|privileged`).
   - `CallScreeningService` (Android 10+ / API 29+) provides incoming/outgoing call number metadata, call direction, and verification status (`CALL_SCREENING` role), **not** audio buffers.
   - **Experimental speakerphone microphone capture (`RECORD_AUDIO`):** Even when microphone permission is granted, Android audio focus/hardware HAL often restricts concurrent mic access during cellular calls, and speakerphone bleed introduces heavy acoustic echo, clipping, and noise. If live audio capture is unavailable or blocked by the OS/device, the Android UI **must** report `"Live audio unavailable — caller metadata & manual scanner active"` rather than faking protection.
2. **Foreground Services & Background Execution (Android 12–15):**
   - Any active microphone analysis requires a visible `FOREGROUND_SERVICE_TYPE_MICROPHONE` notification, explicit user initiation/consent, and displays the system privacy mic indicator.
   - Never silently record calls; never store raw call audio by default.
3. **Floating Warning Overlays (`SYSTEM_ALERT_WINDOW`):**
   - Requires explicit user navigation to system "Display over other apps" settings. Must remain non-disruptive and **never** auto-disconnect/reject calls based on uncertain AI scores.
4. **SMS & Guardian Alert Mode (Google Play Policy):**
   - `SEND_SMS` and `READ_CALL_LOG` are restricted permissions on Google Play. Guardian Alert Mode should default to **backend-dispatched push notifications / user-confirmed action intents (`ACTION_SENDTO`)**, never silent background SMS without explicit Play exemption, and **must never transmit call audio or transcripts**.
5. **Working Tree Hygiene Note:**
   - Local `docs/ARCHITECTURE.md` currently contains pasted UI/UX prompt text at lines 1–454 above the original architecture document; this should be cleaned up when approved, alongside committing the local Phase 1 frontend UI/UX redesign (`frontend/`, `start_backend.ps1`) onto a dedicated development branch rather than pushing directly to `main`.

---

## 6. Phase-by-Phase Implementation Plan

- **Phase 1 — Web Application Stabilization:** Create development branch, resolve uncommitted working-tree state (`frontend/`, `start_backend.ps1`, restore clean `docs/ARCHITECTURE.md`), verify live responsive UI across `1440px`/`1280px`/`768px`/`375px`, add explicit FAR/FRR metrics to `ml/evaluation/metrics.py`, add cybercrime shortcut links (`1930`, `cybercrime.gov.in`, `sancharsaathi.gov.in`) in Web Scanner/Reports, and validate full test suite + PostgreSQL Docker config.
- **Phase 2 — Web Application Completion:** Implement JWT user registration/login (`djangorestframework_simplejwt`), scope `AnalysisRecord` by user, add Django models/APIs/React pages for Trusted Contacts, Family Safe-Word, Guardian Alert preferences, and Trusted Business Whitelist, and verify end-to-end tests.
- **Phase 3 — Android Foundation:** Initialize separate native Kotlin + Jetpack Compose Android project, modular architecture (Clean/MVVM), JWT auth client against Django API, onboarding/permission flows (with honest OS capability disclosures), encrypted local storage (`EncryptedSharedPreferences` / Room), and settings/whitelist sync.
- **Phase 4 — Android Audio Scanner:** Implement WAV/MP3/OGG file picker, Android share-intent receiver (`ACTION_SEND`), local/API audio scanning, waveform playback, report viewer, and cybercrime shortcuts.
- **Phase 5 — Android Call Protection:** Implement `CallScreeningService`, unsaved/international prefix risk checks, whitelist suppression, experimental foreground mic chunk analyzer (only where device-supported, with clear fallback when blocked), non-disruptive overlay (`SYSTEM_ALERT_WINDOW`), and distinct vibration alerts.
- **Phase 6 — On-Device AI Optimization:** Benchmark `onnxruntime-android` with `aasist.onnx` (2s/3s/padded-4s chunks, memory, battery, latency), implement local multilingual keyword spotter + risk engine in Kotlin, evaluate mobile ASR options, and measure FAR/FRR/EER on bona fide/spoof + compressed/noisy Indian-language audio.
- **Phase 7 — Family Protection:** Implement safe-word display during suspicious alerts, Hang Up & Call Trusted Contact flow, Guardian Alert Mode (privacy-preserving push/user-confirmed SMS without audio/transcripts), and trusted business whitelist suppression.
- **Phase 8 — Final Integration & Release:** Cross-platform Web ↔ Android sync verification, security/permission/privacy audit, physical Android device matrix testing, and release deployment documentation.
