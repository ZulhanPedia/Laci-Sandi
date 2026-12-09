import 'package:flutter/material.dart';

import '../models/vault_entry.dart';

Future<VaultEntry?> showEntryFormSheet(
  BuildContext context, {
  required List<AppGroup> existingGroups,
  VaultEntry? editingEntry,
  AppGroup? prefilledGroup,
}) {
  return showModalBottomSheet<VaultEntry>(
    context: context,
    isScrollControlled: true,
    backgroundColor: Colors.transparent,
    builder: (ctx) => _EntryFormSheet(
      existingGroups: existingGroups,
      editingEntry: editingEntry,
      prefilledGroup: prefilledGroup,
    ),
  );
}

class _EntryFormSheet extends StatefulWidget {
  final List<AppGroup> existingGroups;
  final VaultEntry? editingEntry;
  final AppGroup? prefilledGroup;

  const _EntryFormSheet({
    required this.existingGroups,
    this.editingEntry,
    this.prefilledGroup,
  });

  @override
  State<_EntryFormSheet> createState() => _EntryFormSheetState();
}

class _EntryFormSheetState extends State<_EntryFormSheet> {
  late final TextEditingController _appCtrl;
  late final TextEditingController _userCtrl;
  late final TextEditingController _passCtrl;
  late final TextEditingController _notesCtrl;

  bool _showPassword = false;
  bool _showGenerator = false;
  double _genLength = 16;
  bool _genUpper = true;
  bool _genNums = true;
  bool _genSyms = true;
  String? _error;

  @override
  void initState() {
    super.initState();
    _appCtrl = TextEditingController(
      text: widget.editingEntry?.appName ?? widget.prefilledGroup?.displayName ?? '',
    );
    _userCtrl = TextEditingController(text: widget.editingEntry?.username ?? '');
    _passCtrl = TextEditingController(text: widget.editingEntry?.password ?? '');
    _notesCtrl = TextEditingController(text: widget.editingEntry?.notes ?? '');
  }

  @override
  void dispose() {
    _appCtrl.dispose();
    _userCtrl.dispose();
    _passCtrl.dispose();
    _notesCtrl.dispose();
    super.dispose();
  }

  void _submit() {
    final appText = _appCtrl.text.trim();
    final userText = _userCtrl.text.trim();
    final passText = _passCtrl.text;

    if (appText.isEmpty || userText.isEmpty || passText.isEmpty) {
      setState(() => _error = 'Nama aplikasi, username, dan password wajib diisi.');
      return;
    }

    final norm = normalizeAppKey(appText);
    AppGroup? matched;
    for (final g in widget.existingGroups) {
      if (g.groupKey == norm.groupKey) {
        matched = g;
        break;
      }
    }

    final now = DateTime.now();
    final entry = VaultEntry(
      id: widget.editingEntry?.id ?? 'entry_${now.millisecondsSinceEpoch}',
      appName: matched?.displayName ?? norm.displayName,
      appUrl: norm.cleanUrl ?? matched?.primaryUrl,
      groupKey: norm.groupKey,
      username: userText,
      password: passText,
      notes: _notesCtrl.text.trim().isEmpty ? null : _notesCtrl.text.trim(),
      createdAt: widget.editingEntry?.createdAt ?? now,
      updatedAt: now,
    );

    Navigator.of(context).pop(entry);
  }

