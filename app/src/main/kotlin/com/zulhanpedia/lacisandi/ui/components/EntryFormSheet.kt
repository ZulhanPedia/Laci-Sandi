package com.zulhanpedia.lacisandi.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zulhanpedia.lacisandi.model.AppGroup
import com.zulhanpedia.lacisandi.model.PasswordStrength
import com.zulhanpedia.lacisandi.model.VaultEntry
import com.zulhanpedia.lacisandi.model.evaluatePasswordStrength
import com.zulhanpedia.lacisandi.model.generateSecurePassword
import com.zulhanpedia.lacisandi.model.normalizeAppKey
import java.time.Instant

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntryFormSheet(
    editingEntry: VaultEntry?,
    prefilledGroup: AppGroup?,
    onSave: (VaultEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var appName by remember {
        mutableStateOf(editingEntry?.appName ?: prefilledGroup?.displayName ?: "")
    }
    var appUrl by remember {
        mutableStateOf(editingEntry?.appUrl ?: prefilledGroup?.primaryUrl ?: "")
    }
    var username by remember { mutableStateOf(editingEntry?.username ?: "") }
    var password by remember { mutableStateOf(editingEntry?.password ?: "") }
    var notes by remember { mutableStateOf(editingEntry?.notes ?: "") }
    var showPassword by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val previewGroupKey = remember(appName, appUrl) {
        normalizeAppKey(appName, appUrl)
    }
    val strength = remember(password) { evaluatePasswordStrength(password) }
    val strengthColor = when (strength) {
        PasswordStrength.WEAK -> Color(0xFFDC2626)
        PasswordStrength.MEDIUM -> Color(0xFFD97706)
        PasswordStrength.STRONG -> Color(0xFF059669)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (editingEntry != null) "Edit Akun Tersimpan" else "Tambah Akun Baru",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = appName,
                onValueChange = { appName = it; errorMsg = null },
                label = { Text("Nama Aplikasi / Website") },
                placeholder = { Text("Contoh: Instagram, Google, BCA Mobile") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = appUrl,
                onValueChange = { appUrl = it },
                label = { Text("Website / Domain (opsional)") },
                placeholder = { Text("Contoh: instagram.com") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            if (appName.isNotBlank() || appUrl.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0B4F6C).copy(alpha = 0.10f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Otomatis masuk ke folder: $previewGroupKey",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF0B4F6C),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            OutlinedTextField(
                value = username,
                onValueChange = { username = it; errorMsg = null },
                label = { Text("Username / Email / No. HP") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = password,
                onValueChange = { password = it; errorMsg = null },
                label = { Text("Password") },
                singleLine = true,
                visualTransformation = if (showPassword) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                trailingIcon = {
                    Row {
                        IconButton(onClick = { password = generateSecurePassword(); showPassword = true }) {
                            Icon(Icons.Outlined.AutoFixHigh, contentDescription = "Buat password acak")
                        }
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                contentDescription = "Lihat password"
                            )
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            if (password.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Kekuatan: ${strength.label}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = strengthColor
                    )
                    TextButton(onClick = { password = generateSecurePassword(); showPassword = true }) {
                        Text("Acak Ulang", fontSize = 12.sp)
                    }
                }
            }

            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Catatan (opsional)") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            if (errorMsg != null) {
                Text(
                    text = errorMsg!!,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    if (appName.trim().isEmpty()) {
                        errorMsg = "Nama aplikasi wajib diisi."
                        return@Button
                    }
                    if (username.trim().isEmpty()) {
                        errorMsg = "Username atau email wajib diisi."
                        return@Button
                    }
                    if (password.isEmpty()) {
                        errorMsg = "Password wajib diisi."
                        return@Button
                    }
                    val now = Instant.now().toString()
                    val entry = VaultEntry(
                        id = editingEntry?.id ?: "entry-${System.currentTimeMillis()}",
                        appName = appName.trim(),
                        appUrl = appUrl.trim(),
                        groupKey = normalizeAppKey(appName, appUrl),
                        category = editingEntry?.category ?: "Lainnya",
                        username = username.trim(),
                        password = password,
                        notes = notes.trim(),
                        createdAt = editingEntry?.createdAt ?: now,
                        updatedAt = now
                    )
                    onSave(entry)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF0B4F6C),
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text(
                    text = if (editingEntry != null) "Simpan Perubahan" else "Simpan ke LaciSandi",
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
