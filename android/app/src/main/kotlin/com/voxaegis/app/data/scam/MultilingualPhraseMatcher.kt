package com.voxaegis.app.data.scam

import com.voxaegis.app.core.model.IntentCategory
import com.voxaegis.app.domain.scam.MatchedScamPhrase
import com.voxaegis.app.domain.scam.PhraseMatcher
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Maintainable offline multilingual phrase bank organized by language and scam category:
 * - Languages: Hindi (hi / hi-en), Telugu (te / te-en), Malayalam (ml / ml-en), Tamil (ta / ta-en), English (en)
 * - Categories: FINANCIAL_PRESSURE, EMERGENCY_IMPERSONATION, SOCIAL_ENGINEERING
 */
@Singleton
class MultilingualPhraseMatcher @Inject constructor() : PhraseMatcher {

    private data class PhraseRule(
        val category: IntentCategory,
        val regex: Regex,
        val languageTag: String,
        val severity: Float
    )

    private val rules: List<PhraseRule> = listOf(
        // ============================================================
        // 1. FINANCIAL PRESSURE
        // ============================================================
        // English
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

        // Tamil & Tanglish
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

        // Hindi & Hinglish
        PhraseRule(
            IntentCategory.FINANCIAL_PRESSURE,
            Regex("""\b(abhi|turant|jaldi|fauran)\s+(paise|paisa|amount|rupaye|transfer)\s*(bhejo|bhejiye|karo|kijiye|daalo)?\b""", RegexOption.IGNORE_CASE),
            "hi-en", 0.90f
        ),
        PhraseRule(
            IntentCategory.FINANCIAL_PRESSURE,
            Regex("""\b(otp|upi\s*pin|pin|mpin)\s+(batao|bataiye|bhejo|daalo|share\s+karo)\b""", RegexOption.IGNORE_CASE),
            "hi-en", 0.94f
        ),
        PhraseRule(
            IntentCategory.FINANCIAL_PRESSURE,
            Regex("""(तुरंत|अभी|जल्दी).{0,24}(पैसे|रुपये|ट्रांसफर|भेजो)|((ओटीपी|यूपीआई\s*पिन|पिन).{0,20}(बताओ|बताइए|भेजो|डालो))"""),
            "hi", 0.94f
        ),

        // Telugu & Tenglish
        PhraseRule(
            IntentCategory.FINANCIAL_PRESSURE,
            Regex("""\b(dabbu|money|amount)\s+(ventane|ippudu)\s+(pampandi|transfer\s+cheyandi)\b|\b(ventane|ippudu)\s+(dabbu|money)\s+(pampandi|transfer\s+cheyandi)\b""", RegexOption.IGNORE_CASE),
            "te-en", 0.91f
        ),
        PhraseRule(
            IntentCategory.FINANCIAL_PRESSURE,
            Regex("""\b(otp|upi\s*pin|pin)\s+(cheppandi|pampandi|iyyandi)\b""", RegexOption.IGNORE_CASE),
            "te-en", 0.93f
        ),
        PhraseRule(
            IntentCategory.FINANCIAL_PRESSURE,
            Regex("""(వెంటనే|ఇప్పుడే|అర్జెంట్).{0,24}(డబ్బు|పంపండి|ట్రాన్స్ఫర్)|((ఓటీపీ|యూపీఐ\s*పిన్|పిన్).{0,20}(చెప్పండి|పంపండి))"""),
            "te", 0.93f
        ),

        // Malayalam & Manglish
        PhraseRule(
            IntentCategory.FINANCIAL_PRESSURE,
            Regex("""\b(udane|ippol|vegam)\s+(panam|cash|money)\s+(ayakkoo|ayakkuka|send\s+cheyyuka)\b""", RegexOption.IGNORE_CASE),
            "ml-en", 0.91f
        ),
        PhraseRule(
            IntentCategory.FINANCIAL_PRESSURE,
            Regex("""\b(otp|upi\s*pin|pin)\s+(parayoo|ayakkoo|tharu)\b""", RegexOption.IGNORE_CASE),
            "ml-en", 0.93f
        ),
        PhraseRule(
            IntentCategory.FINANCIAL_PRESSURE,
            Regex("""(ഉടനെ|ഇപ്പോൾ|വേഗം).{0,24}(പണം|അയക്കൂ|അയക്കുക)|((ഒടിപി|യുപിഐ\s*പിൻ|പിൻ).{0,20}(പറയൂ|അയക്കൂ))"""),
            "ml", 0.93f
        ),

        // ============================================================
        // 2. EMERGENCY IMPERSONATION
        // ============================================================
        // English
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

        // Tamil & Tanglish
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

        // Hindi & Hinglish
        PhraseRule(
            IntentCategory.EMERGENCY_IMPERSONATION,
            Regex("""\b(accident\s+ho\s+gaya|hospital\s+mein\s+hai|police\s+station\s+mein|giraftar\s+kiya|jail\s+jana\s+padega)\b""", RegexOption.IGNORE_CASE),
            "hi-en", 0.90f
        ),
        PhraseRule(
            IntentCategory.EMERGENCY_IMPERSONATION,
            Regex("""(एक्सीडेंट|दुर्घटना|अस्पताल|आईसीयू|पुलिस\s*स्टेशन|डिजिटल\s*अरेस्ट|गिरफ्तार|वारंट)"""),
            "hi", 0.90f
        ),

        // Telugu & Tenglish
        PhraseRule(
            IntentCategory.EMERGENCY_IMPERSONATION,
            Regex("""\b(accident\s+ayyindi|hospital\s+lo\s+unnaru|police\s+(case|station\s+lo)|arrest\s+chestharu)\b""", RegexOption.IGNORE_CASE),
            "te-en", 0.89f
        ),
        PhraseRule(
            IntentCategory.EMERGENCY_IMPERSONATION,
            Regex("""(యాక్సిడెంట్|ప్రమాదం|ఆసుపత్రి|పోలీస్\s*స్టేషన్|అరెస్ట్|అత్యవసర\s*పరిస్థితి)"""),
            "te", 0.90f
        ),

        // Malayalam & Manglish
        PhraseRule(
            IntentCategory.EMERGENCY_IMPERSONATION,
            Regex("""\b(accident\s+patti|apakadam\s+patti|hospital\s+il\s+aanu|police\s+(station|case)|arrest\s+cheyyum)\b""", RegexOption.IGNORE_CASE),
            "ml-en", 0.89f
        ),
        PhraseRule(
            IntentCategory.EMERGENCY_IMPERSONATION,
            Regex("""(അപകടം|ആശുപത്രി|പോലീസ്\s*സ്റ്റേഷൻ|അറസ്റ്റ്|അടിയന്തര\s*സാഹചര്യം)"""),
            "ml", 0.90f
        ),

        // ============================================================
        // 3. SOCIAL ENGINEERING & COERCION
        // ============================================================
        // English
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

        // Tamil & Tanglish
        PhraseRule(
            IntentCategory.SOCIAL_ENGINEERING,
            Regex("""\b(yaarukkum\s+solladheenga|yaarittayum\s+solladha|call\s+cut\s+pannadheenga|account\s+(freeze|block)\s+aagum|bank\s+la\s+irundhu\s+pesuren)\b""", RegexOption.IGNORE_CASE),
            "ta-en", 0.90f
        ),
        PhraseRule(
            IntentCategory.SOCIAL_ENGINEERING,
            Regex("""(யாருக்கும்\s*சொல்லாதீங்க|கால்\s*கட்\s*பண்ணாதீங்க|வங்கி\s*கணக்கு\s*முடக்கப்படும்|உடனே\s*செய்யுங்கள்)"""),
            "ta", 0.90f
        ),

        // Hindi & Hinglish
        PhraseRule(
            IntentCategory.SOCIAL_ENGINEERING,
            Regex("""\b(kisi\s+ko\s+mat\s+batana|phone\s+mat\s+kaatna|call\s+disconnect\s+mat\s+karna|account\s+block\s+ho\s+jayega)\b""", RegexOption.IGNORE_CASE),
            "hi-en", 0.90f
        ),
        PhraseRule(
            IntentCategory.SOCIAL_ENGINEERING,
            Regex("""(किसी\s*को\s*मत\s*बताना|फोन\s*मत\s*काटना|खाता\s*बंद\s*हो\s*जाएगा|तुरंत\s*करो)"""),
            "hi", 0.90f
        ),

        // Telugu & Tenglish
        PhraseRule(
            IntentCategory.SOCIAL_ENGINEERING,
            Regex("""\b(evariki\s+cheppakandi|call\s+cut\s+cheyyakandi|account\s+block\s+avtundi)\b""", RegexOption.IGNORE_CASE),
            "te-en", 0.90f
        ),
        PhraseRule(
            IntentCategory.SOCIAL_ENGINEERING,
            Regex("""(ఎవరికీ\s*చెప్పకండి|కాల్\s*కట్\s*చేయకండి|ఖాతా\s*బ్లాక్|వెంటనే\s*చేయండి)"""),
            "te", 0.90f
        ),

        // Malayalam & Manglish
        PhraseRule(
            IntentCategory.SOCIAL_ENGINEERING,
            Regex("""\b(aarodum\s+parayaruthu|call\s+cut\s+cheyyaruthu|account\s+block\s+aakum)\b""", RegexOption.IGNORE_CASE),
            "ml-en", 0.90f
        ),
        PhraseRule(
            IntentCategory.SOCIAL_ENGINEERING,
            Regex("""(ആരോടും\s*പറയരുത്|കോൾ\s*കട്ട്\s*ചെയ്യരുത്|അക്കൗണ്ട്\s*ബ്ലോക്ക്|ഉടൻ\s*ചെയ്യൂ)"""),
            "ml", 0.90f
        )
    )

    private val isolatedRegex = Regex(
        """\b(otp|upi|pin|kyc|transfer|money|accident|hospital|police|arrest|emergency|urgent|secret|blocked|panam|kaasu|paise|dabbu|கைது|விபத்து|பணம்|ஓடிபி|पैसे|ओटीपी|अस्पताल|డబ్బు|ఓటీపీ|പണം|ഒടിപി)\b""",
        RegexOption.IGNORE_CASE
    )

    private val defensiveAdviceRegex = Regex(
        """\b(never\s+share|dont\s+share|mat\s+batao|official\s+app\s+only|saw\s+(an\s+)?accident|reached\s+(the\s+)?bank\s+safely|transfer\s+(the\s+)?(rent|files|notes)|grocery\s+bill|tomorrow\s+morning|for\s+coffee|ghar\s+pahunch\s+gaya)\b""",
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
