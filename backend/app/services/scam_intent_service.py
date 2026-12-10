"""
Multilingual Scam-Intent & Social-Engineering Context Detector.

Covers Indian English, Hinglish, Tanglish, Hindi, Tamil, Telugu, and Malayalam
contextual scam patterns:
1. urgent_money_transfer
2. upi_pin_request
3. otp_request
4. arrest_threat
5. accident_emergency_claim
6. secrecy_demand
7. impersonation_claim

Combines timestamped contextual phrase matching with a configurable TF-IDF +
Logistic Regression intent classifier. An isolated keyword alone is NEVER
treated as proof of fraud.
"""

from __future__ import annotations

import re
from dataclasses import dataclass, field
from typing import Dict, List, Optional, Tuple

from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from sklearn.pipeline import Pipeline

from app.services.asr_service import TranscriptSegment


INTENT_LABELS: Dict[str, str] = {
    "urgent_money_transfer": "Urgent Money Transfer",
    "upi_pin_request": "UPI / ATM PIN / Credential Request",
    "otp_request": "OTP / Verification Code Request",
    "arrest_threat": "Threat of Arrest / Legal Coercion",
    "accident_emergency_claim": "Accident / Medical Emergency Claim",
    "secrecy_demand": "Secrecy / Isolation Demand",
    "impersonation_claim": "Authority / Bank / Family Impersonation",
}

