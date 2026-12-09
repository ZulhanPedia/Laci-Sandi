package com.zulhanpedia.lacisandi.ui.screens

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.common.api.ApiException
import com.zulhanpedia.lacisandi.data.BackupCryptoService
import com.zulhanpedia.lacisandi.data.DriveBackupService
import com.zulhanpedia.lacisandi.model.DriveBackupItem
import com.zulhanpedia.lacisandi.model.VaultEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DriveBackupScreen(
    entries: List<VaultEntry>,
    onRestoreEntries: (List<VaultEntry>, Boolean) -> Unit,
    onExternalActivityOpening: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val driveService = remember(context) { DriveBackupService(context) }

    var accountEmail by remember { mutableStateOf(driveService.getLastSignedInAccount()?.email) }
    var useAppData by remember { mutableStateOf(true) }
    var loadingDrive by remember { mutableStateOf(false) }
    var backups by remember { mutableStateOf<List<DriveBackupItem>>(emptyList()) }
    var selectedBackupId by remember { mutableStateOf<String?>(null) }

    var backupPassphrase by remember { mutableStateOf("") }
    var restorePassphrase by remember { mutableStateOf("") }
    var replaceExisting by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    fun refreshDriveList() {
        if (accountEmail == null) return
        scope.launch {
            loadingDrive = true
            try {
                val list = driveService.listBackups(useAppData)
                backups = list
                selectedBackupId = list.firstOrNull()?.id
            } catch (e: Exception) {
                statusMsg = "Gagal memuat daftar Google Drive: ${e.localizedMessage}"
            } finally {
                loadingDrive = false
            }
        }
    }

    LaunchedEffect(accountEmail, useAppData) {
        if (accountEmail != null) {
            refreshDriveList()
        }
    }

    val signInLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        onExternalActivityOpening(false)
        if (result.resultCode == Activity.RESULT_OK) {
            try {
                val account = GoogleSignIn.getSignedInAccountFromIntent(result.data)
                    .getResult(ApiException::class.java)
                accountEmail = account.email
                statusMsg = "Terhubung ke Google Drive (${account.email})."
            } catch (e: ApiException) {
                statusMsg = "Login Google Drive dibatalkan atau belum dikonfigurasi SHA-1 (kode ${e.statusCode}). Gunakan Ekspor Lokal .vault sebagai alternatif."
            }
        }
    }

    val exportVaultLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        onExternalActivityOpening(false)
        if (uri == null) return@rememberLauncherForActivityResult
        val pass = backupPassphrase.trim()
        if (pass.length < 6) {
            statusMsg = "Passphrase minimal 6 karakter."
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            try {
                val encrypted = withContext(Dispatchers.Default) {
                    BackupCryptoService.encryptEntries(entries, pass)
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(encrypted.toByteArray(Charsets.UTF_8))
                    }
                }
                backupPassphrase = ""
                statusMsg = "File backup terenkripsi .vault berhasil disimpan ke penyimpanan HP."
            } catch (e: Exception) {
                statusMsg = "Gagal menyimpan file lokal: ${e.localizedMessage}"
            }
        }
    }

    val importVaultLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        onExternalActivityOpening(false)
        if (uri == null) return@rememberLauncherForActivityResult
        val pass = restorePassphrase.trim()
        if (pass.isEmpty()) {
            statusMsg = "Isi passphrase cadangan sebelum memilih file .vault."
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: error("Tidak bisa membaca file")
                }
                val restored = withContext(Dispatchers.Default) {
                    BackupCryptoService.decryptEntries(raw, pass)
                }
                onRestoreEntries(restored, replaceExisting)
                restorePassphrase = ""
                statusMsg = "${restored.size} akun berhasil didekripsi dan dipulihkan dari file lokal."
            } catch (_: Exception) {
                statusMsg = "File .vault tidak valid atau passphrase salah."
            }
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
            text = "Backup & Restore Google Drive",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Seluruh akun dienkripsi AES-256-GCM dengan passphrase Anda sebelum diunggah ke Google Drive atau disimpan ke file .vault lokal.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Google Drive account card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Cloud,
                    contentDescription = null,
                    tint = Color(0xFF0B4F6C)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (accountEmail != null) "Akun Google Terhubung" else "Belum Terhubung Google Drive",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = accountEmail ?: "Ketuk Hubungkan atau pakai Ekspor Lokal .vault",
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
                        }
                    }) {
                        Text("Putuskan")
                    }
                } else {
                    Button(
                        onClick = {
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

        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = useAppData,
                onClick = { useAppData = true },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
            ) {
                Text("AppData Tersembunyi", fontSize = 12.sp)
            }
            SegmentedButton(
                selected = !useAppData,
                onClick = { useAppData = false },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
            ) {
                Text("/LaciSandiBackup", fontSize = 12.sp)
            }
        }

        OutlinedTextField(
            value = backupPassphrase,
            onValueChange = { backupPassphrase = it },
            label = { Text("Passphrase Enkripsi Backup (.vault)") },
            placeholder = { Text("Minimal 6 karakter") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    val pass = backupPassphrase.trim()
                    if (pass.length < 6) {
                        statusMsg = "Passphrase enkripsi minimal 6 karakter."
                        return@Button
                    }
                    scope.launch {
                        loadingDrive = true
                        try {
                            val encrypted = withContext(Dispatchers.Default) {
                                BackupCryptoService.encryptEntries(entries, pass)
                            }
                            driveService.uploadEncryptedBackup(encrypted, useAppData)
                            backupPassphrase = ""
                            refreshDriveList()
                            statusMsg = "Backup AES-256 berhasil diunggah ke Google Drive."
                        } catch (e: Exception) {
                            statusMsg = "Gagal upload ke Drive: ${e.localizedMessage}"
                        } finally {
                            loadingDrive = false
                        }
                    }
                },
                enabled = !loadingDrive && accountEmail != null,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0B4F6C),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
            ) {
                Icon(Icons.Outlined.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Upload Drive", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }

            OutlinedButton(
                onClick = {
                    if (backupPassphrase.trim().length < 6) {
                        statusMsg = "Isi passphrase minimal 6 karakter sebelum ekspor lokal."
                        return@OutlinedButton
                    }
                    val date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                    onExternalActivityOpening(true)
                    exportVaultLauncher.launch("lacisandi_$date.vault")
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(46.dp)
            ) {
                Icon(Icons.Outlined.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Ekspor .vault", fontSize = 13.sp)
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        Text(
            text = "Restore dari Google Drive atau File Lokal",
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )

        if (backups.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    backups.forEach { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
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
        }

        OutlinedTextField(
            value = restorePassphrase,
            onValueChange = { restorePassphrase = it },
            label = { Text("Passphrase Cadangan untuk Dekripsi") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Timpa seluruh data lokal saat restore",
                fontSize = 13.sp
            )
            Switch(
                checked = replaceExisting,
                onCheckedChange = { replaceExisting = it }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = {
                    val id = selectedBackupId ?: return@Button
                    val pass = restorePassphrase.trim()
                    if (pass.isEmpty()) {
                        statusMsg = "Masukkan passphrase cadangan terlebih dahulu."
                        return@Button
                    }
                    scope.launch {
                        loadingDrive = true
                        try {
                            val raw = driveService.downloadBackup(id)
                            val restored = withContext(Dispatchers.Default) {
                                BackupCryptoService.decryptEntries(raw, pass)
                            }
                            onRestoreEntries(restored, replaceExisting)
                            restorePassphrase = ""
                            statusMsg = "${restored.size} akun berhasil dipulihkan dari Google Drive."
                        } catch (_: Exception) {
                            statusMsg = "Dekripsi gagal atau passphrase salah."
                        } finally {
                            loadingDrive = false
                        }
                    }
                },
                enabled = !loadingDrive && selectedBackupId != null,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
            ) {
                Icon(Icons.Outlined.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Restore Drive", fontSize = 13.sp)
            }

            OutlinedButton(
                onClick = {
                    if (restorePassphrase.trim().isEmpty()) {
                        statusMsg = "Isi passphrase cadangan sebelum memilih file .vault."
                        return@OutlinedButton
                    }
                    onExternalActivityOpening(true)
                    importVaultLauncher.launch(arrayOf("*/*"))
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.height(46.dp)
            ) {
                Icon(Icons.Outlined.FolderOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Pilih .vault", fontSize = 13.sp)
            }
        }

        if (statusMsg != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = statusMsg!!,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}
