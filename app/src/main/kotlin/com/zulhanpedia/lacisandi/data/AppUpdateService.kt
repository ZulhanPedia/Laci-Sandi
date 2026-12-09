package com.zulhanpedia.lacisandi.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.zulhanpedia.lacisandi.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val tagName: String,
    val versionName: String,
    val versionCode: Int?,
    val apkUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val changelogLines: List<String>
)

object AppUpdateService {

    private const val GITHUB_LATEST_RELEASE_URL =
        "https://api.github.com/repos/ZulhanPedia/Laci-Sandi/releases/latest"
    private const val PREFS_NAME = "lacisandi_update_prefs"
    private const val KEY_POSTPONED_TAG = "postponed_tag"
    private const val KEY_POSTPONED_UNTIL_MS = "postponed_until_ms"
    private const val KEY_LAST_SEEN_VERSION_CODE = "last_seen_version_code"
    private const val POSTPONE_DURATION_MS = 12L * 60L * 60L * 1000L

    @Volatile
    private var checkedThisLaunch = false

    val CURRENT_VERSION_CHANGELOG = listOf(
        "Pembaruan aplikasi kini bisa diunduh dan dipasang langsung dari dalam LaciSandi.",
        "Pop-up catatan perubahan tampil setiap ada pembaruan baru maupun setelah update terpasang.",
        "Tersedia pilihan Update Nanti jika Anda belum ingin memperbarui aplikasi saat ini.",
        "Keamanan kunci otomatis aktif kembali setelah aplikasi ditinggalkan selama 30 detik.",
        "Indikator status kunci lebih ringkas dan tema otomatis mengikuti sistem perangkat."
    )

    fun shouldShowPostUpdateChangelog(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val lastSeen = prefs.getInt(KEY_LAST_SEEN_VERSION_CODE, 0)
        return lastSeen < BuildConfig.VERSION_CODE
    }

    fun markCurrentVersionSeen(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putInt(KEY_LAST_SEEN_VERSION_CODE, BuildConfig.VERSION_CODE).apply()
    }

