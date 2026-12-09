package com.zulhanpedia.lacisandi.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zulhanpedia.lacisandi.BuildConfig
import com.zulhanpedia.lacisandi.data.AppUpdateInfo
import com.zulhanpedia.lacisandi.data.AppUpdateService
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

@Composable
fun UpdateAvailableDialog(
    updateInfo: AppUpdateInfo,
    onPostpone: () -> Unit,
    onExternalActivityOpening: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isDownloading by remember { mutableStateOf(false) }
    var progressPercent by remember { mutableStateOf<Int?>(null) }
    var downloadedApk by remember { mutableStateOf<File?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var waitingPermission by remember { mutableStateOf(false) }

    fun proceedInstall(apkFile: File) {
        if (AppUpdateService.canRequestPackageInstalls(context)) {
            waitingPermission = false
            onExternalActivityOpening(true)
            AppUpdateService.launchApkInstaller(context, apkFile)
        } else {
            waitingPermission = true
        }
    }

    val permissionSettingsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        onExternalActivityOpening(false)
        val file = downloadedApk
        if (file != null && file.exists() && AppUpdateService.canRequestPackageInstalls(context)) {
            waitingPermission = false
            onExternalActivityOpening(true)
            AppUpdateService.launchApkInstaller(context, file)
        }
    }

    fun startDownloadAndInstall() {
        if (isDownloading) return
        val existing = downloadedApk
        if (existing != null && existing.exists()) {
            proceedInstall(existing)
            return
        }

        errorMsg = null
        isDownloading = true
        progressPercent = 0

        scope.launch {
            try {
                val apkFile = AppUpdateService.downloadApk(context, updateInfo) { pct ->
                    progressPercent = pct
                }
                downloadedApk = apkFile
                isDownloading = false
                proceedInstall(apkFile)
            } catch (e: Exception) {
                isDownloading = false
                errorMsg = e.localizedMessage ?: "Gagal mengunduh pembaruan."
            }
        }
    }

    AlertDialog(
        onDismissRequest = {
            if (!isDownloading) {
                onPostpone()
            }
        },
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.SystemUpdate,
                    contentDescription = null,
                    tint = Color(0xFF0B4F6C)
                )
                Column {
                    Text(
                        text = "Pembaruan Tersedia · v${updateInfo.versionName}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (updateInfo.apkSizeBytes > 0L) {
                        val sizeMb = updateInfo.apkSizeBytes / (1024.0 * 1024.0)
                        Text(
                            text = String.format(Locale.US, "Ukuran berkas: %.1f MB", sizeMb),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Daftar perubahan pada pembaruan ini:",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        updateInfo.changelogLines.forEach { item ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("•", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    text = item,
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp
                                )
                            }
                        }
                    }
                }

                if (isDownloading) {
                    Spacer(modifier = Modifier.height(2.dp))
                    val pct = progressPercent
                    if (pct != null) {
                        LinearProgressIndicator(
                            progress = { pct / 100f },
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFF0B4F6C)
                        )
                        Text(
                            text = "Mengunduh pembaruan... $pct%",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = Color(0xFF0B4F6C)
                        )
                        Text(
                            text = "Mengunduh pembaruan...",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (waitingPermission) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFF0B4F6C).copy(alpha = 0.12f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Aktifkan izin \"Izinkan dari sumber ini\" agar pemasang pembaruan dapat dibuka.",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            if (waitingPermission) {
                Button(
                    onClick = {
                        onExternalActivityOpening(true)
                        permissionSettingsLauncher.launch(
                            AppUpdateService.createUnknownSourcesIntent(context)
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0B4F6C),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Izinkan & Pasang", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            } else {
                Button(
                    onClick = { startDownloadAndInstall() },
                    enabled = !isDownloading,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0B4F6C),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        text = if (isDownloading) "Mengunduh..." else "Update Sekarang",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        dismissButton = {
            if (!isDownloading) {
                TextButton(onClick = onPostpone) {
                    Text("Update Nanti")
                }
            }
        }
    )
}

@Composable
fun PostUpdateChangelogDialog(
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(22.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.NewReleases,
                    contentDescription = null,
                    tint = Color(0xFF0B4F6C)
                )
                Column {
                    Text(
                        text = "Pembaruan v${BuildConfig.VERSION_NAME}",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Perubahan yang baru diterapkan",
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    AppUpdateService.CURRENT_VERSION_CHANGELOG.forEach { item ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("•", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = item,
                                fontSize = 12.sp,
                                lineHeight = 17.sp
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0B4F6C),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Mengerti", color = Color.White, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}
