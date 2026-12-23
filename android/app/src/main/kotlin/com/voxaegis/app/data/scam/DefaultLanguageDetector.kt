package com.voxaegis.app.data.scam

import com.voxaegis.app.domain.scam.DetectedLanguageInfo
import com.voxaegis.app.domain.scam.LanguageDetector
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Multilingual script & lexicon detector covering Phase 4 supported languages:
 * - Hindi ("hi", "hi-en" Hinglish)
 * - Telugu ("te", "te-en" Tenglish)
 * - Malayalam ("ml", "ml-en" Manglish)
 * - Tamil ("ta", "ta-en" Tanglish)
 * - English ("en")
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

        if (hasTamilScript) {
            return if (hasLatin) {
                DetectedLanguageInfo("ta-en", "Tamil + English (Mixed)", true)
            } else {
                DetectedLanguageInfo("ta", "Tamil", true)
            }
        }
        if (hasDevanagari) {
            return if (hasLatin) {
                DetectedLanguageInfo("hi-en", "Hindi + English (Mixed)", true)
            } else {
                DetectedLanguageInfo("hi", "Hindi", true)
            }
        }
        if (hasTelugu) {
            return if (hasLatin) {
                DetectedLanguageInfo("te-en", "Telugu + English (Mixed)", true)
            } else {
                DetectedLanguageInfo("te", "Telugu", true)
            }
        }
        if (hasMalayalam) {
            return if (hasLatin) {
                DetectedLanguageInfo("ml-en", "Malayalam + English (Mixed)", true)
            } else {
                DetectedLanguageInfo("ml", "Malayalam", true)
            }
        }

        val tokens = clean.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toSet()
        val tanglishHits = tokens.count { it in TANGLISH_LEXICON }
        val hinglishHits = tokens.count { it in HINGLISH_LEXICON }
        val tenglishHits = tokens.count { it in TENGLISH_LEXICON }
        val manglishHits = tokens.count { it in MANGLISH_LEXICON }

        val top = listOf(
            "ta-en" to tanglishHits,
            "hi-en" to hinglishHits,
            "te-en" to tenglishHits,
            "ml-en" to manglishHits
        ).maxByOrNull { it.second }

        return when {
            top != null && top.second > 0 && top.first == "ta-en" ->
                DetectedLanguageInfo("ta-en", "Tanglish (Tamil-English Code-Switch)", true)
            top != null && top.second > 0 && top.first == "hi-en" ->
                DetectedLanguageInfo("hi-en", "Hinglish (Hindi-English Code-Switch)", true)
            top != null && top.second > 0 && top.first == "te-en" ->
                DetectedLanguageInfo("te-en", "Tenglish (Telugu-English Code-Switch)", true)
            top != null && top.second > 0 && top.first == "ml-en" ->
                DetectedLanguageInfo("ml-en", "Manglish (Malayalam-English Code-Switch)", true)
            else ->
                DetectedLanguageInfo("en", "English", true)
        }
    }

    companion object {
        private val TANGLISH_LEXICON = setOf(
            "udane", "ippo", "ippove", "seekiram", "panam", "kaasu", "anuppunga", "anuppu",
            "pannunga", "pannadheenga", "sollunga", "solladheenga", "yaarukkum", "yaarittayum",
            "pesuren", "irundhu", "irukkanga", "vandhirukkum", "aayiduchu", "aagum", "podunga",
            "unga", "paiyanukku", "vandhu", "irukken", "veetukku", "la"
        )
        private val HINGLISH_LEXICON = setOf(
            "abhi", "turant", "jaldi", "fauran", "paise", "paisa", "bhejo", "bhejiye",
            "batao", "bataiye", "daalo", "mat", "batana", "kaatna", "kisi", "aapka",
            "giraftar", "karo", "kijiye", "haan", "hoon", "pahunch", "gaya"
        )
        private val TENGLISH_LEXICON = setOf(
            "dabbu", "ventane", "ippudu", "pampandi", "cheppandi", "evariki", "cheppakandi",
            "cheyyakandi", "ayyindi", "unnaru", "avtundi", "cheyandi", "vachindi"
        )
        private val MANGLISH_LEXICON = setOf(
            "ippol", "ayakkoo", "ayakkuka", "parayoo", "aarodum", "parayaruthu", "cheyyaruthu",
            "cheyyuka", "aanu", "patti", "aakum", "panam"
        )
    }
}
