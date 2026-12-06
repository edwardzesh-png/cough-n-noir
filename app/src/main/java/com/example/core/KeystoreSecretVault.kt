package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import org.json.JSONObject

/**
 * Hardware-backed Android Keystore AES-256-GCM vault for storing user API keys,
 * webhook secrets, and MCP authorization tokens without logging or plaintext storage.
 */
class KeystoreSecretVault(context: Context) {
    private val appContext = context.applicationContext
    private val vaultFile = File(appContext.filesDir, "autopen_secrets.enc")
    private val lock = Any()

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun readMap(): MutableMap<String, String> {
        if (!vaultFile.exists()) return mutableMapOf()
        return runCatching {
            val raw = vaultFile.readText(StandardCharsets.UTF_8)
            val envelope = JSONObject(raw)
            val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
            val cipherText = Base64.decode(envelope.getString("data"), Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            val plain = String(cipher.doFinal(cipherText), StandardCharsets.UTF_8)
            val json = JSONObject(plain)
            val result = mutableMapOf<String, String>()
            json.keys().forEach { key ->
                result[key] = json.optString(key, "")
            }
            result
        }.getOrElse { mutableMapOf() }
    }

    private fun writeMap(map: Map<String, String>) {
        val json = JSONObject()
        map.forEach { (k, v) -> json.put(k, v) }
        val plainBytes = json.toString().toByteArray(StandardCharsets.UTF_8)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(plainBytes)
        val envelope = JSONObject().apply {
            put("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            put("data", Base64.encodeToString(encrypted, Base64.NO_WRAP))
        }
        vaultFile.writeText(envelope.toString(), StandardCharsets.UTF_8)
    }

    fun putSecret(key: String, value: String) {
        synchronized(lock) {
            val map = readMap()
            if (value.isBlank()) {
                map.remove(key)
            } else {
                map[key] = value.trim()
            }
            writeMap(map)
        }
    }

    fun getSecret(key: String): String {
        synchronized(lock) {
            return readMap()[key].orEmpty()
        }
    }

    fun hasSecret(key: String): Boolean = getSecret(key).isNotBlank()

    fun clearAll() {
        synchronized(lock) {
            if (vaultFile.exists()) {
                vaultFile.delete()
            }
        }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "autopen_keystore_aes_v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