# Multi-lingual & code-switched (Indian English, Hinglish, Tanglish, Hindi, Tamil, Telugu, Malayalam) patterns
INTENT_PATTERNS: Dict[str, List[Tuple[str, float]]] = {
    "urgent_money_transfer": [
        (r"\b(send|transfer|pay)\s+(the\s+)?(money|amount|cash|funds)\s+(immediately|right\s+now|urgently|fast|now)\b", 0.9),
        (r"\b(immediate|urgent)\s+(payment|transfer|remittance|settlement)\b", 0.85),
        (r"\b(abhi|turant|jaldi|fauran)\s+(paise|paisa|amount|rupaye|transfer)\s+(bhejo|bhejiye|karo|kijiye|daalo)\b", 0.9),
        (r"\bpaise\s+bhej(o|iye)\s+(abhi|turant|jaldi)\b", 0.9),
        (r"\b(udane|ippo|ippove|seekiram)\s+(panam|amount|kaasu|money)\s+(anuppunga|send\s+pannunga|transfer\s+pannunga)\b", 0.9),
        (r"\b(dabbu|money)\s+(ventane|ippudu)\s+(pampandi|transfer\s+cheyandi)\b", 0.9),
        (r"\b(udane|ippol)\s+(panam|cash)\s+(ayakkuka|ayakkoo|send\s+cheyyuka)\b", 0.9),
        (r"(तुरंत|अभी|जल्दी).{0,20}(पैसे|रुपये|ट्रांसफर)", 0.9),
        (r"(உடனே|இப்போ).{0,20}(பணம்|காசு|அனுப்பு)", 0.9),
        (r"(వెంటనే|ఇప్పుడే).{0,20}(డబ్బు|పంపండి)", 0.9),
        (r"(ഉടനെ|ഇപ്പോൾ).{0,20}(പണം|അയക്കൂ)", 0.9),
    ],
    "upi_pin_request": [
        (r"\b(share|tell|enter|give|send|type|confirm)\s+(me\s+)?(your\s+)?(upi\s*pin|mpin|atm\s*pin|tpin|pin\s+number|cvv)\b", 0.95),
        (r"\b(gpay|google\s*pay|phonepe|paytm|bhim|upi)\s*(ka\s+|oda\s+)?pin\b", 0.9),
        (r"\b(upi\s*pin|mpin|pin\s*number)\s+(batao|bataiye|daalo|sollunga|cheppandi|parayoo)\b", 0.95),
        (r"\bcollect\s+request\s+(accept|approve)\s+(karo|pannunga|cheyandi)\b", 0.85),
        (r"(यूपीआई\s*पिन|एटीएम\s*पिन|पिन\s*नंबर).{0,20}(बताओ|बताइए|डालो)", 0.95),
        (r"(யுபிஐ\s*பின்|பின்\s*நம்பர்).{0,20}(சொல்லுங்க|போடுங்க)", 0.95),
    ],
    "otp_request": [
        (r"\b(share|tell|read|give|send|forward|verify)\s+(me\s+)?(the\s+|your\s+)?(otp|one\s+time\s+password|6[\s-]*digit\s+code|verification\s+code)\b", 0.95),
        (r"\botp\s+(batao|bataiye|bhejo|sollunga|anuppunga|cheppandi|parayoo|aaya\s+hoga|vandhirukkum)\b", 0.95),
        (r"\b(aaya\s+hoga|vandhirukkum|vachindi)\s+otp\b", 0.9),
        (r"(ओटीपी|कोड).{0,20}(बताओ|बताइए|भेजो|शेयर)", 0.95),
        (r"(ஓடிபி|OTP).{0,20}(சொல்லுங்க|அனுப்புங்க)", 0.95),
    ],
    "arrest_threat": [
        (r"\b(digital\s+arrest|house\s+arrest|arrest\s+warrant|non[\s-]*bailable\s+warrant)\b", 0.95),
        (r"\b(cbi|ncb|ed|enforcement\s+directorate|cyber\s*crime|crime\s+branch|narcotics|customs)\s+(officer|department|police|notice)\b", 0.85),
        (r"\b(fir\s+registered|money\s+laundering|illegal\s+parcel|drugs\s+in\s+parcel|fedex\s+parcel|aadhaar\s+misused)\b", 0.9),
        (r"\b(aapko\s+giraftar|giraftar\s+kiya|jail\s+jana|police\s+bhej|arrest\s+pannuvom|jail\s+la\s+poduvom)\b", 0.95),
        (r"(डिजिटल\s*अरेस्ट|गिरफ्तार|वारंट|सीबीआई|पुलिस\s*केस)", 0.95),
        (r"(கைது|போலீஸ்\s*வழக்கு|வாரண்ட்)", 0.9),
    ],
    "accident_emergency_claim": [
        (r"\b(met\s+with\s+(a\s+)?(serious\s+)?accident|in\s+(the\s+)?icu|emergency\s+surgery|hospitalized\s+critically|need\s+bail\s+money)\b", 0.9),
        (r"\b(accident\s+(ho\s+gaya|aayiduchu|ayyindi)|hospital\s+(mein\s+hai|la\s+irukkanga)|police\s+station\s+mein)\b", 0.9),
        (r"\b(my\s+phone\s+is\s+broken|calling\s+from\s+a\s+stranger'?s\s+number|in\s+deep\s+trouble)\b", 0.75),
        (r"(एक्सीडेंट|अस्पताल|आईसीयू|जमानत)", 0.85),
        (r"(விபத்து|ஆஸ்பத்திரி|அவசர\s*சிகிச்சை)", 0.85),
    ],
    "secrecy_demand": [
        (r"\b(do\s+not|don'?t|never)\s+(tell|inform|call|mention\s+to)\s+(anyone|anybody|your\s+family|police|friends)\b", 0.9),
        (r"\b(keep\s+(this|it)\s+(a\s+)?secret|stay\s+on\s+(the\s+)?(video\s+)?call|do\s+not\s+disconnect|don'?t\s+hang\s+up)\b", 0.85),
        (r"\b(kisi\s+ko\s+mat\s+batana|phone\s+mat\s+kaatna|call\s+disconnect\s+mat\s+karna)\b", 0.9),
        (r"\b(yaarukkum\s+solladheenga|call\s+cut\s+pannadheenga|yaarittayum\s+solladha)\b", 0.9),
        (r"\b(evariki\s+cheppakandi|call\s+cut\s+cheyyakandi|aarodum\s+parayaruthu)\b", 0.9),
        (r"(किसी\s*को\s*मत\s*बताना|फोन\s*मत\s*काटना)", 0.9),
        (r"(யாருக்கும்\s*சொல்லாதீங்க|கால்\s*கட்\s*பண்ணாதீங்க)", 0.9),
    ],
    "impersonation_claim": [
        (r"\b(calling\s+from|this\s+is)\s+(the\s+)?(rbi|reserve\s+bank|sbi|hdfc|icici|axis|bank\s+head\s+office|income\s+tax|trai|telecom\s+department)\b", 0.8),
        (r"\b(your\s+(bank\s+account|sim\s+card|aadhaar|pan|kyc)|account\s+will\s+be\s+(blocked|frozen|suspended))\b", 0.8),
        (r"\b(kyc\s+(update|expired|pending)|pan\s+card\s+blocked|sim\s+block\s+ho\s+jayega)\b", 0.8),
        (r"\b(bank\s+(manager|se\s+bol\s+raha|la\s+irundhu\s+pesuren)|police\s+(station\s+se|officer\s+pesuren))\b", 0.85),
        (r"(केवाईसी|खाता\s*बंद|सिम\s*ब्लॉक|बैंक\s*मैनेजर)", 0.85),
        (r"(கேஒய்சி|வங்கி\s*கணக்கு\s*முடக்கப்படும்)", 0.85),
    ],
}

