package com.zulhanpedia.lacisandi.autofill

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.service.autofill.Dataset
import android.view.WindowManager
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.zulhanpedia.lacisandi.R
import com.zulhanpedia.lacisandi.data.KeystoreCrypto
import com.zulhanpedia.lacisandi.data.VaultDatabaseHelper
import com.zulhanpedia.lacisandi.model.VaultEntry
import com.zulhanpedia.lacisandi.ui.components.FinderHeader
import com.zulhanpedia.lacisandi.ui.components.FolderIcon
import com.zulhanpedia.lacisandi.ui.screens.AppLockGateScreen
import java.util.Locale

private val AutofillLightPalette = lightColorScheme(
    primary = Color(0xFF0B4F6C),
    onPrimary = Color.White,
    background = Color(0xFFF3F4F6),
    onBackground = Color(0xFF111827),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111827),
    onSurfaceVariant = Color(0xFF6B7280)
)

private val AutofillDarkPalette = darkColorScheme(
    primary = Color(0xFF67D2F7),
    onPrimary = Color.White,
    background = Color(0xFF111215),
    onBackground = Color(0xFFF4F4F5),
    surface = Color(0xFF181A1F),
    onSurface = Color(0xFFF4F4F5),
    onSurfaceVariant = Color(0xFFA1A1AA)
)

class AutofillAuthActivity : FragmentActivity() {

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

        val targetEntryId = intent.getStringExtra(EXTRA_ENTRY_ID)
        val usernameIds = getParcelableListExtra(EXTRA_USERNAME_IDS)
        val passwordIds = getParcelableListExtra(EXTRA_PASSWORD_IDS)
        val contextHint = intent.getStringExtra(EXTRA_CONTEXT_HINT).orEmpty()

        val secSettings = crypto.getSecuritySettings()
        if (!secSettings.isConfigured || (usernameIds.isEmpty() && passwordIds.isEmpty())) {
            setResult(Activity.RESULT_CANCELED)
            finish()
            return
        }

        fun returnSelectedEntry(entry: VaultEntry) {
            val presentation = RemoteViews(packageName, R.layout.autofill_suggestion_item).apply {
                setTextViewText(R.id.autofill_title, entry.username)
                setTextViewText(R.id.autofill_subtitle, entry.appName)
            }
            val builder = Dataset.Builder(presentation)
            for (uid in usernameIds) {
                builder.setValue(uid, AutofillValue.forText(entry.username))
            }
            for (pid in passwordIds) {
                builder.setValue(pid, AutofillValue.forText(entry.password))
            }
            val resultIntent = Intent().apply {
                putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, builder.build())
            }
            setResult(Activity.RESULT_OK, resultIntent)
            finish()
        }

        setContent {
            val useDark = isSystemInDarkTheme()
            var isVerified by remember { mutableStateOf(false) }
            val entries = remember(isVerified) {
                if (isVerified) dbHelper.getAllEntries() else emptyList()
            }

            MaterialTheme(colorScheme = if (useDark) AutofillDarkPalette else AutofillLightPalette) {
                if (!isVerified) {
                    AppLockGateScreen(
                        biometricEnabled = secSettings.biometricEnabled,
                        onGetLockoutState = { crypto.getPinLockoutState() },
                        onVerifyPinWithLockout = { crypto.verifyPinWithLockout(it) },
                        onBiometricSuccess = { crypto.resetPinLockout() },
                        onUnlockSuccess = {
                            if (targetEntryId != null) {
                                val matched = dbHelper.getAllEntries().firstOrNull { it.id == targetEntryId }
                                if (matched != null) {
                                    returnSelectedEntry(matched)
                                    return@AppLockGateScreen
                                }
                            }
                            isVerified = true
                        }
                    )
                } else {
                    AutofillPickerScreen(
                        entries = entries,
                        contextHint = contextHint,
                        onSelectEntry = { returnSelectedEntry(it) },
                        onCancel = {
                            setResult(Activity.RESULT_CANCELED)
                            finish()
                        }
                    )
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getParcelableListExtra(key: String): ArrayList<AutofillId> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(key, AutofillId::class.java) ?: arrayListOf()
        } else {
            intent.getParcelableArrayListExtra<AutofillId>(key) ?: arrayListOf()
        }
    }

    companion object {
        const val EXTRA_ENTRY_ID = "extra_entry_id"
        const val EXTRA_USERNAME_IDS = "extra_username_ids"
        const val EXTRA_PASSWORD_IDS = "extra_password_ids"
        const val EXTRA_CONTEXT_HINT = "extra_context_hint"
    }
}

@Composable
private fun AutofillPickerScreen(
    entries: List<VaultEntry>,
    contextHint: String,
    onSelectEntry: (VaultEntry) -> Unit,
    onCancel: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(entries, search) {
        val q = search.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) entries
        else entries.filter {
            it.appName.lowercase(Locale.ROOT).contains(q) ||
                it.username.lowercase(Locale.ROOT).contains(q) ||
                it.appUrl.lowercase(Locale.ROOT).contains(q)
        }
    }

    Scaffold(
        topBar = {
            FinderHeader(isUnlocked = true, onToggleLock = null)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Pilih Akun untuk Diisi",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (contextHint.isNotBlank()) "Tujuan: $contextHint" else "${filtered.size} akun tersimpan",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onCancel) {
                            Icon(Icons.Outlined.Close, contentDescription = "Batal")
                        }
                    }

                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Cari aplikasi atau username...") },
                        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            if (filtered.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (entries.isEmpty()) "Belum ada akun tersimpan di LaciSandi." else "Tidak ada akun yang cocok.",
                        fontSize = 14.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(filtered, key = { it.id }) { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectEntry(entry) }
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FolderIcon(
                                groupKey = entry.groupKey,
                                displayName = entry.appName,
                                size = 40.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.appName,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = entry.username,
                                    fontSize = 12.sp,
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
                            modifier = Modifier.padding(start = 68.dp, end = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                    }
                }
            }
        }
    }
}
