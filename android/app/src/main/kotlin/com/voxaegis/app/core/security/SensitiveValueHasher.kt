package com.voxaegis.app.core.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * One-way salted PBKDF2-HMAC-SHA256 hasher so Family Safe-Words are never stored
 * in plain text in Room or DataStore.
 */
@Singleton
class SensitiveValueHasher @Inject constructor() {

    fun hash(rawSecret: String): String {
        val normalized = rawSecret.trim().lowercase()
        require(normalized.length >= 2) { "Safe word must be at least 2 characters." }
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val derived = derive(normalized, salt, ITERATIONS)
        val saltB64 = Base64.getEncoder().encodeToString(salt)
        val hashB64 = Base64.getEncoder().encodeToString(derived)
        return "pbkdf2_sha256$$ITERATIONS$$saltB64$$hashB64"
    }

    fun verify(candidate: String, encodedHash: String): Boolean {
        val parts = encodedHash.split("$")
        if (parts.size != 4 || parts[0] != "pbkdf2_sha256") return false
        val iterations = parts[1].toIntOrNull() ?: return false
        val salt = runCatching { Base64.getDecoder().decode(parts[2]) }.getOrNull() ?: return false
        val expected = runCatching { Base64.getDecoder().decode(parts[3]) }.getOrNull() ?: return false
        val actual = derive(candidate.trim().lowercase(), salt, iterations)
        return MessageDigest.isEqual(expected, actual)
    }

    private fun derive(value: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(value.toCharArray(), salt, iterations, KEY_LENGTH_BITS)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    companion object {
        private const val ITERATIONS = 100_000
        private const val SALT_BYTES = 16
        private const val KEY_LENGTH_BITS = 256
    }
}
