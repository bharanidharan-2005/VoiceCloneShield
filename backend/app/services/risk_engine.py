"""
Adaptive Risk Engine for VoiceClone Shield.

Combines four independent signals into an explainable assessment:
  A. Anti-spoofing assessment (AASIST raw logits / verdict)
  B. Scam-intent assessment (multilingual phrase + contextual classifier)
  C. Audio quality & model reliability (SNR, clipping, silence, speech duration, ASR confidence)
  D. Available caller context (optional user-supplied call metadata)

Design principles:
- Uses configurable, calibration-ready validation thresholds (RiskThresholds).
- Never assigns arbitrary "scientific" weights or claims 100% certainty.
- Does not treat an isolated keyword as proof of fraud.
- Keeps all four signal contributions transparent and inspectable.
"""

from __future__ import annotations

from dataclasses import asdict
from typing import List, Optional

from app.core.thresholds import RiskThresholds
from app.schemas.analysis import (
    CallerContextInput,
    RiskAssessmentSchema,
    SignalContributionSchema,
)
from app.services.asr_service import ASRResult
from app.services.detector_base import DeepfakeDetectionResult
from app.services.scam_intent_service import ScamIntentResult
from ml.preprocessing.audio_pipeline import AudioQualityMetrics

LIMITATIONS_NOTICE = (
    "AI Detection Limitations: VoiceClone Shield provides probabilistic risk indicators, "
    "NOT legal proof or positive criminal identification. Anti-spoofing scores can be "
    "affected by telephony codecs, packet loss, background noise, or unseen voice synthesis "
    "systems. Multilingual ASR accuracy varies across accents, code-switching, and noisy audio. "
    "Do not treat model output as conclusive proof that a recording is AI-generated or authentic."
)


