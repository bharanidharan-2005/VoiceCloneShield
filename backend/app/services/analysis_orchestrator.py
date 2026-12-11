"""
End-to-End Audio Analysis Orchestrator (Django ORM persistence).

Coordinates:
1. Secure temporary storage & magic-byte validation
2. Audio preprocessing & quality assessment
3. AASIST anti-spoofing inference
4. Multilingual ASR transcription
5. Multilingual scam-intent detection
6. Adaptive Risk Engine fusion
7. Django ORM persistence & SHA-256 report integrity hashing
8. Guaranteed cleanup of temporary audio unless explicit consent & server retention are enabled
"""

from __future__ import annotations

import shutil
import time
import uuid
from datetime import datetime, timezone
from pathlib import Path
from typing import Optional

from app.core.config import Settings
from app.core.security import (
    compute_report_hash,
    safe_temp_audio_path,
    sanitize_display_filename,
)
from app.core.thresholds import RiskThresholds
from app.schemas.analysis import (
    AnalysisResponse,
    AudioQualitySchema,
    AudioUploadResponse,
    CallerContextInput,
    DeepfakeAssessmentSchema,
    FlaggedPhraseSchema,
    ScamIntentSchema,
    SegmentInferenceSchema,
    SpeechTranscriptionSchema,
    TranscriptSegmentSchema,
)
from app.services.asr_service import ASRAdapter, ASRResult, SUPPORTED_LANGUAGES
from app.services.detector_base import AntiSpoofingDetector
from app.services.risk_engine import AdaptiveRiskEngine
from app.services.scam_intent_service import ScamIntentDetector
from ml.preprocessing.audio_pipeline import (
    AudioValidationError,
    decode_audio_to_mono_16k,
    preprocess_audio_file,
)
from shield_api.models import AnalysisRecord


