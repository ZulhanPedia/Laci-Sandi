import 'dart:math';

class VaultEntry {
  final String id;
  final String appName;
  final String? appUrl;
  final String groupKey;
  final String username;
  final String password;
  final String? notes;
  final DateTime createdAt;
  final DateTime updatedAt;

  const VaultEntry({
    required this.id,
    required this.appName,
    this.appUrl,
    required this.groupKey,
    required this.username,
    required this.password,
    this.notes,
    required this.createdAt,
    required this.updatedAt,
  });

  VaultEntry copyWith({
    String? id,
    String? appName,
    String? appUrl,
    String? groupKey,
    String? username,
    String? password,
    String? notes,
    DateTime? createdAt,
    DateTime? updatedAt,
  }) {
    return VaultEntry(
      id: id ?? this.id,
      appName: appName ?? this.appName,
      appUrl: appUrl ?? this.appUrl,
      groupKey: groupKey ?? this.groupKey,
      username: username ?? this.username,
      password: password ?? this.password,
      notes: notes ?? this.notes,
      createdAt: createdAt ?? this.createdAt,
      updatedAt: updatedAt ?? this.updatedAt,
    );
  }

  Map<String, dynamic> toMap() {
    return {
      'id': id,
      'app_name': appName,
      'app_url': appUrl,
      'group_key': groupKey,
      'username': username,
      'password': password,
      'notes': notes,
      'created_at': createdAt.toIso8601String(),
      'updated_at': updatedAt.toIso8601String(),
    };
  }

  factory VaultEntry.fromMap(Map<String, dynamic> map) {
    return VaultEntry(
      id: map['id'] as String,
      appName: map['app_name'] as String,
      appUrl: map['app_url'] as String?,
      groupKey: map['group_key'] as String,
      username: map['username'] as String,
      password: map['password'] as String,
      notes: map['notes'] as String?,
      createdAt: DateTime.tryParse(map['created_at'] as String? ?? '') ?? DateTime.now(),
      updatedAt: DateTime.tryParse(map['updated_at'] as String? ?? '') ?? DateTime.now(),
    );
  }
}

class AppGroup {
  final String groupKey;
  final String displayName;
  final String? primaryUrl;
  final List<VaultEntry> entries;
  final DateTime lastUpdated;

  const AppGroup({
    required this.groupKey,
    required this.displayName,
    this.primaryUrl,
    required this.entries,
    required this.lastUpdated,
  });
}

class NormalizedAppInfo {
  final String groupKey;
  final String displayName;
  final String? cleanUrl;

  const NormalizedAppInfo({
    required this.groupKey,
    required this.displayName,
    this.cleanUrl,
  });
}

const Map<String, Map<String, String>> _knownBrands = {
  'instagram': {'displayName': 'Instagram', 'url': 'instagram.com'},
  'ig': {'displayName': 'Instagram', 'url': 'instagram.com'},
  'google': {'displayName': 'Google', 'url': 'accounts.google.com'},
  'gmail': {'displayName': 'Google', 'url': 'mail.google.com'},
  'github': {'displayName': 'GitHub', 'url': 'github.com'},
  'shopee': {'displayName': 'Shopee', 'url': 'shopee.co.id'},
  'tokopedia': {'displayName': 'Tokopedia', 'url': 'tokopedia.com'},
  'bca': {'displayName': 'BCA Mobile', 'url': 'klikbca.com'},
  'klikbca': {'displayName': 'BCA Mobile', 'url': 'klikbca.com'},
  'mandiri': {'displayName': 'Livin Mandiri', 'url': 'bankmandiri.co.id'},
  'spotify': {'displayName': 'Spotify', 'url': 'spotify.com'},
  'netflix': {'displayName': 'Netflix', 'url': 'netflix.com'},
  'tiktok': {'displayName': 'TikTok', 'url': 'tiktok.com'},
  'facebook': {'displayName': 'Facebook', 'url': 'facebook.com'},
  'x': {'displayName': 'X / Twitter', 'url': 'x.com'},
  'twitter': {'displayName': 'X / Twitter', 'url': 'x.com'},
};