class AdaptiveRiskEngine:
    """Combines independent acoustic, linguistic, quality, and context signals."""

    def __init__(self, thresholds: RiskThresholds):
        self.thresholds = thresholds

    def evaluate(
        self,
        deepfake: DeepfakeDetectionResult,
        scam_intent: ScamIntentResult,
        quality: AudioQualityMetrics,
        asr: ASRResult,
        caller_context: Optional[CallerContextInput] = None,
    ) -> RiskAssessmentSchema:
        contributions: List[SignalContributionSchema] = []
        indicators: List[str] = []

        # --- Signal C: Audio Quality & Model Reliability ---
        quality_issues: List[str] = list(quality.quality_warnings)
        if quality.active_speech_sec < self.thresholds.min_speech_duration_sec:
            quality_issues.append(
                f"Active speech duration ({quality.active_speech_sec:.2f}s) is below "
                f"reliability minimum ({self.thresholds.min_speech_duration_sec:.2f}s)."
            )
        if asr.status in {"low_confidence", "unsupported_language", "empty_speech"}:
            quality_issues.extend(asr.warnings)

        if deepfake.demo_mode:
            reliability_status = "demo_mode"
            quality_direction = "uncertain"
            quality_status = "demo_mode"
            quality_summary = "Anti-spoofing checkpoint is running in demo mode; acoustic predictions are disabled."
            indicators.append("AASIST checkpoint missing — operating in explicitly labelled demo mode.")
        elif quality.is_silent or quality.silence_ratio > self.thresholds.max_silence_ratio:
            reliability_status = "degraded"
            quality_direction = "uncertain"
            quality_status = "near_silent"
            quality_summary = "Recording is mostly silent; insufficient vocal content for reliable forensic scoring."
            indicators.append("Audio lacks sufficient voiced speech for reliable deepfake evaluation.")
        elif quality.is_low_quality or quality.active_speech_sec < self.thresholds.min_speech_duration_sec:
            reliability_status = "degraded"
            quality_direction = "uncertain"
            quality_status = "degraded"
            quality_summary = "; ".join(quality_issues) if quality_issues else "Degraded signal quality reduces model confidence."
            indicators.append("Degraded signal quality (low SNR, clipping, or short speech) lowers assessment reliability.")
        else:
            reliability_status = "reliable"
            quality_direction = "reassuring"
            quality_status = "good"
            quality_summary = (
                f"Clear speech signal ({quality.active_speech_sec:.1f}s active speech, "
                f"est. SNR {quality.estimated_snr_db:.1f} dB, clipping {quality.clipping_ratio * 100:.2f}%)."
            )

        contributions.append(
            SignalContributionSchema(
                signal_id="audio_quality",
                label="Audio Quality & Model Reliability",
                status=quality_status,
                direction=quality_direction,
                summary=quality_summary,
                details={
                    "active_speech_sec": quality.active_speech_sec,
                    "estimated_snr_db": quality.estimated_snr_db,
                    "clipping_ratio": quality.clipping_ratio,
                    "silence_ratio": quality.silence_ratio,
                    "asr_confidence": asr.confidence_level,
                },
            )
        )

        # --- Signal A: Anti-Spoofing Assessment ---
        if deepfake.demo_mode:
            df_direction = "uncertain"
            df_summary = "Demo mode active (no real checkpoint loaded); acoustic verdict forced to inconclusive."
        elif deepfake.verdict == "spoof_suspicious":
            df_direction = "risk_increasing"
            df_summary = (
                f"AASIST detected synthetic/spoof acoustic artifacts "
                f"(mean logit margin {deepfake.aggregate_logit_margin:.2f}, "
                f"worst segment {deepfake.min_segment_logit_margin:.2f}; negative values indicate spoof)."
            )
            indicators.append(
                f"Anti-spoofing model flagged synthetic acoustic patterns (logit margin {deepfake.aggregate_logit_margin:.2f})."
            )
        elif deepfake.verdict == "bona_fide":
            df_direction = "reassuring"
            df_summary = (
                f"AASIST scores align with bona fide speech "
                f"(mean logit margin {deepfake.aggregate_logit_margin:.2f} >= {self.thresholds.bonafide_margin_high:.2f})."
            )
            indicators.append(
                f"Anti-spoofing acoustic scores align with natural human speech (logit margin {deepfake.aggregate_logit_margin:.2f})."
            )
        else:
            df_direction = "uncertain"
            df_summary = (
                f"AASIST logit margin ({deepfake.aggregate_logit_margin:.2f}) falls within the "
                f"uncertain band [{self.thresholds.spoof_margin_low:.2f}, {self.thresholds.bonafide_margin_high:.2f}]."
            )
            indicators.append("Anti-spoofing acoustic score fell in the ambiguous threshold zone.")

        contributions.append(
            SignalContributionSchema(
                signal_id="anti_spoofing",
                label="AASIST Anti-Spoofing Detector",
                status=deepfake.verdict,
                direction=df_direction,
                summary=df_summary,
                details={
                    "aggregate_bonafide_logit": deepfake.aggregate_bonafide_logit,
                    "aggregate_spoof_logit": deepfake.aggregate_spoof_logit,
                    "aggregate_logit_margin": deepfake.aggregate_logit_margin,
                    "min_segment_logit_margin": deepfake.min_segment_logit_margin,
                },
            )
        )

        # --- Signal B: Scam-Intent Assessment ---
        if asr.status == "unavailable":
            scam_direction = "uncertain"
            scam_summary = "ASR model unavailable; linguistic scam-intent signal could not be evaluated."
        elif scam_intent.verdict == "scam_indicators_detected":
            scam_direction = "risk_increasing"
            scam_summary = scam_intent.explanation
            indicators.append(scam_intent.explanation)
        elif scam_intent.verdict == "isolated_keyword_only":
            scam_direction = "neutral"
            scam_summary = scam_intent.explanation
            indicators.append(
                "Isolated financial/urgency keyword noted without corroborating coercion context (not treated as fraud)."
            )
        else:
            scam_direction = "reassuring"
            scam_summary = scam_intent.explanation

        contributions.append(
            SignalContributionSchema(
                signal_id="scam_intent",
                label="Multilingual Scam-Intent Context",
                status=scam_intent.verdict if asr.status != "unavailable" or scam_intent.flagged_phrases else "unavailable",
                direction=scam_direction,
                summary=scam_summary,
                details={
                    "intent_score": scam_intent.intent_score,
                    "detected_categories": scam_intent.detected_categories,
                    "flagged_phrase_count": len(scam_intent.flagged_phrases),
                    "isolated_keywords": scam_intent.isolated_keywords_found,
                },
            )
        )

        # --- Signal D: Caller Context (Optional User-Supplied) ---
        ctx_risk_flags = 0
        ctx_safe_flags = 0
        ctx_notes: List[str] = []
        if caller_context is not None:
            if caller_context.unknown_caller:
                ctx_risk_flags += 1
                ctx_notes.append("unknown/unverified caller")
            if caller_context.claims_authority:
                ctx_risk_flags += 1
                ctx_notes.append("claims institutional/police authority")
            if caller_context.asks_for_money_or_credentials:
                ctx_risk_flags += 1
                ctx_notes.append("requests money, OTP, or PIN")
            if caller_context.known_contact:
                ctx_safe_flags += 1
                ctx_notes.append("caller marked as known contact")
            if caller_context.callback_verified:
                ctx_safe_flags += 2
                ctx_notes.append("independently callback-verified")

        if caller_context is None or not ctx_notes:
            ctx_status = "not_supplied"
            ctx_direction = "neutral"
            ctx_summary = "No caller context metadata supplied by user."
        elif ctx_risk_flags >= 2 and not caller_context.callback_verified:
            ctx_status = "high_risk_context"
            ctx_direction = "risk_increasing"
            ctx_summary = "Caller context raises risk: " + ", ".join(ctx_notes) + "."
            indicators.append(f"Caller context warning: {', '.join(ctx_notes)}.")
        elif ctx_safe_flags >= 2:
            ctx_status = "verified_context"
            ctx_direction = "reassuring"
            ctx_summary = "Caller context provides verification signals: " + ", ".join(ctx_notes) + "."
        else:
            ctx_status = "partial_context"
            ctx_direction = "neutral"
            ctx_summary = "Supplied caller context: " + ", ".join(ctx_notes) + "."

        contributions.append(
            SignalContributionSchema(
                signal_id="caller_context",
                label="Caller Context (User-Supplied)",
                status=ctx_status,
                direction=ctx_direction,
                summary=ctx_summary,
                details=caller_context.model_dump() if caller_context else {},
            )
        )

        # --- Final Assessment Combination ---
        has_strong_scam = scam_intent.verdict == "scam_indicators_detected"
        has_spoof = (not deepfake.demo_mode) and (deepfake.verdict == "spoof_suspicious")
        has_bonafide = (not deepfake.demo_mode) and (deepfake.verdict == "bona_fide")
        high_risk_caller = ctx_risk_flags >= 2 and not (caller_context and caller_context.callback_verified)

        if quality.is_silent:
            overall = "inconclusive"
            summary = (
                "Assessment is INCONCLUSIVE because the recording is silent or lacks sufficient "
                "speech energy for anti-spoofing and speech analysis."
            )
        elif has_spoof and has_strong_scam:
            overall = "suspicious"
            summary = (
                "Assessment is SUSPICIOUS: both AASIST acoustic analysis (spoof-suspicious patterns) "
                "and multilingual scam-intent detection flagged risk indicators."
            )
        elif has_spoof:
            if reliability_status == "degraded":
                overall = "inconclusive"
                summary = (
                    "Assessment is INCONCLUSIVE: AASIST flagged potential spoof patterns, but "
                    "degraded audio quality (low SNR/clipping/short speech) prevents a reliable call."
                )
            else:
                overall = "suspicious"
                summary = (
                    "Assessment is SUSPICIOUS: AASIST detected synthetic/spoof acoustic artifacts. "
                    "Even without confirmed scam phrases, treat unexpected voice requests cautiously."
                )
        elif has_strong_scam:
            overall = "suspicious"
            if has_bonafide:
                summary = (
                    "Assessment is SUSPICIOUS: although acoustic scores resemble human speech, "
                    "strong social-engineering / scam-intent patterns were detected in the transcript "
                    "(human scammers can still execute voice fraud without AI cloning)."
                )
            else:
                summary = (
                    "Assessment is SUSPICIOUS: strong multilingual scam-intent indicators were detected."
                )
        elif deepfake.demo_mode or deepfake.verdict == "inconclusive" or reliability_status == "degraded":
            if high_risk_caller and scam_intent.verdict == "isolated_keyword_only":
                overall = "suspicious"
                summary = (
                    "Assessment is SUSPICIOUS based on high-risk caller context combined with "
                    "financial/authority keywords, though acoustic verification was inconclusive."
                )
            else:
                overall = "inconclusive"
                summary = (
                    "Assessment is INCONCLUSIVE: acoustic evidence or signal reliability is insufficient "
                    "to classify this recording cleanly as genuine or spoofed."
                )
        elif has_bonafide and high_risk_caller:
            overall = "suspicious"
            summary = (
                "Assessment is SUSPICIOUS: caller context reports high-risk social-engineering "
                "behavior despite natural-sounding speech acoustics."
            )
        else:
            overall = "likely_genuine"
            summary = (
                "Assessment is LIKELY GENUINE: AASIST acoustic scores align with bona fide speech, "
                "audio quality passed reliability checks, and no multi-indicator scam coercion was detected."
            )

        recommendations = self._build_recommendations(overall, scam_intent, has_spoof, quality)

        return RiskAssessmentSchema(
            overall_assessment=overall,
            reliability_status=reliability_status,
            signal_contributions=contributions,
            indicators=indicators or ["No elevated synthetic or scam indicators triggered."],
            explainable_summary=summary,
            safety_recommendations=recommendations,
            limitations_notice=LIMITATIONS_NOTICE,
            thresholds_used=asdict(self.thresholds),
        )

    @staticmethod
    def _build_recommendations(
        overall: str,
        scam_intent: ScamIntentResult,
        has_spoof: bool,
        quality: AudioQualityMetrics,
    ) -> List[str]:
        recs: List[str] = []
        if overall == "suspicious":
            recs.append(
                "Do NOT transfer money, share OTPs, UPI PINs, MPINs, or approve collect requests based on this call."
            )
            recs.append(
                "Disconnect and independently call back the family member or institution using an official, previously saved number."
            )
            if "arrest_threat" in scam_intent.detected_categories or "impersonation_claim" in scam_intent.detected_categories:
                recs.append(
                    "Indian law enforcement, CBI, RBI, and customs do NOT conduct 'digital arrest' or demand clearance fees over video/voice calls."
                )
            if has_spoof:
                recs.append(
                    "Establish a private family verification passphrase before acting on urgent voice messages."
                )
            recs.append(
                "In India, report suspected financial or cyber-voice fraud immediately via the National Cyber Crime Helpline (1930) or cybercrime.gov.in."
            )
        elif overall == "inconclusive":
            recs.append(
                "Treat the recording with caution because signal quality or acoustic evidence was inconclusive."
            )
            if quality.is_low_quality or quality.is_silent:
                recs.append(
                    "If possible, re-submit a clearer recording with at least 2–4 seconds of unobstructed speech."
                )
            recs.append(
                "Verify any financial or urgent request through an independent secondary channel."
            )
        else:
            recs.append(
                "No strong synthetic speech or scam coercion indicators were detected, though AI detectors are not infallible."
            )
            recs.append(
                "Continue standard verification hygiene: never share OTPs, UPI PINs, or passwords over any voice call."
            )
        return recs

