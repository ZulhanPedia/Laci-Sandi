package com.zulhanpedia.lacisandi.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DriveBackupService(private val context: Context) {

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
}
