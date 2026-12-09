package com.zulhanpedia.lacisandi.data

import android.util.Base64
import com.zulhanpedia.lacisandi.model.VaultEntry
import com.zulhanpedia.lacisandi.model.normalizeAppKey
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.time.Instant
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

object BackupCryptoService {

    private const val ITERATIONS = 120_000

    fun encryptEntries(entries: List<VaultEntry>, passphrase: String): String {
        val array = JSONArray()
        for (e in entries) {
            array.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("appName", e.appName)
                    put("appUrl", e.appUrl)
                    put("groupKey", e.groupKey)
                    put("category", e.category)
                    put("username", e.username)
                    put("password", e.password)
                    put("notes", e.notes)
                    put("createdAt", e.createdAt)
                    put("updatedAt", e.updatedAt)
                }
            )
        }

        val plainBytes = array.toString().toByteArray(Charsets.UTF_8)
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val key = deriveAesKey(passphrase, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val cipherBytes = cipher.doFinal(plainBytes)

        return JSONObject().apply {
            put("format", "lacisandi_backup_v1")
            put("cipher", "AES-256-GCM")
            put("kdf", "PBKDF2-SHA256")
            put("iterations", ITERATIONS)
            put("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("ciphertext", Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
        }.toString(2)
    }

    fun decryptEntries(rawJson: String, passphrase: String): List<VaultEntry> {
        val root = JSONObject(rawJson)
        val format = root.optString("format")
        require(format == "lacisandi_backup_v1" || format == "sakufinder_backup_v1") {
            "Format file .vault tidak dikenali"
        }

        val salt = Base64.decode(root.getString("salt"), Base64.NO_WRAP)
        val iv = Base64.decode(root.getString("iv"), Base64.NO_WRAP)
        val cipherBytes = Base64.decode(root.getString("ciphertext"), Base64.NO_WRAP)
        val key = deriveAesKey(passphrase, salt)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        val plain = String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        val array = JSONArray(plain)

        val now = Instant.now().toString()
        val result = mutableListOf<VaultEntry>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val appName = obj.optString("appName")
            val appUrl = obj.optString("appUrl")
            val groupKey = obj.optString("groupKey").ifBlank { normalizeAppKey(appName, appUrl) }
            result.add(
                VaultEntry(
                    id = obj.optString("id").ifBlank { "restored-${System.currentTimeMillis()}-$i" },
                    appName = appName,
                    appUrl = appUrl,
                    groupKey = groupKey,
                    category = obj.optString("category", "Lainnya"),
                    username = obj.optString("username"),
                    password = obj.optString("password"),
                    notes = obj.optString("notes"),
                    createdAt = obj.optString("createdAt", now),
                    updatedAt = obj.optString("updatedAt", now)
                )
            )
        }
        return result
    }

    private fun deriveAesKey(passphrase: String, salt: ByteArray): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, 256)
        val encoded = factory.generateSecret(spec).encoded
        return SecretKeySpec(encoded, "AES")
    }
}
