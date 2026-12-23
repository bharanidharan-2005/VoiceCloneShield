package com.voxaegis.app.data.scam

import com.voxaegis.app.domain.scam.ProcessedTranscript
import com.voxaegis.app.domain.scam.TranscriptProcessor
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultTranscriptProcessor @Inject constructor() : TranscriptProcessor {

    override fun process(rawTranscript: String): ProcessedTranscript {
        val collapsedWhitespace = rawTranscript
            .replace(Regex("[\\r\\n\\t]+"), " ")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        val normalized = collapsedWhitespace
            .replace("’", "'")
            .replace("don't", "dont", ignoreCase = true)
            .replace("do not", "dont", ignoreCase = true)
            .lowercase()

        val sentences = collapsedWhitespace
            .split(Regex("(?<=[.!?।])\\s+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        return ProcessedTranscript(
            rawText = rawTranscript,
            normalizedText = normalized,
            sentences = sentences
        )
    }
}
