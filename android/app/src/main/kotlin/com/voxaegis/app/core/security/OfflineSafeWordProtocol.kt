package com.voxaegis.app.core.security

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Collections
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import javax.inject.Inject
import javax.inject.Singleton

data class SafeWordChallenge(
    val nonce: String,
    val issuedAtEpochSec: Long,
    val expiresAtEpochSec: Long,
    val macTagBase64: String
)

sealed interface SafeWordVerifyOutcome {
    data object Verified : SafeWordVerifyOutcome
    data class Failed(val reason: String) : SafeWordVerifyOutcome
    data class Unavailable(val reason: String) : SafeWordVerifyOutcome
}

/**
 * Offline & pre-paired family safe-word challenge protocol with bounded expiry and replay protection.
 * Two devices MUST pair or establish a shared secret beforehand; codes never auto-sync silently
 * without communication or pre-paired cryptographic material.
 */
@Singleton
class OfflineSafeWordProtocol @Inject constructor(
    private val hasher: SensitiveValueHasher
) {
    private val rng = SecureRandom()
    private val consumedNonces: MutableSet<String> = Collections.synchronizedSet(HashSet())

    fun generatePrePairedSecretBase64(): String {
        val bytes = ByteArray(32)
        rng.nextBytes(bytes)
        return Base64.getEncoder().encodeToString(bytes)
    }

    fun generateInvitationToken(): String {
        val bytes = ByteArray(24)
        rng.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun issueVerificationChallenge(
        prePairedSecretBase64: String,
        answerHash: String,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L,
        ttlSec: Long = CHALLENGE_TTL_SECONDS
    ): SafeWordChallenge {
        val nonceBytes = ByteArray(16)
        rng.nextBytes(nonceBytes)
        val nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(nonceBytes)
        val expiresAt = nowEpochSec + ttlSec
        val tag = computeHmac(prePairedSecretBase64, "$nonce|$nowEpochSec|$expiresAt|$answerHash")
        return SafeWordChallenge(nonce, nowEpochSec, expiresAt, tag)
    }

    fun verifyWithReplayProtection(
        candidateAnswer: String,
        storedAnswerHash: String?,
        challenge: SafeWordChallenge?,
        prePairedSecretBase64: String?,
        nowEpochSec: Long = System.currentTimeMillis() / 1000L
    ): SafeWordVerifyOutcome {
        if (storedAnswerHash.isNullOrBlank()) {
            return SafeWordVerifyOutcome.Unavailable("No family safe-word configured.")
        }
        val clean = candidateAnswer.trim()
        if (clean.isEmpty()) {
            return SafeWordVerifyOutcome.Failed("Enter the safe-word answer to verify.")
        }

        if (challenge != null) {
            if (nowEpochSec > challenge.expiresAtEpochSec) {
                return SafeWordVerifyOutcome.Failed("Verification challenge expired. Issue a fresh challenge.")
            }
            if (challenge.nonce in consumedNonces) {
                return SafeWordVerifyOutcome.Failed("Replay detected: verification nonce was already consumed.")
            }
            if (prePairedSecretBase64.isNullOrBlank()) {
                return SafeWordVerifyOutcome.Unavailable("Pre-paired family secret unavailable for challenge validation.")
            }
            val expectedTag = computeHmac(
                prePairedSecretBase64,
                "${challenge.nonce}|${challenge.issuedAtEpochSec}|${challenge.expiresAtEpochSec}|$storedAnswerHash"
            )
            if (!MessageDigest.isEqual(
                    expectedTag.toByteArray(StandardCharsets.UTF_8),
                    challenge.macTagBase64.toByteArray(StandardCharsets.UTF_8)
                )
            ) {
                return SafeWordVerifyOutcome.Failed("Challenge signature mismatch.")
            }
            consumedNonces.add(challenge.nonce)
        }

        return if (hasher.verify(clean, storedAnswerHash)) {
            SafeWordVerifyOutcome.Verified
        } else {
            SafeWordVerifyOutcome.Failed("Safe-word answer did not match.")
        }
    }

    private fun computeHmac(secretBase64: String, message: String): String {
        val keyBytes = Base64.getDecoder().decode(secretBase64)
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(keyBytes, "HmacSHA256"))
        return Base64.getEncoder().encodeToString(mac.doFinal(message.toByteArray(StandardCharsets.UTF_8)))
    }

    companion object {
        const val CHALLENGE_TTL_SECONDS = 300L
    }
}
