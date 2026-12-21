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
    OGG("ogg", setOf("audio/ogg", "application/ogg"), "OGG"),
    M4A("m4a", setOf("audio/mp4", "audio/aac", "audio/x-m4a"), "M4A");

    companion object {
        fun fromExtensionOrMime(extension: String?, mimeType: String?): SupportedAudioFormat? {
            val cleanExt = extension?.trim()?.lowercase()
            val cleanMime = mimeType?.trim()?.lowercase()
            return entries.firstOrNull { format ->
                (cleanExt != null && format.extension == cleanExt) ||
                    (cleanMime != null && cleanMime in format.mimeTypes)
            }
        }
    }
}

enum class ProtectionStatus(val label: String) {
    FOUNDATION_READY("Foundation Ready"),
    ACTIVE("Protection Active"),
    PERMISSIONS_NEEDED("Action Recommended")
}
