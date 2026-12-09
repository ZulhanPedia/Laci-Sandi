package com.zulhanpedia.lacisandi.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Restore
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.zulhanpedia.lacisandi.data.BackupCryptoService
import com.zulhanpedia.lacisandi.data.DriveBackupService
import com.zulhanpedia.lacisandi.model.VaultEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class BackupTarget { SHARE_DRIVE, LOCAL_FILE }

@Composable
fun DriveBackupScreen(
    entries: List<VaultEntry>,
    onVerifyAppPin: (String) -> Boolean,
    onRestoreEntries: (List<VaultEntry>, Boolean) -> Unit,
    onExternalActivityOpening: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val backupHelper = remember(context) { DriveBackupService(context) }

    var isBusy by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    var backupTargetDialog by remember { mutableStateOf<BackupTarget?>(null) }
    var pendingLocalBackupSecret by remember { mutableStateOf<String?>(null) }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }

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
            isBusy = true
            try {
                val encrypted = withContext(Dispatchers.Default) {
                    BackupCryptoService.encryptEntries(entries, secret)
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(encrypted.toByteArray(Charsets.UTF_8))
                    }
                }
                statusMsg = "Cadangan (${entries.size} akun) berhasil disimpan."
            } catch (e: Exception) {
                statusMsg = "Gagal menyimpan cadangan: ${e.localizedMessage}"
            } finally {
                isBusy = false
            }
        }
    }

    val importVaultLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        onExternalActivityOpening(false)
        if (uri != null) {
            pendingRestoreUri = uri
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
            text = "Simpan salinan akun terenkripsi ke Google Drive atau penyimpanan HP agar data tetap aman saat ganti perangkat.",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Card 1: Simpan Cadangan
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
                        text = "Siap mencadangkan ${entries.size} akun. File dikunci dengan sandi agar tidak bisa dibuka orang lain.",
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
                        onClick = { backupTargetDialog = BackupTarget.SHARE_DRIVE },
                        enabled = !isBusy && entries.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0B4F6C),
                            contentColor = Color.White,
                            disabledContainerColor = Color(0xFF27272A),
                            disabledContentColor = Color(0xFF71717A)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1.1f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Ke Drive / Bagikan",
                            color = if (!isBusy && entries.isNotEmpty()) Color.White else Color(0xFF9CA3AF),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = { backupTargetDialog = BackupTarget.LOCAL_FILE },
                        enabled = !isBusy && entries.isNotEmpty(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .height(48.dp)
                    ) {
                        Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan ke HP", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0B4F6C).copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            tint = Color(0xFF0B4F6C),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Untuk simpan ke Google Drive: tekan Ke Drive / Bagikan, pilih ikon Drive, lalu pilih akun Google Anda.",
                            fontSize = 11.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Card 2: Pulihkan Data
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
                        text = "Pulihkan Data",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Pilih file cadangan (.vault) dari Google Drive atau dari penyimpanan HP Anda.",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Button(
                    onClick = {
                        onExternalActivityOpening(true)
                        importVaultLauncher.launch(arrayOf("*/*"))
                    },
                    enabled = !isBusy,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0B4F6C),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Pilih File Cadangan (.vault)",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Text(
                    text = "Tips: Jika file tersimpan di Google Drive, ketuk ikon garis tiga (☰) di pojok kiri atas pemilih file lalu pilih Drive.",
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (statusMsg != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = statusMsg!!,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(14.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    val activeTarget = backupTargetDialog
    if (activeTarget != null) {
        BackupLockDialog(
            targetLabel = if (activeTarget == BackupTarget.SHARE_DRIVE) "Google Drive / Bagikan" else "Penyimpanan HP",
            onVerifyAppPin = onVerifyAppPin,
            onConfirm = { secret ->
                backupTargetDialog = null
                if (activeTarget == BackupTarget.LOCAL_FILE) {
                    pendingLocalBackupSecret = secret
                    val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    onExternalActivityOpening(true)
                    exportVaultLauncher.launch("lacisandi_$date.vault")
                } else {
                    scope.launch {
                        isBusy = true
                        try {
                            val encrypted = withContext(Dispatchers.Default) {
                                BackupCryptoService.encryptEntries(entries, secret)
                            }
                            val shareFile = backupHelper.createShareableVaultFile(encrypted)
                            val chooser = backupHelper.createShareChooserIntent(shareFile)
                            onExternalActivityOpening(true)
                            shareBackupLauncher.launch(chooser)
                            statusMsg = "File cadangan siap (${entries.size} akun). Pilih Drive di menu Bagikan untuk menyimpan online."
                        } catch (e: Exception) {
                            onExternalActivityOpening(false)
                            statusMsg = "Gagal menyiapkan file cadangan: ${e.localizedMessage}"
                        } finally {
                            isBusy = false
                        }
                    }
                }
            },
            onDismiss = { backupTargetDialog = null }
        )
    }

    val activeUri = pendingRestoreUri
    if (activeUri != null) {
        RestoreLockDialog(
            sourceLabel = "File Cadangan (.vault)",
            isProcessing = isBusy,
            onConfirm = { secret, replaceExisting, onError ->
                scope.launch {
                    isBusy = true
                    try {
                        val raw = withContext(Dispatchers.IO) {
                            context.contentResolver.openInputStream(activeUri)
                                ?.bufferedReader()?.use { it.readText() }
                                ?: error("Tidak dapat membaca file")
                        }
                        val restored = withContext(Dispatchers.Default) {
                            BackupCryptoService.decryptEntries(raw, secret)
                        }
                        onRestoreEntries(restored, replaceExisting)
                        pendingRestoreUri = null
                        statusMsg = "${restored.size} akun berhasil dipulihkan."
                    } catch (_: Exception) {
                        onError("PIN / Sandi cadangan salah atau file tidak valid.")
                    } finally {
                        isBusy = false
                    }
                }
            },
            onDismiss = {
                if (!isBusy) {
                    pendingRestoreUri = null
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
                        Text("Lanjutkan", color = Color.White, fontWeight = FontWeight.SemiBold)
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
