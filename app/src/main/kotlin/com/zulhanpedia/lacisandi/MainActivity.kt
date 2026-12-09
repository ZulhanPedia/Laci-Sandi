package com.zulhanpedia.lacisandi

import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.zulhanpedia.lacisandi.data.KeystoreCrypto
import com.zulhanpedia.lacisandi.data.VaultDatabaseHelper
import com.zulhanpedia.lacisandi.ui.screens.AppLockGateScreen
import com.zulhanpedia.lacisandi.ui.screens.HomeScreen
import com.zulhanpedia.lacisandi.ui.screens.InitialLockSetupScreen

private val LightPalette = lightColorScheme(
    primary = Color(0xFF0B4F6C),
    onPrimary = Color.White,
    background = Color(0xFFF3F4F6),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111827),
    onSurfaceVariant = Color(0xFF6B7280)
)

private val DarkPalette = darkColorScheme(
    primary = Color(0xFF67D2F7),
    onPrimary = Color.White,
    background = Color(0xFF111215),
    onBackground = Color(0xFFF4F4F5),
    surface = Color(0xFF181A1F),
    onSurface = Color(0xFFF4F4F5),
    onSurfaceVariant = Color(0xFFA1A1AA)
)

class MainActivity : FragmentActivity() {

    private lateinit var crypto: KeystoreCrypto
    private lateinit var dbHelper: VaultDatabaseHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(
            WindowManager.LayoutParams.FLAG_SECURE,
            WindowManager.LayoutParams.FLAG_SECURE
        )
        enableEdgeToEdge()

        crypto = KeystoreCrypto(applicationContext)
        dbHelper = VaultDatabaseHelper(applicationContext, crypto)

        setContent {
            LaciSandiRoot(crypto = crypto, dbHelper = dbHelper)
        }
    }
}

@Composable
private fun LaciSandiRoot(
    crypto: KeystoreCrypto,
    dbHelper: VaultDatabaseHelper
) {
    var secSettings by remember { mutableStateOf(crypto.getSecuritySettings()) }
    var entries by remember { mutableStateOf(dbHelper.getAllEntries()) }
    var isAppEntered by remember { mutableStateOf(false) }
    var isUnlocked by remember { mutableStateOf(false) }
    var suppressAutoLock by remember { mutableStateOf(false) }
    var backgroundedAtElapsedMs by remember { mutableLongStateOf(0L) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    if (!suppressAutoLock && secSettings.isConfigured) {
                        backgroundedAtElapsedMs = SystemClock.elapsedRealtime()
                    }
                }
                Lifecycle.Event.ON_START -> {
                    if (backgroundedAtElapsedMs > 0L && secSettings.isConfigured) {
                        val elapsed = SystemClock.elapsedRealtime() - backgroundedAtElapsedMs
                        if (elapsed >= secSettings.autoLockTimeoutMs) {
                            isAppEntered = false
                            isUnlocked = false
                        }
                    }
                    backgroundedAtElapsedMs = 0L
                    suppressAutoLock = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val useDark = isSystemInDarkTheme()

    MaterialTheme(colorScheme = if (useDark) DarkPalette else LightPalette) {
        if (!secSettings.isConfigured) {
            InitialLockSetupScreen(
                onSetupComplete = { pin, bioEnabled ->
                    crypto.saveInitialSecurity(pin, bioEnabled)
                    secSettings = crypto.getSecuritySettings()
                    isAppEntered = true
                    isUnlocked = true
                }
            )
        } else if (!isAppEntered) {
            AppLockGateScreen(
                biometricEnabled = secSettings.biometricEnabled,
                onGetLockoutState = { crypto.getPinLockoutState() },
                onVerifyPinWithLockout = { crypto.verifyPinWithLockout(it) },
                onBiometricSuccess = { crypto.resetPinLockout() },
                onUnlockSuccess = {
                    isAppEntered = true
                    isUnlocked = true
                }
            )
        } else {
            HomeScreen(
                entries = entries,
                secSettings = secSettings,
                isUnlocked = isUnlocked,
                onSetUnlocked = { isUnlocked = it },
                onVerifyPin = { crypto.verifyPin(it) },
                onGetLockoutState = { crypto.getPinLockoutState() },
                onVerifyPinWithLockout = { crypto.verifyPinWithLockout(it) },
                onBiometricSuccess = { crypto.resetPinLockout() },
                onToggleBiometric = { enabled ->
                    crypto.setBiometricEnabled(enabled)
                    secSettings = crypto.getSecuritySettings()
                },
                onUpdateAutoLockTimeout = { timeoutMs ->
                    crypto.setAutoLockTimeoutMs(timeoutMs)
                    secSettings = crypto.getSecuritySettings()
                },
                onChangePin = { currentPin, newPin ->
                    crypto.changePin(currentPin, newPin)
                },
                onSaveEntry = { saved ->
                    dbHelper.upsertEntry(saved)
                    entries = dbHelper.getAllEntries()
                },
                onDeleteEntry = { removed ->
                    dbHelper.deleteEntry(removed.id)
                    entries = dbHelper.getAllEntries()
                },
                onRestoreEntries = { restored, replace ->
                    dbHelper.restoreEntries(restored, replace)
                    entries = dbHelper.getAllEntries()
                },
                onExternalActivityOpening = { suppressAutoLock = it }
            )
        }
    }
}
