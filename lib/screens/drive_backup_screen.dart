import 'dart:io';

import 'package:file_picker/file_picker.dart';
import 'package:flutter/material.dart';
import 'package:path_provider/path_provider.dart';
import 'package:share_plus/share_plus.dart';

import '../models/vault_entry.dart';
import '../services/crypto_backup_service.dart';
import '../services/drive_backup_service.dart';
import '../services/vault_db.dart';

class DriveBackupScreen extends StatefulWidget {
  final List<VaultEntry> entries;
  final VoidCallback onVaultRestored;

  const DriveBackupScreen({
    super.key,
    required this.entries,
    required this.onVaultRestored,
  });

  @override
  State<DriveBackupScreen> createState() => _DriveBackupScreenState();
}

class _DriveBackupScreenState extends State<DriveBackupScreen> {
  final DriveBackupService _drive = DriveBackupService();
  final CryptoBackupService _crypto = CryptoBackupService();

  final TextEditingController _backupPassCtrl = TextEditingController();
  final TextEditingController _restorePassCtrl = TextEditingController();

  bool _useAppData = true;
  bool _loadingDrive = false;
  bool _replaceOnRestore = false;
  String? _statusMsg;
  List<DriveBackupItem> _backups = [];
  String? _selectedBackupId;

  @override
  void initState() {
    super.initState();
    _initDrive();
  }

  @override
  void dispose() {
    _backupPassCtrl.dispose();
    _restorePassCtrl.dispose();
    super.dispose();
  }

  Future<void> _initDrive() async {
    await _drive.signInSilently();
    if (_drive.currentUser != null) {
      await _refreshBackups();
    } else if (mounted) {
      setState(() {});
    }
  }

  Future<void> _refreshBackups() async {
    setState(() => _loadingDrive = true);
    try {
      final list = await _drive.listBackups(useAppDataFolder: _useAppData);
      if (!mounted) return;
      setState(() {
        _backups = list;
        _selectedBackupId = list.isNotEmpty ? list.first.id : null;
      });
    } catch (e) {
      if (mounted) {
        setState(() => _statusMsg = 'Gagal memuat daftar Drive: $e');
      }
    } finally {
      if (mounted) setState(() => _loadingDrive = false);
    }
  }

  Future<void> _uploadToDrive() async {
    final pass = _backupPassCtrl.text.trim();
    if (pass.length < 6) {
      setState(() => _statusMsg = 'Passphrase enkripsi minimal 6 karakter.');
      return;
    }

    setState(() {
      _loadingDrive = true;
      _statusMsg = null;
    });

    try {
      final encrypted = await _crypto.encryptEntries(widget.entries, pass);
      await _drive.uploadEncryptedBackup(
        encryptedPayload: encrypted,
        useAppDataFolder: _useAppData,
      );
      _backupPassCtrl.clear();
      await _refreshBackups();
      if (mounted) {
        setState(() => _statusMsg = 'Backup AES-256 berhasil diunggah ke Google Drive.');
      }
    } catch (e) {
      if (mounted) {
        setState(() => _statusMsg = 'Gagal upload ke Google Drive: $e');
      }
    } finally {
      if (mounted) setState(() => _loadingDrive = false);
    }
  }

  Future<void> _exportLocalFile() async {
    final pass = _backupPassCtrl.text.trim();
    if (pass.length < 6) {
      setState(() => _statusMsg = 'Isi passphrase minimal 6 karakter sebelum ekspor.');
      return;
    }
    final encrypted = await _crypto.encryptEntries(widget.entries, pass);
    final dir = await getTemporaryDirectory();
    final file = File('${dir.path}/lacisandi_backup.vault');
    await file.writeAsString(encrypted);
    await Share.shareXFiles([XFile(file.path)], text: 'Backup LaciSandi (.vault)');
  }

  Future<void> _restoreFromDrive() async {
    final id = _selectedBackupId;
    final pass = _restorePassCtrl.text.trim();
    if (id == null || pass.isEmpty) {
      setState(() => _statusMsg = 'Pilih file Drive dan isi passphrase cadangan.');
      return;
    }

    setState(() {
      _loadingDrive = true;
      _statusMsg = null;
    });

    try {
      final raw = await _drive.downloadBackup(id);
      final restored = await _crypto.decryptEntries(raw, pass);
      await VaultDb.instance.restoreEntries(
        restored,
        replaceExisting: _replaceOnRestore,
      );
      _restorePassCtrl.clear();
      widget.onVaultRestored();
      if (mounted) {
        setState(() => _statusMsg = '${restored.length} akun berhasil dipulihkan dari Drive.');
      }
    } catch (e) {
      if (mounted) {
        setState(() => _statusMsg = 'Dekripsi gagal atau passphrase salah.');
      }
    } finally {
      if (mounted) setState(() => _loadingDrive = false);
    }
  }

