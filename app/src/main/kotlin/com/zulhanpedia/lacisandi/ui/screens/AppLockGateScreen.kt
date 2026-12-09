package com.zulhanpedia.lacisandi.ui.screens

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.zulhanpedia.lacisandi.data.KeystoreCrypto
import com.zulhanpedia.lacisandi.ui.components.FinderHeader
import kotlinx.coroutines.delay

@Composable
fun AppLockGateScreen(
    biometricEnabled: Boolean,
    onGetLockoutState: () -> KeystoreCrypto.PinLockoutState,
    onVerifyPinWithLockout: (String) -> KeystoreCrypto.PinVerifyResult,
    onBiometricSuccess: () -> Unit,
    onUnlockSuccess: () -> Unit
) {
    val context = LocalContext.current
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var remainingSeconds by remember {
        mutableLongStateOf(onGetLockoutState().remainingSeconds)
    }

    LaunchedEffect(remainingSeconds) {
        if (remainingSeconds > 0L) {
            delay(1000L)
            val next = onGetLockoutState().remainingSeconds
            remainingSeconds = next
            if (next == 0L) {
                errorMsg = null
            }
        }
    }

    val isLockedOut = remainingSeconds > 0L

    val canBiometric = remember(context, biometricEnabled) {
        if (!biometricEnabled) false
        else {
            val status = BiometricManager.from(context).canAuthenticate(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                    BiometricManager.Authenticators.BIOMETRIC_WEAK
            )
            status == BiometricManager.BIOMETRIC_SUCCESS
        }
    }

    fun launchBiometric() {
        val activity = context as? FragmentActivity ?: return
        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onBiometricSuccess()
                    onUnlockSuccess()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                    ) {
                        errorMsg = errString.toString()
                    }
                }
            }
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Masuk ke LaciSandi")
            .setNegativeButtonText("Pakai PIN")
            .build()
        prompt.authenticate(info)
    }

    LaunchedEffect(canBiometric) {
        if (canBiometric) {
            launchBiometric()
        }
    }

    val isReady = pinInput.length == 6 && !isLockedOut

    Scaffold(
        topBar = {
            FinderHeader(
                isUnlocked = false,
                onToggleLock = null
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                tonalElevation = 2.dp,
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
                            color = Color(0xFF0B4F6C).copy(alpha = 0.14f),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = Color(0xFF0B4F6C)
                                )
                            }
                        }
                        Column {
                            Text(
                                text = "Aplikasi Terkunci",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Masukkan PIN 6 digit atau sidik jari untuk masuk.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (canBiometric) {
                        OutlinedButton(
                            onClick = { launchBiometric() },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Icon(Icons.Outlined.Fingerprint, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Gunakan Sidik Jari")
                        }
                    }

                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { raw ->
                            if (!isLockedOut) {
                                pinInput = raw.filter { it.isDigit() }.take(6)
                                errorMsg = null
                            }
                        },
                        enabled = !isLockedOut,
                        label = { Text("Masukkan PIN 6 digit") },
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
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Timer,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Salah memasukkan PIN terlalu sering. Tunggu $remainingSeconds detik sebelum mencoba lagi.",
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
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

                    Button(
                        onClick = {
                            when (val result = onVerifyPinWithLockout(pinInput)) {
                                is KeystoreCrypto.PinVerifyResult.Success -> onUnlockSuccess()
                                is KeystoreCrypto.PinVerifyResult.Failed -> {
                                    pinInput = ""
                                    if (result.lockoutSeconds > 0L) {
                                        remainingSeconds = result.lockoutSeconds
                                        errorMsg = null
                                    } else {
                                        errorMsg = "PIN salah. Sisa ${result.attemptsLeft} percobaan sebelum terkunci 30 detik."
                                    }
                                }
                                is KeystoreCrypto.PinVerifyResult.LockedOut -> {
                                    pinInput = ""
                                    remainingSeconds = result.remainingSeconds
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
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text(
                            text = if (isLockedOut) "Tunggu ${remainingSeconds}d" else "Masuk ke Aplikasi",
                            color = if (isReady) Color.White else Color(0xFF9CA3AF),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
