# Pertahankan kelas SQLCipher, LocalAuth, dan Google APIs saat R8 shrink aktif
-keep class net.sqlcipher.** { *; }
-keep class net.sqlcipher.database.** { *; }
-keep class androidx.biometric.** { *; }
-keep class com.google.android.gms.** { *; }