    fun postponeUpdate(context: Context, tagName: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_POSTPONED_TAG, tagName)
            .putLong(KEY_POSTPONED_UNTIL_MS, System.currentTimeMillis() + POSTPONE_DURATION_MS)
            .apply()
    }

    private fun isPostponed(context: Context, tagName: String): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val savedTag = prefs.getString(KEY_POSTPONED_TAG, null) ?: return false
        val untilMs = prefs.getLong(KEY_POSTPONED_UNTIL_MS, 0L)
        return savedTag == tagName && System.currentTimeMillis() < untilMs
    }

    suspend fun checkLatestUpdate(
        context: Context,
        forceCheck: Boolean = false
    ): AppUpdateInfo? = withContext(Dispatchers.IO) {
        if (!forceCheck && checkedThisLaunch) return@withContext null
        checkedThisLaunch = true

        try {
            val conn = (URL(GITHUB_LATEST_RELEASE_URL).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 7000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "LaciSandi-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return@withContext null
            }

            val rawJson = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()

            val json = JSONObject(rawJson)
            if (json.optBoolean("draft", false)) return@withContext null

            val tagName = json.optString("tag_name", "").trim()
            val releaseName = json.optString("name", "").trim()
            val body = json.optString("body", "")

            val assets = json.optJSONArray("assets") ?: return@withContext null
            var apkUrl: String? = null
            var apkFileName = "LaciSandi-update.apk"
            var apkSize = 0L

            for (i in 0 until assets.length()) {
                val asset = assets.getJSONObject(i)
                val name = asset.optString("name", "")
                val url = asset.optString("browser_download_url", "")
                if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
                    apkUrl = url
                    apkFileName = name
                    apkSize = asset.optLong("size", 0L)
                    break
                }
            }

            if (apkUrl == null) return@withContext null

            val parsedVersionName = extractSemver(tagName)
                ?: extractSemver(releaseName)
                ?: extractSemver(apkFileName)
                ?: return@withContext null

            val parsedVersionCode = extractVersionCode(body)

            if (!isNewerVersion(parsedVersionName, parsedVersionCode)) {
                return@withContext null
            }

            if (!forceCheck && isPostponed(context, tagName)) {
                return@withContext null
            }

            val changelog = sanitizeChangelog(body)

            AppUpdateInfo(
                tagName = tagName,
                versionName = parsedVersionName,
                versionCode = parsedVersionCode,
                apkUrl = apkUrl,
                apkFileName = apkFileName,
                apkSizeBytes = apkSize,
                changelogLines = changelog
            )
        } catch (_: Exception) {
            null
        }
    }

    suspend fun downloadApk(
        context: Context,
        updateInfo: AppUpdateInfo,
        onProgress: (percent: Int?) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply {
            if (exists()) {
                listFiles()?.forEach { it.delete() }
            } else {
                mkdirs()
            }
        }
        val targetFile = File(updatesDir, "LaciSandi-update.apk")

        var currentUrl = updateInfo.apkUrl
        var connection: HttpURLConnection? = null
        var redirects = 0

        try {
            while (redirects < 6) {
                if (!currentUrl.startsWith("https://")) {
                    error("Tautan unduhan pembaruan tidak aman.")
                }
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    connectTimeout = 10000
                    readTimeout = 30000
                    setRequestProperty("User-Agent", "LaciSandi-Android/${BuildConfig.VERSION_NAME}")
                }
                val status = conn.responseCode
                if (status == HttpURLConnection.HTTP_MOVED_PERM ||
                    status == HttpURLConnection.HTTP_MOVED_TEMP ||
                    status == HttpURLConnection.HTTP_SEE_OTHER ||
                    status == 307 ||
                    status == 308
                ) {
                    val nextLocation = conn.getHeaderField("Location")
                        ?: error("Alamat pengalihan unduhan tidak ditemukan.")
                    conn.disconnect()
                    currentUrl = nextLocation
                    redirects++
                    continue
                }
                connection = conn
                break
            }

            val activeConn = connection ?: error("Terlalu banyak pengalihan saat mengunduh pembaruan.")
            if (activeConn.responseCode !in 200..299) {
                error("Gagal mengunduh file pembaruan (kode ${activeConn.responseCode}).")
            }

            val totalBytes = activeConn.contentLengthLong.takeIf { it > 0L }
                ?: updateInfo.apkSizeBytes.takeIf { it > 0L }
                ?: -1L

            activeConn.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var lastPercent = -1
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastPercent) {
                                lastPercent = pct
                                withContext(Dispatchers.Main) { onProgress(pct) }
                            }
                        } else {
                            withContext(Dispatchers.Main) { onProgress(null) }
                        }
                    }
                    output.flush()
                }
            }
            activeConn.disconnect()

            if (!targetFile.exists() || targetFile.length() < 100_000L) {
                targetFile.delete()
                error("File pembaruan tidak lengkap.")
            }

            val magic = ByteArray(2)
            targetFile.inputStream().use { it.read(magic) }
            if (magic[0] != 0x50.toByte() || magic[1] != 0x4B.toByte()) {
                targetFile.delete()
                error("Format file pembaruan tidak valid.")
            }

            targetFile
        } catch (e: Exception) {
            connection?.disconnect()
            throw e
        }
    }

    fun canRequestPackageInstalls(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun createUnknownSourcesIntent(context: Context): Intent {
        return Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        )
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    }

    private fun extractSemver(raw: String): String? {
        val match = Regex("""(\d+\.\d+\.\d+)""").find(raw)
        return match?.groupValues?.getOrNull(1)
    }

    private fun extractVersionCode(body: String): Int? {
        val match = Regex("""(?:Code|Build)\s*[:#]?\s*(\d+)""", RegexOption.IGNORE_CASE).find(body)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()
    }

    private fun isNewerVersion(remoteSemver: String, remoteCode: Int?): Boolean {
        if (remoteCode != null) {
            return remoteCode > BuildConfig.VERSION_CODE
        }
        val remoteParts = remoteSemver.split('.').map { it.toIntOrNull() ?: 0 }
        val localParts = BuildConfig.VERSION_NAME.split('.').map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(remoteParts.size, localParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val l = localParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }

    private fun sanitizeChangelog(body: String): List<String> {
        val cleaned = body.lines()
            .map { it.trim() }
            .filter { line ->
                line.isNotEmpty() &&
                    !line.startsWith("#") &&
                    !line.contains("package:", ignoreCase = true) &&
                    !line.contains("commit:", ignoreCase = true) &&
                    !line.contains("build otomatis", ignoreCase = true) &&
                    !line.startsWith("pembaruan lacisandi v", ignoreCase = true) &&
                    !line.contains("com.zulhanpedia", ignoreCase = true) &&
                    !line.contains("http://", ignoreCase = true) &&
                    !line.contains("https://", ignoreCase = true) &&
                    !line.matches(Regex("""^-?\s*versi\s*[:.].*""", RegexOption.IGNORE_CASE))
            }
            .map { line ->
                line.removePrefix("-")
                    .removePrefix("•")
                    .removePrefix("*")
                    .replace("`", "")
                    .trim()
            }
            .filter { it.isNotEmpty() }
            .take(8)

        return if (cleaned.isNotEmpty()) {
            cleaned
        } else {
            listOf(
                "Perbaikan stabilitas dan peningkatan kinerja aplikasi.",
                "Peningkatan keamanan brankas sandi lokal."
            )
        }
    }
}
