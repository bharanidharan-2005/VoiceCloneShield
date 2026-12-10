"""Unit tests for AASIST detector, multilingual scam-intent detection, risk engine, and evaluation metrics."""

from __future__ import annotations

from pathlib import Path

import numpy as np
import pytest

from app.core.config import get_settings
from app.core.thresholds import RiskThresholds
from app.schemas.analysis import CallerContextInput
from app.services.aasist_detector import AASISTDetector, CheckpointUnavailableError
from app.services.asr_service import ASRResult, TranscriptSegment
from app.services.detector_base import DeepfakeDetectionResult, SegmentInferenceResult
from app.services.risk_engine import AdaptiveRiskEngine
from app.services.scam_intent_service import ScamIntentDetector
from ml.evaluation.metrics import compute_classification_metrics, evaluate_stratified
from ml.preprocessing.audio_pipeline import AudioQualityMetrics, AudioSegment


def test_scam_intent_multilingual_and_isolated_keyword_guard():
    detector = ScamIntentDetector()

    # English + Tanglish + Hinglish scam test cases
    eng_scam = detector.analyze(
        "This is CBI officer calling about a digital arrest warrant. Do not tell anyone and share your OTP immediately.",
        segments=[
            TranscriptSegment(0, 0.0, 3.0, "This is CBI officer calling about a digital arrest warrant."),
            TranscriptSegment(1, 3.0, 6.0, "Do not tell anyone and share your OTP immediately."),
        ],
    )
    assert eng_scam.verdict == "scam_indicators_detected"
    assert "arrest_threat" in eng_scam.detected_categories
    assert "otp_request" in eng_scam.detected_categories
    assert any(fp.start_sec == 3.0 for fp in eng_scam.flagged_phrases)

    tanglish_scam = detector.analyze(
        "Bank la irundhu pesuren, unga account freeze aagum. Udane panam anuppunga, yaarukkum solladheenga."
    )
    assert tanglish_scam.verdict == "scam_indicators_detected"
    assert "impersonation_claim" in tanglish_scam.detected_categories
    assert "secrecy_demand" in tanglish_scam.detected_categories

    hinglish_scam = detector.analyze(
        "Main police station se bol raha hoon. Kisi ko mat batana, turant paise bhejo aur UPI PIN batao."
    )
    assert hinglish_scam.verdict == "scam_indicators_detected"

    # Isolated keyword must NOT prove fraud
    benign = detector.analyze("Hey, I reached the bank safely and will transfer the rent tomorrow.")
    assert benign.verdict != "scam_indicators_detected"

    advice = detector.analyze("Remember never to share your OTP or PIN with anyone on a call.")
    assert advice.verdict != "scam_indicators_detected"


def test_real_aasist_checkpoint_inference_and_missing_checkpoint_behavior(tmp_path: Path):
    settings = get_settings()
    real_detector = AASISTDetector(
        repo_dir=Path(settings.AASIST_REPO_DIR),
        config_path=Path(settings.AASIST_CONFIG_PATH),
        checkpoint_path=Path(settings.AASIST_CHECKPOINT_PATH),
    )
    assert real_detector.is_ready() is True
    assert real_detector.get_model_info()["demo_mode"] is False

    seg = AudioSegment(
        segment_index=0,
        start_sec=0.0,
        end_sec=4.0375,
        original_samples=64600,
        padded_samples=64600,
        is_padded=False,
        waveform=(0.1 * np.sin(2 * np.pi * 180 * np.linspace(0, 4.0375, 64600))).astype(np.float32),
    )
    res = real_detector.predict_segments([seg])
    assert res.checkpoint_loaded is True
    assert res.demo_mode is False
    assert res.verdict in {"bona_fide", "spoof_suspicious", "inconclusive"}
    assert len(res.segments) == 1

    # Missing checkpoint with demo mode disabled raises CheckpointUnavailableError
    strict_missing = AASISTDetector(
        repo_dir=tmp_path,
        config_path=tmp_path / "missing.conf",
        checkpoint_path=tmp_path / "missing.pth",
        allow_demo_mode=False,
    )
    with pytest.raises(CheckpointUnavailableError):
        strict_missing.predict_segments([seg])

    # Missing checkpoint with demo mode enabled returns explicitly marked inconclusive demo output
    demo_detector = AASISTDetector(
        repo_dir=tmp_path,
        config_path=tmp_path / "missing.conf",
        checkpoint_path=tmp_path / "missing.pth",
        allow_demo_mode=True,
    )
    demo_res = demo_detector.predict_segments([seg])
    assert demo_res.demo_mode is True
    assert demo_res.verdict == "inconclusive"


