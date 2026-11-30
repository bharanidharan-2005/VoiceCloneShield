"""
Audio Preprocessing & Signal Quality Pipeline for VoiceClone Shield.

Every preprocessing step is explicitly logged and preserved in metadata so
model requirements (16 kHz mono float32 waveform, 64,600-sample AASIST windows)
are never silently altered.
"""

from __future__ import annotations

import logging
import shutil
import subprocess
import tempfile
from dataclasses import dataclass, field
from pathlib import Path
from typing import List, Optional, Tuple

import librosa
import numpy as np
import soundfile as sf

logger = logging.getLogger(__name__)

TARGET_SAMPLE_RATE = 16000
AASIST_DEFAULT_WINDOW_SAMPLES = 64600  # 4.0375 s at 16 kHz (clovaai/aasist nb_samp)
AASIST_DEFAULT_HOP_SAMPLES = 16000     # 1.0000 s hop at 16 kHz
ALLOWED_FORMATS = {"wav", "mp3", "ogg"}


class AudioValidationError(ValueError):
    """Raised when uploaded audio fails format, integrity, size, or duration checks."""

    def __init__(self, message: str, error_code: str = "invalid_audio"):
        super().__init__(message)
        self.error_code = error_code


@dataclass
class AudioQualityMetrics:
    """Signal quality diagnostics computed on the 16 kHz mono waveform."""

    duration_sec: float
    sample_rate_original: int
    channels_original: int
    sample_rate_target: int
    rms_dbfs: float
    peak_amplitude: float
    clipping_ratio: float
    silence_ratio: float
    active_speech_sec: float
    estimated_snr_db: float
    is_silent: bool
    is_clipped: bool
    is_low_quality: bool
    quality_warnings: List[str] = field(default_factory=list)


@dataclass
class AudioSegment:
    """A single time-aligned window prepared for anti-spoofing inference."""

    segment_index: int
    start_sec: float
    end_sec: float
    original_samples: int
    padded_samples: int
    is_padded: bool
    waveform: np.ndarray  # shape: (target_window_samples,), dtype: float32


@dataclass
class PreprocessedAudio:
    """Complete output of the preprocessing pipeline."""

    detected_format: str
    waveform_16k: np.ndarray  # shape: (N,), dtype: float32 in [-1.0, 1.0]
    sample_rate: int
    duration_sec: float
    quality: AudioQualityMetrics
    segments: List[AudioSegment]
    waveform_peaks: List[float]
    preprocessing_steps: List[str]


def detect_audio_format(header_bytes: bytes) -> Optional[str]:
    """
    Identify audio container format strictly from magic bytes / binary headers.
    Never trusts filename extension or HTTP Content-Type alone.
    """
    if len(header_bytes) < 12:
        return None

    # WAV: "RIFF" <4-byte size> "WAVE"
    if header_bytes[:4] == b"RIFF" and header_bytes[8:12] == b"WAVE":
        return "wav"

    # OGG: "OggS"
    if header_bytes[:4] == b"OggS":
        return "ogg"

    # MP3: ID3v2 tag ("ID3") or MPEG ADTS/frame sync (0xFFE0 mask, valid layer != 0)
    if header_bytes[:3] == b"ID3":
        return "mp3"

    # Scan first 512 bytes for an MPEG audio frame sync header
    scan_limit = min(len(header_bytes) - 1, 512)
    for idx in range(scan_limit):
        b0 = header_bytes[idx]
        b1 = header_bytes[idx + 1]
        if b0 == 0xFF and (b1 & 0xE0) == 0xE0:
            layer_bits = (b1 >> 1) & 0x03
            version_bits = (b1 >> 3) & 0x03
            # Valid MPEG version (!= 1) and MPEG Layer I/II/III (!= 0)
            if version_bits != 1 and layer_bits != 0:
                return "mp3"

    return None


