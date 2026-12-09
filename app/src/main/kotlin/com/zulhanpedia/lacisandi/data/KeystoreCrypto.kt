package com.zulhanpedia.lacisandi.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.zulhanpedia.lacisandi.model.SecuritySettings
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec

class KeystoreCrypto(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun getOrCreateMasterKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    fun encryptField(plainText: String): String {
        if (plainText.isEmpty()) return ""
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateMasterKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP)
        val dataB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)
        return "$ENC_PREFIX$ivB64:$dataB64"
    }

    fun decryptField(stored: String): String {
        if (stored.isEmpty()) return ""
        if (!stored.startsWith(ENC_PREFIX)) return stored
        val body = stored.removePrefix(ENC_PREFIX)
        val parts = body.split(":", limit = 2)
        if (parts.size != 2) return ""
        return try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val cipherBytes = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateMasterKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }

    fun getSecuritySettings(): SecuritySettings {
        val pinHash = prefs.getString(KEY_PIN_HASH, null)
        val bio = prefs.getBoolean(KEY_BIO_ENABLED, true)
        val timeoutMs = prefs.getLong(KEY_AUTO_LOCK_MS, 30_000L)
        return SecuritySettings(
            isConfigured = !pinHash.isNullOrBlank(),
            biometricEnabled = bio,
            autoLockTimeoutMs = timeoutMs
        )
    }

    fun saveInitialSecurity(pin: String, biometricEnabled: Boolean) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2Pin(pin, salt)
        prefs.edit()
            .putString(KEY_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_PIN_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .putBoolean(KEY_BIO_ENABLED, biometricEnabled)
            .putLong(KEY_AUTO_LOCK_MS, 30_000L)
            .apply()
    }

    fun setBiometricEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BIO_ENABLED, enabled).apply()
    }

    fun setAutoLockTimeoutMs(timeoutMs: Long) {
        prefs.edit().putLong(KEY_AUTO_LOCK_MS, timeoutMs.coerceAtLeast(0L)).apply()
    }

    fun changePin(currentPin: String, newPin: String): PinVerifyResult {
        val check = verifyPinWithLockout(currentPin)
        if (check !is PinVerifyResult.Success) {
            return check
        }
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = pbkdf2Pin(newPin, salt)
        prefs.edit()
            .putString(KEY_PIN_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
            .putString(KEY_PIN_HASH, Base64.encodeToString(hash, Base64.NO_WRAP))
            .apply()
        return PinVerifyResult.Success
    }

    fun verifyPin(inputPin: String): Boolean {
        val saltB64 = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val expectedB64 = prefs.getString(KEY_PIN_HASH, null) ?: return false
        return try {
            val salt = Base64.decode(saltB64, Base64.NO_WRAP)
            val expected = Base64.decode(expectedB64, Base64.NO_WRAP)
            val actual = pbkdf2Pin(inputPin, salt)
            MessageDigest.isEqual(actual, expected)
        } catch (_: Exception) {
            false
        }
    }

    fun getPinLockoutState(): PinLockoutState {
        val failed = prefs.getInt(KEY_FAILED_PIN_COUNT, 0)
        val lockUntil = prefs.getLong(KEY_PIN_LOCK_UNTIL_MS, 0L)
        val now = System.currentTimeMillis()
        val maxReasonableMs = 3_600_000L // guard against anomalous clock jumps > 1h
        val rawRemainingMs = (lockUntil - now).coerceAtMost(maxReasonableMs)
        val remainingSec = if (rawRemainingMs > 0L) (rawRemainingMs + 999L) / 1000L else 0L
        if (remainingSec == 0L && lockUntil > 0L) {
            prefs.edit().putLong(KEY_PIN_LOCK_UNTIL_MS, 0L).apply()
        }
        return PinLockoutState(
            failedAttempts = failed,
            remainingSeconds = remainingSec
        )
    }

    fun verifyPinWithLockout(inputPin: String): PinVerifyResult {
        val lockout = getPinLockoutState()
        if (lockout.isLockedOut) {
            return PinVerifyResult.LockedOut(lockout.remainingSeconds)
        }
        return if (verifyPin(inputPin)) {
            resetPinLockout()
            PinVerifyResult.Success
        } else {
            val nextFailed = prefs.getInt(KEY_FAILED_PIN_COUNT, 0) + 1
            if (nextFailed >= MAX_FREE_ATTEMPTS) {
                val penaltySec = (nextFailed - (MAX_FREE_ATTEMPTS - 1)) * LOCKOUT_STEP_SECONDS
                val untilMs = System.currentTimeMillis() + penaltySec * 1000L
                prefs.edit()
                    .putInt(KEY_FAILED_PIN_COUNT, nextFailed)
                    .putLong(KEY_PIN_LOCK_UNTIL_MS, untilMs)
                    .apply()
                PinVerifyResult.Failed(attemptsLeft = 0, lockoutSeconds = penaltySec)
            } else {
                prefs.edit()
                    .putInt(KEY_FAILED_PIN_COUNT, nextFailed)
                    .putLong(KEY_PIN_LOCK_UNTIL_MS, 0L)
                    .apply()
                PinVerifyResult.Failed(
                    attemptsLeft = MAX_FREE_ATTEMPTS - nextFailed,
                    lockoutSeconds = 0L
                )
            }
        }
    }

    fun resetPinLockout() {
        prefs.edit()
            .putInt(KEY_FAILED_PIN_COUNT, 0)
            .putLong(KEY_PIN_LOCK_UNTIL_MS, 0L)
            .apply()
    }

    private fun pbkdf2Pin(pin: String, salt: ByteArray): ByteArray {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(pin.toCharArray(), salt, 60_000, 256)
        return factory.generateSecret(spec).encoded
    }

    data class PinLockoutState(
        val failedAttempts: Int,
        val remainingSeconds: Long
    ) {
        val isLockedOut: Boolean get() = remainingSeconds > 0L
    }

    sealed class PinVerifyResult {
        data object Success : PinVerifyResult()
        data class Failed(val attemptsLeft: Int, val lockoutSeconds: Long) : PinVerifyResult()
        data class LockedOut(val remainingSeconds: Long) : PinVerifyResult()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "lacisandi_master_aes_key"
        private const val ENC_PREFIX = "enc_v1:"
        private const val PREFS_NAME = "lacisandi_sec_prefs"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_BIO_ENABLED = "bio_enabled"
        private const val KEY_AUTO_LOCK_MS = "auto_lock_ms"
        private const val KEY_FAILED_PIN_COUNT = "failed_pin_count"
        private const val KEY_PIN_LOCK_UNTIL_MS = "pin_lock_until_ms"
        private const val MAX_FREE_ATTEMPTS = 3
        private const val LOCKOUT_STEP_SECONDS = 30L
    }
}
