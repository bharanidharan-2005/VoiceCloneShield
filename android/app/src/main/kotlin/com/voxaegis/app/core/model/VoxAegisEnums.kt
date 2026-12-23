package com.voxaegis.app.core.model

enum class RiskLevel(val displayName: String) {
    UNKNOWN("Not Analyzed"),
    LOW_RISK("Likely Genuine"),
    INCONCLUSIVE("Inconclusive"),
    HIGH_RISK("Suspicious")
}

enum class SupportedAudioFormat(
    val extension: String,
    val mimeTypes: Set<String>,
    val label: String
) {
    WAV("wav", setOf("audio/wav", "audio/x-wav", "audio/vnd.wave"), "WAV"),
    MP3("mp3", setOf("audio/mpeg", "audio/mp3"), "MP3"),
    M4A("m4a", setOf("audio/mp4", "audio/x-m4a", "audio/mp4a-latm"), "M4A"),
    AAC("aac", setOf("audio/aac", "audio/aacp", "audio/adts"), "AAC"),
    FLAC("flac", setOf("audio/flac", "audio/x-flac"), "FLAC"),
    OGG("ogg", setOf("audio/ogg", "application/ogg", "audio/opus"), "OGG");

    companion object {
        fun fromExtensionOrMime(extension: String?, mimeType: String?): SupportedAudioFormat? {
            val cleanExt = extension?.trim()?.lowercase()
            val cleanMime = mimeType?.trim()?.lowercase()
            return entries.firstOrNull { format ->
                (cleanExt != null && format.extension == cleanExt) ||
                    (cleanMime != null && cleanMime in format.mimeTypes)
            }
        }

        fun detectFromMagicBytes(header: ByteArray): SupportedAudioFormat? {
            if (header.size < 4) return null
            // WAV: RIFF....WAVE
            if (header.size >= 12 &&
                header[0] == 'R'.code.toByte() &&
                header[1] == 'I'.code.toByte() &&
                header[2] == 'F'.code.toByte() &&
                header[3] == 'F'.code.toByte() &&
                header[8] == 'W'.code.toByte() &&
                header[9] == 'A'.code.toByte() &&
                header[10] == 'V'.code.toByte() &&
                header[11] == 'E'.code.toByte()
            ) {
                return WAV
            }
            // FLAC: fLaC
            if (header[0] == 'f'.code.toByte() &&
                header[1] == 'L'.code.toByte() &&
                header[2] == 'a'.code.toByte() &&
                header[3] == 'C'.code.toByte()
            ) {
                return FLAC
            }
            // OGG: OggS
            if (header[0] == 'O'.code.toByte() &&
                header[1] == 'g'.code.toByte() &&
                header[2] == 'g'.code.toByte() &&
                header[3] == 'S'.code.toByte()
            ) {
                return OGG
            }
            // ISO BMFF / M4A: ....ftyp
            if (header.size >= 8 &&
                header[4] == 'f'.code.toByte() &&
                header[5] == 't'.code.toByte() &&
                header[6] == 'y'.code.toByte() &&
                header[7] == 'p'.code.toByte()
            ) {
                return M4A
            }
            // MP3 ID3 tag
            if (header[0] == 'I'.code.toByte() &&
                header[1] == 'D'.code.toByte() &&
                header[2] == '3'.code.toByte()
            ) {
                return MP3
            }
            // MPEG frame sync (MP3 / ADTS AAC)
            val limit = minOf(header.size - 1, 512)
            for (i in 0 until limit) {
                val b0 = header[i].toInt() and 0xFF
                val b1 = header[i + 1].toInt() and 0xFF
                if (b0 == 0xFF && (b1 and 0xE0) == 0xE0) {
                    val layer = (b1 ushr 1) and 0x03
                    val version = (b1 ushr 3) and 0x03
                    if ((b1 and 0xF6) == 0xF0) return AAC // ADTS AAC syncword (FFF0..FFF7 with layer == 0)
                    if (version != 1 && layer != 0) return MP3
                }
            }
            return null
        }
    }
}

enum class ProtectionStatus(val label: String) {
    FOUNDATION_READY("Foundation Ready"),
    ACTIVE("Protection Active"),
    PERMISSIONS_NEEDED("Action Recommended")
}

enum class ScreeningVerdict(val label: String) {
    TRUSTED("Trusted Contact"),
    IN_CONTACTS("In Device Contacts"),
    UNKNOWN_CALLER("Unknown Caller"),
    MANUAL_FLAGGED("Flagged for Review"),
    PRIVATE_OR_HIDDEN("Hidden / Unidentified")
}

enum class ScamIntentVerdict(val label: String) {
    NO_SCAM_INTENT("No Scam Intent Detected"),
    ISOLATED_KEYWORD_ONLY("Isolated Keyword Only"),
    SCAM_INDICATORS_DETECTED("Multiple Scam Indicators")
}

enum class IntentCategory(val label: String) {
    FINANCIAL_PRESSURE("Financial Pressure"),
    EMERGENCY_IMPERSONATION("Emergency Impersonation"),
    SOCIAL_ENGINEERING("Social Engineering & Coercion")
}
