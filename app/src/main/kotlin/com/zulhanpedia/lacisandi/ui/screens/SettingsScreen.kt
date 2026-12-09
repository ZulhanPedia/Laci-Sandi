package com.zulhanpedia.lacisandi.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.autofill.AutofillManager
import androidx.biometric.BiometricManager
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
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.LockClock
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.zulhanpedia.lacisandi.BuildConfig
import com.zulhanpedia.lacisandi.data.AppUpdateInfo
import com.zulhanpedia.lacisandi.data.AppUpdateService
import com.zulhanpedia.lacisandi.data.KeystoreCrypto
import com.zulhanpedia.lacisandi.model.SecuritySettings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val AUTO_LOCK_OPTIONS = listOf(
    0L to "Langsung saat keluar",
    30_000L to "30 detik",
    60_000L to "1 menit",
    300_000L to "5 menit"
)

@Composable
fun SettingsScreen(
    secSettings: SecuritySettings,
    onToggleBiometric: (Boolean) -> Unit,
    onUpdateAutoLockTimeout: (Long) -> Unit,
    onGetLockoutState: () -> KeystoreCrypto.PinLockoutState,
    onChangePin: (currentPin: String, newPin: String) -> KeystoreCrypto.PinVerifyResult,
    onUpdateFound: (AppUpdateInfo) -> Unit,
    onOpenCurrentChangelog: () -> Unit,
    onExternalActivityOpening: (Boolean) -> Unit,
    onStatusMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val autofillManager = remember(context) {
        context.getSystemService(AutofillManager::class.java)
    }
    var isAutofillActive by remember {
        mutableStateOf(autofillManager?.hasEnabledAutofillServices() == true)
    }

    val biometricHardwareReady = remember(context) {
        val status = BiometricManager.from(context).canAuthenticate(
            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK
        )
        status == BiometricManager.BIOMETRIC_SUCCESS
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAutofillActive = autofillManager?.hasEnabledAutofillServices() == true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showChangePinDialog by remember { mutableStateOf(false) }
    var showAutoLockDialog by remember { mutableStateOf(false) }
    var checkingUpdate by remember { mutableStateOf(false) }

    val currentAutoLockLabel = remember(secSettings.autoLockTimeoutMs) {
        AUTO_LOCK_OPTIONS.firstOrNull { it.first == secSettings.autoLockTimeoutMs }?.second
            ?: "${secSettings.autoLockTimeoutMs / 1000} detik"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            text = "Pengaturan",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Kelola kunci aplikasi, isi otomatis di browser/aplikasi lain, dan pembaruan.",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        // Section 1: Keamanan & Kunci
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Text(
                    text = "Keamanan & Kunci",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 16.dp, top = 14.dp, bottom = 6.dp)
                )

                // Ubah PIN
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showChangePinDialog = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Key,
                        contentDescription = null,
                        tint = Color(0xFF0B4F6C)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ubah PIN 6 Digit", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Ganti PIN yang dipakai untuk masuk & membuka sandi",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )

                // Sidik Jari
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Fingerprint,
                        contentDescription = null,
                        tint = Color(0xFF0B4F6C)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Login dengan Sidik Jari", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (biometricHardwareReady) {
                                "Buka aplikasi dan sandi lebih cepat"
                            } else {
                                "Sensor sidik jari belum diatur di HP ini"
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = secSettings.biometricEnabled && biometricHardwareReady,
                        enabled = biometricHardwareReady,
                        onCheckedChange = { enabled ->
                            onToggleBiometric(enabled)
                            onStatusMessage(if (enabled) "Sidik jari diaktifkan." else "Sidik jari dinonaktifkan.")
                        }
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                )

                // Jeda Kunci Otomatis
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAutoLockDialog = true }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.LockClock,
                        contentDescription = null,
                        tint = Color(0xFF0B4F6C)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Kunci Otomatis Saat Keluar", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = "Saat ini: $currentAutoLockLabel",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Section 2: Isi Otomatis (Autofill)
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
                                imageVector = Icons.Outlined.AutoFixHigh,
                                contentDescription = null,
                                tint = Color(0xFF0B4F6C)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Isi Otomatis (Autofill)",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isAutofillActive) {
                                "Aktif · Siap mengisi login di Chrome & aplikasi lain"
                            } else {
                                "Belum aktif · Aktifkan agar login lebih cepat"
                            },
                            fontSize = 11.sp,
                            color = if (isAutofillActive) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = "Saat Anda membuka halaman login di aplikasi atau browser, LaciSandi dapat menyarankan akun dan mengisi sandi setelah sidik jari/PIN terverifikasi.",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Button(
                    onClick = {
                        onExternalActivityOpening(true)
                        val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        try {
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            onExternalActivityOpening(false)
                            onStatusMessage("Buka Pengaturan HP > Sistem > Bahasa & Masukan > Layanan Isi Otomatis lalu pilih LaciSandi.")
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF0B4F6C),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Text(
                        text = if (isAutofillActive) "Kelola di Pengaturan HP" else "Aktifkan Isi Otomatis",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Section 3: Pembaruan Aplikasi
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
                                imageVector = Icons.Outlined.SystemUpdate,
                                contentDescription = null,
                                tint = Color(0xFF0B4F6C)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Versi Aplikasi",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "LaciSandi v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (checkingUpdate) return@Button
                            checkingUpdate = true
                            scope.launch {
                                val update = AppUpdateService.checkLatestUpdate(context, forceCheck = true)
                                checkingUpdate = false
                                if (update != null) {
                                    onUpdateFound(update)
                                } else {
                                    onStatusMessage("Aplikasi sudah versi terbaru (v${BuildConfig.VERSION_NAME}).")
                                }
                            }
                        },
                        enabled = !checkingUpdate,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0B4F6C),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Text(
                            text = if (checkingUpdate) "Mengecek..." else "Cek Pembaruan",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    OutlinedButton(
                        onClick = onOpenCurrentChangelog,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(Icons.Outlined.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Apa yang Baru", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    if (showAutoLockDialog) {
        Dialog(onDismissRequest = { showAutoLockDialog = false }) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                tonalElevation = 6.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Jeda Kunci Otomatis",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Pilih berapa lama aplikasi menunggu sebelum meminta PIN lagi setelah ditinggalkan.",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    AUTO_LOCK_OPTIONS.forEach { (ms, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateAutoLockTimeout(ms)
                                    showAutoLockDialog = false
                                    onStatusMessage("Jeda kunci otomatis diubah ke: $label.")
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = secSettings.autoLockTimeoutMs == ms,
                                onClick = {
                                    onUpdateAutoLockTimeout(ms)
                                    showAutoLockDialog = false
                                    onStatusMessage("Jeda kunci otomatis diubah ke: $label.")
                                }
                            )
                            Text(label, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }

    if (showChangePinDialog) {
        ChangePinDialog(
            onGetLockoutState = onGetLockoutState,
            onChangePin = onChangePin,
            onSuccess = {
                showChangePinDialog = false
                onStatusMessage("PIN berhasil diperbarui.")
            },
            onDismiss = { showChangePinDialog = false }
        )
    }
}

@Composable
private fun ChangePinDialog(
    onGetLockoutState: () -> KeystoreCrypto.PinLockoutState,
    onChangePin: (currentPin: String, newPin: String) -> KeystoreCrypto.PinVerifyResult,
    onSuccess: () -> Unit,
    onDismiss: () -> Unit
) {
    var currentPin by remember { mutableStateOf("") }
    var newPin by remember { mutableStateOf("") }
    var confirmPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var remainingSeconds by remember {
        mutableLongStateOf(onGetLockoutState().remainingSeconds)
    }

    LaunchedEffect(remainingSeconds) {
        if (remainingSeconds > 0L) {
            delay(1000L)
            val next = onGetLockoutState().remainingSeconds
            remainingSeconds = next
            if (next == 0L) errorMsg = null
        }
    }

    val isLockedOut = remainingSeconds > 0L
    val isReady = !isLockedOut && currentPin.length == 6 && newPin.length == 6 && confirmPin.length == 6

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
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Ubah PIN 6 Digit",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = currentPin,
                    onValueChange = { raw ->
                        if (!isLockedOut) {
                            currentPin = raw.filter { it.isDigit() }.take(6)
                            errorMsg = null
                        }
                    },
                    enabled = !isLockedOut,
                    label = { Text("PIN Lama (6 digit)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = newPin,
                    onValueChange = { raw ->
                        newPin = raw.filter { it.isDigit() }.take(6)
                        errorMsg = null
                    },
                    enabled = !isLockedOut,
                    label = { Text("PIN Baru (6 digit)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = confirmPin,
                    onValueChange = { raw ->
                        confirmPin = raw.filter { it.isDigit() }.take(6)
                        errorMsg = null
                    },
                    enabled = !isLockedOut,
                    label = { Text("Ulangi PIN Baru") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )

                if (isLockedOut) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.errorContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Timer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Tunggu $remainingSeconds detik sebelum mencoba PIN lama lagi.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                } else if (errorMsg != null) {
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
                            if (newPin != confirmPin) {
                                errorMsg = "Konfirmasi PIN baru tidak cocok."
                                return@Button
                            }
                            when (val res = onChangePin(currentPin, newPin)) {
                                is KeystoreCrypto.PinVerifyResult.Success -> onSuccess()
                                is KeystoreCrypto.PinVerifyResult.Failed -> {
                                    currentPin = ""
                                    if (res.lockoutSeconds > 0L) {
                                        remainingSeconds = res.lockoutSeconds
                                        errorMsg = null
                                    } else {
                                        errorMsg = "PIN lama salah. Sisa ${res.attemptsLeft} percobaan."
                                    }
                                }
                                is KeystoreCrypto.PinVerifyResult.LockedOut -> {
                                    currentPin = ""
                                    remainingSeconds = res.remainingSeconds
                                }
                            }
                        },
                        enabled = isReady,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF0B4F6C),
                            contentColor = Color.White,
                            disabledContainerColor = Color(0xFF27272A),
                            disabledContentColor = Color(0xFF71717A)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1.2f)
                            .height(46.dp)
                    ) {
                        Text(
                            text = if (isLockedOut) "Tunggu ${remainingSeconds}d" else "Simpan PIN",
                            color = if (isReady) Color.White else Color(0xFF9CA3AF),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
