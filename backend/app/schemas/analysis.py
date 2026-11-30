"""Pydantic schemas for VoiceClone Shield API requests and responses."""

from __future__ import annotations

from datetime import datetime
from typing import Any, Dict, List, Literal, Optional

from pydantic import BaseModel, Field


class CallerContextInput(BaseModel):
    """Optional user-supplied call context (Signal D)."""

    unknown_caller: Optional[bool] = Field(
        default=None, description="True if caller number is unknown/unverified."
    )
    claims_authority: Optional[bool] = Field(
        default=None, description="True if caller claims to be bank, police, CBI, RBI, etc."
    )
    asks_for_money_or_credentials: Optional[bool] = Field(
        default=None, description="True if caller asks for money, OTP, UPI PIN, or KYC action."
    )
    known_contact: Optional[bool] = Field(
        default=None, description="True if caller is a known personal/business contact."
    )
    callback_verified: Optional[bool] = Field(
        default=None, description="True if user independently verified via official/known number."
    )
    notes: Optional[str] = Field(default=None, max_length=500)


class AudioUploadResponse(BaseModel):
    upload_id: str
    filename: str
    detected_format: str
    file_size_bytes: int
    duration_sec: float
    sample_rate_original: int
    channels_original: int
    retain_audio_consented: bool
    message: str


class AudioQualitySchema(BaseModel):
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
    quality_warnings: List[str]


class SegmentInferenceSchema(BaseModel):
    segment_index: int
    start_sec: float
    end_sec: float
    bonafide_logit: float
    spoof_logit: float
    logit_margin: float
    verdict: Literal["bona_fide", "spoof_suspicious", "inconclusive"]
    is_padded: bool


class DeepfakeAssessmentSchema(BaseModel):
    model_name: str
    model_version: str
    architecture: str
    checkpoint_loaded: bool
    demo_mode: bool
    score_description: str
    aggregate_bonafide_logit: float
    aggregate_spoof_logit: float
    aggregate_logit_margin: float
    min_segment_logit_margin: float
    verdict: Literal["bona_fide", "spoof_suspicious", "inconclusive"]
    segments: List[SegmentInferenceSchema]
    notes: List[str]


class TranscriptSegmentSchema(BaseModel):
    segment_index: int
    start_sec: float
    end_sec: float
    text: str
    avg_logprob: Optional[float] = None
    no_speech_prob: Optional[float] = None


class SpeechTranscriptionSchema(BaseModel):
    backend: str
    status: Literal["completed", "low_confidence", "unsupported_language", "unavailable", "empty_speech"]
    transcript: str
    language_code: Optional[str] = None
    language_name: Optional[str] = None
    language_supported: bool
    confidence_level: Literal["high", "medium", "low", "unavailable"]
    mean_logprob: Optional[float] = None
    segments: List[TranscriptSegmentSchema]
    warnings: List[str]


class FlaggedPhraseSchema(BaseModel):
    category: str
    category_label: str
    matched_text: str
    severity: float
    start_sec: Optional[float] = None
    end_sec: Optional[float] = None


class ScamIntentSchema(BaseModel):
    verdict: Literal["scam_indicators_detected", "isolated_keyword_only", "no_scam_intent_detected"]
    intent_score: float
    detected_categories: List[str]
    flagged_phrases: List[FlaggedPhraseSchema]
    isolated_keywords_found: List[str]
    explanation: str


class SignalContributionSchema(BaseModel):
    signal_id: Literal["anti_spoofing", "scam_intent", "audio_quality", "caller_context"]
    label: str
    status: str
    direction: Literal["risk_increasing", "reassuring", "uncertain", "neutral"]
    summary: str
    details: Dict[str, Any] = Field(default_factory=dict)


class RiskAssessmentSchema(BaseModel):
    overall_assessment: Literal["likely_genuine", "suspicious", "inconclusive"]
    reliability_status: Literal["reliable", "degraded", "demo_mode"]
    signal_contributions: List[SignalContributionSchema]
    indicators: List[str]
    explainable_summary: str
    safety_recommendations: List[str]
    limitations_notice: str
    thresholds_used: Dict[str, float]


class AnalysisResponse(BaseModel):
    analysis_id: str
    created_at: datetime
    filename: str
    detected_format: str
    file_size_bytes: int
    processing_latency_ms: float
    audio_retained: bool
    retention_consent_recorded: bool
    audio_quality: AudioQualitySchema
    waveform_peaks: List[float]
    preprocessing_steps: List[str]
    deepfake_assessment: DeepfakeAssessmentSchema
    speech_transcription: SpeechTranscriptionSchema
    scam_intent: ScamIntentSchema
    risk_assessment: RiskAssessmentSchema
    caller_context: Optional[CallerContextInput] = None
    report_hash: str


class AnalysisSummaryItem(BaseModel):
    analysis_id: str
    created_at: datetime
    filename: str
    detected_format: str
    duration_sec: float
    overall_assessment: Literal["likely_genuine", "suspicious", "inconclusive"]
    deepfake_verdict: Literal["bona_fide", "spoof_suspicious", "inconclusive"]
    scam_verdict: Literal["scam_indicators_detected", "isolated_keyword_only", "no_scam_intent_detected"]
    aggregate_logit_margin: float
    language_code: Optional[str] = None
    model_version: str
    processing_latency_ms: float
    audio_retained: bool
    demo_mode: bool


class AnalysisHistoryResponse(BaseModel):
    total: int
    items: List[AnalysisSummaryItem]
    stats: Dict[str, Any]


class ReportResponse(BaseModel):
    analysis_id: str
    generated_at: datetime
    report_hash: str
    hash_purpose_note: str
    limitations_notice: str
    analysis: AnalysisResponse


class DeleteAnalysisResponse(BaseModel):
    analysis_id: str
    deleted: bool
    message: str


class SystemHealthResponse(BaseModel):
    status: Literal["healthy", "degraded"]
    app_name: str
    app_version: str
    environment: str
    database_connected: bool
    database_dialect: str
    aasist_checkpoint_loaded: bool
    demo_mode_active: bool
    asr_status: Dict[str, Any]
    privacy_status: Dict[str, Any]
    total_analyses: int
    average_latency_ms: float


class ModelsListResponse(BaseModel):
    anti_spoofing_models: List[Dict[str, Any]]
    asr_models: List[Dict[str, Any]]
    risk_thresholds: Dict[str, float]

