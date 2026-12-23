package com.voxaegis.app.data.scam

import com.voxaegis.app.domain.scam.DetectedLanguageInfo
import com.voxaegis.app.domain.scam.LanguageDetector
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline script & lexicon detector covering Phase 3 languages:
 * - Tamil ("ta")
 * - English ("en")
 * - Tamil-English code switching / Tanglish ("ta-en")
 * Includes extensible Unicode detection hooks for Hindi, Telugu, and Malayalam.
 */
@Singleton
class DefaultLanguageDetector @Inject constructor() : LanguageDetector {

    override fun detect(text: String): DetectedLanguageInfo {
        val clean = text.trim()
        if (clean.isEmpty()) {
            return DetectedLanguageInfo("unknown", "No Text Provided", false, "Empty transcript input.")
        }

        val hasTamilScript = clean.any { it in '\u0B80'..'\u0BFF' }
        val hasDevanagari = clean.any { it in '\u0900'..'\u097F' }
        val hasTelugu = clean.any { it in '\u0C00'..'\u0C7F' }
        val hasMalayalam = clean.any { it in '\u0D00'..'\u0D7F' }
        val hasLatin = clean.any { it in 'a'..'z' || it in 'A'..'Z' }

        if (hasTamilScript && hasLatin) {
            return DetectedLanguageInfo("ta-en", "Tamil + English (Mixed)", true)
        }
        if (hasTamilScript) {
            return DetectedLanguageInfo("ta", "Tamil", true)
        }
        if (hasDevanagari) {
            return DetectedLanguageInfo("hi", "Hindi (Extensible)", false, "Phase 3 focuses on Tamil, English & Tanglish; Hindi rules scheduled next.")
        }
        if (hasTelugu) {
            return DetectedLanguageInfo("te", "Telugu (Extensible)", false, "Phase 3 focuses on Tamil, English & Tanglish; Telugu rules scheduled next.")
        }
        if (hasMalayalam) {
            return DetectedLanguageInfo("ml", "Malayalam (Extensible)", false, "Phase 3 focuses on Tamil, English & Tanglish; Malayalam rules scheduled next.")
        }

        val tokens = clean.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()
        val tanglishMatches = tokens.count { it in TANGLISH_LEXICON }
        return if (tanglishMatches >= 1) {
            DetectedLanguageInfo("ta-en", "Tanglish (Tamil-English Code-Switch)", true)
        } else {
            DetectedLanguageInfo("en", "English", true)
        }
    }

    companion object {
        private val TANGLISH_LEXICON = setOf(
            "udane", "ippo", "ippove", "seekiram", "panam", "kaasu", "anuppunga", "anuppu",
            "pannunga", "pannadheenga", "sollunga", "solladheenga", "yaarukkum", "yaarittayum",
            "pesuren", "irundhu", "irukkanga", "vandhirukkum", "aayiduchu", "aagum", "podunga",
            "la", "unga", "paiyanukku", "vandhu", "irukken", "veetukku", "call", "cut"
        ).filterNot { it in setOf("call", "cut") }.toSet()
    }
}