def pad_repeat_to_length(waveform: np.ndarray, target_len: int = AASIST_DEFAULT_WINDOW_SAMPLES) -> np.ndarray:
    """
    Match official clovaai/aasist `data_utils.pad()` behavior:
    repeat-tile short signals until reaching `target_len`, then slice.
    """
    x_len = waveform.shape[0]
    if x_len == 0:
        raise AudioValidationError("Cannot pad an empty waveform.", error_code="empty_audio")
    if x_len >= target_len:
        return waveform[:target_len].astype(np.float32, copy=False)
    num_repeats = int(target_len // x_len) + 1
    return np.tile(waveform, num_repeats)[:target_len].astype(np.float32, copy=False)


def _decode_with_ffmpeg(file_path: Path, target_sr: int = TARGET_SAMPLE_RATE) -> Tuple[np.ndarray, int, int]:
    """
    Decode audio using FFmpeg into 16 kHz mono float32 PCM.
    Also probes original stream metadata via ffprobe when available.
    """
    ffmpeg_bin = shutil.which("ffmpeg")
    if not ffmpeg_bin:
        raise AudioValidationError(
            "FFmpeg is required to decode MP3/non-PCM audio streams but was not found on PATH.",
            error_code="decoder_unavailable",
        )

    orig_sr = target_sr
    orig_channels = 1
    ffprobe_bin = shutil.which("ffprobe")
    if ffprobe_bin:
        try:
            probe = subprocess.run(
                [
                    ffprobe_bin,
                    "-v",
                    "error",
                    "-select_streams",
                    "a:0",
                    "-show_entries",
                    "stream=sample_rate,channels",
                    "-of",
                    "default=noprint_wrappers=1:nokey=1",
                    str(file_path),
                ],
                capture_output=True,
                text=True,
                timeout=15,
                check=False,
            )
            lines = [ln.strip() for ln in probe.stdout.splitlines() if ln.strip()]
            if len(lines) >= 2:
                orig_sr = int(lines[0])
                orig_channels = int(lines[1])
        except Exception:
            pass

    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp_wav:
        tmp_wav_path = Path(tmp_wav.name)

    try:
        proc = subprocess.run(
            [
                ffmpeg_bin,
                "-y",
                "-v",
                "error",
                "-i",
                str(file_path),
                "-vn",
                "-ac",
                "1",
                "-ar",
                str(target_sr),
                "-acodec",
                "pcm_f32le",
                str(tmp_wav_path),
            ],
            capture_output=True,
            text=True,
            timeout=60,
            check=False,
        )
        if proc.returncode != 0 or not tmp_wav_path.exists() or tmp_wav_path.stat().st_size == 0:
            stderr_msg = (proc.stderr or "").strip()[:300]
            raise AudioValidationError(
                f"Corrupted or unreadable audio stream ({stderr_msg or 'ffmpeg decode failed'}).",
                error_code="corrupted_audio",
            )
        waveform, decoded_sr = sf.read(str(tmp_wav_path), dtype="float32", always_2d=False)
        if decoded_sr != target_sr:
            waveform = librosa.resample(waveform, orig_sr=decoded_sr, target_sr=target_sr)
        waveform = np.asarray(waveform, dtype=np.float32).reshape(-1)
        return waveform, orig_sr, orig_channels
    finally:
        try:
            tmp_wav_path.unlink(missing_ok=True)
        except OSError:
            pass


def decode_audio_to_mono_16k(
    file_path: Path,
    target_sr: int = TARGET_SAMPLE_RATE,
) -> Tuple[np.ndarray, int, int, str, List[str]]:
    """
    Decode WAV, MP3, or OGG audio into mono float32 waveform at `target_sr` (16 kHz).
    Returns: (waveform_16k, original_sr, original_channels, detected_format, steps_log)
    """
    if not file_path.exists():
        raise AudioValidationError("Audio file does not exist.", error_code="file_missing")

    file_size = file_path.stat().st_size
    if file_size == 0:
        raise AudioValidationError("Uploaded audio file is empty (0 bytes).", error_code="empty_audio")

    with open(file_path, "rb") as fh:
        header = fh.read(1024)

    detected_format = detect_audio_format(header)
    if detected_format not in ALLOWED_FORMATS:
        raise AudioValidationError(
            "Unsupported or unrecognized audio file header. Only valid WAV, MP3, and OGG files are accepted.",
            error_code="unsupported_format",
        )

    steps: List[str] = [f"magic_byte_validation: verified container={detected_format}"]

    waveform: Optional[np.ndarray] = None
    orig_sr = target_sr
    orig_channels = 1

    # Prefer soundfile for WAV/OGG, fallback to FFmpeg for MP3 or compressed OGG codecs
    if detected_format in {"wav", "ogg"}:
        try:
            data, orig_sr = sf.read(str(file_path), dtype="float32", always_2d=True)
            orig_channels = data.shape[1]
            if orig_channels > 1:
                waveform = np.mean(data, axis=1, dtype=np.float32)
                steps.append(f"channel_mixdown: averaged {orig_channels} channels to mono")
            else:
                waveform = data[:, 0].astype(np.float32, copy=False)
                steps.append("channel_check: already mono")

            if orig_sr != target_sr:
                waveform = librosa.resample(waveform, orig_sr=orig_sr, target_sr=target_sr).astype(np.float32)
                steps.append(f"resample: {orig_sr} Hz -> {target_sr} Hz (soxr/librosa)")
            else:
                steps.append(f"sample_rate_check: already {target_sr} Hz")
        except Exception:
            waveform = None

    if waveform is None:
        waveform, orig_sr, orig_channels = _decode_with_ffmpeg(file_path, target_sr=target_sr)
        steps.append(
            f"ffmpeg_decode: decoded {detected_format} (orig_sr={orig_sr} Hz, orig_ch={orig_channels}) -> mono {target_sr} Hz float32"
        )

    if waveform.size == 0 or not np.all(np.isfinite(waveform)):
        raise AudioValidationError(
            "Audio stream contains no valid finite samples.",
            error_code="corrupted_audio",
        )

    # Clamp extreme out-of-range float PCM samples gently while logging if clipped
    max_abs = float(np.max(np.abs(waveform)))
    if max_abs > 1.0:
        waveform = np.clip(waveform, -1.0, 1.0).astype(np.float32)
        steps.append(f"amplitude_clamp: clamped peak {max_abs:.3f} to [-1.0, 1.0]")

    return waveform, orig_sr, orig_channels, detected_format, steps


def assess_audio_quality(
    waveform: np.ndarray,
    sample_rate: int,
    orig_sr: int,
    orig_channels: int,
    min_snr_db: float = 8.0,
    max_clipping_ratio: float = 0.05,
) -> AudioQualityMetrics:
    """
    Evaluate clipping, silence, active speech duration, and estimated SNR on the mono waveform.
    """
    duration_sec = float(len(waveform) / sample_rate)
    abs_wav = np.abs(waveform)
    peak_amp = float(np.max(abs_wav)) if waveform.size > 0 else 0.0
    rms = float(np.sqrt(np.mean(np.square(waveform)))) if waveform.size > 0 else 0.0
    rms_dbfs = float(20.0 * np.log10(max(rms, 1e-8)))

    clipping_ratio = float(np.mean(abs_wav >= 0.99)) if waveform.size > 0 else 0.0

    # Frame-level energy analysis (25 ms frames, 10 ms hop)
    frame_len = max(1, int(0.025 * sample_rate))
    hop_len = max(1, int(0.010 * sample_rate))
    if len(waveform) >= frame_len:
        frames = librosa.util.frame(waveform, frame_length=frame_len, hop_length=hop_len)
        frame_rms = np.sqrt(np.mean(np.square(frames), axis=0))
    else:
        frame_rms = np.array([rms], dtype=np.float32)

    frame_db = 20.0 * np.log10(np.maximum(frame_rms, 1e-8))
    silence_threshold_db = max(-50.0, float(np.max(frame_db)) - 30.0) if np.max(frame_db) > -55.0 else -50.0
    silent_frames = frame_db < max(-52.0, min(-38.0, silence_threshold_db))
    silence_ratio = float(np.mean(silent_frames))
    active_speech_sec = float(duration_sec * (1.0 - silence_ratio))

    # Estimate SNR from active speech percentile (90th) vs background floor (15th)
    signal_db = float(np.percentile(frame_db, 90))
    noise_db = float(np.percentile(frame_db, 15))
    estimated_snr_db = float(max(0.0, signal_db - noise_db))

    warnings: List[str] = []
    is_silent = bool(rms_dbfs < -52.0 or active_speech_sec < 0.4)
    is_clipped = bool(clipping_ratio > max_clipping_ratio)
    is_low_snr = bool(estimated_snr_db < min_snr_db and not is_silent)

    if is_silent:
        warnings.append(
            f"Audio is near-silent (RMS {rms_dbfs:.1f} dBFS, active speech {active_speech_sec:.2f}s)."
        )
    if is_clipped:
        warnings.append(
            f"Significant waveform clipping detected ({clipping_ratio * 100:.2f}% samples >= 0.99)."
        )
    if is_low_snr:
        warnings.append(
            f"Low signal-to-noise contrast (estimated SNR {estimated_snr_db:.1f} dB < {min_snr_db:.1f} dB)."
        )
    if orig_sr < 16000:
        warnings.append(
            f"Original sample rate was {orig_sr} Hz (< 16 kHz); upsampling cannot recover lost high-frequency artifacts."
        )

    is_low_quality = bool(is_silent or is_clipped or is_low_snr)

    return AudioQualityMetrics(
        duration_sec=round(duration_sec, 4),
        sample_rate_original=orig_sr,
        channels_original=orig_channels,
        sample_rate_target=sample_rate,
        rms_dbfs=round(rms_dbfs, 2),
        peak_amplitude=round(peak_amp, 4),
        clipping_ratio=round(clipping_ratio, 6),
        silence_ratio=round(silence_ratio, 4),
        active_speech_sec=round(active_speech_sec, 3),
        estimated_snr_db=round(estimated_snr_db, 2),
        is_silent=is_silent,
        is_clipped=is_clipped,
        is_low_quality=is_low_quality,
        quality_warnings=warnings,
    )


def segment_waveform(
    waveform: np.ndarray,
    sample_rate: int = TARGET_SAMPLE_RATE,
    window_samples: int = AASIST_DEFAULT_WINDOW_SAMPLES,
    hop_samples: int = AASIST_DEFAULT_HOP_SAMPLES,
    pad_short_tail_to: int = AASIST_DEFAULT_WINDOW_SAMPLES,
) -> Tuple[List[AudioSegment], List[str]]:
    """
    Slice waveform into overlapping windows while preserving exact timestamps.
    If audio (or final tail) is shorter than `pad_short_tail_to`, repeat-tile
    padding is applied cleanly and flagged with `is_padded=True`.
    """
    total_samples = len(waveform)
    segments: List[AudioSegment] = []
    steps: List[str] = []

    if total_samples <= window_samples:
        padded = pad_repeat_to_length(waveform, target_len=pad_short_tail_to)
        is_padded = total_samples < pad_short_tail_to
        segments.append(
            AudioSegment(
                segment_index=0,
                start_sec=0.0,
                end_sec=round(total_samples / sample_rate, 4),
                original_samples=total_samples,
                padded_samples=len(padded),
                is_padded=is_padded,
                waveform=padded,
            )
        )
        steps.append(
            f"segmentation: single window 0.00s-{total_samples / sample_rate:.2f}s "
            f"(orig_samples={total_samples}, padded_to={len(padded)}, is_padded={is_padded})"
        )
        return segments, steps

    idx = 0
    start = 0
    while start < total_samples:
        end = min(start + window_samples, total_samples)
        chunk = waveform[start:end]
        orig_len = len(chunk)

        # Avoid creating a tiny redundant < 0.8s tail if previous window already covered most of it
        if idx > 0 and orig_len < int(0.8 * sample_rate):
            break

        is_padded = orig_len < pad_short_tail_to
        model_chunk = (
            pad_repeat_to_length(chunk, target_len=pad_short_tail_to)
            if is_padded
            else chunk[:pad_short_tail_to].astype(np.float32, copy=False)
        )

        segments.append(
            AudioSegment(
                segment_index=idx,
                start_sec=round(start / sample_rate, 4),
                end_sec=round(end / sample_rate, 4),
                original_samples=orig_len,
                padded_samples=len(model_chunk),
                is_padded=is_padded,
                waveform=model_chunk,
            )
        )
        idx += 1
        if end >= total_samples:
            break
        start += hop_samples

    steps.append(
        f"segmentation: {len(segments)} overlapping windows "
        f"(window={window_samples / sample_rate:.4f}s [{window_samples} samples], "
        f"hop={hop_samples / sample_rate:.4f}s [{hop_samples} samples])"
    )
    return segments, steps


def compute_waveform_peaks(waveform: np.ndarray, num_bins: int = 140) -> List[float]:
    """Compute normalized peak amplitudes per time bin for UI waveform rendering."""
    if waveform.size == 0 or num_bins <= 0:
        return []
    if len(waveform) <= num_bins:
        return [round(float(abs(x)), 4) for x in waveform]
    edges = np.linspace(0, len(waveform), num_bins + 1, dtype=int)
    peaks = [
        round(float(np.max(np.abs(waveform[edges[i] : edges[i + 1]]))), 4)
        for i in range(num_bins)
    ]
    return peaks


def preprocess_audio_file(
    file_path: Path,
    min_duration_sec: float = 1.0,
    max_duration_sec: float = 300.0,
    window_samples: int = AASIST_DEFAULT_WINDOW_SAMPLES,
    hop_samples: int = AASIST_DEFAULT_HOP_SAMPLES,
    min_snr_db: float = 8.0,
    max_clipping_ratio: float = 0.05,
) -> PreprocessedAudio:
    """
    End-to-end validation, decoding, quality assessment, and windowing for an audio file.
    """
    waveform, orig_sr, orig_ch, detected_format, decode_steps = decode_audio_to_mono_16k(
        file_path, target_sr=TARGET_SAMPLE_RATE
    )

    duration_sec = float(len(waveform) / TARGET_SAMPLE_RATE)
    if duration_sec < min_duration_sec:
        raise AudioValidationError(
            f"Audio duration ({duration_sec:.2f}s) is shorter than minimum required ({min_duration_sec:.2f}s).",
            error_code="audio_too_short",
        )
    if duration_sec > max_duration_sec:
        raise AudioValidationError(
            f"Audio duration ({duration_sec:.2f}s) exceeds maximum allowed ({max_duration_sec:.2f}s).",
            error_code="audio_too_long",
        )

    quality = assess_audio_quality(
        waveform=waveform,
        sample_rate=TARGET_SAMPLE_RATE,
        orig_sr=orig_sr,
        orig_channels=orig_ch,
        min_snr_db=min_snr_db,
        max_clipping_ratio=max_clipping_ratio,
    )

    segments, seg_steps = segment_waveform(
        waveform=waveform,
        sample_rate=TARGET_SAMPLE_RATE,
        window_samples=window_samples,
        hop_samples=hop_samples,
        pad_short_tail_to=window_samples,
    )

    peaks = compute_waveform_peaks(waveform, num_bins=140)
    all_steps = decode_steps + [f"quality_check: rms={quality.rms_dbfs}dBFS, snr={quality.estimated_snr_db}dB, silence_ratio={quality.silence_ratio}"] + seg_steps

    return PreprocessedAudio(
        detected_format=detected_format,
        waveform_16k=waveform,
        sample_rate=TARGET_SAMPLE_RATE,
        duration_sec=round(duration_sec, 4),
        quality=quality,
        segments=segments,
        waveform_peaks=peaks,
        preprocessing_steps=all_steps,
    )