  Future<void> _restoreFromLocalFile() async {
    final pass = _restorePassCtrl.text.trim();
    if (pass.isEmpty) {
      setState(() => _statusMsg = 'Isi passphrase cadangan sebelum memilih file lokal.');
      return;
    }

    final result = await FilePicker.platform.pickFiles(type: FileType.any);
    if (result == null || result.files.single.path == null) return;

    try {
      final raw = await File(result.files.single.path!).readAsString();
      final restored = await _crypto.decryptEntries(raw, pass);
      await VaultDb.instance.restoreEntries(
        restored,
        replaceExisting: _replaceOnRestore,
      );
      _restorePassCtrl.clear();
      widget.onVaultRestored();
      if (mounted) {
        setState(() => _statusMsg = '${restored.length} akun berhasil dipulihkan dari file lokal.');
      }
    } catch (e) {
      if (mounted) {
        setState(() => _statusMsg = 'File .vault tidak valid atau passphrase salah.');
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final user = _drive.currentUser;
    return ListView(
      padding: const EdgeInsets.all(16),
      children: [
        const Text(
          'Backup & Restore Google Drive',
          style: TextStyle(fontSize: 18, fontWeight: FontWeight.w700),
        ),
        const SizedBox(height: 6),
        Text(
          'Seluruh akun dienkripsi AES-256 dengan passphrase Anda sebelum dikirim ke Google Drive.',
          style: TextStyle(fontSize: 12, color: Colors.grey[500]),
        ),
        const SizedBox(height: 16),
        Card(
          elevation: 0,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(16),
            side: BorderSide(color: Colors.grey.withValues(alpha: 0.25)),
          ),
          child: ListTile(
            leading: const Icon(Icons.cloud_outlined),
            title: Text(user != null ? 'Terhubung: ${user.email}' : 'Belum terhubung Google Drive'),
            trailing: user != null
                ? TextButton(
                    onPressed: () async {
                      await _drive.signOut();
                      if (mounted) setState(() => _backups = []);
                    },
                    child: const Text('Putuskan'),
                  )
                : FilledButton(
                    onPressed: () async {
                      await _drive.signIn();
                      await _refreshBackups();
                    },
                    child: const Text('Hubungkan'),
                  ),
          ),
        ),
        const SizedBox(height: 12),
        SegmentedButton<bool>(
          segments: const [
            ButtonSegment(value: true, label: Text('AppData Tersembunyi')),
            ButtonSegment(value: false, label: Text('Folder /LaciSandiBackup')),
          ],
          selected: {_useAppData},
          onSelectionChanged: (v) {
            setState(() => _useAppData = v.first);
            if (_drive.currentUser != null) _refreshBackups();
          },
        ),
        const SizedBox(height: 18),
        TextField(
          controller: _backupPassCtrl,
          obscureText: true,
          decoration: const InputDecoration(
            labelText: 'Passphrase Enkripsi Backup (.vault)',
            border: OutlineInputBorder(),
          ),
        ),
        const SizedBox(height: 10),
        Row(
          children: [
            Expanded(
              child: FilledButton.icon(
                style: FilledButton.styleFrom(
                  backgroundColor: const Color(0xFF0B4F6C),
                  minimumSize: const Size.fromHeight(46),
                ),
                onPressed: (_loadingDrive || user == null) ? null : _uploadToDrive,
                icon: const Icon(Icons.cloud_upload_outlined, size: 18),
                label: const Text('Upload ke Drive'),
              ),
            ),
            const SizedBox(width: 10),
            OutlinedButton.icon(
              style: OutlinedButton.styleFrom(minimumSize: const Size(0, 46)),
              onPressed: _exportLocalFile,
              icon: const Icon(Icons.download_outlined, size: 18),
              label: const Text('Ekspor Lokal'),
            ),
          ],
        ),
        const Divider(height: 32),
        const Text(
          'Restore dari Google Drive atau File Lokal',
          style: TextStyle(fontSize: 15, fontWeight: FontWeight.w700),
        ),
        const SizedBox(height: 10),
        if (_backups.isNotEmpty)
          ..._backups.map(
            (b) => RadioListTile<String>(
              value: b.id,
              groupValue: _selectedBackupId,
              onChanged: (v) => setState(() => _selectedBackupId = v),
              title: Text(b.name, style: const TextStyle(fontSize: 13)),
              subtitle: Text('${b.createdTime.toLocal()} · ${(b.sizeBytes / 1024).toStringAsFixed(1)} KB'),
            ),
          ),
        const SizedBox(height: 8),
        TextField(
          controller: _restorePassCtrl,
          obscureText: true,
          decoration: const InputDecoration(
            labelText: 'Passphrase Cadangan untuk Dekripsi',
            border: OutlineInputBorder(),
          ),
        ),
        SwitchListTile(
          contentPadding: EdgeInsets.zero,
          title: const Text('Timpa seluruh data lokal saat restore'),
          value: _replaceOnRestore,
          onChanged: (v) => setState(() => _replaceOnRestore = v),
        ),
        Row(
          children: [
            Expanded(
              child: FilledButton(
                onPressed: (_loadingDrive || _selectedBackupId == null) ? null : _restoreFromDrive,
                child: const Text('Restore dari Drive'),
              ),
            ),
            const SizedBox(width: 10),
            OutlinedButton(
              onPressed: _restoreFromLocalFile,
              child: const Text('Pilih File .vault'),
            ),
          ],
        ),
        if (_statusMsg != null) ...[
          const SizedBox(height: 14),
          Text(_statusMsg!, style: const TextStyle(fontSize: 13)),
        ],
      ],
    );
  }
}