def _dummy_quality(is_silent: bool = False, is_low_quality: bool = False) -> AudioQualityMetrics:
    return AudioQualityMetrics(
        duration_sec=5.0,
        sample_rate_original=16000,
        channels_original=1,
        sample_rate_target=16000,
        rms_dbfs=-22.0 if not is_silent else -70.0,
        peak_amplitude=0.5 if not is_silent else 0.0,
        clipping_ratio=0.0,
        silence_ratio=0.1 if not is_silent else 1.0,
        active_speech_sec=4.5 if not is_silent else 0.0,
        estimated_snr_db=20.0 if not is_low_quality else 4.0,
        is_silent=is_silent,
        is_clipped=False,
        is_low_quality=is_low_quality,
        quality_warnings=[],
    )


def _dummy_deepfake(verdict: str, margin: float, demo_mode: bool = False) -> DeepfakeDetectionResult:
    return DeepfakeDetectionResult(
        model_name="AASIST",
        model_version="aasist-v1",
        architecture="AASIST",
        checkpoint_loaded=not demo_mode,
        demo_mode=demo_mode,
        score_description="logit margin",
        aggregate_bonafide_logit=margin / 2,
        aggregate_spoof_logit=-margin / 2,
        aggregate_logit_margin=margin,
        min_segment_logit_margin=margin,
        verdict=verdict,
        segments=[SegmentInferenceResult(0, 0.0, 4.0, margin / 2, -margin / 2, margin, verdict, False)],
    )


def test_adaptive_risk_engine_combinations():
    engine = AdaptiveRiskEngine(RiskThresholds())
    scam_detector = ScamIntentDetector()
    good_asr = ASRResult("faster_whisper", "completed", "Hello, let us meet at 5 pm.", "en", "English", True, "high")
    scam_asr = ASRResult(
        "faster_whisper",
        "completed",
        "Your account will be frozen. Share the OTP and transfer money immediately.",
        "en",
        "English",
        True,
        "high",
    )

    # 1. Likely genuine
    out_gen = engine.evaluate(
        _dummy_deepfake("bona_fide", 3.5),
        scam_detector.analyze(good_asr.transcript),
        _dummy_quality(),
        good_asr,
        CallerContextInput(known_contact=True, callback_verified=True),
    )
    assert out_gen.overall_assessment == "likely_genuine"

    # 2. Suspicious due to spoof acoustics even without scam words
    out_spoof = engine.evaluate(
        _dummy_deepfake("spoof_suspicious", -4.2),
        scam_detector.analyze(good_asr.transcript),
        _dummy_quality(),
        good_asr,
    )
    assert out_spoof.overall_assessment == "suspicious"

    # 3. Suspicious due to scam intent even with bona fide voice (human scammer)
    out_human_scam = engine.evaluate(
        _dummy_deepfake("bona_fide", 2.8),
        scam_detector.analyze(scam_asr.transcript),
        _dummy_quality(),
        scam_asr,
    )
    assert out_human_scam.overall_assessment == "suspicious"

    # 4. Inconclusive when silent or degraded
    out_inc = engine.evaluate(
        _dummy_deepfake("spoof_suspicious", -3.0),
        scam_detector.analyze(""),
        _dummy_quality(is_silent=True, is_low_quality=True),
        ASRResult("faster_whisper", "empty_speech", "", None, None, False, "low"),
    )
    assert out_inc.overall_assessment == "inconclusive"


def test_evaluation_metrics_and_stratification():
    y_true = [1, 1, 1, 0, 0, 0]
    scores = [4.2, 2.5, 1.8, -1.2, -3.5, -5.0]
    m = compute_classification_metrics(y_true, scores, spoof_threshold=0.0)
    assert m.eer == 0.0
    assert m.roc_auc == 1.0
    assert m.f1_spoof == 1.0
    assert m.false_acceptance_rate == 0.0
    assert m.false_rejection_rate == 0.0

    # Mixed error case: 1 spoof accepted (>0.0), 1 bona fide rejected (<=0.0)
    m_err = compute_classification_metrics([1, 1, 0, 0], [2.0, -0.5, 0.4, -2.0], spoof_threshold=0.0)
    assert m_err.false_acceptance_rate == 0.5
    assert m_err.false_rejection_rate == 0.5

    rows = [
        {"y_true_bonafide": 1, "score_bonafide": 3.0, "language": "ta"},
        {"y_true_bonafide": 0, "score_bonafide": -2.0, "language": "ta"},
        {"y_true_bonafide": 1, "score_bonafide": 2.5, "language": "hi"},
        {"y_true_bonafide": 0, "score_bonafide": -3.1, "language": "hi"},
    ]
    strat = evaluate_stratified(rows, group_by="language")
    assert set(strat.keys()) == {"hi", "ta"}
    assert strat["ta"].eer == 0.0

