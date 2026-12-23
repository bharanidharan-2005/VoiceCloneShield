package com.voxaegis.app.domain.scam

import com.voxaegis.app.core.model.IntentCategory
import com.voxaegis.app.core.model.RiskLevel
import com.voxaegis.app.core.model.ScamIntentVerdict
import com.voxaegis.app.core.model.ScreeningVerdict
import com.voxaegis.app.domain.model.AudioQualityMetrics
import com.voxaegis.app.domain.model.SpoofDetectionResult

data class DetectedLanguageInfo(
    val languageCode: String,
    val languageLabel: String,
    val isSupportedInPhase3: Boolean,
    val note: String = ""
)

data class ProcessedTranscript(
    val rawText: String,
    val normalizedText: String,
    val sentences: List<String>
)

data class MatchedScamPhrase(
    val category: IntentCategory,
    val matchedText: String,
    val languageTag: String,
    val severity: Float
)

data class ScamClassificationResult(
    val verdict: ScamIntentVerdict,
    val contextScore: Float,
    val detectedCategories: Set<IntentCategory>,
    val flaggedPhrases: List<MatchedScamPhrase>,
    val isolatedKeywordsFound: List<String>,
    val defensiveContextDetected: Boolean,
    val explanation: String
)

data class KeywordSpottingResult(
    val language: DetectedLanguageInfo,
    val transcript: ProcessedTranscript,
    val classification: ScamClassificationResult
)

data class EvidenceCategoryItem(
    val id: String,
    val label: String,
    val status: String,
    val summary: String
)

data class CombinedRiskAssessment(
    val overallRisk: RiskLevel,
    val evidenceCategories: List<EvidenceCategoryItem>,
    val explanation: String,
    val limitationsNotice: String
)

interface LanguageDetector {
    fun detect(text: String): DetectedLanguageInfo
}

interface TranscriptProcessor {
    fun process(rawTranscript: String): ProcessedTranscript
}

interface PhraseMatcher {
    fun findContextualPhrases(normalizedText: String): List<MatchedScamPhrase>
    fun findIsolatedKeywords(normalizedText: String): List<String>
    fun hasDefensiveEducationContext(normalizedText: String): Boolean
}

interface ScamIntentClassifier {
    fun classify(
        normalizedText: String,
        matchedPhrases: List<MatchedScamPhrase>,
        isolatedKeywords: List<String>,
        hasDefensiveContext: Boolean
    ): ScamClassificationResult
}

interface KeywordSpottingEngine {
    fun analyzeTranscript(rawTranscript: String): KeywordSpottingResult
}

interface KeywordRiskEvaluator {
    fun evaluate(
        callerVerdict: ScreeningVerdict?,
        callerExplanation: String?,
        spoofResult: SpoofDetectionResult?,
        audioQuality: AudioQualityMetrics?,
        keywordResult: KeywordSpottingResult?
    ): CombinedRiskAssessment
}
