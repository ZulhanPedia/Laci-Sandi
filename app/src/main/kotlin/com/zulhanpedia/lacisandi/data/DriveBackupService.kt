package com.zulhanpedia.lacisandi.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import com.zulhanpedia.lacisandi.model.DriveBackupItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class DriveConsentRequiredException(val consentIntent: Intent) :
    Exception("Diperlukan persetujuan izin Google Drive.")

class DriveBackupService(private val context: Context) {

    companion object {
        private const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
        private const val BACKUP_FOLDER_NAME = "LaciSandiBackup"
    }

    private val scopeDriveFile = Scope(DRIVE_FILE_SCOPE)

    private val client: GoogleSignInClient by lazy {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(scopeDriveFile)
            .build()
        GoogleSignIn.getClient(context, gso)
    }

    fun getLastSignedInAccount(): GoogleSignInAccount? =
        GoogleSignIn.getLastSignedInAccount(context)

    fun hasDrivePermission(account: GoogleSignInAccount? = getLastSignedInAccount()): Boolean =
        account != null && GoogleSignIn.hasPermissions(account, scopeDriveFile)

    fun getSignInIntent(): Intent = client.signInIntent

    fun signOut(onComplete: () -> Unit) {
        client.signOut().addOnCompleteListener { onComplete() }
    }

    private suspend fun getAccessToken(): String = withContext(Dispatchers.IO) {
        val signedIn = getLastSignedInAccount()
        val accountObj = signedIn?.account
            ?: error("Belum terhubung ke akun Google. Ketuk Hubungkan terlebih dahulu.")
        try {
            GoogleAuthUtil.getToken(context, accountObj, "oauth2:$DRIVE_FILE_SCOPE")
        } catch (e: UserRecoverableAuthException) {
            val intent = e.intent
            if (intent != null) {
                throw DriveConsentRequiredException(intent)
            }
            throw e
        }
    }

    private suspend fun <T> withValidToken(block: (token: String) -> T): T =
        withContext(Dispatchers.IO) {
            val firstToken = getAccessToken()
            try {
                block(firstToken)
            } catch (e: HttpUnauthorizedException) {
                GoogleAuthUtil.clearToken(context, firstToken)
                val refreshed = getAccessToken()
                block(refreshed)
            }
        }

    suspend fun listBackups(): List<DriveBackupItem> = withValidToken { token ->
        val folderId = findFolderId(token) ?: return@withValidToken emptyList()
        val q = "'$folderId' in parents and trashed = false"
        val urlStr = "https://www.googleapis.com/drive/v3/files?spaces=drive" +
            "&q=${URLEncoder.encode(q, "UTF-8")}" +
            "&fields=${URLEncoder.encode("files(id,name,createdTime,size)", "UTF-8")}" +
            "&orderBy=${URLEncoder.encode("createdTime desc", "UTF-8")}"

        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 15000
            setRequestProperty("Authorization", "Bearer $token")
        }
        val body = readResponse(conn)
        val files = JSONObject(body).optJSONArray("files") ?: return@withValidToken emptyList()
        buildList {
            for (i in 0 until files.length()) {
                val f = files.getJSONObject(i)
                add(
                    DriveBackupItem(
                        id = f.getString("id"),
                        name = f.optString("name", "lacisandi.vault"),
                        createdTime = f.optString("createdTime", ""),
                        sizeBytes = f.optString("size", "0").toLongOrNull() ?: 0L
                    )
                )
            }
        }
    }

    suspend fun uploadEncryptedBackup(encryptedPayload: String) = withValidToken { token ->
        val stamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
        val fileName = "lacisandi_$stamp.vault"
        val folderId = getOrCreateBackupFolderId(token)

        val metadata = JSONObject().apply {
            put("name", fileName)
            put("parents", JSONArray().put(folderId))
        }.toString()

        val boundary = "lacisandi-${UUID.randomUUID()}"
        val multipartBody = buildString {
            append("--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(metadata)
            append("\r\n--$boundary\r\n")
            append("Content-Type: application/json; charset=UTF-8\r\n\r\n")
            append(encryptedPayload)
            append("\r\n--$boundary--\r\n")
        }

        val url = URL("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10000
            readTimeout = 20000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        }
        conn.outputStream.use { it.write(multipartBody.toByteArray(Charsets.UTF_8)) }
        readResponse(conn)
    }

    suspend fun downloadBackup(fileId: String): String = withValidToken { token ->
        val url = URL("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 20000
            setRequestProperty("Authorization", "Bearer $token")
        }
        readResponse(conn)
    }

    suspend fun createShareableVaultFile(encryptedPayload: String): File =
        withContext(Dispatchers.IO) {
            val backupDir = File(context.cacheDir, "backups").apply {
                if (exists()) {
                    listFiles()?.forEach { it.delete() }
                } else {
                    mkdirs()
                }
            }
            val stamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
            val targetFile = File(backupDir, "lacisandi_$stamp.vault")
            targetFile.writeText(encryptedPayload, Charsets.UTF_8)
            targetFile
        }

    fun createShareChooserIntent(vaultFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            vaultFile
        )
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, vaultFile.name)
            putExtra(Intent.EXTRA_TITLE, vaultFile.name)
            clipData = ClipData.newRawUri(vaultFile.name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(
            sendIntent,
            "Simpan ke Google Drive atau Bagikan"
        ).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun findFolderId(token: String): String? {
        val q = "name = '$BACKUP_FOLDER_NAME' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        val url = URL(
            "https://www.googleapis.com/drive/v3/files?q=${URLEncoder.encode(q, "UTF-8")}&fields=files(id)"
        )
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 15000
            setRequestProperty("Authorization", "Bearer $token")
        }
        val files = JSONObject(readResponse(conn)).optJSONArray("files")
        return if (files != null && files.length() > 0) files.getJSONObject(0).getString("id") else null
    }

    private fun getOrCreateBackupFolderId(token: String): String {
        findFolderId(token)?.let { return it }
        val url = URL("https://www.googleapis.com/drive/v3/files")
        val body = JSONObject().apply {
            put("name", BACKUP_FOLDER_NAME)
            put("mimeType", "application/vnd.google-apps.folder")
        }.toString()
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 10000
            readTimeout = 15000
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
        }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        return JSONObject(readResponse(conn)).getString("id")
    }

    private fun readResponse(conn: HttpURLConnection): String {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.use { BufferedReader(InputStreamReader(it)).readText() }.orEmpty()
        if (code == HttpURLConnection.HTTP_UNAUTHORIZED) {
            throw HttpUnauthorizedException()
        }
        if (code !in 200..299) {
            if (code == HttpURLConnection.HTTP_FORBIDDEN && text.contains("accessNotConfigured", ignoreCase = true)) {
                error("Google Drive API belum diaktifkan di Google Cloud Console.")
            }
            error("Drive HTTP $code: ${text.take(180)}")
        }
        return text
    }

    private class HttpUnauthorizedException : Exception()
}
