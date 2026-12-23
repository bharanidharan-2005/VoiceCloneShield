package com.voxaegis.app.data.scam

import com.voxaegis.app.core.model.IntentCategory
import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.core.model.ScamIntentVerdict
import com.voxaegis.app.core.model.ScreeningVerdict
import com.voxaegis.app.domain.model.AudioQualityMetrics
import com.voxaegis.app.domain.model.SpoofDetectionResult
import com.voxaegis.app.domain.scam.CombinedRiskAssessment
import com.voxaegis.app.domain.scam.EvidenceCategoryItem
import com.voxaegis.app.domain.scam.KeywordRiskEvaluator
import com.voxaegis.app.domain.scam.KeywordSpottingResult
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Evaluates 6 distinct evidence categories independently before combining into an explainable result:
 * 1) Caller Context
 * 2) Voice Spoof Evidence
 * 3) Suspicious Language (Social Engineering / Secrecy)
 * 4) Emergency Impersonation Indicators
 * 5) Financial Pressure
 * 6) Audio Quality & Model Reliability
 */
@Singleton
class DefaultKeywordRiskEvaluator @Inject constructor() : KeywordRiskEvaluator {

    override fun evaluate(
        callerVerdict: ScreeningVerdict?,
        callerExplanation: String?,
        spoofResult: SpoofDetectionResult?,
        audioQuality: AudioQualityMetrics?,
        keywordResult: KeywordSpottingResult?
    ): CombinedRiskAssessment {
        val evidence = mutableListOf<EvidenceCategoryItem>()

        // 1. Caller Context
        val callerRiskElevated = callerVerdict == ScreeningVerdict.MANUAL_FLAGGED
        val callerUnknown = callerVerdict == ScreeningVerdict.UNKNOWN_CALLER || callerVerdict == ScreeningVerdict.PRIVATE_OR_HIDDEN
        evidence += EvidenceCategoryItem(
            id = "caller_context",
            label = "Caller Context",
            status = callerVerdict?.label ?: "Not Provided",
            summary = callerExplanation ?: "No incoming caller metadata evaluated."
        )

        // 2. Voice Spoof Evidence (only when acoustic model ran)
        val hasSpoof = spoofResult?.modelReady == true && spoofResult.verdict == "spoof_suspicious"
        val hasBonafide = spoofResult?.modelReady == true && spoofResult.verdict == "bona_fide"
        evidence += EvidenceCategoryItem(
            id = "voice_spoof",
            label = "Voice Spoof Evidence",
            status = when {
                spoofResult == null -> "Unavailable"
                !spoofResult.modelReady -> "Model Unavailable"
                else -> "${spoofResult.verdict} (margin ${"%.2f".format(spoofResult.aggregateLogitMargin)})"
            },
            summary = spoofResult?.scoreDescription ?: "No audio waveform evaluated (CallScreeningService has no call audio access)."
        )

        val cats = keywordResult?.classification?.detectedCategories.orEmpty()
        val scamVerdict = keywordResult?.classification?.verdict

        // 3. Suspicious Language (Social Engineering / Secrecy / Threats)
        val hasSocialEng = IntentCategory.SOCIAL_ENGINEERING in cats
        evidence += EvidenceCategoryItem(
            id = "suspicious_language",
            label = "Suspicious Language",
            status = if (hasSocialEng) "Detected" else "Clear",
            summary = keywordResult?.classification?.flaggedPhrases
                ?.filter { it.category == IntentCategory.SOCIAL_ENGINEERING }
                ?.joinToString { "\"${it.matchedText}\"" }
                ?.ifBlank { "No secrecy or urgency pressure phrases found." }
                ?: "No transcript inspected."
        )

        // 4. Emergency Impersonation Indicators
        val hasEmergency = IntentCategory.EMERGENCY_IMPERSONATION in cats
        evidence += EvidenceCategoryItem(
            id = "emergency_impersonation",
            label = "Emergency Impersonation Indicators",
            status = if (hasEmergency) "Detected" else "Clear",
            summary = keywordResult?.classification?.flaggedPhrases
                ?.filter { it.category == IntentCategory.EMERGENCY_IMPERSONATION }
                ?.joinToString { "\"${it.matchedText}\"" }
                ?.ifBlank { "No accident/arrest/authority impersonation phrases found." }
                ?: "No transcript inspected."
        )

        // 5. Financial Pressure
        val hasFinancial = IntentCategory.FINANCIAL_PRESSURE in cats
        evidence += EvidenceCategoryItem(
            id = "financial_pressure",
            label = "Financial Pressure",
            status = if (hasFinancial) "Detected" else "Clear",
            summary = keywordResult?.classification?.flaggedPhrases
                ?.filter { it.category == IntentCategory.FINANCIAL_PRESSURE }
                ?.joinToString { "\"${it.matchedText}\"" }
                ?.ifBlank { "No UPI/OTP/urgent transfer phrases found." }
                ?: "No transcript inspected."
        )

        // 6. Audio Quality & Model Reliability
        val qualityDegraded = audioQuality?.isSilent == true || audioQuality?.isLowQuality == true
        evidence += EvidenceCategoryItem(
            id = "audio_quality",
            label = "Audio Quality & Model Reliability",
            status = audioQuality?.qualityLabel ?: "No Audio",
            summary = audioQuality?.warnings?.joinToString(" ")?.ifBlank { "Signal quality is reliable." }
                ?: "Reliability metrics apply when audio waveform is supplied."
        )

        val strongScamIntent = scamVerdict == ScamIntentVerdict.SCAM_INDICATORS_DETECTED
        val trustedCaller = callerVerdict == ScreeningVerdict.TRUSTED

        val (overall, explanation) = when {
            audioQuality?.isSilent == true && !strongScamIntent ->
                RiskLevel.INCONCLUSIVE to "Audio is near-silent and insufficient for reliable acoustic verification."
            strongScamIntent && hasSpoof ->
                RiskLevel.HIGH_RISK to "Suspicious: BOTH multi-factor scam coercion (${cats.joinToString { it.label }}) and AASIST spoof acoustic patterns were detected."
            strongScamIntent && callerRiskElevated ->
                RiskLevel.HIGH_RISK to "Suspicious: multi-factor scam coercion detected on a manually flagged caller number."
            strongScamIntent ->
                RiskLevel.HIGH_RISK to "Suspicious language context: ${keywordResult?.classification?.explanation}"
            hasSpoof && qualityDegraded ->
                RiskLevel.INCONCLUSIVE to "Inconclusive: AASIST flagged negative logit margin, but degraded audio quality lowered reliability."
            hasSpoof ->
                RiskLevel.HIGH_RISK to "Suspicious acoustic signature from AASIST ONNX (${"%.2f".format(spoofResult?.aggregateLogitMargin ?: 0f)}), independent of transcript content."
            callerRiskElevated ->
                RiskLevel.INCONCLUSIVE to "Flagged caller metadata noted; without audio/transcript verification this alone is not conclusive proof of fraud."
            hasBonafide && !qualityDegraded && scamVerdict != ScamIntentVerdict.ISOLATED_KEYWORD_ONLY ->
                RiskLevel.LOW_RISK to "Likely genuine acoustics and no multi-factor scam coercion phrases detected. Caller identity is still not proven."
            trustedCaller && !strongScamIntent && spoofResult == null ->
                RiskLevel.LOW_RISK to "Caller matches a user-saved Trusted Contact."
            scamVerdict == ScamIntentVerdict.ISOLATED_KEYWORD_ONLY || callerUnknown ->
                RiskLevel.INCONCLUSIVE to "Inconclusive: isolated keyword or unknown number metadata alone is insufficient to classify as fraud."
            spoofResult == null && keywordResult == null ->
                RiskLevel.UNKNOWN to "No voice audio or transcript evidence supplied yet."
            else ->
                RiskLevel.INCONCLUSIVE to "Available acoustic/language evidence fell inside the inconclusive band."
        }

        return CombinedRiskAssessment(
            overallRisk = overall,
            evidenceCategories = evidence,
            explanation = explanation,
            limitationsNotice = LIMITATIONS
        )
    }

    companion object {
        const val LIMITATIONS =
            "Important: Voice authenticity scores do not prove scam intent, scam keywords do not prove synthetic speech, and neither confirms caller identity or legal guilt. VoxAegis never auto-disconnects calls."
    }
}