  @override
  Widget build(BuildContext context) {
    final isDark = Theme.of(context).brightness == Brightness.dark;
    final norm = normalizeAppKey(_appCtrl.text);
    AppGroup? matched;
    if (_appCtrl.text.trim().isNotEmpty) {
      for (final g in widget.existingGroups) {
        if (g.groupKey == norm.groupKey) {
          matched = g;
          break;
        }
      }
    }

    return Container(
      decoration: BoxDecoration(
        color: isDark ? const Color(0xFF18181B) : Colors.white,
        borderRadius: const BorderRadius.vertical(top: Radius.circular(24)),
      ),
      padding: EdgeInsets.fromLTRB(
        20,
        14,
        20,
        20 + MediaQuery.of(context).viewInsets.bottom,
      ),
      child: SingleChildScrollView(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Center(
              child: Container(
                width: 40,
                height: 4,
                decoration: BoxDecoration(
                  color: Colors.grey.withValues(alpha: 0.4),
                  borderRadius: BorderRadius.circular(4),
                ),
              ),
            ),
            const SizedBox(height: 14),
            Text(
              widget.editingEntry != null ? 'Edit Akun' : 'Simpan Password Baru',
              style: const TextStyle(fontSize: 17, fontWeight: FontWeight.w700),
            ),
            const SizedBox(height: 14),
            if (_error != null) ...[
              Text(
                _error!,
                style: const TextStyle(color: Color(0xFFEF4444), fontSize: 12),
              ),
              const SizedBox(height: 10),
            ],
            TextField(
              controller: _appCtrl,
              onChanged: (_) => setState(() {}),
              decoration: const InputDecoration(
                labelText: 'Aplikasi / Website',
                hintText: 'Contoh: Instagram atau instagram.com',
                border: OutlineInputBorder(),
              ),
            ),
            if (_appCtrl.text.trim().isNotEmpty) ...[
              const SizedBox(height: 6),
              Text(
                matched != null
                    ? 'Otomatis masuk ke group ${matched.displayName} (${matched.entries.length} akun)'
                    : 'Folder baru akan dibuat: ${norm.displayName}',
                style: TextStyle(
                  fontSize: 12,
                  color: matched != null
                      ? const Color(0xFF3B82F6)
                      : const Color(0xFF10B981),
                ),
              ),
            ],
            const SizedBox(height: 12),
            TextField(
              controller: _userCtrl,
              decoration: const InputDecoration(
                labelText: 'Username / Email / No. HP',
                border: OutlineInputBorder(),
              ),
            ),
            const SizedBox(height: 12),
            TextField(
              controller: _passCtrl,
              obscureText: !_showPassword,
              onChanged: (_) => setState(() {}),
              decoration: InputDecoration(
                labelText: 'Password',
                border: const OutlineInputBorder(),
                suffixIcon: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    IconButton(
                      tooltip: 'Generator Password',
                      icon: const Icon(Icons.casino_outlined),
                      onPressed: () => setState(() => _showGenerator = !_showGenerator),
                    ),
                    IconButton(
                      icon: Icon(_showPassword
                          ? Icons.visibility_off_outlined
                          : Icons.visibility_outlined),
                      onPressed: () => setState(() => _showPassword = !_showPassword),
                    ),
                  ],
                ),
              ),
            ),
            if (_passCtrl.text.isNotEmpty) ...[
              const SizedBox(height: 6),
              Text(
                'Kekuatan: ${evaluatePasswordStrength(_passCtrl.text)} (${_passCtrl.text.length} karakter)',
                style: TextStyle(fontSize: 12, color: Colors.grey[500]),
              ),
            ],
            if (_showGenerator) ...[
              const SizedBox(height: 10),
              Container(
                padding: const EdgeInsets.all(12),
                decoration: BoxDecoration(
                  borderRadius: BorderRadius.circular(12),
                  border: Border.all(color: Colors.grey.withValues(alpha: 0.3)),
                ),
                child: Column(
                  children: [
                    Row(
                      mainAxisAlignment: MainAxisAlignment.spaceBetween,
                      children: [
                        const Text('Panjang Karakter', style: TextStyle(fontSize: 12)),
                        Text('${_genLength.round()}',
                            style: const TextStyle(fontWeight: FontWeight.bold)),
                      ],
                    ),
                    Slider(
                      min: 8,
                      max: 32,
                      divisions: 24,
                      value: _genLength,
                      onChanged: (v) => setState(() => _genLength = v),
                    ),
                    Wrap(
                      spacing: 8,
                      children: [
                        FilterChip(
                          label: const Text('Huruf Besar'),
                          selected: _genUpper,
                          onSelected: (v) => setState(() => _genUpper = v),
                        ),
                        FilterChip(
                          label: const Text('Angka'),
                          selected: _genNums,
                          onSelected: (v) => setState(() => _genNums = v),
                        ),
                        FilterChip(
                          label: const Text('Simbol'),
                          selected: _genSyms,
                          onSelected: (v) => setState(() => _genSyms = v),
                        ),
                      ],
                    ),
                    const SizedBox(height: 8),
                    SizedBox(
                      width: double.infinity,
                      child: FilledButton(
                        onPressed: () {
                          setState(() {
                            _passCtrl.text = generateSecurePassword(
                              length: _genLength.round(),
                              includeUppercase: _genUpper,
                              includeNumbers: _genNums,
                              includeSymbols: _genSyms,
                            );
                            _showPassword = true;
                          });
                        },
                        child: const Text('Terapkan Password Acak'),
                      ),
                    ),
                  ],
                ),
              ),
            ],
            const SizedBox(height: 12),
            TextField(
              controller: _notesCtrl,
              maxLines: 2,
              decoration: const InputDecoration(
                labelText: 'Catatan (Opsional)',
                border: OutlineInputBorder(),
              ),
            ),
            const SizedBox(height: 16),
            FilledButton(
              style: FilledButton.styleFrom(
                backgroundColor: const Color(0xFF0B4F6C),
                minimumSize: const Size.fromHeight(48),
              ),
              onPressed: _submit,
              child: Text(widget.editingEntry != null ? 'Simpan Perubahan' : 'Simpan ke SQLite'),
            ),
          ],
        ),
      ),
    );
  }
}
