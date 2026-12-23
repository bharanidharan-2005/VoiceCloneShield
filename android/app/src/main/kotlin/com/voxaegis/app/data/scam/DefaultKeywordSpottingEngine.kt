package com.voxaegis.app.data.scam

import com.voxaegis.app.domain.scam.KeywordSpottingEngine
import com.voxaegis.app.domain.scam.KeywordSpottingResult
import com.voxaegis.app.domain.scam.LanguageDetector
import com.voxaegis.app.domain.scam.PhraseMatcher
import com.voxaegis.app.domain.scam.ScamIntentClassifier
import com.voxaegis.app.domain.scam.TranscriptProcessor
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultKeywordSpottingEngine @Inject constructor(
    private val languageDetector: LanguageDetector,
    private val transcriptProcessor: TranscriptProcessor,
    private val phraseMatcher: PhraseMatcher,
    private val classifier: ScamIntentClassifier
) : KeywordSpottingEngine {

    override fun analyzeTranscript(rawTranscript: String): KeywordSpottingResult {
        val processed = transcriptProcessor.process(rawTranscript)
        val lang = languageDetector.detect(processed.rawText)
        val phrases = phraseMatcher.findContextualPhrases(processed.normalizedText)
        val isolated = phraseMatcher.findIsolatedKeywords(processed.normalizedText)
        val defensive = phraseMatcher.hasDefensiveEducationContext(processed.normalizedText)
        val classification = classifier.classify(
            normalizedText = processed.normalizedText,
            matchedPhrases = phrases,
            isolatedKeywords = isolated,
            hasDefensiveContext = defensive
        )
        return KeywordSpottingResult(
            language = lang,
            transcript = processed,
            classification = classification
        )
    }
}