# Soft single keywords used ONLY to notice benign/isolated mentions without escalating on their own
ISOLATED_KEYWORDS_RE = re.compile(
    r"\b(otp|upi|pin|kyc|bank|transfer|police|arrest|accident|urgent|rbi|parcel|warrant)\b",
    re.IGNORECASE,
)

# Curated training corpus for the configurable contextual intent classifier (scam_context=1, benign=0)
_INTENT_TRAINING_CORPUS: List[Tuple[str, int]] = [
    # Scam-context examples (English, Hinglish, Tanglish, regional mix)
    ("This is CBI cyber crime branch. A digital arrest warrant is issued against your Aadhaar. Do not tell anyone and stay on video call.", 1),
    ("Your bank account will be blocked today due to pending KYC. Share the OTP sent to your phone immediately.", 1),
    ("I am calling from RBI fraud department. Enter your UPI PIN to cancel the unauthorized transaction right now.", 1),
    ("Sir your son met with a serious accident and is in ICU. Transfer 50000 rupees immediately, don't hang up.", 1),
    ("Main police station se bol raha hoon, FedEx parcel mein drugs mila hai. Kisi ko mat batana, turant paise bhejo.", 1),
    ("Aapka KYC expire ho gaya hai, account block ho jayega. Abhi OTP batao aur UPI PIN daalo.", 1),
    ("Bank la irundhu pesuren, unga account freeze aagum. Udane OTP sollunga, yaarukkum solladheenga.", 1),
    ("Unga paiyanukku accident aayiduchu, hospital la irukkanga. Ippo money send pannunga, call cut pannadheenga.", 1),
    ("TRAI telecom notice: your SIM card will be blocked in two hours. Press 1 and share verification code.", 1),
    ("Customs department seized your parcel with money laundering links. Transfer clearance fee urgently.", 1),
    ("Income tax department warning: verify your account by sharing MPIN and 6 digit OTP right now.", 1),
    ("Dabbu ventane pampandi, police case file aindi, evariki cheppakandi.", 1),
    ("Unga friend pesuren, emergency hospital bill, udane gpay pin podunga.", 1),
    # Benign / normal conversation examples (including isolated financial/emergency words)
    ("Hey, I reached the bank safely and will transfer the rent tomorrow morning.", 0),
    ("Please check your OTP on the official banking app when you log in yourself, never share it.", 0),
    ("Mom, I saw an accident on the highway, traffic is slow so I will reach home in thirty minutes.", 0),
    ("Did you finish your KYC paperwork at the branch yesterday?", 0),
    ("Let's meet near the police station road café at five pm for coffee.", 0),
    ("Can you send me the notes from today's machine learning lecture?", 0),
    ("My UPI app needs an update from the Play Store before I pay the grocery bill.", 0),
    ("Thank you for calling customer support. You can visit your nearest branch with your ID card.", 0),
    ("Main ghar pahunch gaya hoon, khana kha kar baat karte hain.", 0),
    ("Naan office la irukken, evening veetukku vandhu pesuren.", 0),
    ("I need to transfer my files to the new laptop before the meeting starts.", 0),
    ("Remember never to share your PIN or OTP with anyone on a phone call.", 0),
]


@dataclass
class FlaggedPhrase:
    category: str
    category_label: str
    matched_text: str
    severity: float
    start_sec: Optional[float] = None
    end_sec: Optional[float] = None


@dataclass
class ScamIntentResult:
    verdict: str  # "scam_indicators_detected" | "isolated_keyword_only" | "no_scam_intent_detected"
    intent_score: float  # 0.0 to 1.0 contextual classifier score
    detected_categories: List[str] = field(default_factory=list)
    flagged_phrases: List[FlaggedPhrase] = field(default_factory=list)
    isolated_keywords_found: List[str] = field(default_factory=list)
    explanation: str = ""


