import 'dart:async';

import 'package:flutter/foundation.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../models/vault_entry.dart';
import '../widgets/finder_header.dart';
import '../widgets/folder_icon.dart';

class GroupDetailScreen extends StatefulWidget {
  final String groupKey;
  final ValueListenable<List<VaultEntry>> entriesListenable;
  final ValueListenable<bool> unlockedListenable;
  final ValueListenable<ThemeMode> themeModeListenable;
  final ValueChanged<ThemeMode> onChangeTheme;
  final Future<bool> Function({String reason}) onRequestUnlock;
  final VoidCallback onLockNow;
  final ValueChanged<AppGroup> onAddEntry;
  final ValueChanged<VaultEntry> onEditEntry;
  final ValueChanged<String> onDeleteEntry;

  const GroupDetailScreen({
    super.key,
    required this.groupKey,
    required this.entriesListenable,
    required this.unlockedListenable,
    required this.themeModeListenable,
    required this.onChangeTheme,
    required this.onRequestUnlock,
    required this.onLockNow,
    required this.onAddEntry,
    required this.onEditEntry,
    required this.onDeleteEntry,
  });

  @override
  State<GroupDetailScreen> createState() => _GroupDetailScreenState();
}

class _GroupDetailScreenState extends State<GroupDetailScreen> {
  final Set<String> _revealedIds = {};
  Timer? _clipboardTimer;
  int _clipboardSecondsLeft = 0;

  @override
  void initState() {
    super.initState();
    widget.unlockedListenable.addListener(_onLockChanged);
  }

  @override
  void dispose() {
    widget.unlockedListenable.removeListener(_onLockChanged);
    _clipboardTimer?.cancel();
    super.dispose();
  }

  void _onLockChanged() {
    if (!widget.unlockedListenable.value && mounted) {
      setState(() => _revealedIds.clear());
    }
  }

  Future<void> _toggleReveal(String entryId, String appName) async {
    if (!widget.unlockedListenable.value) {
      final ok = await widget.onRequestUnlock(
        reason: 'Verifikasi sidik jari atau PIN untuk melihat password $appName.',
      );
      if (!ok || !mounted) return;
      setState(() => _revealedIds.add(entryId));
      return;
    }

    setState(() {
      if (_revealedIds.contains(entryId)) {
        _revealedIds.remove(entryId);
      } else {
        _revealedIds.add(entryId);
      }
    });
  }

  Future<void> _copyPassword(VaultEntry entry, String appName) async {
    if (!widget.unlockedListenable.value) {
      final ok = await widget.onRequestUnlock(
        reason: 'Verifikasi sidik jari atau PIN untuk menyalin password $appName.',
      );
      if (!ok || !mounted) return;
    }

    await Clipboard.setData(ClipboardData(text: entry.password));
    _clipboardTimer?.cancel();
    setState(() => _clipboardSecondsLeft = 20);
    _clipboardTimer = Timer.periodic(const Duration(seconds: 1), (timer) async {
      if (!mounted) {
        timer.cancel();
        return;
      }
      if (_clipboardSecondsLeft <= 1) {
        timer.cancel();
        await Clipboard.setData(const ClipboardData(text: ''));
        if (mounted) {
          setState(() => _clipboardSecondsLeft = 0);
        }
      } else {
        setState(() => _clipboardSecondsLeft--);
      }
    });
  }

