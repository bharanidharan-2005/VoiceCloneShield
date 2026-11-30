# VoiceClone Shield — Phase 1 AI Detection Prototype

VoiceClone Shield is a Phase 1 AI-powered voice authenticity and multilingual scam-context detection platform built with **Django 5 + Django REST Framework**, **PyTorch (AASIST)**, **faster-whisper**, **PostgreSQL (or SQLite dev fallback)**, and **React + Vite + Tailwind CSS + Recharts**.

> **Scope Disclaimer:** This is a Phase 1 web/desktop prototype. It does **not** implement SIM call interception, floating call overlays, automatic SMS, or UPI transaction interception. AI detection scores are risk indicators, **not** legal proof or positive criminal identification.

---

## Project Structure

```text
voiceclone-shield/
  frontend/                 # React + Vite + Tailwind + Recharts cybersecurity dashboard
  backend/
    manage.py               # Django management CLI
    voiceclone_backend/     # Django settings, URLs, WSGI/ASGI entrypoints
    shield_api/             # DRF API views, Django ORM models, migrations, admin, permissions
    app/
      core/                 # Settings, security, rate limiting, risk thresholds
      schemas/              # Pydantic v2 validation & response contracts
      services/             # AASIST adapter, ASR adapter, scam intent, risk engine, PDF reports
      tests/                # Unit and DRF integration tests
  ml/
    datasets/               # Dataset & checkpoint download instructions (no copyrighted audio bundled)
    preprocessing/          # Magic-byte validator, FFmpeg/SoundFile 16kHz pipeline, quality checks
    checkpoints/            # Official clovaai/aasist repo & weights + Whisper cache
    evaluation/             # EER, precision, recall, F1, ROC-AUC, FPR, stratified & latency metrics
    experiments/            # 4s vs 3s vs 2s window eval + ONNX export for Android Phase 2+
  docs/                     # Architecture & Android ONNX roadmap
  docker-compose.yml        # PostgreSQL 16 + Django Gunicorn backend + Nginx React frontend
  .env.example
```

---

## Implemented Features (Phase 1)

1. **Audio Upload, Security & Django Backend (Modules 1, 9, 10)**
   - Built on **Django 5** + **Django REST Framework** + **drf-spectacular** OpenAPI/Swagger docs (`/docs`) + **Django Admin** (`/admin/`).
   - Supports WAV, MP3, OGG (1s–300s, max 25 MB) verified strictly via magic bytes (`RIFF..WAVE`, `OggS`, `ID3` / MPEG frame sync).
   - Randomized UUID temporary filenames prevent path traversal; raw audio is purged immediately after inference unless explicit consent and `ALLOW_AUDIO_RETENTION=true` are enabled.
   - Optional `X-API-Key` authentication and sliding-window rate limiting via DRF permissions. Zero biometric voiceprints are stored.

2. **Audio Preprocessing & Quality Diagnostics (Module 2)**
   - Decodes to 16 kHz mono float32 waveform (`soundfile` + `librosa`/`soxr`, with `ffmpeg` fallback for MP3 and compressed OGG).
   - Computes RMS dBFS, peak amplitude, clipping ratio, silence ratio, active speech duration, and estimated SNR (dB).
   - Segments audio into overlapping `64,600`-sample (~4.0375s) windows with `16,000`-sample (1.0s) hops preserving exact timestamps.

3. **Real Pretrained AASIST Deepfake Detection (Module 3)**
   - Integrates official `clovaai/aasist` (MIT License, 297,866 params) and pretrained `AASIST.pth` weights.
   - Reports raw `bonafide_logit`, `spoof_logit`, and `logit_margin = bonafide_logit - spoof_logit` (never mislabelled as a probability of fraud).
   - Pluggable `AntiSpoofingDetector` interface + ONNX export (`ml/experiments/export_aasist_onnx.py`).

4. **Multilingual Speech & Scam Intent (Module 4)**
   - Pluggable `FasterWhisperASRAdapter` targeting Tamil (`ta`), Hindi (`hi`), Telugu (`te`), Malayalam (`ml`), and Indian English (`en`), with Tanglish and Hinglish phrase matching + TF-IDF/LogisticRegression contextual classifier across 7 scam categories.
   - Isolated keywords alone never trigger fraud classification.

5. **Adaptive Risk Engine, Dashboard & Reports (Modules 5, 6, 7, 8)**
   - Combines anti-spoofing, scam intent, audio quality/reliability, and optional caller context using configurable validation thresholds (`backend/app/core/thresholds.py`) into `likely_genuine`, `suspicious`, or `inconclusive`.
   - Dark cybersecurity React dashboard with Overview, Audio Scanner, Analysis History, Reports (SHA-256 tamper-evident hash + downloadable PDF via ReportLab), Model Performance, and Settings.

---

## Local Setup & Running

### 1. Prerequisites
- Python 3.12+
- Node.js 20+ & npm
- FFmpeg installed on `PATH`
- (Optional) Docker & Docker Compose for PostgreSQL containerized deployment

### 2. Fetch Pretrained Model Weights

```bash
git clone --depth 1 https://github.com/clovaai/aasist.git ml/checkpoints/aasist_upstream
```
Optional (pre-cache offline Whisper weights for ASR):
```bash
python -c "from faster_whisper import WhisperModel; WhisperModel('small', device='cpu', compute_type='int8', download_root='ml/checkpoints/whisper')"
```

### 3. Run Django Backend (PowerShell)

```powershell
cd c:\Users\M.BHARANIDHARAN\OneDrive\Documents\VoiceClone\voiceclone-shield\backend
$env:PYTHONPATH = ".;.."
.\.venv\Scripts\python.exe manage.py migrate
.\.venv\Scripts\python.exe manage.py runserver 127.0.0.1:8000
```
- Swagger API Docs: `http://127.0.0.1:8000/docs`
- Django Admin: `http://127.0.0.1:8000/admin/`
- Health endpoint: `http://127.0.0.1:8000/api/v1/system/health`

### 4. Run Frontend

```powershell
cd c:\Users\M.BHARANIDHARAN\OneDrive\Documents\VoiceClone\voiceclone-shield\frontend
npm install
npm run dev
```
Open `http://127.0.0.1:5173`.

### 5. Docker Compose (PostgreSQL + Django + Nginx)

```bash
docker compose up --build
```

---

## Testing & Evaluation

### Backend Tests (pytest & Django test runner)
```powershell
cd backend
$env:PYTHONPATH = ".;.."
.\.venv\Scripts\python.exe -m pytest app/tests -v
# Or run Django's native test runner:
.\.venv\Scripts\python.exe manage.py test app.tests.test_api_integration
```

### Frontend Tests
```powershell
cd frontend
npm test
```
