package com.voxaegis.app.data.scam

import com.voxaegis.app.core.model.ScamIntentVerdict
import com.voxaegis.app.domain.scam.MatchedScamPhrase
import com.voxaegis.app.domain.scam.ScamClassificationResult
import com.voxaegis.app.domain.scam.ScamIntentClassifier
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

/**
 * Rule + context-calibrated classifier ensuring a single keyword NEVER causes a definitive
 * scam classification on its own, while multi-category pressure/coercion combinations alert reliably.
 */
@Singleton
class DefaultScamIntentClassifier @Inject constructor() : ScamIntentClassifier {

    override fun classify(
        normalizedText: String,
        matchedPhrases: List<MatchedScamPhrase>,
        isolatedKeywords: List<String>,
        hasDefensiveContext: Boolean
    ): ScamClassificationResult {
        if (normalizedText.isBlank()) {
            return ScamClassificationResult(
                verdict = ScamIntentVerdict.NO_SCAM_INTENT,
                contextScore = 0f,
                detectedCategories = emptySet(),
                flaggedPhrases = emptyList(),
                isolatedKeywordsFound = emptyList(),
                defensiveContextDetected = false,
                explanation = "No transcript provided for keyword spotting."
            )
        }

        val categories = matchedPhrases.map { it.category }.toSet()
        val maxSeverity = matchedPhrases.maxOfOrNull { it.severity } ?: 0f

        // Compute multi-factor contextual score (bounded 0..1)
        var score = when {
            categories.size >= 3 -> min(0.95f, 0.80f + maxSeverity * 0.15f)
            categories.size == 2 -> min(0.88f, 0.65f + maxSeverity * 0.20f)
            categories.size == 1 && matchedPhrases.size >= 2 -> 0.58f
            categories.size == 1 -> maxSeverity * 0.55f
            isolatedKeywords.isNotEmpty() -> 0.15f
            else -> 0.0f
        }

        if (hasDefensiveContext && categories.size <= 1) {
            score = min(score, 0.20f)
        }

        val verdict = when {
            categories.size >= 2 -> ScamIntentVerdict.SCAM_INDICATORS_DETECTED
            categories.size == 1 && matchedPhrases.size >= 2 && !hasDefensiveContext ->
                ScamIntentVerdict.SCAM_INDICATORS_DETECTED
            categories.size == 1 || isolatedKeywords.isNotEmpty() ->
                if (hasDefensiveContext && categories.isEmpty()) {
                    ScamIntentVerdict.NO_SCAM_INTENT
                } else {
                    ScamIntentVerdict.ISOLATED_KEYWORD_ONLY
                }
            else -> ScamIntentVerdict.NO_SCAM_INTENT
        }

        val explanation = when (verdict) {
            ScamIntentVerdict.SCAM_INDICATORS_DETECTED ->
                "Detected ${categories.size} contextual risk category/categories (${categories.joinToString { it.label }}) across ${matchedPhrases.size} phrase match(es)."
            ScamIntentVerdict.ISOLATED_KEYWORD_ONLY ->
                if (hasDefensiveContext) {
                    "Defensive or benign conversation context detected; isolated terms (${isolatedKeywords.joinToString()}) do not indicate scam coercion."
                } else {
                    "Observed isolated keyword/single phrase (${isolatedKeywords.joinToString()}) without multi-factor urgency/secrecy coercion; not treated as proof of fraud."
                }
            ScamIntentVerdict.NO_SCAM_INTENT ->
                "No scam pressure or social-engineering phrase combinations detected."
        }

        return ScamClassificationResult(
            verdict = verdict,
            contextScore = score,
            detectedCategories = categories,
            flaggedPhrases = matchedPhrases,
            isolatedKeywordsFound = isolatedKeywords,
            defensiveContextDetected = hasDefensiveContext,
            explanation = explanation
        )
    }
}
