package com.zulhanpedia.lacisandi.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zulhanpedia.lacisandi.data.AppUpdateInfo
import com.zulhanpedia.lacisandi.data.AppUpdateService
import com.zulhanpedia.lacisandi.data.KeystoreCrypto
import com.zulhanpedia.lacisandi.model.AppGroup
import com.zulhanpedia.lacisandi.model.SecuritySettings
import com.zulhanpedia.lacisandi.model.VaultEntry
import com.zulhanpedia.lacisandi.model.groupVaultEntries
import com.zulhanpedia.lacisandi.ui.components.EntryFormSheet
import com.zulhanpedia.lacisandi.ui.components.FinderHeader
import com.zulhanpedia.lacisandi.ui.components.FolderIcon
import com.zulhanpedia.lacisandi.ui.components.PostUpdateChangelogDialog
import com.zulhanpedia.lacisandi.ui.components.UnlockModal
import com.zulhanpedia.lacisandi.ui.components.UpdateAvailableDialog
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun HomeScreen(
    entries: List<VaultEntry>,
    secSettings: SecuritySettings,
    isUnlocked: Boolean,
    onSetUnlocked: (Boolean) -> Unit,
    onVerifyPin: (String) -> Boolean,
    onGetLockoutState: () -> KeystoreCrypto.PinLockoutState,
    onVerifyPinWithLockout: (String) -> KeystoreCrypto.PinVerifyResult,
    onBiometricSuccess: () -> Unit,
    onToggleBiometric: (Boolean) -> Unit,
    onUpdateAutoLockTimeout: (Long) -> Unit,
    onChangePin: (String, String) -> KeystoreCrypto.PinVerifyResult,
    onSaveEntry: (VaultEntry) -> Unit,
    onDeleteEntry: (VaultEntry) -> Unit,
    onRestoreEntries: (List<VaultEntry>, Boolean) -> Unit,
    onExternalActivityOpening: (Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Beranda, 1 = Drive
    var searchQuery by remember { mutableStateOf("") }
    var activeGroupKey by remember { mutableStateOf<String?>(null) }

    var showUnlockModal by remember { mutableStateOf(false) }
    var pendingAfterUnlock by remember { mutableStateOf<(() -> Unit)?>(null) }

    var showEntrySheet by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<VaultEntry?>(null) }
    var prefilledGroup by remember { mutableStateOf<AppGroup?>(null) }

    var showPostUpdateChangelog by remember {
        mutableStateOf(AppUpdateService.shouldShowPostUpdateChangelog(context))
    }
    var pendingUpdateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }

    LaunchedEffect(Unit) {
        val update = AppUpdateService.checkLatestUpdate(context)
        if (update != null) {
            pendingUpdateInfo = update
        }
    }

    val allGroups = remember(entries) { groupVaultEntries(entries) }
    val filteredGroups = remember(allGroups, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) allGroups
        else allGroups.filter { grp ->
            grp.displayName.lowercase(Locale.ROOT).contains(q) ||
                grp.primaryUrl.lowercase(Locale.ROOT).contains(q) ||
                grp.entries.any { it.username.lowercase(Locale.ROOT).contains(q) }
        }
    }
    val activeGroup = remember(allGroups, activeGroupKey) {
        activeGroupKey?.let { key -> allGroups.firstOrNull { it.groupKey == key } }
    }

    fun showNotice(msg: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(msg)
        }
    }

    fun requestUnlock(afterUnlock: (() -> Unit)? = null) {
        pendingAfterUnlock = afterUnlock
        showUnlockModal = true
    }

    BackHandler(enabled = activeGroup != null) {
        activeGroupKey = null
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            FinderHeader(
                isUnlocked = isUnlocked,
                onToggleLock = {
                    if (isUnlocked) {
                        onSetUnlocked(false)
                        showNotice("Brankas dikunci (Locked) · Password kembali disembunyikan.")
                    } else {
                        requestUnlock()
                    }
                }
            )
        },
        floatingActionButton = {
            // Floating (+) ONLY shown on Beranda main list (hidden inside folder & Drive tab)
            if (selectedTab == 0 && activeGroup == null) {
                FloatingActionButton(
                    onClick = {
                        editingEntry = null
                        prefilledGroup = null
                        showEntrySheet = true
                    },
                    containerColor = Color(0xFF0B4F6C),
                    contentColor = Color(0xFFD8F3FF),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.size(58.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "Tambah password baru",
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = {
                        selectedTab = 0
                        activeGroupKey = null
                    },
                    icon = { Icon(Icons.Outlined.Folder, contentDescription = null) },
                    label = { Text("Beranda") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = {
                        selectedTab = 1
                        activeGroupKey = null
                    },
                    icon = { Icon(Icons.Outlined.Cloud, contentDescription = null) },
                    label = { Text("Cadangan") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = {
                        selectedTab = 2
                        activeGroupKey = null
                    },
                    icon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                    label = { Text("Pengaturan") }
                )
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (selectedTab == 1) {
                DriveBackupScreen(
                    entries = entries,
                    onVerifyAppPin = onVerifyPin,
                    onRestoreEntries = { restored, replace ->
                        onRestoreEntries(restored, replace)
                    },
                    onExternalActivityOpening = onExternalActivityOpening
                )
            } else if (selectedTab == 2) {
                SettingsScreen(
                    secSettings = secSettings,
                    onToggleBiometric = onToggleBiometric,
                    onUpdateAutoLockTimeout = onUpdateAutoLockTimeout,
                    onGetLockoutState = onGetLockoutState,
                    onChangePin = onChangePin,
                    onUpdateFound = { pendingUpdateInfo = it },
                    onOpenCurrentChangelog = { showPostUpdateChangelog = true },
                    onExternalActivityOpening = onExternalActivityOpening,
                    onStatusMessage = { msg -> showNotice(msg) }
                )
            } else if (activeGroup != null) {
                GroupDetailScreen(
                    group = activeGroup,
                    isUnlocked = isUnlocked,
                    onBack = { activeGroupKey = null },
                    onRequestUnlock = { cb -> requestUnlock(cb) },
                    onAddAccount = {
                        editingEntry = null
                        prefilledGroup = activeGroup
                        showEntrySheet = true
                    },
                    onEditEntry = { entry ->
                        editingEntry = entry
                        prefilledGroup = null
                        showEntrySheet = true
                    },
                    onDeleteEntry = { entry ->
                        onDeleteEntry(entry)
                        showNotice("Akun ${entry.username} dihapus.")
                    },
                    onStatusMessage = { msg -> showNotice(msg) }
                )
            } else {
                // Beranda: List-only Finder folder list + Search-only filter
                Column(modifier = Modifier.fillMaxSize()) {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "Beranda",
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "${filteredGroups.size} group aplikasi",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Cari aplikasi, website, atau username...") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Search, contentDescription = null)
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                    if (filteredGroups.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (entries.isEmpty()) "Belum ada akun tersimpan" else "Tidak ada folder ditemukan",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Tekan tombol + di kanan bawah untuk menambahkan akun baru.",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(bottom = 92.dp)
                        ) {
                            items(filteredGroups, key = { it.groupKey }) { group ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { activeGroupKey = group.groupKey }
                                        .padding(horizontal = 16.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FolderIcon(
                                        groupKey = group.groupKey,
                                        displayName = group.displayName,
                                        size = 42.dp
                                    )
                                    Spacer(modifier = Modifier.width(14.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = group.displayName,
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = "${group.entries.size} akun",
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
                                    modifier = Modifier.padding(start = 72.dp, end = 16.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showUnlockModal) {
        UnlockModal(
            biometricEnabled = secSettings.biometricEnabled,
            onGetLockoutState = onGetLockoutState,
            onVerifyPinWithLockout = onVerifyPinWithLockout,
            onBiometricSuccess = onBiometricSuccess,
            onSuccess = {
                onSetUnlocked(true)
                val cb = pendingAfterUnlock
                showUnlockModal = false
                pendingAfterUnlock = null
                cb?.invoke()
                showNotice("Sesi terbuka (Unlock) · Password kini dapat dilihat.")
            },
            onDismiss = {
                showUnlockModal = false
                pendingAfterUnlock = null
            }
        )
    }

    if (showEntrySheet) {
        EntryFormSheet(
            editingEntry = editingEntry,
            prefilledGroup = prefilledGroup,
            onSave = { saved ->
                onSaveEntry(saved)
                showEntrySheet = false
                editingEntry = null
                prefilledGroup = null
                activeGroupKey = saved.groupKey
                showNotice("Akun ${saved.appName} tersimpan terenkripsi.")
            },
            onDismiss = {
                showEntrySheet = false
                editingEntry = null
                prefilledGroup = null
            }
        )
    }

    if (showPostUpdateChangelog) {
        PostUpdateChangelogDialog(
            onDismiss = {
                AppUpdateService.markCurrentVersionSeen(context)
                showPostUpdateChangelog = false
            }
        )
    } else if (pendingUpdateInfo != null && !showUnlockModal && !showEntrySheet) {
        val updateInfo = pendingUpdateInfo!!
        UpdateAvailableDialog(
            updateInfo = updateInfo,
            onPostpone = {
                AppUpdateService.postponeUpdate(context, updateInfo.tagName)
                pendingUpdateInfo = null
            },
            onExternalActivityOpening = onExternalActivityOpening
        )
    }
}
