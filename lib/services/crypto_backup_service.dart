import 'dart:convert';
import 'dart:math';

import 'package:cryptography/cryptography.dart';

import '../models/vault_entry.dart';

class CryptoBackupService {
  static const _formatTag = 'LACISANDI_VAULT_AES256_V1';

  final Pbkdf2 _pbkdf2 = Pbkdf2(
    macAlgorithm: Hmac.sha256(),
    iterations: 100000,
    bits: 256,
  );
  final AesGcm _aesGcm = AesGcm.with256bits();

  Future<String> encryptEntries(List<VaultEntry> entries, String passphrase) async {
    final rng = Random.secure();
    final salt = List<int>.generate(16, (_) => rng.nextInt(256));
    final nonce = _aesGcm.newNonce();

    final secretKey = await _pbkdf2.deriveKeyFromPassword(
      password: passphrase,
      nonce: salt,
    );

    final payloadJson = jsonEncode({
      'version': 1,
      'exportedAt': DateTime.now().toIso8601String(),
      'entries': entries.map((e) => e.toMap()).toList(),
    });

    final secretBox = await _aesGcm.encrypt(
      utf8.encode(payloadJson),
      secretKey: secretKey,
      nonce: nonce,
    );

    return jsonEncode({
      'format': _formatTag,
      'salt': base64Encode(salt),
      'nonce': base64Encode(secretBox.nonce),
      'mac': base64Encode(secretBox.mac.bytes),
      'data': base64Encode(secretBox.cipherText),
    });
  }

  Future<List<VaultEntry>> decryptEntries(String rawPayload, String passphrase) async {
    final decoded = jsonDecode(rawPayload) as Map<String, dynamic>;
    if (decoded['format'] != _formatTag) {
      throw const FormatException('Format file .vault tidak dikenali.');
    }

    final salt = base64Decode(decoded['salt'] as String);
    final nonce = base64Decode(decoded['nonce'] as String);
    final macBytes = base64Decode(decoded['mac'] as String);
    final cipherText = base64Decode(decoded['data'] as String);

    final secretKey = await _pbkdf2.deriveKeyFromPassword(
      password: passphrase,
      nonce: salt,
    );

    final secretBox = SecretBox(
      cipherText,
      nonce: nonce,
      mac: Mac(macBytes),
    );

    final clearBytes = await _aesGcm.decrypt(secretBox, secretKey: secretKey);
    final json = jsonDecode(utf8.decode(clearBytes)) as Map<String, dynamic>;
    final list = json['entries'] as List<dynamic>;
    return list
        .map((item) => VaultEntry.fromMap(item as Map<String, dynamic>))
        .toList();
  }
}