NormalizedAppInfo normalizeAppKey(String rawInput) {
  final trimmed = rawInput.trim();
  if (trimmed.isEmpty) {
    return const NormalizedAppInfo(groupKey: 'lainnya', displayName: 'Tanpa Nama');
  }

  var cleaned = trimmed.toLowerCase();
  cleaned = cleaned.replaceFirst(RegExp(r'^https?://'), '');
  cleaned = cleaned.replaceFirst(RegExp(r'^www\.'), '');
  cleaned = cleaned.replaceFirst(RegExp(r'^accounts\.'), '');
  cleaned = cleaned.replaceFirst(RegExp(r'^mail\.'), '');
  cleaned = cleaned.replaceFirst(RegExp(r'^m\.'), '');
  cleaned = cleaned.split('/').first.split('?').first;

  final baseToken = cleaned
      .replaceFirst(RegExp(r'\.(co\.id|com|net|org|id|io|app|dev|tv|me)$'), '')
      .replaceAll(RegExp(r'[^a-z0-9]'), '');

  final key = baseToken.isNotEmpty
      ? baseToken
      : cleaned.replaceAll(RegExp(r'[^a-z0-9]'), '');
  final safeKey = key.isNotEmpty ? key : 'lainnya';

  final known = _knownBrands[safeKey];
  if (known != null) {
    final name = known['displayName']!;
    return NormalizedAppInfo(
      groupKey: name.toLowerCase().replaceAll(RegExp(r'[^a-z0-9]'), ''),
      displayName: name,
      cleanUrl: cleaned.contains('.') ? cleaned : known['url'],
    );
  }

  final display = trimmed
      .replaceFirst(RegExp(r'^https?://(www\.)?', caseSensitive: false), '')
      .split('/')
      .first
      .replaceFirst(RegExp(r'\.(co\.id|com|net|org|id|io|app|dev)$', caseSensitive: false), '')
      .trim();

  final titleCased = display.isNotEmpty
      ? '${display[0].toUpperCase()}${display.substring(1)}'
      : trimmed;

  return NormalizedAppInfo(
    groupKey: safeKey,
    displayName: titleCased,
    cleanUrl: cleaned.contains('.') ? cleaned : null,
  );
}

List<AppGroup> groupVaultEntries(List<VaultEntry> entries) {
  final map = <String, List<VaultEntry>>{};
  for (final entry in entries) {
    map.putIfAbsent(entry.groupKey, () => []).add(entry);
  }

  final groups = map.entries.map((item) {
    final list = List<VaultEntry>.from(item.value)
      ..sort((a, b) => b.updatedAt.compareTo(a.updatedAt));
    String? url;
    for (final e in list) {
      if (e.appUrl != null && e.appUrl!.isNotEmpty) {
        url = e.appUrl;
        break;
      }
    }
    return AppGroup(
      groupKey: item.key,
      displayName: list.first.appName,
      primaryUrl: url,
      entries: list,
      lastUpdated: list.first.updatedAt,
    );
  }).toList();

  groups.sort((a, b) {
    if (a.entries.length != b.entries.length) {
      return b.entries.length.compareTo(a.entries.length);
    }
    return a.displayName.toLowerCase().compareTo(b.displayName.toLowerCase());
  });

  return groups;
}

String evaluatePasswordStrength(String password) {
  var score = 0;
  if (password.length >= 8) score++;
  if (password.length >= 12) score++;
  if (RegExp(r'[A-Z]').hasMatch(password) && RegExp(r'[a-z]').hasMatch(password)) score++;
  if (RegExp(r'\d').hasMatch(password)) score++;
  if (RegExp(r'[^A-Za-z0-9]').hasMatch(password)) score++;
  if (score <= 2) return 'Lemah';
  if (score <= 3) return 'Sedang';
  return 'Kuat';
}

String generateSecurePassword({
  int length = 16,
  bool includeUppercase = true,
  bool includeNumbers = true,
  bool includeSymbols = true,
}) {
  const lower = 'abcdefghijkmnopqrstuvwxyz';
  const upper = 'ABCDEFGHJKLMNPQRSTUVWXYZ';
  const nums = '23456789';
  const syms = '!@#\$%^&*-_+=';

  final rng = Random.secure();
  var charset = lower;
  final chars = <String>[lower[rng.nextInt(lower.length)]];

  if (includeUppercase) {
    charset += upper;
    chars.add(upper[rng.nextInt(upper.length)]);
  }
  if (includeNumbers) {
    charset += nums;
    chars.add(nums[rng.nextInt(nums.length)]);
  }
  if (includeSymbols) {
    charset += syms;
    chars.add(syms[rng.nextInt(syms.length)]);
  }

  while (chars.length < length) {
    chars.add(charset[rng.nextInt(charset.length)]);
  }

  chars.shuffle(rng);
  return chars.join();
}