class AnalysisOrchestrator:
    """Service orchestrating the complete Phase 1 VoiceClone Shield pipeline."""

    def __init__(
        self,
        settings: Settings,
        detector: AntiSpoofingDetector,
        asr_adapter: ASRAdapter,
        scam_detector: ScamIntentDetector,
    ):
        self.settings = settings
        self.detector = detector
        self.asr_adapter = asr_adapter
        self.scam_detector = scam_detector
        self.thresholds = RiskThresholds.from_settings(settings)
        self.risk_engine = AdaptiveRiskEngine(self.thresholds)

    def validate_upload_bytes(
        self,
        raw_bytes: bytes,
        raw_filename: Optional[str],
        retain_audio: bool = False,
        retention_consent: bool = False,
    ) -> AudioUploadResponse:
        """Validate an uploaded audio payload without leaving untracked temp files."""
        if not raw_bytes:
            raise AudioValidationError("Uploaded file is empty (0 bytes).", error_code="empty_audio")
        if len(raw_bytes) > self.settings.max_upload_bytes:
            raise AudioValidationError(
                f"File size ({len(raw_bytes) / (1024 * 1024):.2f} MB) exceeds limit of "
                f"{self.settings.MAX_UPLOAD_SIZE_MB} MB.",
                error_code="file_too_large",
            )

        temp_dir = Path(self.settings.TEMP_UPLOAD_DIR)
        temp_path = safe_temp_audio_path(temp_dir, suffix=".bin")
        upload_id = uuid.uuid4().hex
        display_name = sanitize_display_filename(raw_filename)

        try:
            temp_path.write_bytes(raw_bytes)
            waveform, orig_sr, orig_ch, detected_format, _ = decode_audio_to_mono_16k(temp_path)
            duration_sec = round(float(len(waveform) / 16000), 4)
            if duration_sec < self.settings.MIN_AUDIO_DURATION_SEC:
                raise AudioValidationError(
                    f"Audio duration ({duration_sec:.2f}s) is shorter than minimum "
                    f"{self.settings.MIN_AUDIO_DURATION_SEC:.2f}s.",
                    error_code="audio_too_short",
                )
            if duration_sec > self.settings.MAX_AUDIO_DURATION_SEC:
                raise AudioValidationError(
                    f"Audio duration ({duration_sec:.2f}s) exceeds maximum "
                    f"{self.settings.MAX_AUDIO_DURATION_SEC:.2f}s.",
                    error_code="audio_too_long",
                )

            retained = bool(retain_audio and retention_consent and self.settings.ALLOW_AUDIO_RETENTION)
            if retained:
                ret_dir = Path(self.settings.RETENTION_STORAGE_DIR)
                ret_dir.mkdir(parents=True, exist_ok=True)
                shutil.move(str(temp_path), str(ret_dir / f"{upload_id}.{detected_format}"))

            return AudioUploadResponse(
                upload_id=upload_id,
                filename=display_name,
                detected_format=detected_format,
                file_size_bytes=len(raw_bytes),
                duration_sec=duration_sec,
                sample_rate_original=orig_sr,
                channels_original=orig_ch,
                retain_audio_consented=retained,
                message=(
                    "Audio validated. Retained with recorded consent."
                    if retained
                    else "Audio validated and temporary buffer purged (privacy-by-default)."
                ),
            )
        finally:
            temp_path.unlink(missing_ok=True)

    def analyze_audio_bytes(
        self,
        raw_bytes: bytes,
        raw_filename: Optional[str],
        caller_context: Optional[CallerContextInput] = None,
        language_hint: Optional[str] = None,
        transcript_override: Optional[str] = None,
        retain_audio: bool = False,
        retention_consent: bool = False,
        user: Optional[object] = None,
    ) -> AnalysisResponse:
        """Execute full upload -> preprocess -> AASIST -> ASR -> scam intent -> risk -> persist."""
        started = time.perf_counter()
        if not raw_bytes:
            raise AudioValidationError("Uploaded audio file is empty (0 bytes).", error_code="empty_audio")
        if len(raw_bytes) > self.settings.max_upload_bytes:
            raise AudioValidationError(
                f"File size ({len(raw_bytes) / (1024 * 1024):.2f} MB) exceeds limit of "
                f"{self.settings.MAX_UPLOAD_SIZE_MB} MB.",
                error_code="file_too_large",
            )

        analysis_id = str(uuid.uuid4())
        created_at = datetime.now(timezone.utc)
        display_name = sanitize_display_filename(raw_filename)
        temp_path = safe_temp_audio_path(Path(self.settings.TEMP_UPLOAD_DIR), suffix=".bin")
        retained_path_str: Optional[str] = None
        should_retain = bool(retain_audio and retention_consent and self.settings.ALLOW_AUDIO_RETENTION)

        try:
            temp_path.write_bytes(raw_bytes)

            preprocessed = preprocess_audio_file(
                file_path=temp_path,
                min_duration_sec=self.settings.MIN_AUDIO_DURATION_SEC,
                max_duration_sec=self.settings.MAX_AUDIO_DURATION_SEC,
                window_samples=self.settings.AASIST_WINDOW_SAMPLES,
                hop_samples=self.settings.AASIST_HOP_SAMPLES,
                min_snr_db=self.settings.MIN_SNR_DB_RELIABLE,
                max_clipping_ratio=self.settings.MAX_CLIPPING_RATIO_RELIABLE,
            )

            deepfake_res = self.detector.predict_segments(
                segments=preprocessed.segments,
                bonafide_margin_high=self.thresholds.bonafide_margin_high,
                spoof_margin_low=self.thresholds.spoof_margin_low,
            )

            if transcript_override and transcript_override.strip():
                lang_code = language_hint if language_hint in SUPPORTED_LANGUAGES else "en"
                asr_res = ASRResult(
                    backend="user_supplied_transcript",
                    status="completed",
                    transcript=transcript_override.strip(),
                    language_code=lang_code,
                    language_name=SUPPORTED_LANGUAGES.get(lang_code, {}).get("name", lang_code),
                    language_supported=lang_code in SUPPORTED_LANGUAGES,
                    confidence_level="high",
                    warnings=["Transcript provided directly via API input for scam-context evaluation."],
                )
            else:
                asr_res = self.asr_adapter.transcribe(
                    preprocessed.waveform_16k,
                    language_hint=language_hint,
                )

            scam_res = self.scam_detector.analyze(
                transcript=asr_res.transcript,
                segments=asr_res.segments,
            )

            risk_assessment = self.risk_engine.evaluate(
                deepfake=deepfake_res,
                scam_intent=scam_res,
                quality=preprocessed.quality,
                asr=asr_res,
                caller_context=caller_context,
            )

            if should_retain:
                ret_dir = Path(self.settings.RETENTION_STORAGE_DIR)
                ret_dir.mkdir(parents=True, exist_ok=True)
                dest = (ret_dir / f"{analysis_id}.{preprocessed.detected_format}").resolve()
                shutil.move(str(temp_path), str(dest))
                retained_path_str = str(dest)

            latency_ms = round((time.perf_counter() - started) * 1000.0, 2)

            hash_input = {
                "analysis_id": analysis_id,
                "created_at": created_at.isoformat(),
                "filename": display_name,
                "detected_format": preprocessed.detected_format,
                "file_size_bytes": len(raw_bytes),
                "deepfake_verdict": deepfake_res.verdict,
                "aggregate_logit_margin": deepfake_res.aggregate_logit_margin,
                "scam_verdict": scam_res.verdict,
                "overall_assessment": risk_assessment.overall_assessment,
                "model_version": deepfake_res.model_version,
            }
            report_hash = compute_report_hash(hash_input)

            response = AnalysisResponse(
                analysis_id=analysis_id,
                created_at=created_at,
                filename=display_name,
                detected_format=preprocessed.detected_format,
                file_size_bytes=len(raw_bytes),
                processing_latency_ms=latency_ms,
                audio_retained=bool(retained_path_str),
                retention_consent_recorded=bool(retention_consent),
                audio_quality=AudioQualitySchema(
                    duration_sec=preprocessed.quality.duration_sec,
                    sample_rate_original=preprocessed.quality.sample_rate_original,
                    channels_original=preprocessed.quality.channels_original,
                    sample_rate_target=preprocessed.quality.sample_rate_target,
                    rms_dbfs=preprocessed.quality.rms_dbfs,
                    peak_amplitude=preprocessed.quality.peak_amplitude,
                    clipping_ratio=preprocessed.quality.clipping_ratio,
                    silence_ratio=preprocessed.quality.silence_ratio,
                    active_speech_sec=preprocessed.quality.active_speech_sec,
                    estimated_snr_db=preprocessed.quality.estimated_snr_db,
                    is_silent=preprocessed.quality.is_silent,
                    is_clipped=preprocessed.quality.is_clipped,
                    is_low_quality=preprocessed.quality.is_low_quality,
                    quality_warnings=preprocessed.quality.quality_warnings,
                ),
                waveform_peaks=preprocessed.waveform_peaks,
                preprocessing_steps=preprocessed.preprocessing_steps,
                deepfake_assessment=DeepfakeAssessmentSchema(
                    model_name=deepfake_res.model_name,
                    model_version=deepfake_res.model_version,
                    architecture=deepfake_res.architecture,
                    checkpoint_loaded=deepfake_res.checkpoint_loaded,
                    demo_mode=deepfake_res.demo_mode,
                    score_description=deepfake_res.score_description,
                    aggregate_bonafide_logit=deepfake_res.aggregate_bonafide_logit,
                    aggregate_spoof_logit=deepfake_res.aggregate_spoof_logit,
                    aggregate_logit_margin=deepfake_res.aggregate_logit_margin,
                    min_segment_logit_margin=deepfake_res.min_segment_logit_margin,
                    verdict=deepfake_res.verdict,
                    segments=[
                        SegmentInferenceSchema(
                            segment_index=s.segment_index,
                            start_sec=s.start_sec,
                            end_sec=s.end_sec,
                            bonafide_logit=s.bonafide_logit,
                            spoof_logit=s.spoof_logit,
                            logit_margin=s.logit_margin,
                            verdict=s.verdict,
                            is_padded=s.is_padded,
                        )
                        for s in deepfake_res.segments
                    ],
                    notes=deepfake_res.notes,
                ),
                speech_transcription=SpeechTranscriptionSchema(
                    backend=asr_res.backend,
                    status=asr_res.status,
                    transcript=asr_res.transcript,
                    language_code=asr_res.language_code,
                    language_name=asr_res.language_name,
                    language_supported=asr_res.language_supported,
                    confidence_level=asr_res.confidence_level,
                    mean_logprob=asr_res.mean_logprob,
                    segments=[
                        TranscriptSegmentSchema(
                            segment_index=ts.segment_index,
                            start_sec=ts.start_sec,
                            end_sec=ts.end_sec,
                            text=ts.text,
                            avg_logprob=ts.avg_logprob,
                            no_speech_prob=ts.no_speech_prob,
                        )
                        for ts in asr_res.segments
                    ],
                    warnings=asr_res.warnings,
                ),
                scam_intent=ScamIntentSchema(
                    verdict=scam_res.verdict,
                    intent_score=scam_res.intent_score,
                    detected_categories=scam_res.detected_categories,
                    flagged_phrases=[
                        FlaggedPhraseSchema(
                            category=fp.category,
                            category_label=fp.category_label,
                            matched_text=fp.matched_text,
                            severity=fp.severity,
                            start_sec=fp.start_sec,
                            end_sec=fp.end_sec,
                        )
                        for fp in scam_res.flagged_phrases
                    ],
                    isolated_keywords_found=scam_res.isolated_keywords_found,
                    explanation=scam_res.explanation,
                ),
                risk_assessment=risk_assessment,
                caller_context=caller_context,
                report_hash=report_hash,
            )

            AnalysisRecord.objects.create(
                id=analysis_id,
                user=user,
                created_at=created_at,
                filename=display_name,
                detected_format=preprocessed.detected_format,
                file_size_bytes=len(raw_bytes),
                duration_sec=preprocessed.quality.duration_sec,
                overall_assessment=risk_assessment.overall_assessment,
                deepfake_verdict=deepfake_res.verdict,
                scam_verdict=scam_res.verdict,
                aggregate_logit_margin=deepfake_res.aggregate_logit_margin,
                language_code=asr_res.language_code,
                model_version=deepfake_res.model_version,
                processing_latency_ms=latency_ms,
                demo_mode=deepfake_res.demo_mode,
                audio_retained=bool(retained_path_str),
                retention_consent_recorded=bool(retention_consent),
                retained_audio_path=retained_path_str,
                report_hash=report_hash,
                payload_json=response.model_dump_json(),
            )

            return response
        finally:
            # Always clean up temporary uploaded audio unless moved to consented retention
            temp_path.unlink(missing_ok=True)