class ScamIntentDetector:
    """Configurable multilingual phrase + contextual ML scam-intent detector."""

    def __init__(self, moderate_threshold: float = 0.35, high_threshold: float = 0.65):
        self.moderate_threshold = moderate_threshold
        self.high_threshold = high_threshold
        self._compiled_patterns: Dict[str, List[Tuple[re.Pattern[str], float]]] = {
            cat: [(re.compile(pat, re.IGNORECASE | re.UNICODE), weight) for pat, weight in pats]
            for cat, pats in INTENT_PATTERNS.items()
        }
        self._classifier = self._build_classifier()

    @staticmethod
    def _build_classifier() -> Pipeline:
        texts = [item[0] for item in _INTENT_TRAINING_CORPUS]
        labels = [item[1] for item in _INTENT_TRAINING_CORPUS]
        pipe = Pipeline(
            [
                (
                    "tfidf",
                    TfidfVectorizer(
                        ngram_range=(1, 2),
                        analyzer="char_wb",
                        min_df=1,
                        lowercase=True,
                    ),
                ),
                ("clf", LogisticRegression(solver="liblinear", C=2.5, max_iter=500, random_state=42)),
            ]
        )
        pipe.fit(texts, labels)
        return pipe

    def analyze(
        self,
        transcript: str,
        segments: Optional[List[TranscriptSegment]] = None,
    ) -> ScamIntentResult:
        clean_text = (transcript or "").strip()
        if not clean_text:
            return ScamIntentResult(
                verdict="no_scam_intent_detected",
                intent_score=0.0,
                explanation="No transcript text available for scam-context analysis.",
            )

        flagged: List[FlaggedPhrase] = []
        matched_categories = set()
        seen_matches = set()

        # Search segment-by-segment first so timestamps are preserved
        if segments:
            for seg in segments:
                for cat, pat_list in self._compiled_patterns.items():
                    for regex, severity in pat_list:
                        for match in regex.finditer(seg.text):
                            matched_str = match.group(0).strip()
                            key = (cat, matched_str.lower(), seg.start_sec)
                            if key in seen_matches:
                                continue
                            seen_matches.add(key)
                            matched_categories.add(cat)
                            flagged.append(
                                FlaggedPhrase(
                                    category=cat,
                                    category_label=INTENT_LABELS[cat],
                                    matched_text=matched_str,
                                    severity=severity,
                                    start_sec=seg.start_sec,
                                    end_sec=seg.end_sec,
                                )
                            )

        # Also run over full transcript to catch phrases spanning ASR segment boundaries
        for cat, pat_list in self._compiled_patterns.items():
            for regex, severity in pat_list:
                for match in regex.finditer(clean_text):
                    matched_str = match.group(0).strip()
                    if any(
                        fp.category == cat and fp.matched_text.lower() == matched_str.lower()
                        for fp in flagged
                    ):
                        continue
                    matched_categories.add(cat)
                    flagged.append(
                        FlaggedPhrase(
                            category=cat,
                            category_label=INTENT_LABELS[cat],
                            matched_text=matched_str,
                            severity=severity,
                            start_sec=None,
                            end_sec=None,
                        )
                    )

        # Contextual classifier score
        clf_prob = float(self._classifier.predict_proba([clean_text])[0][1])

        # Safety guardrail: avoid treating educational warnings ("never share OTP") as scam coercion
        defensive_advice = bool(
            re.search(r"\b(never\s+share|do\s+not\s+share|mat\s+batao|official\s+app\s+only)\b", clean_text, re.IGNORECASE)
        )
        if defensive_advice and len(matched_categories) <= 1:
            clf_prob = min(clf_prob, 0.25)

        isolated_matches = sorted({m.group(0).lower() for m in ISOLATED_KEYWORDS_RE.finditer(clean_text)})

        # Combine pattern co-occurrence and classifier score without treating single isolated keywords as fraud
        max_severity = max((fp.severity for fp in flagged), default=0.0)
        cat_count = len(matched_categories)
        combined_score = clf_prob
        if cat_count >= 2:
            combined_score = max(combined_score, min(0.95, 0.55 + 0.15 * cat_count))
        elif cat_count == 1:
            combined_score = max(combined_score, max_severity * 0.65)

        combined_score = round(float(min(1.0, max(0.0, combined_score))), 4)

        if cat_count >= 2 or (cat_count == 1 and combined_score >= self.high_threshold and not defensive_advice):
            verdict = "scam_indicators_detected"
            explanation = (
                f"Detected {cat_count} contextual scam-intent pattern(s): "
                + ", ".join(INTENT_LABELS[c] for c in sorted(matched_categories))
                + f" (contextual classifier score {combined_score:.2f})."
            )
        elif cat_count == 1 or isolated_matches:
            verdict = "isolated_keyword_only"
            explanation = (
                "Only an isolated keyword or single weak phrase was observed without multi-factor "
                "coercion/urgency context; not treated as proof of fraud."
            )
        else:
            verdict = "no_scam_intent_detected"
            explanation = "No scam-intent phrases or social-engineering patterns detected in transcript."

        return ScamIntentResult(
            verdict=verdict,
            intent_score=combined_score,
            detected_categories=sorted(matched_categories),
            flagged_phrases=flagged,
            isolated_keywords_found=isolated_matches,
            explanation=explanation,
        )

