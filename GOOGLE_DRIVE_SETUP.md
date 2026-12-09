# Panduan Setup Google Drive OAuth (Adaptasi Cara Swift Backup)

Supaya tombol **Hubungkan Google Drive** bisa langsung dipakai siapa saja tanpa error (kode 10 / 12500), **developer hanya perlu melakukan 3 tahap ini 1 kali saja** — pengguna akhir tidak perlu mengatur apa-apa.

---

## Tahap 1 — Pastikan Keystore Permanen & Ambil SHA-1 (di Termux)

Jika Anda belum membuat keystore permanen, buat di Termux (simpan file `.jks` di folder aman, jangan sampai hilang):

```bash
pkg install openjdk-17 -y
keytool -genkey -v -keystore ~/lacisandi-release.jks -keyalg RSA -keysize 2048 -validity 10000 -alias lacisandi
```

Lihat sidik jari **SHA-1** dari keystore tersebut (simpan hasilnya untuk Tahap 3):

```bash
keytool -list -v -keystore ~/lacisandi-release.jks -alias lacisandi | grep SHA1
```

Pasang 4 Secrets berikut di GitHub Repo **Settings → Secrets and variables → Actions**:
1. `KEYSTORE_BASE64`: hasil dari `base64 -w 0 ~/lacisandi-release.jks`
2. `KEYSTORE_PASSWORD`: password keystore Anda
3. `KEY_ALIAS`: `lacisandi`
4. `KEY_PASSWORD`: password key Anda

---

## Tahap 2 — Aktifkan Google Drive API & OAuth Consent Screen

1. Buka [Google Cloud Console](https://console.cloud.google.com/) dan buat **1 Project baru** (misal: `LaciSandi`).
2. Masuk ke **APIs & Services → Library**, cari **Google Drive API**, lalu klik **Enable**.
3. Masuk ke **Google Auth Platform / OAuth consent screen**:
   - Pilih **External** → isi nama aplikasi (`LaciSandi`), email dukungan, dan email developer.
   - Pada bagian **Scopes**, klik **Add or remove scopes** lalu tambahkan **hanya**:
     `https://www.googleapis.com/auth/drive.file`
   - Pada tahap **Testing**: tambahkan email penguji di **Test users** (untuk uji coba awal).
   - Jika ingin **dibagikan ke siapa saja**, klik **Publish App** (dan ajukan **Verification** menggunakan file `PRIVACY_POLICY.md` agar tidak muncul peringatan *"Unverified App"*).

---

## Tahap 3 — Buat OAuth 2.0 Client ID (Android)

1. Masuk ke **Google Auth Platform → Clients** (atau **Credentials → Create Credentials → OAuth client ID**).
2. Pilih Application type: **Android**.
3. Isi:
   - **Name**: `LaciSandi Android Release`
   - **Package name**: `com.zulhanpedia.lacisandi`
   - **SHA-1 certificate fingerprint**: tempel hasil `SHA1` dari Tahap 1.
4. Klik **Create**. (Tidak perlu menaruh `google-services.json` ke project; Google Play Services otomatis mencocokkan `packageName + SHA-1` dari APK yang sudah ditandatangani keystore Anda).
