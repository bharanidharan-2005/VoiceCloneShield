"""Unit tests for audio validation, magic-byte inspection, decoding, quality checks, and windowing."""

from __future__ import annotations

import shutil
import subprocess
from pathlib import Path

import numpy as np
import pytest
import soundfile as sf

from ml.preprocessing.audio_pipeline import (
    AASIST_DEFAULT_HOP_SAMPLES,
    AASIST_DEFAULT_WINDOW_SAMPLES,
    AudioValidationError,
    detect_audio_format,
    preprocess_audio_file,
)


def _write_sine_wav(path: Path, sr: int = 44100, duration_sec: float = 6.0, channels: int = 2, amp: float = 0.4) -> None:
    t = np.linspace(0, duration_sec, int(sr * duration_sec), endpoint=False, dtype=np.float32)
    mono = amp * np.sin(2.0 * np.pi * 220.0 * t)
    if channels == 1:
        data = mono
    else:
        data = np.stack([mono, 0.8 * mono], axis=1)
    sf.write(str(path), data, sr, subtype="PCM_16")


def test_magic_byte_rejects_spoofed_extension():
    assert detect_audio_format(b"<html>not audio</html>") is None
    assert detect_audio_format(b"RIFF1234WAVEfmt ") == "wav"
    assert detect_audio_format(b"OggS\x00\x02") is None  # < 12 bytes
    assert detect_audio_format(b"OggS\x00\x02\x00\x00\x00\x00\x00\x00") == "ogg"
    assert detect_audio_format(b"ID3\x04\x00\x00\x00\x00\x00\x00\x00\x00") == "mp3"


def test_empty_and_corrupted_and_short_files(tmp_path: Path):
    empty_file = tmp_path / "empty.wav"
    empty_file.write_bytes(b"")
    with pytest.raises(AudioValidationError) as exc:
        preprocess_audio_file(empty_file)
    assert exc.value.error_code == "empty_audio"

    fake_wav = tmp_path / "fake.wav"
    fake_wav.write_bytes(b"NOT_A_WAV_HEADER_PAYLOAD_123456")
    with pytest.raises(AudioValidationError) as exc2:
        preprocess_audio_file(fake_wav)
    assert exc2.value.error_code == "unsupported_format"

    short_wav = tmp_path / "short.wav"
    _write_sine_wav(short_wav, sr=16000, duration_sec=0.4, channels=1)
    with pytest.raises(AudioValidationError) as exc3:
        preprocess_audio_file(short_wav, min_duration_sec=1.0)
    assert exc3.value.error_code == "audio_too_short"


def test_stereo_resample_and_overlapping_windows(tmp_path: Path):
    wav_path = tmp_path / "stereo_6s.wav"
    _write_sine_wav(wav_path, sr=44100, duration_sec=6.0, channels=2, amp=0.35)

    res = preprocess_audio_file(
        wav_path,
        window_samples=AASIST_DEFAULT_WINDOW_SAMPLES,
        hop_samples=AASIST_DEFAULT_HOP_SAMPLES,
    )
    assert res.detected_format == "wav"
    assert res.sample_rate == 16000
    assert res.quality.sample_rate_original == 44100
    assert res.quality.channels_original == 2
    assert not res.quality.is_silent
    assert len(res.segments) >= 2
    assert res.segments[0].start_sec == 0.0
    assert res.segments[0].end_sec == pytest.approx(64600 / 16000, abs=1e-3)
    assert res.segments[1].start_sec == pytest.approx(1.0, abs=1e-3)
    assert all(seg.waveform.shape == (64600,) for seg in res.segments)


def test_silent_and_clipped_quality_detection(tmp_path: Path):
    silent_wav = tmp_path / "silent.wav"
    sf.write(str(silent_wav), np.zeros(16000 * 3, dtype=np.float32), 16000)
    res_silent = preprocess_audio_file(silent_wav)
    assert res_silent.quality.is_silent is True
    assert res_silent.quality.is_low_quality is True

    clipped_wav = tmp_path / "clipped.wav"
    t = np.linspace(0, 3.0, 16000 * 3, endpoint=False, dtype=np.float32)
    square_clipped = np.where(np.sin(2 * np.pi * 300 * t) >= 0, 1.0, -1.0).astype(np.float32)
    sf.write(str(clipped_wav), square_clipped, 16000, subtype="FLOAT")
    res_clipped = preprocess_audio_file(clipped_wav)
    assert res_clipped.quality.is_clipped is True
    assert res_clipped.quality.clipping_ratio > 0.05


@pytest.mark.skipif(shutil.which("ffmpeg") is None, reason="FFmpeg required for MP3/OGG transcoding test")
def test_mp3_and_ogg_decoding(tmp_path: Path):
    src_wav = tmp_path / "source.wav"
    _write_sine_wav(src_wav, sr=16000, duration_sec=4.5, channels=1, amp=0.3)

    mp3_path = tmp_path / "sample.mp3"
    ogg_path = tmp_path / "sample.ogg"
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", str(src_wav), str(mp3_path)], check=True)
    subprocess.run(["ffmpeg", "-y", "-v", "error", "-i", str(src_wav), "-c:a", "libvorbis", str(ogg_path)], check=True)

    mp3_res = preprocess_audio_file(mp3_path)
    ogg_res = preprocess_audio_file(ogg_path)
    assert mp3_res.detected_format == "mp3"
    assert ogg_res.detected_format == "ogg"
    assert mp3_res.sample_rate == 16000
    assert ogg_res.sample_rate == 16000

