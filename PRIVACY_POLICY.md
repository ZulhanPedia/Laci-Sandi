# Kebijakan Privasi LaciSandi

**LaciSandi** adalah pengelola sandi offline-first untuk Android.

## 1. Penyimpanan Data Lokal
Seluruh nama akun, username, sandi, dan catatan Anda disimpan secara lokal di perangkat Anda dan dienkripsi menggunakan Android Keystore serta AES-256-GCM. Pengembang tidak memiliki server dan tidak pernah mengumpulkan, melihat, atau menjual data sandi Anda.

## 2. Penggunaan Google Drive (Opsional)
Fitur cadangan Google Drive menggunakan izin terbatas `https://www.googleapis.com/auth/drive.file`:
- LaciSandi **hanya** membuat dan mengakses folder `LaciSandiBackup` beserta file `.vault` buatan LaciSandi sendiri.
- LaciSandi **tidak dapat** membaca, mengubah, atau menghapus file Google Drive Anda yang lain.
- Seluruh data di dalam file `.vault` sudah dienkripsi terlebih dahulu di HP Anda menggunakan PIN atau sandi khusus sebelum diunggah.

## 3. Kontak Pengembang
Untuk pertanyaan privasi atau dukungan, hubungi pengembang melalui repositori resmi:
https://github.com/ZulhanPedia/Laci-Sandi
