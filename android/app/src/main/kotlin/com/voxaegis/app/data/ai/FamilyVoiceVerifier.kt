package com.voxaegis.app.data.ai

import com.voxaegis.app.core.security.KeystoreCryptoManager
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.cos
import kotlin.math.sqrt

data class VoiceSimilarityResult(
    val similarityScore: Float,
    val label: String,
    val explanation: String,
    val nonProofWarning: String = FamilyVoiceVerifier.NON_PROOF_WARNING
)

/**
 * Local Keystore-encrypted acoustic spectral summary foundation for family voice verification.
 * Stores compact quantized band energy profiles (NOT raw audio recordings) encrypted via AES-256-GCM.
 * Never claims speaker identity proof or immunity to neural voice cloning.
 */
@Singleton
class FamilyVoiceVerifier @Inject constructor(
    private val cryptoManager: KeystoreCryptoManager
) {

    fun extractEncryptedTemplate(samples16k: FloatArray, consentGranted: Boolean): Result<String> {
        if (!consentGranted) {
            return Result.failure(SecurityException("Explicit voice enrollment consent is required."))
        }
        if (samples16k.size < 16_000) {
            return Result.failure(IllegalArgumentException("Speak for at least 1.0 second to enroll a template."))
        }
        val vector = computeSpectralEnergyProfile(samples16k)
        val encodedPayload = vector.joinToString(",") { String.format(Locale.US, "%.6f", it) }
        val encrypted = runCatching { cryptoManager.encrypt(encodedPayload) }
            .getOrElse { return Result.failure(it) }
        return Result.success(encrypted)
    }

    fun compareWithEncryptedTemplate(
        samples16k: FloatArray,
        encryptedTemplate: String
    ): Result<VoiceSimilarityResult> {
        if (encryptedTemplate.isBlank()) {
            return Result.failure(IllegalStateException("No enrolled family voice template found."))
        }
        if (samples16k.size < 16_000) {
            return Result.failure(IllegalArgumentException("Capture at least 1.0 second of speech to compare."))
        }
        val decodedPayload = runCatching { cryptoManager.decrypt(encryptedTemplate) }
            .getOrElse { return Result.failure(SecurityException("Unable to decrypt stored template: ${it.message}", it)) }
        val enrolled = decodedPayload.split(",").mapNotNull { it.toFloatOrNull() }.toFloatArray()
        if (enrolled.size != FEATURE_BINS) {
            return Result.failure(IllegalStateException("Stored template format mismatch."))
        }
        val probe = computeSpectralEnergyProfile(samples16k)
        val sim = cosineSimilarity(enrolled, probe).coerceIn(0f, 1f)
        val label = when {
            sim >= 0.85f -> "High Acoustic Similarity (Auxiliary Signal Only)"
            sim >= 0.65f -> "Moderate Acoustic Similarity (Inconclusive Alone)"
            else -> "Low Acoustic Similarity"
        }
        return Result.success(
            VoiceSimilarityResult(
                similarityScore = sim,
                label = label,
                explanation = "Cosine similarity = ${"%.2f".format(sim)} over 16 spectral energy bands. Microphone distance and background noise affect this value."
            )
        )
    }

    internal fun computeSpectralEnergyProfile(samples: FloatArray): FloatArray {
        val bins = FloatArray(FEATURE_BINS)
        val n = minOf(samples.size, 64_600)
        // Compact normalized Goertzel-style DFT energy over 16 bands between 120 Hz and 3,600 Hz
        val step = 2
        val sampleRate = 16_000.0
        for (b in 0 until FEATURE_BINS) {
            val freq = 120.0 + b * (3480.0 / (FEATURE_BINS - 1))
            var real = 0.0
            var imag = 0.0
            val omega = 2.0 * Math.PI * freq / sampleRate
            var i = 0
            while (i < n) {
                val x = samples[i].toDouble()
                real += x * cos(omega * i)
                imag -= x * kotlin.math.sin(omega * i)
                i += step
            }
            bins[b] = sqrt(real * real + imag * imag).toFloat()
        }
        val norm = sqrt(bins.sumOf { (it * it).toDouble() }).toFloat().coerceAtLeast(1e-6f)
        return FloatArray(FEATURE_BINS) { i -> bins[i] / norm }
    }

    private fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        var dot = 0.0
        var na = 0.0
        var nb = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            na += a[i] * a[i]
            nb += b[i] * b[i]
        }
        val denom = sqrt(na * nb)
        return if (denom <= 1e-8) 0f else (dot / denom).toFloat()
    }

    companion object {
        const val FEATURE_BINS = 16
        const val NON_PROOF_WARNING =
            "Important: A voice similarity score is NOT proof of identity and has not been evaluated against genuine/spoof datasets on this device. Always confirm using your Family Safe-Word or a trusted callback."
    }
}
