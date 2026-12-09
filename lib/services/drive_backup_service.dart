import 'dart:convert';

import 'package:google_sign_in/google_sign_in.dart';
import 'package:googleapis/drive/v3.dart' as drive;
import 'package:http/http.dart' as http;

class DriveBackupItem {
  final String id;
  final String name;
  final DateTime createdTime;
  final int sizeBytes;

  const DriveBackupItem({
    required this.id,
    required this.name,
    required this.createdTime,
    required this.sizeBytes,
  });
}

class _GoogleAuthClient extends http.BaseClient {
  final Map<String, String> _headers;
  final http.Client _inner = http.Client();

  _GoogleAuthClient(this._headers);

  @override
  Future<http.StreamedResponse> send(http.BaseRequest request) {
    request.headers.addAll(_headers);
    return _inner.send(request);
  }
}

class DriveBackupService {
  final GoogleSignIn _googleSignIn = GoogleSignIn(
    scopes: [
      drive.DriveApi.driveAppdataScope,
      drive.DriveApi.driveFileScope,
    ],
  );

  GoogleSignInAccount? get currentUser => _googleSignIn.currentUser;

  Future<GoogleSignInAccount?> signInSilently() {
    return _googleSignIn.signInSilently();
  }

  Future<GoogleSignInAccount?> signIn() {
    return _googleSignIn.signIn();
  }

  Future<void> signOut() async {
    await _googleSignIn.disconnect();
  }

  Future<drive.DriveApi> _getApi() async {
    final account = _googleSignIn.currentUser ?? await _googleSignIn.signIn();
    if (account == null) {
      throw StateError('Login Google dibatalkan.');
    }
    final headers = await account.authHeaders;
    return drive.DriveApi(_GoogleAuthClient(headers));
  }

  Future<String> _getOrCreateBackupFolderId(drive.DriveApi api) async {
    const folderName = 'LaciSandiBackup';
    final res = await api.files.list(
      q: "name = '$folderName' and mimeType = 'application/vnd.google-apps.folder' and trashed = false",
      spaces: 'drive',
      $fields: 'files(id, name)',
    );
    if (res.files != null && res.files!.isNotEmpty) {
      return res.files!.first.id!;
    }
    final folder = drive.File()
      ..name = folderName
      ..mimeType = 'application/vnd.google-apps.folder';
    final created = await api.files.create(folder);
    return created.id!;
  }

  Future<void> uploadEncryptedBackup({
    required String encryptedPayload,
    required bool useAppDataFolder,
  }) async {
    final api = await _getApi();
    final now = DateTime.now();
    final stamp =
        '${now.year}-${now.month.toString().padLeft(2, '0')}-${now.day.toString().padLeft(2, '0')}_${now.hour.toString().padLeft(2, '0')}${now.minute.toString().padLeft(2, '0')}';
    final fileName = 'lacisandi_$stamp.vault';

    final bytes = utf8.encode(encryptedPayload);
    final media = drive.Media(Stream.value(bytes), bytes.length);

    final meta = drive.File()..name = fileName;
    if (useAppDataFolder) {
      meta.parents = ['appDataFolder'];
    } else {
      final folderId = await _getOrCreateBackupFolderId(api);
      meta.parents = [folderId];
    }

    await api.files.create(meta, uploadMedia: media);
  }

  Future<List<DriveBackupItem>> listBackups({required bool useAppDataFolder}) async {
    final api = await _getApi();
    final spaces = useAppDataFolder ? 'appDataFolder' : 'drive';
    final query = useAppDataFolder
        ? "name contains 'lacisandi_' and trashed = false"
        : "name contains 'lacisandi_' and trashed = false";

    final result = await api.files.list(
      spaces: spaces,
      q: query,
      orderBy: 'createdTime desc',
      $fields: 'files(id, name, createdTime, size)',
    );

    final files = result.files ?? [];
    return files
        .where((f) => f.id != null && f.name != null)
        .map(
          (f) => DriveBackupItem(
            id: f.id!,
            name: f.name!,
            createdTime: f.createdTime ?? DateTime.now(),
            sizeBytes: int.tryParse(f.size ?? '0') ?? 0,
          ),
        )
        .toList();
  }

  Future<String> downloadBackup(String fileId) async {
    final api = await _getApi();
    final media = await api.files.get(
      fileId,
      downloadOptions: drive.DownloadOptions.fullMedia,
    ) as drive.Media;

    final chunks = <int>[];
    await for (final part in media.stream) {
      chunks.addAll(part);
    }
    return utf8.decode(chunks);
  }
}
