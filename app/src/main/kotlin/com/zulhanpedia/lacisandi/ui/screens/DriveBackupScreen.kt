package com.zulhanpedia.lacisandi.ui.screens

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.CommonStatusCodes
import com.zulhanpedia.lacisandi.data.BackupCryptoService
import com.zulhanpedia.lacisandi.data.DriveBackupService
import com.zulhanpedia.lacisandi.data.DriveConsentRequiredException
import com.zulhanpedia.lacisandi.model.DriveBackupItem
import com.zulhanpedia.lacisandi.model.VaultEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class BackupTarget { DRIVE, LOCAL, SHARE }

private sealed class RestoreSource {
    data class Drive(val item: DriveBackupItem) : RestoreSource()
    data class Local(val uri: Uri) : RestoreSource()
}

@Composable
fun DriveBackupScreen(
    entries: List<VaultEntry>,
    onVerifyAppPin: (String) -> Boolean,
    onRestoreEntries: (List<VaultEntry>, Boolean) -> Unit,
    onExternalActivityOpening: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val driveService = remember(context) { DriveBackupService(context) }

    var accountEmail by remember { mutableStateOf(driveService.getLastSignedInAccount()?.email) }
    var loadingDrive by remember { mutableStateOf(false) }
    var backups by remember { mutableStateOf<List<DriveBackupItem>>(emptyList()) }
    var selectedBackupId by remember { mutableStateOf<String?>(null) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var isErrorStatus by remember { mutableStateOf(false) }

    var backupTargetDialog by remember { mutableStateOf<BackupTarget?>(null) }
    var pendingLocalBackupSecret by remember { mutableStateOf<String?>(null) }
    var restoreSourceDialog by remember { mutableStateOf<RestoreSource?>(null) }
    var pendingDriveRetryAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun setStatus(msg: String, isError: Boolean = false) {
        statusMsg = msg
        isErrorStatus = isError
    }

    val authConsentLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        onExternalActivityOpening(false)
        val retry = pendingDriveRetryAction
        pendingDriveRetryAction = null
        if (result.resultCode == Activity.RESULT_OK) {
            retry?.invoke()
        } else {
            setStatus("Izin akses Google Drive tidak diberikan.", isError = true)
        }
    }

    fun launchConsent(e: DriveConsentRequiredException, retryAction: () -> Unit) {
        pendingDriveRetryAction = retryAction
        onExternalActivityOpening(true)
        authConsentLauncher.launch(e.consentIntent)
    }

    fun refreshDriveList() {
        if (accountEmail == null) return
        scope.launch {
            loadingDrive = true
            try {
                val list = driveService.listBackups()
                backups = list
                selectedBackupId = list.firstOrNull()?.id
                if (list.isEmpty() && statusMsg == null) {
                    setStatus("Terhubung ke Google Drive ($accountEmail). Belum ada file di folder LaciSandiBackup.")
                }
            } catch (e: DriveConsentRequiredException) {
                launchConsent(e) { refreshDriveList() }
            } catch (e: Exception) {
                setStatus("Gagal memuat cadangan Drive: ${e.localizedMessage}", isError = true)
            } finally {
                loadingDrive = false
            }
        }
    }

    LaunchedEffect(accountEmail) {
        if (accountEmail != null) {
            refreshDriveList()
        }
    }

    val signInLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        onExternalActivityOpening(false)
        try {
            val account = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                .getResult(ApiException::class.java)
            accountEmail = account.email
            setStatus("Terhubung ke Google Drive (${account.email}).")
        } catch (e: ApiException) {
            val detail = when (e.statusCode) {
                GoogleSignInStatusCodes.SIGN_IN_CANCELLED,
                CommonStatusCodes.CANCELED ->
                    "Login Google dibatalkan."
                GoogleSignInStatusCodes.DEVELOPER_ERROR,
                CommonStatusCodes.DEVELOPER_ERROR ->
                    "Koneksi Google Drive belum aktif di Google Cloud (kode 10: OAuth SHA-1 belum cocok untuk APK ini). Gunakan Simpan ke HP atau Bagikan .vault sambil menunggu konfigurasi."
                GoogleSignInStatusCodes.SIGN_IN_FAILED ->
                    "Login Google Drive ditolak (kode 12500). Pastikan Google Drive API, OAuth Consent Screen, atau daftar Test Users sudah dikonfigurasi."
                CommonStatusCodes.NETWORK_ERROR ->
                    "Tidak ada koneksi internet. Periksa jaringan Anda lalu coba lagi."
                else ->
                    "Login Google Drive gagal (kode ${e.statusCode}). Anda tetap bisa memakai Simpan ke HP atau Bagikan .vault."
            }
            setStatus(detail, isError = true)
        } catch (e: Exception) {
            setStatus(
                "Login Google Drive tidak selesai (${e.localizedMessage ?: "error tidak diketahui"}).",
                isError = true
            )
        }
    }

    val shareBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        onExternalActivityOpening(false)
    }

    val exportVaultLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        onExternalActivityOpening(false)
        val secret = pendingLocalBackupSecret
        pendingLocalBackupSecret = null
        if (uri == null || secret.isNullOrBlank()) return@rememberLauncherForActivityResult

        scope.launch {
            try {
                val encrypted = withContext(Dispatchers.Default) {
                    BackupCryptoService.encryptEntries(entries, secret)
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(encrypted.toByteArray(Charsets.UTF_8))
                    }
                }
                setStatus("Cadangan (${entries.size} akun) berhasil disimpan ke HP.")
            } catch (e: Exception) {
                setStatus("Gagal menyimpan cadangan ke HP: ${e.localizedMessage}", isError = true)
            }
        }
    }

    val importVaultLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        onExternalActivityOpening(false)
        if (uri != null) {
            restoreSourceDialog = RestoreSource.Local(uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Cadangkan & Pulihkan Data",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Pilih akun Google untuk mencadangkan otomatis ke folder LaciSandiBackup di Google Drive, atau simpan langsung ke HP.",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Card 1: Koneksi Google Drive (Adaptasi gaya Swift Backup)
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0B4F6C).copy(alpha = 0.14f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Outlined.Cloud,
                            contentDescription = null,
                            tint = Color(0xFF0B4F6C)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (accountEmail != null) "Google Drive Terhubung" else "Google Drive",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = accountEmail ?: "Masuk dengan akun Google untuk simpan & pulihkan otomatis",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (accountEmail != null) {
                    TextButton(onClick = {
                        driveService.signOut {
                            accountEmail = null
                            backups = emptyList()
                            selectedBackupId = null
                            setStatus("Koneksi Google Drive diputuskan.")
                        }
                    }) {
                        Text("Putuskan")
                    }
                } else {
                    Button(
                        onClick = {
                            statusMsg = null
                            onExternalActivityOpening(true)
                            signInLauncher.launch(driveService.getSignInIntent())
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0B4F6C),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("Hubungkan", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        // Card 2: Simpan Cadangan
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Simpan Cadangan",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Siap mencadangkan ${entries.size} akun. File dikunci dengan sandi supaya tidak bisa dibuka orang lain.",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = { backupTargetDialog = BackupTarget.DRIVE },
                        enabled = !loadingDrive && accountEmail != null && entries.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0B4F6C),
                            contentColor = Color.White,
                            disabledContainerColor = Color(0xFF27272A),
                            disabledContentColor = Color(0xFF71717A)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Ke Google Drive",
                            color = if (!loadingDrive && accountEmail != null && entries.isNotEmpty()) Color.White else Color(0xFF9CA3AF),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = { backupTargetDialog = BackupTarget.LOCAL },
                        enabled = entries.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan ke HP", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                OutlinedButton(
                    onClick = { backupTargetDialog = BackupTarget.SHARE },
                    enabled = !loadingDrive && entries.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Bagikan File (.vault) ke Drive / Aplikasi Lain", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // Card 3: Pulihkan Data
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Pulihkan Data",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Pilih file cadangan dari Google Drive (folder LaciSandiBackup) atau penyimpanan HP.",
                            fontSize = 12.sp,
                            lineHeight = 17.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (accountEmail != null) {
                        IconButton(
                            onClick = { refreshDriveList() },
                            enabled = !loadingDrive
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Muat ulang Drive")
                        }
                    }
                }

                if (backups.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            backups.forEach { item ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedBackupId = item.id }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selectedBackupId == item.id,
                                        onClick = { selectedBackupId = item.id }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.name, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        Text(
                                            text = "${item.createdTime.take(10)} · ${(item.sizeBytes / 1024.0).let { "%.1f".format(it) }} KB",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else if (accountEmail != null) {
                    Text(
                        text = if (loadingDrive) "Memeriksa cadangan di Google Drive..." else "Belum ada file cadangan di folder LaciSandiBackup.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (backups.isNotEmpty()) {
                        val selected = backups.firstOrNull { it.id == selectedBackupId }
                        Button(
                            onClick = {
                                if (selected != null) {
                                    restoreSourceDialog = RestoreSource.Drive(selected)
                                }
                            },
                            enabled = !loadingDrive && selected != null,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF0B4F6C),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Dari Drive", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            onExternalActivityOpening(true)
                            importVaultLauncher.launch(arrayOf("*/*"))
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pilih File di HP", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        if (statusMsg != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isErrorStatus) {
                    MaterialTheme.colorScheme.errorContainer
                } else {
                    MaterialTheme.colorScheme.secondaryContainer
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = statusMsg!!,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = if (isErrorStatus) {
                        MaterialTheme.colorScheme.onErrorContainer
                    } else {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    },
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    fun executeDriveUpload(secret: String) {
        scope.launch {
            loadingDrive = true
            try {
                val encrypted = withContext(Dispatchers.Default) {
                    BackupCryptoService.encryptEntries(entries, secret)
                }
                driveService.uploadEncryptedBackup(encrypted)
                refreshDriveList()
                setStatus("Cadangan (${entries.size} akun) berhasil disimpan ke folder LaciSandiBackup di Google Drive.")
            } catch (e: DriveConsentRequiredException) {
                launchConsent(e) { executeDriveUpload(secret) }
            } catch (e: Exception) {
                setStatus("Gagal menyimpan ke Drive: ${e.localizedMessage}", isError = true)
            } finally {
                loadingDrive = false
            }
        }
    }

    val activeTarget = backupTargetDialog
    if (activeTarget != null) {
        BackupLockDialog(
            targetLabel = when (activeTarget) {
                BackupTarget.DRIVE -> "Google Drive"
                BackupTarget.LOCAL -> "Penyimpanan HP"
                BackupTarget.SHARE -> "Bagikan File (.vault)"
            },
            onVerifyAppPin = onVerifyAppPin,
            onConfirm = { secret ->
                backupTargetDialog = null
                when (activeTarget) {
                    BackupTarget.LOCAL -> {
                        pendingLocalBackupSecret = secret
                        val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                        onExternalActivityOpening(true)
                        exportVaultLauncher.launch("lacisandi_$date.vault")
                    }
                    BackupTarget.SHARE -> {
                        scope.launch {
                            loadingDrive = true
                            try {
                                val encrypted = withContext(Dispatchers.Default) {
                                    BackupCryptoService.encryptEntries(entries, secret)
                                }
                                val file = driveService.createShareableVaultFile(encrypted)
                                val chooser = driveService.createShareChooserIntent(file)
                                onExternalActivityOpening(true)
                                shareBackupLauncher.launch(chooser)
                                setStatus("File cadangan siap dibagikan.")
                            } catch (e: Exception) {
                                onExternalActivityOpening(false)
                                setStatus("Gagal menyiapkan file: ${e.localizedMessage}", isError = true)
                            } finally {
                                loadingDrive = false
                            }
                        }
                    }
                    BackupTarget.DRIVE -> executeDriveUpload(secret)
                }
            },
            onDismiss = { backupTargetDialog = null }
        )
    }

    val activeRestore = restoreSourceDialog
    if (activeRestore != null) {
        RestoreLockDialog(
            sourceLabel = when (activeRestore) {
                is RestoreSource.Drive -> activeRestore.item.name
                is RestoreSource.Local -> "File Cadangan HP"
            },
            isProcessing = loadingDrive,
            onConfirm = { secret, replaceExisting, onError ->
                fun executeRestore() {
                    scope.launch {
                        loadingDrive = true
                        try {
                            val raw = when (activeRestore) {
                                is RestoreSource.Drive -> driveService.downloadBackup(activeRestore.item.id)
                                is RestoreSource.Local -> withContext(Dispatchers.IO) {
                                    context.contentResolver.openInputStream(activeRestore.uri)
                                        ?.bufferedReader()?.use { it.readText() }
                                        ?: error("Tidak dapat membaca file")
                                }
                            }
                            val restored = withContext(Dispatchers.Default) {
                                BackupCryptoService.decryptEntries(raw, secret)
                            }
                            onRestoreEntries(restored, replaceExisting)
                            restoreSourceDialog = null
                            setStatus("${restored.size} akun berhasil dipulihkan.")
                        } catch (e: DriveConsentRequiredException) {
                            launchConsent(e) { executeRestore() }
                        } catch (e: Exception) {
                            onError(
                                if (e.message?.contains("Drive HTTP", ignoreCase = true) == true) {
                                    e.message ?: "Gagal mengunduh dari Google Drive."
                                } else {
                                    "PIN / Sandi cadangan salah atau file tidak valid."
                                }
                            )
                        } finally {
                            loadingDrive = false
                        }
                    }
                }
                executeRestore()
            },
            onDismiss = {
                if (!loadingDrive) {
                    restoreSourceDialog = null
                }
            }
        )
    }
}

@Composable
private fun BackupLockDialog(
    targetLabel: String,
    onVerifyAppPin: (String) -> Boolean,
    onConfirm: (secret: String) -> Unit,
    onDismiss: () -> Unit
) {
    var useAppPin by remember { mutableStateOf(true) }
    var secretInput by remember { mutableStateOf("") }
    var showSecret by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0B4F6C).copy(alpha = 0.16f),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Kunci Cadangan",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Simpan ke $targetLabel",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "Data dikunci dengan sandi ini supaya file cadangan tidak bisa dibuka orang lain.",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (useAppPin) Color(0xFF0B4F6C).copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(
                            1.dp,
                            if (useAppPin) Color(0xFF0B4F6C) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        onClick = {
                            useAppPin = true
                            secretInput = ""
                            errorMsg = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = useAppPin,
                                onClick = {
                                    useAppPin = true
                                    secretInput = ""
                                    errorMsg = null
                                }
                            )
                            Column {
                                Text("Gunakan PIN Aplikasi", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "Paling mudah, tidak perlu hafal sandi baru",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (!useAppPin) Color(0xFF0B4F6C).copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(
                            1.dp,
                            if (!useAppPin) Color(0xFF0B4F6C) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        ),
                        onClick = {
                            useAppPin = false
                            secretInput = ""
                            errorMsg = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = !useAppPin,
                                onClick = {
                                    useAppPin = false
                                    secretInput = ""
                                    errorMsg = null
                                }
                            )
                            Column {
                                Text("Buat Sandi Khusus", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    text = "Bebas pilih huruf atau angka (min. 6 karakter)",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = secretInput,
                    onValueChange = { raw ->
                        secretInput = if (useAppPin) raw.filter { it.isDigit() }.take(6) else raw
                        errorMsg = null
                    },
                    label = {
                        Text(if (useAppPin) "Masukkan PIN 6 digit Anda" else "Buat sandi cadangan")
                    },
                    leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showSecret = !showSecret }) {
                            Icon(
                                imageVector = if (showSecret) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    singleLine = true,
                    visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (useAppPin) KeyboardType.NumberPassword else KeyboardType.Password
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text("Batal")
                    }
                    Button(
                        onClick = {
                            val trimmed = secretInput.trim()
                            if (useAppPin) {
                                if (trimmed.length != 6) {
                                    errorMsg = "Masukkan 6 digit PIN aplikasi."
                                    return@Button
                                }
                                if (!onVerifyAppPin(trimmed)) {
                                    errorMsg = "PIN tidak cocok dengan PIN aplikasi Anda."
                                    return@Button
                                }
                                onConfirm(trimmed)
                            } else {
                                if (trimmed.length < 6) {
                                    errorMsg = "Sandi cadangan minimal 6 karakter."
                                    return@Button
                                }
                                onConfirm(trimmed)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0B4F6C),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(46.dp)
                    ) {
                        Text("Simpan", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun RestoreLockDialog(
    sourceLabel: String,
    isProcessing: Boolean,
    onConfirm: (secret: String, replaceExisting: Boolean, onError: (String) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    var secretInput by remember { mutableStateOf("") }
    var showSecret by remember { mutableStateOf(false) }
    var replaceExisting by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFF0B4F6C).copy(alpha = 0.16f),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Restore,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pulihkan Data",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = sourceLabel,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedTextField(
                    value = secretInput,
                    onValueChange = {
                        secretInput = it
                        errorMsg = null
                    },
                    label = { Text("Masukkan PIN atau Sandi Cadangan") },
                    placeholder = { Text("PIN 6 digit atau sandi khusus file ini") },
                    leadingIcon = { Icon(Icons.Outlined.Key, contentDescription = null) },
                    trailingIcon = {
                        IconButton(onClick = { showSecret = !showSecret }) {
                            Icon(
                                imageVector = if (showSecret) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = null
                            )
                        }
                    },
                    singleLine = true,
                    visualTransformation = if (showSecret) VisualTransformation.None else PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { replaceExisting = false },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = !replaceExisting, onClick = { replaceExisting = false })
                        Text("Gabungkan dengan data saat ini", fontSize = 13.sp)
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { replaceExisting = true },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = replaceExisting, onClick = { replaceExisting = true })
                        Text("Ganti semua data saat ini", fontSize = 13.sp)
                    }
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isProcessing,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                    ) {
                        Text("Batal")
                    }
                    Button(
                        onClick = {
                            val trimmed = secretInput.trim()
                            if (trimmed.isEmpty()) {
                                errorMsg = "Masukkan PIN atau sandi cadangan terlebih dahulu."
                                return@Button
                            }
                            onConfirm(trimmed, replaceExisting) { err -> errorMsg = err }
                        },
                        enabled = !isProcessing,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0B4F6C),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(46.dp)
                    ) {
                        Text(
                            text = if (isProcessing) "Memulihkan..." else "Pulihkan",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
