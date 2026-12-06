package com.example.security

import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

interface Base64Codec {
    fun encode(bytes: ByteArray): String
    fun decode(encoded: String): ByteArray
}

object AndroidBase64Codec : Base64Codec {
    override fun encode(bytes: ByteArray): String = Base64.encodeToString(bytes, Base64.NO_WRAP)
    override fun decode(encoded: String): ByteArray = Base64.decode(encoded, Base64.NO_WRAP)
}

data class VaultCreationArtifacts(
    val kdfSaltBase64: String,
    val kdfIterations: Int,
    val canaryCipherBase64: String,
    val derivedKeyBase64: String
)

/**
 * Zero-knowledge client-side E2EE engine:
 * - Key derivation: PBKDF2WithHmacSHA256 (120,000 iterations, 256-bit AES key, random 128-bit salt).
 * - Authenticated encryption: AES-256-GCM with 96-bit random IV per ciphertext and UID-bound AAD.
 * Neither the passphrase nor the raw AES key ever leaves the device.
 */
class E2eeCryptoEngine(
    private val base64: Base64Codec = AndroidBase64Codec
) {
    private val random = SecureRandom()

    fun generateSaltBase64(numBytes: Int = DEFAULT_SALT_BYTES): String {
        val salt = ByteArray(numBytes)
        random.nextBytes(salt)
        return base64.encode(salt)
    }

    fun deriveKey(
        passphrase: CharArray,
        saltBase64: String,
        iterations: Int = DEFAULT_ITERATIONS
    ): SecretKeySpec {
        require(passphrase.isNotEmpty()) { "Passphrase must not be empty" }
        require(iterations in MIN_ITERATIONS..MAX_ITERATIONS) { "Unsupported PBKDF2 iteration count" }
        val salt = base64.decode(saltBase64)
        require(salt.size >= 12) { "Salt must be at least 12 bytes" }
        val spec = PBEKeySpec(passphrase, salt, iterations, KEY_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(PBKDF2_ALGO)
            val raw = factory.generateSecret(spec).encoded
            SecretKeySpec(raw, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    fun exportKeyBase64(key: SecretKeySpec): String = base64.encode(key.encoded)

    fun importKeyBase64(keyBase64: String): SecretKeySpec {
        val bytes = base64.decode(keyBase64)
        require(bytes.size == 32) { "AES-256 key must be 32 bytes" }
        return SecretKeySpec(bytes, "AES")
    }

    fun encryptString(plaintext: String, key: SecretKeySpec, aad: String): String {
        val iv = ByteArray(GCM_IV_BYTES)
        random.nextBytes(iv)
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        if (aad.isNotEmpty()) {
            cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        }
        val encrypted = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
        val combined = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
        return base64.encode(combined)
    }

    fun decryptString(cipherBase64: String, key: SecretKeySpec, aad: String): String {
        val combined = base64.decode(cipherBase64)
        if (combined.size <= GCM_IV_BYTES + 16) {
            throw GeneralSecurityException("Ciphertext payload is truncated")
        }
        val iv = combined.copyOfRange(0, GCM_IV_BYTES)
        val encrypted = combined.copyOfRange(GCM_IV_BYTES, combined.size)
        val cipher = Cipher.getInstance(AES_GCM)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        if (aad.isNotEmpty()) {
            cipher.updateAAD(aad.toByteArray(StandardCharsets.UTF_8))
        }
        val plain = cipher.doFinal(encrypted)
        return String(plain, StandardCharsets.UTF_8)
    }

    fun createVaultArtifacts(
        userId: String,
        passphrase: CharArray,
        iterations: Int = DEFAULT_ITERATIONS
    ): VaultCreationArtifacts {
        val saltBase64 = generateSaltBase64()
        val key = deriveKey(passphrase, saltBase64, iterations)
        val canaryCipher = encryptString(CANARY_PLAINTEXT, key, aad = vaultAad(userId))
        return VaultCreationArtifacts(
            kdfSaltBase64 = saltBase64,
            kdfIterations = iterations,
            canaryCipherBase64 = canaryCipher,
            derivedKeyBase64 = exportKeyBase64(key)
        )
    }

    fun unlockWithPassphrase(
        userId: String,
        passphrase: CharArray,
        saltBase64: String,
        iterations: Int,
        canaryCipherBase64: String
    ): Result<String> = runCatching {
        val key = deriveKey(passphrase, saltBase64, iterations)
        val decoded = decryptString(canaryCipherBase64, key, aad = vaultAad(userId))
        if (decoded != CANARY_PLAINTEXT) {
            throw GeneralSecurityException("Passphrase verification canary mismatch")
        }
        exportKeyBase64(key)
    }

    companion object {
        const val DEFAULT_ITERATIONS = 120_000
        const val MIN_ITERATIONS = 100_000
        const val MAX_ITERATIONS = 1_000_000
        const val DEFAULT_SALT_BYTES = 16
        const val KEY_BITS = 256
        const val GCM_IV_BYTES = 12
        const val GCM_TAG_BITS = 128
        const val CANARY_PLAINTEXT = "KOCH_NOIR_E2EE_OK"
        private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
        private const val AES_GCM = "AES/GCM/NoPadding"

        fun vaultAad(userId: String): String = "vault:$userId"
        fun noteAad(userId: String, noteCloudId: String): String = "note:$userId:$noteCloudId"
    }
}