  Future<void> _copyUsername(String username) async {
    await Clipboard.setData(ClipboardData(text: username));
    if (!mounted) return;
    ScaffoldMessenger.of(context).showSnackBar(
      const SnackBar(
        content: Text('Username disalin ke clipboard.'),
        duration: Duration(seconds: 2),
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;

    return ListenableBuilder(
      listenable: Listenable.merge([
        widget.entriesListenable,
        widget.unlockedListenable,
        widget.themeModeListenable,
      ]),
      builder: (context, _) {
        final allGroups = groupVaultEntries(widget.entriesListenable.value);
        AppGroup? group;
        for (final g in allGroups) {
          if (g.groupKey == widget.groupKey) {
            group = g;
            break;
          }
        }

        final isUnlocked = widget.unlockedListenable.value;
        final themeMode = widget.themeModeListenable.value;

        if (group == null) {
          return Scaffold(
            appBar: FinderHeader(
              isUnlocked: isUnlocked,
              themeMode: themeMode,
              onChangeTheme: widget.onChangeTheme,
              onToggleLock: () async {
                if (isUnlocked) {
                  widget.onLockNow();
                } else {
                  await widget.onRequestUnlock();
                }
              },
            ),
            body: Center(
              child: Column(
                mainAxisSize: MainAxisSize.min,
                children: [
                  const Text('Folder ini kosong.'),
                  const SizedBox(height: 12),
                  FilledButton(
                    onPressed: () => Navigator.of(context).pop(),
                    child: const Text('Kembali ke Beranda'),
                  ),
                ],
              ),
            ),
          );
        }

        final activeGroup = group;

        // Tidak ada tombol + melayang di kanan bawah saat berada di dalam folder
        return Scaffold(
          appBar: FinderHeader(
            isUnlocked: isUnlocked,
            themeMode: themeMode,
            onChangeTheme: widget.onChangeTheme,
            onToggleLock: () async {
              if (isUnlocked) {
                widget.onLockNow();
                ScaffoldMessenger.of(context).showSnackBar(
                  const SnackBar(
                    content: Text('Brankas dikunci (Locked).'),
                    duration: Duration(seconds: 2),
                  ),
                );
              } else {
                await widget.onRequestUnlock(
                  reason: 'Verifikasi 1x untuk membuka sesi lihat password.',
                );
              }
            },
          ),
          body: Column(
            children: [
              Container(
                padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
                decoration: BoxDecoration(
                  color: isDark ? const Color(0xFF18181B) : Colors.white,
                  border: Border(
                    bottom: BorderSide(
                      color: isDark
                          ? const Color(0xFF27272A)
                          : const Color(0xFFE4E4E7),
                    ),
                  ),
                ),
                child: Row(
                  children: [
                    IconButton(
                      icon: const Icon(Icons.arrow_back_rounded),
                      onPressed: () => Navigator.of(context).pop(),
                    ),
                    FolderIcon(
                      groupKey: activeGroup.groupKey,
                      displayName: activeGroup.displayName,
                      size: 38,
                    ),
                    const SizedBox(width: 12),
                    Expanded(
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          Text(
                            activeGroup.displayName,
                            style: const TextStyle(
                              fontSize: 16,
                              fontWeight: FontWeight.w700,
                            ),
                          ),
                          Text(
                            '${activeGroup.entries.length} akun${activeGroup.primaryUrl != null ? ' · ${activeGroup.primaryUrl}' : ''}',
                            style: TextStyle(fontSize: 12, color: Colors.grey[500]),
                            overflow: TextOverflow.ellipsis,
                          ),
                        ],
                      ),
                    ),
                    FilledButton.icon(
                      style: FilledButton.styleFrom(
                        backgroundColor:
                            isDark ? Colors.white : const Color(0xFF18181B),
                        foregroundColor:
                            isDark ? const Color(0xFF18181B) : Colors.white,
                      ),
                      onPressed: () => widget.onAddEntry(activeGroup),
                      icon: const Icon(Icons.add, size: 18),
                      label: const Text('Tambah'),
                    ),
                  ],
                ),
              ),
              if (!isUnlocked)
                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 10),
                  color: const Color(0xFFEF4444).withValues(alpha: 0.12),
                  child: Row(
                    children: [
                      const Icon(
                        Icons.lock_outline_rounded,
                        size: 16,
                        color: Color(0xFFEF4444),
                      ),
                      const SizedBox(width: 8),
                      const Expanded(
                        child: Text(
                          'Status Locked · Verifikasi 1x untuk melihat password',
                          style: TextStyle(fontSize: 12),
                        ),
                      ),
                      TextButton(
                        onPressed: () => widget.onRequestUnlock(
                          reason:
                              'Verifikasi sidik jari atau PIN untuk melihat password.',
                        ),
                        child: const Text('Buka Kunci'),
                      ),
                    ],
                  ),
                ),
              if (_clipboardSecondsLeft > 0)
                Container(
                  width: double.infinity,
                  padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
                  color: const Color(0xFF3B82F6).withValues(alpha: 0.12),
                  child: Row(
                    children: [
                      const Icon(
                        Icons.check_circle_outline,
                        size: 16,
                        color: Color(0xFF3B82F6),
                      ),
                      const SizedBox(width: 8),
                      Expanded(
                        child: Text(
                          'Password disalin · Clipboard dibersihkan dalam $_clipboardSecondsLeft dtk',
                          style: const TextStyle(fontSize: 12),
                        ),
                      ),
                    ],
                  ),
                ),
              Expanded(
                child: ListView.separated(
                  padding: const EdgeInsets.all(16),
                  itemCount: activeGroup.entries.length,
                  separatorBuilder: (_, __) => const Divider(height: 24),
                  itemBuilder: (context, index) {
                    final entry = activeGroup.entries[index];
                    final revealed =
                        isUnlocked && _revealedIds.contains(entry.id);
                    return Column(
                      crossAxisAlignment: CrossAxisAlignment.start,
                      children: [
                        Row(
                          children: [
                            Expanded(
                              child: Column(
                                crossAxisAlignment: CrossAxisAlignment.start,
                                children: [
                                  Text(
                                    'Akun #${index + 1} · ${evaluatePasswordStrength(entry.password)}',
                                    style: TextStyle(
                                      fontSize: 11,
                                      color: Colors.grey[500],
                                    ),
                                  ),
                                  const SizedBox(height: 2),
                                  Text(
                                    entry.username,
                                    style: const TextStyle(
                                      fontSize: 15,
                                      fontWeight: FontWeight.w700,
                                    ),
                                  ),
                                ],
                              ),
                            ),
                            IconButton(
                              tooltip: 'Edit',
                              icon: const Icon(Icons.edit_outlined, size: 20),
                              onPressed: () async {
                                if (!isUnlocked) {
                                  final ok = await widget.onRequestUnlock(
                                    reason: 'Verifikasi untuk mengubah akun.',
                                  );
                                  if (!ok) return;
                                }
                                widget.onEditEntry(entry);
                              },
                            ),
                            IconButton(
                              tooltip: 'Hapus',
                              icon: const Icon(Icons.delete_outline, size: 20),
                              onPressed: () async {
                                if (!isUnlocked) {
                                  final ok = await widget.onRequestUnlock(
                                    reason: 'Verifikasi untuk menghapus akun.',
                                  );
                                  if (!ok) return;
                                }
                                widget.onDeleteEntry(entry.id);
                              },
                            ),
                          ],
                        ),
                        const SizedBox(height: 10),
                        Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 12,
                            vertical: 8,
                          ),
                          decoration: BoxDecoration(
                            color: isDark
                                ? const Color(0xFF18181B)
                                : const Color(0xFFF4F4F5),
                            borderRadius: BorderRadius.circular(12),
                          ),
                          child: Row(
                            children: [
                              Expanded(
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text(
                                      'Username / Email',
                                      style: TextStyle(
                                        fontSize: 11,
                                        color: Colors.grey[500],
                                      ),
                                    ),
                                    Text(
                                      entry.username,
                                      style: const TextStyle(fontSize: 14),
                                    ),
                                  ],
                                ),
                              ),
                              IconButton(
                                icon: const Icon(Icons.copy_rounded, size: 18),
                                onPressed: () => _copyUsername(entry.username),
                              ),
                            ],
                          ),
                        ),
                        const SizedBox(height: 8),
                        Container(
                          padding: const EdgeInsets.symmetric(
                            horizontal: 12,
                            vertical: 8,
                          ),
                          decoration: BoxDecoration(
                            color: isDark
                                ? const Color(0xFF18181B)
                                : const Color(0xFFF4F4F5),
                            borderRadius: BorderRadius.circular(12),
                          ),
                          child: Row(
                            children: [
                              Expanded(
                                child: Column(
                                  crossAxisAlignment: CrossAxisAlignment.start,
                                  children: [
                                    Text(
                                      'Password',
                                      style: TextStyle(
                                        fontSize: 11,
                                        color: Colors.grey[500],
                                      ),
                                    ),
                                    Text(
                                      revealed ? entry.password : '••••••••••••',
                                      style: const TextStyle(
                                        fontFamily: 'monospace',
                                        fontSize: 14,
                                      ),
                                    ),
                                  ],
                                ),
                              ),
                              IconButton(
                                icon: Icon(
                                  revealed
                                      ? Icons.visibility_off_outlined
                                      : Icons.visibility_outlined,
                                  size: 19,
                                ),
                                onPressed: () => _toggleReveal(
                                  entry.id,
                                  activeGroup.displayName,
                                ),
                              ),
                              IconButton(
                                icon: const Icon(Icons.copy_rounded, size: 18),
                                onPressed: () => _copyPassword(
                                  entry,
                                  activeGroup.displayName,
                                ),
                              ),
                            ],
                          ),
                        ),
                        if (entry.notes != null && entry.notes!.isNotEmpty) ...[
                          const SizedBox(height: 8),
                          Text(
                            'Catatan: ${entry.notes}',
                            style: TextStyle(
                              fontSize: 12,
                              color: Colors.grey[500],
                            ),
                          ),
                        ],
                      ],
                    );
                  },
                ),
              ),
            ],
          ),
        );
      },
    );
  }
}
