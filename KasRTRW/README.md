# Kas RT/RW - Android Offline

Aplikasi Android untuk demo pencatatan kas, warga, iuran, pengumuman, dan laporan RT/RW.

## Versi 3.0

- Pendaftaran warga baru dengan NIK, KK, alamat, dan persetujuan RT.
- Pemulihan password berbasis email pada akun lokal.
- Komunitas pesan internal RT dan warga.
- Jadwal siskamling, kerja bakti, dan kegiatan Agustusan beserta konfirmasi hadir/ganti hari.
- Grafik kehadiran dan pengajuan ganti hari pada dashboard.
- Lampiran bukti transfer untuk verifikasi oleh RT.

## Jalankan

1. Buka folder `KasRTRW` di Android Studio.
2. Tunggu Gradle Sync selesai.
3. Hubungkan HP atau mulai emulator, lalu tekan **Run**.
4. Di aplikasi, pilih **Daftar**, buat akun lokal, lalu masuk.

Tidak perlu Node.js, server, kabel USB untuk server, internet, atau akun pembayaran online. Aplikasi dan fitur pencatatan berjalan tanpa koneksi internet.

## Data dan batasan demo

- Data disimpan dalam database lokal pada perangkat yang menjalankan aplikasi.
- Data tidak dibagikan atau disinkronkan ke HP lain. Menghapus aplikasi atau data aplikasi akan menghapus data lokal.
- Untuk mencoba fitur RT, buat akun RT dengan kode demo `RTRW2026`, lalu tambahkan warga, jenis iuran, dan tagihan.
- Pembayaran pada demo dicatat tunai oleh akun RT. Virtual Account dan QRIS tidak tersedia dalam mode offline.
- Warga di perangkat berbeda tidak dapat melihat data perangkat RT tanpa server atau mekanisme sinkronisasi; gunakan satu perangkat untuk demo alur lengkap.

## Build APK

Di Android Studio pilih **Build > Build Bundle(s) / APK(s) > Build APK(s)**, atau jalankan:

```sh
./gradlew assembleRelease
```
