package com.zulhanpedia.lacisandi.data

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import com.zulhanpedia.lacisandi.model.DriveBackupItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class DriveBackupService(private val context: Context) {

    private val scopeAppData = Scope("https://www.googleapis.com/auth/drive.appdata")
    private val scopeDriveFile = Scope("https://www.googleapis.com/auth/drive.file")

    private val client: GoogleSignInClient by lazy {
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(scopeAppData, scopeDriveFile)
            .build()
        GoogleSignIn.getClient(context, gso)
    }

    fun getLastSignedInAccount(): GoogleSignInAccount? =
        GoogleSignIn.getLastSignedInAccount(context)

    fun getSignInIntent(): Intent = client.signInIntent

    fun signOut(onComplete: () -> Unit) {
        client.signOut().addOnCompleteListener { onComplete() }
    }

    private suspend fun getAccessToken(): String = withContext(Dispatchers.IO) {
        val account = getLastSignedInAccount()?.account
            ?: error("Belum terhubung ke akun Google")
        val scope = "oauth2:https://www.googleapis.com/auth/drive.appdata https://www.googleapis.com/auth/drive.file"
        GoogleAuthUtil.getToken(context, account, scope)
    }

    suspend fun listBackups(useAppDataFolder: Boolean): List<DriveBackupItem> = withContext(Dispatchers.IO) {
        val token = getAccessToken()
        val (spaces, q) = if (useAppDataFolder) {
            "appDataFolder" to "name contains '.vault' and trashed = false"
        } else {
            val folderId = findFolderId(token) ?: return@withContext emptyList()
            "drive" to "'$folderId' in parents and trashed = false"
        }
        val urlStr = "https://www.googleapis.com/drive/v3/files?spaces=$spaces" +
            "&q=${URLEncoder.encode(q, "UTF-8")}" +
            "&fields=${URLEncoder.encode("files(id,name,createdTime,size)", "UTF-8")}" +
            "&orderBy=${URLEncoder.encode("createdTime desc", "UTF-8")}"

        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $token")
        }
        val body = readResponse(conn)
        val files = JSONObject(body).optJSONArray("files") ?: return@withContext emptyList()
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

    suspend fun uploadEncryptedBackup(
        encryptedPayload: String,
        useAppDataFolder: Boolean
    ) = withContext(Dispatchers.IO) {
        val token = getAccessToken()
        val stamp = SimpleDateFormat("yyyy-MM-dd_HHmm", Locale.US).format(Date())
        val fileName = "lacisandi_$stamp.vault"

        val parentId = if (useAppDataFolder) {
            "appDataFolder"
        } else {
            getOrCreateBackupFolderId(token)
        }

        val metadata = JSONObject().apply {
            put("name", fileName)
            put("parents", org.json.JSONArray().put(parentId))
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
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("Content-Type", "multipart/related; boundary=$boundary")
        }
        conn.outputStream.use { it.write(multipartBody.toByteArray(Charsets.UTF_8)) }
        readResponse(conn)
    }

    suspend fun downloadBackup(fileId: String): String = withContext(Dispatchers.IO) {
        val token = getAccessToken()
        val url = URL("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $token")
        }
        readResponse(conn)
    }

    private fun findFolderId(token: String): String? {
        val q = "name = 'LaciSandiBackup' and mimeType = 'application/vnd.google-apps.folder' and trashed = false"
        val url = URL(
            "https://www.googleapis.com/drive/v3/files?q=${URLEncoder.encode(q, "UTF-8")}&fields=files(id)"
        )
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            setRequestProperty("Authorization", "Bearer $token")
        }
        val files = JSONObject(readResponse(conn)).optJSONArray("files")
        return if (files != null && files.length() > 0) files.getJSONObject(0).getString("id") else null
    }

    private fun getOrCreateBackupFolderId(token: String): String {
        findFolderId(token)?.let { return it }
        val url = URL("https://www.googleapis.com/drive/v3/files")
        val body = JSONObject().apply {
            put("name", "LaciSandiBackup")
            put("mimeType", "application/vnd.google-apps.folder")
        }.toString()
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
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
        if (code !in 200..299) {
            error("Drive HTTP $code: $text")
        }
        return text
    }
}
