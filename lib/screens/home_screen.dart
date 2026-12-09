import 'package:flutter/material.dart';

import '../models/vault_entry.dart';
import '../services/vault_db.dart';
import '../widgets/entry_form_sheet.dart';
import '../widgets/finder_header.dart';
import '../widgets/folder_icon.dart';
import '../widgets/unlock_modal.dart';
import 'drive_backup_screen.dart';
import 'group_detail_screen.dart';

class HomeScreen extends StatefulWidget {
  final bool biometricEnabled;
  final ThemeMode themeMode;
  final ValueChanged<ThemeMode> onChangeTheme;

  const HomeScreen({
    super.key,
    required this.biometricEnabled,
    required this.themeMode,
    required this.onChangeTheme,
  });

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> with WidgetsBindingObserver {
  int _tabIndex = 0; // 0 = Beranda, 1 = Drive
  bool _loading = true;
  String _searchQuery = '';

  final ValueNotifier<bool> _unlockedNotifier = ValueNotifier<bool>(false);
  final ValueNotifier<List<VaultEntry>> _entriesNotifier =
      ValueNotifier<List<VaultEntry>>([]);
  late final ValueNotifier<ThemeMode> _themeNotifier;

  @override
  void initState() {
    super.initState();
    _themeNotifier = ValueNotifier<ThemeMode>(widget.themeMode);
    WidgetsBinding.instance.addObserver(this);
    _loadEntries();
  }

  @override
  void didUpdateWidget(covariant HomeScreen oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.themeMode != widget.themeMode) {
      _themeNotifier.value = widget.themeMode;
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _unlockedNotifier.dispose();
    _entriesNotifier.dispose();
    _themeNotifier.dispose();
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    // Otomatis kunci kembali saat aplikasi masuk background
    if (state == AppLifecycleState.paused || state == AppLifecycleState.hidden) {
      if (_unlockedNotifier.value && mounted) {
        _unlockedNotifier.value = false;
      }
    }
  }

  Future<void> _loadEntries() async {
    final list = await VaultDb.instance.getAllEntries();
    if (!mounted) return;
    _entriesNotifier.value = list;
    setState(() => _loading = false);
  }

  Future<bool> _requestUnlock({
    String reason = 'Verifikasi 1x untuk membuka sesi lihat password.',
  }) async {
    final ok = await showUnlockVerificationDialog(
      context,
      biometricEnabled: widget.biometricEnabled,
      reason: reason,
    );
    if (ok && mounted) {
      _unlockedNotifier.value = true;
    }
    return ok;
  }

  Future<void> _handleAddOrEdit({
    VaultEntry? editing,
    AppGroup? prefilledGroup,
  }) async {
    final groups = groupVaultEntries(_entriesNotifier.value);
    final result = await showEntryFormSheet(
      context,
      existingGroups: groups,
      editingEntry: editing,
      prefilledGroup: prefilledGroup,
    );
    if (result == null) return;
    await VaultDb.instance.upsertEntry(result);
    await _loadEntries();
  }

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;

    return ValueListenableBuilder<bool>(
      valueListenable: _unlockedNotifier,
      builder: (context, isUnlocked, _) {
        return ValueListenableBuilder<List<VaultEntry>>(
          valueListenable: _entriesNotifier,
          builder: (context, entries, _) {
            final allGroups = groupVaultEntries(entries);
            final q = _searchQuery.trim().toLowerCase();
            final filteredGroups = q.isEmpty
                ? allGroups
                : allGroups.where((g) {
                    if (g.displayName.toLowerCase().contains(q)) return true;
                    if (g.primaryUrl?.toLowerCase().contains(q) ?? false) {
                      return true;
                    }
                    return g.entries
                        .any((e) => e.username.toLowerCase().contains(q));
                  }).toList();

            return Scaffold(
              appBar: FinderHeader(
                isUnlocked: isUnlocked,
                themeMode: widget.themeMode,
                onChangeTheme: widget.onChangeTheme,
                onToggleLock: () async {
                  if (isUnlocked) {
                    _unlockedNotifier.value = false;
                    ScaffoldMessenger.of(context).showSnackBar(
                      const SnackBar(
                        content: Text('Brankas dikunci (Locked).'),
                        duration: Duration(seconds: 2),
                      ),
                    );
                  } else {
                    await _requestUnlock();
                  }
                },
              ),
              body: _tabIndex == 1
                  ? DriveBackupScreen(
                      entries: entries,
                      onVaultRestored: _loadEntries,
                    )
                  : Column(
                      children: [
                        Padding(
                          padding: const EdgeInsets.fromLTRB(16, 14, 16, 8),
                          child: Column(
                            crossAxisAlignment: CrossAxisAlignment.start,
                            children: [
                              const Text(
                                'Beranda',
                                style: TextStyle(
                                  fontSize: 16,
                                  fontWeight: FontWeight.w700,
                                ),
                              ),
                              Text(
                                '${filteredGroups.length} group aplikasi',
                                style: TextStyle(
                                  fontSize: 12,
                                  color: Colors.grey[500],
                                ),
                              ),
                              const SizedBox(height: 12),
                              TextField(
                                onChanged: (v) =>
                                    setState(() => _searchQuery = v),
                                decoration: InputDecoration(
                                  hintText: 'Cari aplikasi atau username...',
                                  prefixIcon: const Icon(Icons.search_rounded),
                                  filled: true,
                                  fillColor: isDark
                                      ? const Color(0xFF18181B)
                                      : const Color(0xFFF4F4F5),
                                  border: OutlineInputBorder(
                                    borderRadius: BorderRadius.circular(14),
                                    borderSide: BorderSide.none,
                                  ),
                                  contentPadding:
                                      const EdgeInsets.symmetric(vertical: 0),
                                ),
                              ),
                            ],
                          ),
                        ),
                        Expanded(
                          child: _loading
                              ? const Center(child: CircularProgressIndicator())
                              : filteredGroups.isEmpty
                                  ? Center(
                                      child: Text(
                                        entries.isEmpty
                                            ? 'Belum ada password tersimpan.\nTekan tombol + di kanan bawah untuk menambahkan.'
                                            : 'Tidak ada folder yang cocok.',
                                        textAlign: TextAlign.center,
                                        style:
                                            TextStyle(color: Colors.grey[500]),
                                      ),
                                    )
                                  : ListView.separated(
                                      padding: const EdgeInsets.fromLTRB(
                                        12,
                                        4,
                                        12,
                                        96,
                                      ),
                                      itemCount: filteredGroups.length,
                                      separatorBuilder: (_, __) => Divider(
                                        height: 1,
                                        color:
                                            Colors.grey.withValues(alpha: 0.14),
                                      ),
                                      itemBuilder: (context, idx) {
                                        final group = filteredGroups[idx];
                                        return ListTile(
                                          contentPadding:
                                              const EdgeInsets.symmetric(
                                            horizontal: 10,
                                            vertical: 4,
                                          ),
                                          leading: FolderIcon(
                                            groupKey: group.groupKey,
                                            displayName: group.displayName,
                                            size: 38,
                                          ),
                                          title: Text(
                                            group.displayName,
                                            style: const TextStyle(
                                              fontWeight: FontWeight.w600,
                                              fontSize: 15,
                                            ),
                                          ),
                                          subtitle: Text(
                                            '${group.entries.length} akun',
                                            style: TextStyle(
                                              fontSize: 12,
                                              color: Colors.grey[500],
                                            ),
                                          ),
                                          trailing: const Icon(
                                            Icons.chevron_right_rounded,
                                            color: Colors.grey,
                                          ),
                                          onTap: () {
                                            Navigator.of(context).push(
                                              MaterialPageRoute(
                                                builder: (_) => GroupDetailScreen(
                                                  groupKey: group.groupKey,
                                                  entriesListenable:
                                                      _entriesNotifier,
                                                  unlockedListenable:
                                                      _unlockedNotifier,
                                                  themeModeListenable:
                                                      _themeNotifier,
                                                  onChangeTheme:
                                                      widget.onChangeTheme,
                                                  onRequestUnlock: ({
                                                    reason =
                                                        'Verifikasi 1x untuk melihat password.',
                                                  }) =>
                                                      _requestUnlock(
                                                    reason: reason,
                                                  ),
                                                  onLockNow: () {
                                                    _unlockedNotifier.value =
                                                        false;
                                                  },
                                                  onAddEntry: (activeGrp) =>
                                                      _handleAddOrEdit(
                                                    prefilledGroup: activeGrp,
                                                  ),
                                                  onEditEntry: (entry) =>
                                                      _handleAddOrEdit(
                                                    editing: entry,
                                                  ),
                                                  onDeleteEntry: (id) async {
                                                    await VaultDb.instance
                                                        .deleteEntry(id);
                                                    await _loadEntries();
                                                  },
                                                ),
                                              ),
                                            );
                                          },
                                        );
                                      },
                                    ),
                        ),
                      ],
                    ),
              // Tombol + melayang hanya tampil di Beranda (tab 0)
              floatingActionButton: _tabIndex == 0
                  ? FloatingActionButton(
                      backgroundColor: const Color(0xFF0B4F6C),
                      foregroundColor: const Color(0xFFD8F3FF),
                      shape: RoundedRectangleBorder(
                        borderRadius: BorderRadius.circular(16),
                      ),
                      onPressed: () => _handleAddOrEdit(),
                      child: const Icon(Icons.add_rounded, size: 28),
                    )
                  : null,
              bottomNavigationBar: NavigationBar(
                selectedIndex: _tabIndex,
                onDestinationSelected: (i) => setState(() => _tabIndex = i),
                destinations: const [
                  NavigationDestination(
                    icon: Icon(Icons.folder_outlined),
                    selectedIcon: Icon(Icons.folder_rounded),
                    label: 'Beranda',
                  ),
                  NavigationDestination(
                    icon: Icon(Icons.cloud_outlined),
                    selectedIcon: Icon(Icons.cloud_rounded),
                    label: 'Drive',
                  ),
                ],
              ),
            );
          },
        );
      },
    );
  }
}
