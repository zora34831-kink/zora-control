# ZORA CONTROL

Aplikasi Android untuk mengelola perangkat yang dipasangkan secara transparan dan atas persetujuan pemilik perangkat.

## Tahap awal
- Dashboard ZORA CONTROL dengan tema gelap navy dan aksen cyan.
- Pembuatan PIN 6 digit dan penggantian PIN dengan verifikasi PIN lama.
- PIN disimpan sebagai hash dengan salt lokal; PIN mentah tidak disimpan.
- Sesi kunci di dalam aplikasi, dengan pembukaan menggunakan PIN.
- Pemutaran nada lokal, senter, dan flash berkedip singkat.
- GitHub Actions menghasilkan APK debug.

## Batasan versi awal
Perintah di atas berjalan pada perangkat tempat aplikasi dipasang. Dashboard belum terhubung ke perangkat lain. Pairing ZORA AGENT, Firebase, sinkronisasi perintah, lokasi dengan izin pemilik, dan riwayat jarak jauh adalah tahap integrasi berikutnya.

Sesi kunci awal adalah kunci di dalam aplikasi, bukan penguncian sistem Android. Aplikasi tidak menonaktifkan tombol darurat atau membuat perangkat tidak dapat dipulihkan. Pengelolaan kiosk penuh memerlukan enrollment Android Device Owner resmi dan prosedur pemulihan yang diketahui pemilik perangkat.

## Build
GitHub Actions workflow **ZORA CONTROL APK** menjalankan gradle :app:assembleDebug dan mengunggah app-debug.apk sebagai artifact bernama ZORA-CONTROL-APK.
