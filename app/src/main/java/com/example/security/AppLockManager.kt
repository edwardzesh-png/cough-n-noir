package com.example.security

import android.content.Context
import android.util.Log
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.example.core.KeystoreSecretVault
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class BiometricAvailability {
    AVAILABLE,
    NONE_ENROLLED,
    UNAVAILABLE
}

/**
 * Manages biometric authentication and salted SHA-256 4-digit PIN lock backed by Android Keystore.
 * Default factory PIN is "1111" until customized by the user in Settings.
 */
class AppLockManager(
    private val secretVault: KeystoreSecretVault
) {
    private val _isLocked = MutableStateFlow(true)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _isDefaultPin = MutableStateFlow(true)
    val isDefaultPin: StateFlow<Boolean> = _isDefaultPin.asStateFlow()

    fun refreshPinStatus() {
        runCatching { ensurePinInitialized() }
    }

    private fun ensurePinInitialized() {
        if (!secretVault.hasSecret(KEY_PIN_HASH) || !secretVault.hasSecret(KEY_PIN_SALT)) {
            savePinInternal(DEFAULT_PIN, isCustom = false)
        } else {
            _isDefaultPin.value = secretVault.getSecret(KEY_PIN_IS_CUSTOM) != "true"
        }
    }

    fun initializeLockForSession(appLockEnabled: Boolean) {
        _isLocked.value = appLockEnabled
    }

    fun setLockState(locked: Boolean) {
        _isLocked.value = locked
    }

    fun lockNow() {
        _isLocked.value = true
    }

    fun unlock() {
        _isLocked.value = false
    }

    fun verifyPin(candidatePin: String): Boolean {
        if (candidatePin.length != PIN_LENGTH || !candidatePin.all(Char::isDigit)) return false
        return runCatching {
            ensurePinInitialized()
            val salt = secretVault.getSecret(KEY_PIN_SALT)
            val expectedHash = secretVault.getSecret(KEY_PIN_HASH)
            if (salt.isBlank() || expectedHash.isBlank()) return false
            val actualHash = hashPin(candidatePin, salt)
            val ok = MessageDigest.isEqual(
                actualHash.toByteArray(StandardCharsets.UTF_8),
                expectedHash.toByteArray(StandardCharsets.UTF_8)
            )
            if (ok) {
                _isLocked.value = false
            }
            ok
        }.getOrElse {
            Log.e(TAG, "Failed to verify PIN from Keystore", it)
            false
        }
    }

    fun updatePin(newPin: String): Result<Unit> = runCatching {
        require(newPin.length == PIN_LENGTH && newPin.all(Char::isDigit)) {
            "ПИН-код должен состоять ровно из 4 цифр"
        }
        savePinInternal(newPin, isCustom = true)
    }

    fun resetToDefaultPin() {
        savePinInternal(DEFAULT_PIN, isCustom = false)
    }

    private fun savePinInternal(pin: String, isCustom: Boolean) {
        val saltBytes = ByteArray(16)
        SecureRandom().nextBytes(saltBytes)
        val saltHex = saltBytes.joinToString("") { "%02x".format(it) }
        val hashHex = hashPin(pin, saltHex)
        secretVault.putSecret(KEY_PIN_SALT, saltHex)
        secretVault.putSecret(KEY_PIN_HASH, hashHex)
        secretVault.putSecret(KEY_PIN_IS_CUSTOM, if (isCustom) "true" else "false")
        _isDefaultPin.value = !isCustom
    }

    private fun hashPin(pin: String, saltHex: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val input = "$saltHex:$pin:koch_noir_vnutryanka".toByteArray(StandardCharsets.UTF_8)
        return digest.digest(input).joinToString("") { "%02x".format(it) }
    }

    fun checkBiometricAvailability(context: Context): BiometricAvailability {
        val manager = BiometricManager.from(context)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK
        return when (manager.canAuthenticate(authenticators)) {
            BiometricManager.BIOMETRIC_SUCCESS -> BiometricAvailability.AVAILABLE
            BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricAvailability.NONE_ENROLLED
            else -> BiometricAvailability.UNAVAILABLE
        }
    }

    fun authenticateWithBiometric(
        activity: FragmentActivity,
        title: String = "Coagh-n-Noir защищён",
        subtitle: String = "Подтвердите вход отпечатком пальца или лицом",
        negativeButtonText: String = "Ввести ПИН-код",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val availability = checkBiometricAvailability(activity)
        if (availability != BiometricAvailability.AVAILABLE) {
            val msg = if (availability == BiometricAvailability.NONE_ENROLLED) {
                "Биометрия не настроена на устройстве — введите ПИН-код."
            } else {
                "Биометрический датчик недоступен — введите ПИН-код."
            }
            onError(msg)
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                _isLocked.value = false
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                if (errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                    errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                    errorCode != BiometricPrompt.ERROR_CANCELED
                ) {
                    Log.w(TAG, "Biometric error ($errorCode): $errString")
                    onError(errString.toString())
                }
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                onError("Отпечаток не распознан, попробуйте ещё раз.")
            }
        }

        val prompt = BiometricPrompt(activity, executor, callback)
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText(negativeButtonText)
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            .build()
        prompt.authenticate(info)
    }

    companion object {
        private const val TAG = "AppLockManager"
        const val DEFAULT_PIN = "1111"
        const val PIN_LENGTH = 4
        private const val KEY_PIN_SALT = "app_lock_pin_salt"
        private const val KEY_PIN_HASH = "app_lock_pin_hash"
        private const val KEY_PIN_IS_CUSTOM = "app_lock_pin_is_custom"
    }
}
