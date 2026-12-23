package com.voxaegis.app.data.scam

import com.voxaegis.app.core.model.IntentCategory
import com.voxaegis.app.domain.scam.MatchedScamPhrase
import com.voxaegis.app.domain.scam.PhraseMatcher
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MultilingualPhraseMatcher @Inject constructor() : PhraseMatcher {

    private data class PhraseRule(
        val category: IntentCategory,
        val regex: Regex,
        val languageTag: String,
        val severity: Float
    )

    private val rules: List<PhraseRule> = listOf(
        // 1. Financial pressure (English, Tanglish, Tamil)
        PhraseRule(
            IntentCategory.FINANCIAL_PRESSURE,
            Regex("""\b(send|transfer|pay)\s+(the\s+)?(money|amount|cash|funds)\s*(immediately|right\s+now|urgently|now|fast)?\b""", RegexOption.IGNORE_CASE),
            "en", 0.85f
        ),
        PhraseRule(
            IntentCategory.FINANCIAL_PRESSURE,
            Regex("""\b(send|transfer|pay)\s+(via\s+)?upi\b|\bupi\s*(id|pin|payment|transfer)\b""", RegexOption.IGNORE_CASE),
            "en", 0.88f
        ),
        PhraseRule(
            IntentCategory.FINANCIAL_PRESSURE,
            Regex("""\b(share|tell|give|send|enter|read)\s+(me\s+)?(your\s+|the\s+)?(otp|pin|upi\s*pin|mpin|cvv)\b""", RegexOption.IGNORE_CASE),
            "en", 0.92f
        ),
        PhraseRule(
            IntentCategory.FINANCIAL_PRESSURE,
            Regex("""\b(account\s+verification|verify\s+your\s+account|kyc\s+(update|verification|pending|expired))\b""", RegexOption.IGNORE_CASE),
            "en", 0.72f
        ),
        PhraseRule(
            IntentCategory.FINANCIAL_PRESSURE,
            Regex("""\b(udane|ippo|ippove|seekiram)\s+(panam|kaasu|money|amount)\s+(anuppunga|send\s+pannunga|transfer\s+pannunga)\b""", RegexOption.IGNORE_CASE),
            "ta-en", 0.92f
        ),
        PhraseRule(
            IntentCategory.FINANCIAL_PRESSURE,
            Regex("""\b(otp|upi\s*pin|pin|gpay\s*pin)\s+(sollunga|anuppunga|podunga|thanga|share\s+pannunga)\b""", RegexOption.IGNORE_CASE),
            "ta-en", 0.94f
        ),
        PhraseRule(
            IntentCategory.FINANCIAL_PRESSURE,
            Regex("""(உடனே|இப்போ|அவசரமாக).{0,24}(பணம்|காசு|அனுப்புங்க|அனுப்பு)|((ஓடிபி|யுபிஐ\s*பின்|பின்).{0,20}(சொல்லுங்க|அனுப்புங்க|போடுங்க))"""),
            "ta", 0.94f
        ),

        // 2. Emergency impersonation (English, Tanglish, Tamil)
        PhraseRule(
            IntentCategory.EMERGENCY_IMPERSONATION,
            Regex("""\b(met\s+with\s+(an\s+)?accident|serious\s+accident|in\s+(the\s+)?(hospital|icu)|emergency\s+(case|surgery|bail))\b""", RegexOption.IGNORE_CASE),
            "en", 0.85f
        ),
        PhraseRule(
            IntentCategory.EMERGENCY_IMPERSONATION,
            Regex("""\b(police\s+station|digital\s+arrest|arrest\s+warrant|under\s+arrest|calling\s+from\s+(cbi|cyber\s*crime|police|ncb))\b""", RegexOption.IGNORE_CASE),
            "en", 0.90f
        ),
        PhraseRule(
            IntentCategory.EMERGENCY_IMPERSONATION,
            Regex("""\b(accident\s+aayiduchu|hospital\s+la\s+irukkanga|police\s+station\s+la|arrest\s+pannuvom|jail\s+la\s+poduvom)\b""", RegexOption.IGNORE_CASE),
            "ta-en", 0.90f
        ),
        PhraseRule(
            IntentCategory.EMERGENCY_IMPERSONATION,
            Regex("""(விபத்து|ஆஸ்பத்திரி|மருத்துவமனை|போலீஸ்\s*ஸ்டேஷன்|கைது\s*செய்வோம்|அவசர\s*நிலை)"""),
            "ta", 0.88f
        ),

        // 3. Social engineering & coercion (English, Tanglish, Tamil)
        PhraseRule(
            IntentCategory.SOCIAL_ENGINEERING,
            Regex("""\b(dont|never)\s+(tell|inform|call)\s+(anyone|anybody|family|police)\b|\bkeep\s+(this|it)\s+(a\s+)?secret\b""", RegexOption.IGNORE_CASE),
            "en", 0.92f
        ),
        PhraseRule(
            IntentCategory.SOCIAL_ENGINEERING,
            Regex("""\b(act\s+immediately|do\s+it\s+right\s+now|dont\s+(hang\s+up|disconnect)|your\s+account\s+will\s+be\s+(blocked|frozen|suspended))\b""", RegexOption.IGNORE_CASE),
            "en", 0.86f
        ),
        PhraseRule(
            IntentCategory.SOCIAL_ENGINEERING,
            Regex("""\b(yaarukkum\s+solladheenga|yaarittayum\s+solladha|call\s+cut\s+pannadheenga|account\s+(freeze|block)\s+aagum|bank\s+la\s+irundhu\s+pesuren)\b""", RegexOption.IGNORE_CASE),
            "ta-en", 0.90f
        ),
        PhraseRule(
            IntentCategory.SOCIAL_ENGINEERING,
            Regex("""(யாருக்கும்\s*சொல்லாதீங்க|கால்\s*கட்\s*பண்ணாதீங்க|வங்கி\s*கணக்கு\s*முடக்கப்படும்|உடனே\s*செய்யுங்கள்)"""),
            "ta", 0.90f
        )
    )

    private val isolatedRegex = Regex(
        """\b(otp|upi|pin|kyc|transfer|money|accident|hospital|police|arrest|emergency|urgent|secret|blocked|panam|kaasu|கைது|விபத்து|பணம்|ஓடிபி)\b""",
        RegexOption.IGNORE_CASE
    )

    private val defensiveAdviceRegex = Regex(
        """\b(never\s+share|dont\s+share|official\s+app\s+only|saw\s+(an\s+)?accident|reached\s+(the\s+)?bank\s+safely|transfer\s+(the\s+)?(rent|files|notes)|grocery\s+bill|tomorrow\s+morning|for\s+coffee)\b""",
        RegexOption.IGNORE_CASE
    )

    override fun findContextualPhrases(normalizedText: String): List<MatchedScamPhrase> {
        val seen = HashSet<String>()
        val hits = mutableListOf<MatchedScamPhrase>()
        for (rule in rules) {
            rule.regex.findAll(normalizedText).forEach { match ->
                val fragment = match.value.trim()
                val key = "${rule.category.name}|${fragment.lowercase()}"
                if (fragment.isNotEmpty() && seen.add(key)) {
                    hits += MatchedScamPhrase(
                        category = rule.category,
                        matchedText = fragment,
                        languageTag = rule.languageTag,
                        severity = rule.severity
                    )
                }
            }
        }
        return hits
    }

    override fun findIsolatedKeywords(normalizedText: String): List<String> {
        return isolatedRegex.findAll(normalizedText)
            .map { it.value.lowercase() }
            .distinct()
            .sorted()
            .toList()
    }

    override fun hasDefensiveEducationContext(normalizedText: String): Boolean {
        return defensiveAdviceRegex.containsMatchIn(normalizedText)
    }
}
