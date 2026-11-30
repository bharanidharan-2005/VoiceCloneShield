# Dataset & Pretrained Checkpoint Download Instructions

VoiceClone Shield does **not** redistribute copyrighted or licensed evaluation corpora. Use the commands below to fetch the official open-source checkpoints and licensed datasets locally.

## 1. Pretrained AASIST Anti-Spoofing Model (MIT License)

```bash
git clone --depth 1 https://github.com/clovaai/aasist.git ml/checkpoints/aasist_upstream
```

This repository provides:
- Architecture: `ml/checkpoints/aasist_upstream/models/AASIST.py`
- Config: `ml/checkpoints/aasist_upstream/config/AASIST.conf`
- Pretrained Checkpoint: `ml/checkpoints/aasist_upstream/models/weights/AASIST.pth`

## 2. Offline Multilingual Whisper Weights (MIT License)

```bash
python -c "from faster_whisper import WhisperModel; WhisperModel('small', device='cpu', compute_type='int8', download_root='ml/checkpoints/whisper')"
```

After caching, set `WHISPER_LOCAL_FILES_ONLY=true` in `.env` to enforce strictly offline ASR execution.

## 3. ASVspoof 2019 Logical Access (LA)

1. Register / accept license terms at Edinburgh DataShare:
   - https://datashare.ed.ac.uk/handle/10283/3336
2. Download `LA.zip` into `ml/datasets/asvspoof2019/` and verify checksum:
```bash
mkdir -p ml/datasets/asvspoof2019
curl -L -o ml/datasets/asvspoof2019/LA.zip "https://datashare.ed.ac.uk/bitstream/handle/10283/3336/LA.zip"
unzip ml/datasets/asvspoof2019/LA.zip -d ml/datasets/asvspoof2019/
```
3. Run window evaluation (keeps speaker IDs separate from training):
```bash
python ml/experiments/window_eval.py \
  --protocol ml/datasets/asvspoof2019/LA/ASVspoof2019_LA_cm_protocols/ASVspoof2019.LA.cm.eval.trl.txt \
  --audio-dir ml/datasets/asvspoof2019/LA/ASVspoof2019_LA_eval/flac \
  --max-files 200
```

## 4. ASVspoof 2021 (LA & DF Tracks)

1. Review licensing & download links from https://www.asvspoof.org/index2021.html (Zenodo record 4835108 / 4837263):
```bash
mkdir -p ml/datasets/asvspoof2021
# Download LA and DF evaluation archives & keys per ASVspoof 2021 instructions
# Example Zenodo URLs (verify checksums against official ASVspoof 2021 README):
# curl -L -o ml/datasets/asvspoof2021/ASVspoof2021_LA_eval.tar.gz https://zenodo.org/record/4837263/files/ASVspoof2021_LA_eval.tar.gz
# curl -L -o ml/datasets/asvspoof2021/ASVspoof2021_DF_eval.tar.gz https://zenodo.org/record/4835108/files/ASVspoof2021_DF_eval.tar.gz
```

## 5. Planned Consent-Based Indian Language Evaluation Corpus

To calibrate thresholds for Tamil, Hindi, Telugu, Malayalam, Indian English, Tanglish, and Hinglish without bias:
- Collect **explicitly consented** bona fide speech from diverse speakers (disjoint speaker IDs between calibration/dev and held-out test splits).
- Generate paired synthetic clones only from consented reference speakers under controlled acoustic conditions (clean, noisy, WhatsApp/Opus, GSM/AMR-NB telephony codecs) across 2s, 3s, 4s, and 10s+ durations.
- Report EER, precision, recall, F1, ROC-AUC, and FPR stratified separately by `language`, `codec`, `noise_level`, and `duration_bucket` using `ml/evaluation/metrics.py`.

