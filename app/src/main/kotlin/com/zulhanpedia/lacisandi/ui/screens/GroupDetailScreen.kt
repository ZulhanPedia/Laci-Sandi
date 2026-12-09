package com.zulhanpedia.lacisandi.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zulhanpedia.lacisandi.model.AppGroup
import com.zulhanpedia.lacisandi.model.PasswordStrength
import com.zulhanpedia.lacisandi.model.VaultEntry
import com.zulhanpedia.lacisandi.model.evaluatePasswordStrength
import com.zulhanpedia.lacisandi.model.formatRelativeIso
import com.zulhanpedia.lacisandi.ui.components.FolderIcon
import kotlinx.coroutines.delay

@Composable
fun GroupDetailScreen(
    group: AppGroup,
    isUnlocked: Boolean,
    onBack: () -> Unit,
    onRequestUnlock: (reason: String, afterUnlock: (() -> Unit)?) -> Unit,
    onAddAccount: () -> Unit,
    onEditEntry: (VaultEntry) -> Unit,
    onDeleteEntry: (VaultEntry) -> Unit,
    onStatusMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = remember(context) {
        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    }

    val revealedMap = remember { mutableStateMapOf<String, Boolean>() }
    var clipboardCountdown by remember { mutableIntStateOf(0) }
    var clipboardToken by remember { mutableIntStateOf(0) }

    LaunchedEffect(isUnlocked) {
        if (!isUnlocked) {
            revealedMap.clear()
        }
    }

    LaunchedEffect(clipboardToken) {
        if (clipboardToken == 0) return@LaunchedEffect
        clipboardCountdown = 20
        while (clipboardCountdown > 0) {
            delay(1000L)
            clipboardCountdown -= 1
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            clipboard.clearPrimaryClip()
        } else {
            clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
        }
    }

    fun copyToClipboard(label: String, text: String, autoClear: Boolean) {
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
        if (autoClear) {
            clipboardToken += 1
            onStatusMessage("$label disalin · Clipboard dibersihkan otomatis 20 detik.")
        } else {
            onStatusMessage("$label disalin.")
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Folder Sub-Header (NO floating + button here)
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Kembali ke Beranda"
                        )
                    }
                    FolderIcon(
                        groupKey = group.groupKey,
                        displayName = group.displayName,
                        size = 38.dp
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = group.displayName,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        val meta = buildString {
                            append("${group.entries.size} akun")
                            if (group.primaryUrl.isNotBlank()) {
                                append(" · ${group.primaryUrl}")
                            }
                        }
                        Text(
                            text = meta,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = onAddAccount,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Tambah", fontSize = 12.sp)
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            }
        }

        if (clipboardCountdown > 0) {
            Surface(
                color = Color(0xFF0B4F6C).copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Clipboard akan otomatis dibersihkan dalam ${clipboardCountdown} detik.",
                    fontSize = 12.sp,
                    color = Color(0xFF0B4F6C),
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!isUnlocked) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFEF4444).copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = Color(0xFFDC2626)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Status Locked · Password Tersembunyi",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFDC2626)
                                )
                                Text(
                                    text = "Verifikasi 1x sidik jari/PIN untuk melihat atau menyalin sandi.",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Button(
                                onClick = {
                                    onRequestUnlock(
                                        "Verifikasi 1x untuk membuka semua password di folder ${group.displayName}.",
                                        null
                                    )
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFDC2626)),
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Text("Buka Kunci", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            itemsIndexed(group.entries, key = { _, item -> item.id }) { index, entry ->
                val isRevealed = isUnlocked && (revealedMap[entry.id] == true)
                val strength = evaluatePasswordStrength(entry.password)
                val strengthColor = when (strength) {
                    PasswordStrength.WEAK -> Color(0xFFDC2626)
                    PasswordStrength.MEDIUM -> Color(0xFFD97706)
                    PasswordStrength.STRONG -> Color(0xFF059669)
                }

                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Akun #${index + 1} · ${formatRelativeIso(entry.updatedAt)} · ${strength.label}",
                                    fontSize = 11.sp,
                                    color = strengthColor,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = entry.username,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row {
                                IconButton(
                                    onClick = {
                                        if (!isUnlocked) {
                                            onRequestUnlock("Buka kunci untuk mengubah akun ini.") {
                                                onEditEntry(entry)
                                            }
                                        } else {
                                            onEditEntry(entry)
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Outlined.Edit, contentDescription = "Edit", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = {
                                        if (!isUnlocked) {
                                            onRequestUnlock("Verifikasi sebelum menghapus akun.") {
                                                onDeleteEntry(entry)
                                            }
                                        } else {
                                            onDeleteEntry(entry)
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "Hapus",
                                        tint = Color(0xFFDC2626),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        // Username box
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Username / Email",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = entry.username,
                                        fontSize = 13.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                TextButton(onClick = { copyToClipboard("Username", entry.username, false) }) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Salin", fontSize = 12.sp)
                                }
                            }
                        }

                        // Password box
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Password",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = if (isRevealed) entry.password else "••••••••••••",
                                        fontSize = 13.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (!isUnlocked) {
                                            onRequestUnlock("Verifikasi 1x untuk melihat password.") {
                                                revealedMap[entry.id] = true
                                            }
                                        } else {
                                            revealedMap[entry.id] = !isRevealed
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isRevealed) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                        contentDescription = "Lihat password",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (!isUnlocked) {
                                            onRequestUnlock("Verifikasi 1x untuk menyalin password.") {
                                                copyToClipboard("Password", entry.password, true)
                                            }
                                        } else {
                                            copyToClipboard("Password", entry.password, true)
                                        }
                                    },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.ContentCopy,
                                        contentDescription = "Salin password",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        if (entry.notes.isNotBlank()) {
                            Text(
                                text = "Catatan: ${entry.notes}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}
