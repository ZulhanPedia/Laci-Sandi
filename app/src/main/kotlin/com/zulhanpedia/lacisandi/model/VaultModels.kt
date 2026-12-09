package com.zulhanpedia.lacisandi.model

import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.random.Random

enum class ThemePref {
    SYSTEM,
    LIGHT,
    DARK
}

enum class PasswordStrength(val label: String) {
    WEAK("Lemah"),
    MEDIUM("Sedang"),
    STRONG("Kuat")
}

data class VaultEntry(
    val id: String,
    val appName: String,
    val appUrl: String = "",
    val groupKey: String,
    val category: String = "Lainnya",
    val username: String,
    val password: String,
    val notes: String = "",
    val createdAt: String,
    val updatedAt: String
)

data class AppGroup(
    val groupKey: String,
    val displayName: String,
    val primaryUrl: String,
    val entries: List<VaultEntry>,
    val latestUpdatedAt: String
)

data class SecuritySettings(
    val isConfigured: Boolean,
    val biometricEnabled: Boolean,
    val autoLockTimeoutMs: Long = 30_000L
)

data class DriveBackupItem(
    val id: String,
    val name: String,
    val createdTime: String,
    val sizeBytes: Long
)

fun normalizeAppKey(appName: String, appUrl: String = ""): String {
    val cleanUrl = appUrl.trim()
        .lowercase(Locale.ROOT)
        .removePrefix("https://")
        .removePrefix("http://")
        .removePrefix("www.")
        .substringBefore('/')
        .substringBefore(':')

    if (cleanUrl.isNotEmpty() && cleanUrl.contains('.')) {
        val parts = cleanUrl.split('.').filter { it.isNotBlank() }
        val ignoredSubdomains = setOf("accounts", "login", "auth", "sso", "m", "mobile", "app", "web", "id")
        val core = if (parts.size >= 3 && parts[0] in ignoredSubdomains) {
            parts[1]
        } else if (parts.size >= 2 && parts[0].length >= 2) {
            parts[0]
        } else {
            cleanUrl
        }
        val normalized = core.replace(Regex("[^a-z0-9]"), "")
        if (normalized.isNotEmpty()) return normalized
    }

    val cleanName = appName.trim()
        .lowercase(Locale.ROOT)
        .replace(Regex("\\.(com|co\\.id|id|net|org|io|app)$"), "")
        .replace(Regex("[^a-z0-9]"), "")

    return cleanName.ifEmpty { "lainnya" }
}

fun groupVaultEntries(entries: List<VaultEntry>): List<AppGroup> {
    val map = linkedMapOf<String, MutableList<VaultEntry>>()
    for (entry in entries) {
        val key = entry.groupKey.ifBlank { normalizeAppKey(entry.appName, entry.appUrl) }
        map.getOrPut(key) { mutableListOf() }.add(entry)
    }

    return map.entries.map { (key, list) ->
        val sorted = list.sortedByDescending { it.updatedAt }
        val newest = sorted.first()
        val display = newest.appName.trim().ifEmpty { key.replaceFirstChar { it.uppercase() } }
        val url = sorted.firstOrNull { it.appUrl.isNotBlank() }?.appUrl.orEmpty()
        AppGroup(
            groupKey = key,
            displayName = display,
            primaryUrl = url,
            entries = sorted,
            latestUpdatedAt = newest.updatedAt
        )
    }.sortedWith(compareByDescending<AppGroup> { it.entries.size }.thenBy { it.displayName.lowercase(Locale.ROOT) })
}

fun evaluatePasswordStrength(password: String): PasswordStrength {
    var score = 0
    if (password.length >= 10) score++
    if (password.length >= 14) score++
    if (password.any { it.isUpperCase() } && password.any { it.isLowerCase() }) score++
    if (password.any { it.isDigit() }) score++
    if (password.any { !it.isLetterOrDigit() }) score++

    return when {
        score <= 2 -> PasswordStrength.WEAK
        score <= 3 -> PasswordStrength.MEDIUM
        else -> PasswordStrength.STRONG
    }
}

fun generateSecurePassword(length: Int = 16): String {
    val chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$%&*_-+"
    val rand = Random(System.currentTimeMillis())
    return buildString(length) {
        repeat(length) {
            append(chars[rand.nextInt(chars.length)])
        }
    }
}

fun formatRelativeIso(iso: String): String {
    return try {
        val instant = Instant.parse(iso)
        val diff = Duration.between(instant, Instant.now())
        val mins = diff.toMinutes()
        when {
            mins < 1 -> "Baru saja"
            mins < 60 -> "$mins menit lalu"
            diff.toHours() < 24 -> "${diff.toHours()} jam lalu"
            diff.toDays() < 30 -> "${diff.toDays()} hari lalu"
            else -> iso.take(10)
        }
    } catch (_: Exception) {
        iso.take(10)
    }
}
