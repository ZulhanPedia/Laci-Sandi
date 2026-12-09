package com.zulhanpedia.lacisandi

import android.os.Bundle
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
import com.zulhanpedia.lacisandi.model.ThemePref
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
    var isUnlocked by remember { mutableStateOf(false) }
    var themePref by remember { mutableStateOf(ThemePref.SYSTEM) }
    var suppressAutoLock by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && !suppressAutoLock) {
                isUnlocked = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val useDark = when (themePref) {
        ThemePref.SYSTEM -> isSystemInDarkTheme()
        ThemePref.LIGHT -> false
        ThemePref.DARK -> true
    }

    fun cycleTheme() {
        themePref = when (themePref) {
            ThemePref.SYSTEM -> ThemePref.DARK
            ThemePref.DARK -> ThemePref.LIGHT
            ThemePref.LIGHT -> ThemePref.SYSTEM
        }
    }

    MaterialTheme(colorScheme = if (useDark) DarkPalette else LightPalette) {
        if (!secSettings.isConfigured) {
            InitialLockSetupScreen(
                themePref = themePref,
                onCycleTheme = ::cycleTheme,
                onSetupComplete = { pin, bioEnabled ->
                    crypto.saveInitialSecurity(pin, bioEnabled)
                    secSettings = crypto.getSecuritySettings()
                    isUnlocked = true
                }
            )
        } else {
            HomeScreen(
                entries = entries,
                isUnlocked = isUnlocked,
                biometricEnabled = secSettings.biometricEnabled,
                themePref = themePref,
                onCycleTheme = ::cycleTheme,
                onSetUnlocked = { isUnlocked = it },
                onVerifyPin = { crypto.verifyPin(it) },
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
