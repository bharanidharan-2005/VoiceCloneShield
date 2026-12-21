package com.voxaegis.app.data.ai

import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.domain.model.AudioQualityMetrics
import com.voxaegis.app.domain.model.SpoofDetectionResult
import javax.inject.Inject
import javax.inject.Singleton

data class RiskInterpretation(
    val riskLevel: RiskLevel,
    val statusNote: String,
    val summary: String,
    val explanation: String
)

/**
 * Combines AASIST acoustic output with audio quality reliability gates matching `backend/app/services/risk_engine.py`:
 * - Poor-quality or near-silent audio never produces high-confidence claims.
 * - Spoof scores are explicitly labelled as acoustic risk indicators, NOT proof of fraud.
 */
@Singleton
class LocalRiskInterpreter @Inject constructor() {

    fun interpret(
        detection: SpoofDetectionResult,
        quality: AudioQualityMetrics
    ): RiskInterpretation {
        if (!detection.modelReady) {
            return RiskInterpretation(
                riskLevel = RiskLevel.INCONCLUSIVE,
                statusNote = "Model unavailable",
                summary = "Analysis is INCONCLUSIVE because the local AI model could not initialize.",
                explanation = buildExplanation(
                    headline = detection.errorMessage ?: "Model unavailable",
                    detection = detection,
                    quality = quality
                )
            )
        }

        if (quality.isSilent) {
            return RiskInterpretation(
                riskLevel = RiskLevel.INCONCLUSIVE,
                statusNote = "Near-silent audio",
                summary = "Assessment is INCONCLUSIVE because the recording lacks sufficient vocal energy (${"%.2f".format(quality.activeSpeechSec)}s active speech).",
                explanation = buildExplanation(
                    headline = "Audio quality gate forced INCONCLUSIVE (near-silent or insufficient speech).",
                    detection = detection,
                    quality = quality
                )
            )
        }

        return when (detection.verdict) {
            "spoof_suspicious" -> {
                if (quality.isLowQuality) {
                    RiskInterpretation(
                        riskLevel = RiskLevel.INCONCLUSIVE,
                        statusNote = "Degraded signal quality",
                        summary = "Assessment is INCONCLUSIVE: AASIST flagged potential synthetic patterns, but degraded audio quality (${quality.warnings.joinToString()}) reduces reliability.",
                        explanation = buildExplanation(
                            headline = "AASIST negative margin occurred under degraded signal quality; withheld high-risk label.",
                            detection = detection,
                            quality = quality
                        )
                    )
                } else {
                    RiskInterpretation(
                        riskLevel = RiskLevel.HIGH_RISK,
                        statusNote = "Spoof-suspicious patterns",
                        summary = "Assessment is SUSPICIOUS: AASIST detected acoustic spoofing artifacts (logit margin ${"%.2f".format(detection.aggregateLogitMargin)}). Acoustic indicators are not legal proof of fraud.",
                        explanation = buildExplanation(
                            headline = "AASIST logit margin fell below spoof threshold (-1.5) across ${detection.segments.size} evaluated window(s).",
                            detection = detection,
                            quality = quality
                        )
                    )
                }
            }
            "bona_fide" -> {
                if (quality.isLowQuality) {
                    RiskInterpretation(
                        riskLevel = RiskLevel.INCONCLUSIVE,
                        statusNote = "Degraded signal quality",
                        summary = "Assessment is INCONCLUSIVE: AASIST scores leaned bona fide, but audio quality issues (${quality.qualityLabel}) prevent a confident assessment.",
                        explanation = buildExplanation(
                            headline = "Signal degradation (SNR ${"%.1f".format(quality.estimatedSnrDb)} dB / clipping / short duration) prevented reliable confirmation.",
                            detection = detection,
                            quality = quality
                        )
                    )
                } else {
                    RiskInterpretation(
                        riskLevel = RiskLevel.LOW_RISK,
                        statusNote = "Likely genuine acoustics",
                        summary = "Assessment is LIKELY GENUINE: AASIST scores align with natural human speech (logit margin ${"%.2f".format(detection.aggregateLogitMargin)}). This does not verify caller identity.",
                        explanation = buildExplanation(
                            headline = "AASIST logit margin exceeded bona fide threshold (+1.5) on reliable audio.",
                            detection = detection,
                            quality = quality
                        )
                    )
                }
            }
            else -> {
                RiskInterpretation(
                    riskLevel = RiskLevel.INCONCLUSIVE,
                    statusNote = "Ambiguous acoustic margin",
                    summary = "Assessment is INCONCLUSIVE: AASIST logit margin (${"%.2f".format(detection.aggregateLogitMargin)}) lies inside the uncertain threshold zone [-1.5, +1.5].",
                    explanation = buildExplanation(
                        headline = "Uncertain threshold zone or codec compression effects prevented a decisive acoustic classification.",
                        detection = detection,
                        quality = quality
                    )
                )
            }
        }
    }

    private fun buildExplanation(
        headline: String,
        detection: SpoofDetectionResult,
        quality: AudioQualityMetrics
    ): String {
        return buildString {
            appendLine(headline)
            appendLine("• Acoustic Logit Margin: ${"%.3f".format(detection.aggregateLogitMargin)} (min segment: ${"%.3f".format(detection.minSegmentLogitMargin)})")
            appendLine("• Raw Logits: bonafide=${"%.3f".format(detection.aggregateBonafideLogit)}, spoof=${"%.3f".format(detection.aggregateSpoofLogit)}")
            appendLine("• Audio Quality: ${quality.qualityLabel} | Active Speech=${"%.2f".format(quality.activeSpeechSec)}s | Est. SNR=${"%.1f".format(quality.estimatedSnrDb)} dB | Clipping=${"%.2f".format(quality.clippingRatio * 100f)}%")
            if (detection.notes.isNotEmpty()) {
                appendLine("• Model Notes: ${detection.notes.joinToString(" ")}")
            }
            if (quality.warnings.isNotEmpty()) {
                appendLine("• Quality Warnings: ${quality.warnings.joinToString(" ")}")
            }
            append(LIMITATIONS_NOTICE)
        }
    }

    companion object {
        const val LIMITATIONS_NOTICE =
            "Limitations: A spoof score is NOT proof of fraud or AI certainty, and a genuine-sounding voice does NOT prove caller identity. Compressed codecs or noise can alter scores."
    }
}
