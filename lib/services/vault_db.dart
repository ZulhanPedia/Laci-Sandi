import 'dart:convert';
import 'dart:math';

import 'package:cryptography/cryptography.dart';
import 'package:flutter_secure_storage/flutter_secure_storage.dart';
import 'package:path/path.dart' as p;
import 'package:path_provider/path_provider.dart';
import 'package:sqflite_sqlcipher/sqflite.dart';

import '../models/vault_entry.dart';

class SecuritySettings {
  final bool isConfigured;
  final bool biometricEnabled;

  const SecuritySettings({
    required this.isConfigured,
    required this.biometricEnabled,
  });
}

class VaultDb {
  VaultDb._();
  static final VaultDb instance = VaultDb._();

  static const _dbName = 'lacisandi_vault.db';
  static const _dbVersion = 1;
  static const _keyAlias = 'lacisandi_sqlcipher_key_v1';
  static const _pinHashAlias = 'lacisandi_pin_hash_v1';
  static const _pinSaltAlias = 'lacisandi_pin_salt_v1';
  static const _bioAlias = 'lacisandi_bio_enabled_v1';

  final FlutterSecureStorage _secureStorage = const FlutterSecureStorage(
    aOptions: AndroidOptions(encryptedSharedPreferences: true),
  );

  Database? _db;

  Future<String> _getOrCreateDbPassword() async {
    var existing = await _secureStorage.read(key: _keyAlias);
    if (existing != null && existing.isNotEmpty) {
      return existing;
    }
    final rng = Random.secure();
    final bytes = List<int>.generate(32, (_) => rng.nextInt(256));
    final generated = base64UrlEncode(bytes);
    await _secureStorage.write(key: _keyAlias, value: generated);
    return generated;
  }

  Future<Database> get database async {
    if (_db != null && _db!.isOpen) return _db!;
    final dir = await getApplicationDocumentsDirectory();
    final dbPath = p.join(dir.path, _dbName);
    final password = await _getOrCreateDbPassword();

    _db = await openDatabase(
      dbPath,
      password: password,
      version: _dbVersion,
      onCreate: (db, version) async {
        await db.execute('''
          CREATE TABLE entries (
            id TEXT PRIMARY KEY,
            app_name TEXT NOT NULL,
            app_url TEXT,
            group_key TEXT NOT NULL,
            username TEXT NOT NULL,
            password TEXT NOT NULL,
            notes TEXT,
            created_at TEXT NOT NULL,
            updated_at TEXT NOT NULL
          )
        ''');
        await db.execute(
          'CREATE INDEX idx_entries_group_key ON entries (group_key)',
        );
      },
      onUpgrade: (db, oldVersion, newVersion) async {
        // Tambahkan migrasi skema di sini setiap kali _dbVersion dinaikkan
      },
    );
    return _db!;
  }

  Future<SecuritySettings> getSecuritySettings() async {
    final hash = await _secureStorage.read(key: _pinHashAlias);
    final bioStr = await _secureStorage.read(key: _bioAlias);
    return SecuritySettings(
      isConfigured: hash != null && hash.isNotEmpty,
      biometricEnabled: bioStr != 'false',
    );
  }

  Future<String> _hashPin(String pin, String salt) async {
    final digest = await Sha256().hash(utf8.encode('$salt:$pin'));
    return base64Encode(digest.bytes);
  }

  Future<void> saveInitialSecurity({
    required String pin,
    required bool biometricEnabled,
  }) async {
    final rng = Random.secure();
    final salt = base64UrlEncode(List<int>.generate(16, (_) => rng.nextInt(256)));
    final hash = await _hashPin(pin, salt);
    await _secureStorage.write(key: _pinSaltAlias, value: salt);
    await _secureStorage.write(key: _pinHashAlias, value: hash);
    await _secureStorage.write(
      key: _bioAlias,
      value: biometricEnabled ? 'true' : 'false',
    );
  }

  Future<bool> verifyPin(String pin) async {
    final salt = await _secureStorage.read(key: _pinSaltAlias);
    final expectedHash = await _secureStorage.read(key: _pinHashAlias);
    if (salt == null || expectedHash == null) return false;
    final actualHash = await _hashPin(pin, salt);
    return actualHash == expectedHash;
  }

  Future<List<VaultEntry>> getAllEntries() async {
    final db = await database;
    final rows = await db.query('entries', orderBy: 'updated_at DESC');
    return rows.map(VaultEntry.fromMap).toList();
  }

  Future<void> upsertEntry(VaultEntry entry) async {
    final db = await database;
    await db.insert(
      'entries',
      entry.toMap(),
      conflictAlgorithm: ConflictAlgorithm.replace,
    );
  }

  Future<void> deleteEntry(String id) async {
    final db = await database;
    await db.delete('entries', where: 'id = ?', whereArgs: [id]);
  }

  Future<void> restoreEntries(
    List<VaultEntry> imported, {
    required bool replaceExisting,
  }) async {
    final db = await database;
    await db.transaction((txn) async {
      if (replaceExisting) {
        await txn.delete('entries');
      }
      for (final entry in imported) {
        await txn.insert(
          'entries',
          entry.toMap(),
          conflictAlgorithm: replaceExisting
              ? ConflictAlgorithm.replace
              : ConflictAlgorithm.ignore,
        );
      }
    });
  }
}
