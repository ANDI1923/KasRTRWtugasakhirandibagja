# Kas RT/RW - Android Offline

Aplikasi Android untuk demo pencatatan kas, warga, iuran, pengumuman, dan laporan RT/RW.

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
- Akun warga dapat mengirim foto bukti pembayaran dari kamera atau galeri; akun RT meninjau dan menyetujui/menolak bukti di menu **Bukti Pembayaran**.
- Akun RT dapat melampirkan foto nota pembelian saat mencatat transaksi. Foto tersimpan secara lokal bersama transaksi.
- Pengingat iuran dan pemeriksaan bukti memakai notifikasi lokal perangkat. Izinkan notifikasi saat diminta.
- Tema terang/gelap dapat diubah dari menu **Pengaturan**; navigasi, daftar, dan formulir memakai animasi ringan.
- Pembayaran VA/QRIS, notifikasi antarperangkat, dan sinkronisasi akun tidak tersedia tanpa backend. Warga di perangkat berbeda tidak dapat melihat data RT; gunakan satu perangkat untuk demo alur lengkap.

## Build APK

Di Android Studio pilih **Build > Build Bundle(s) / APK(s) > Build APK(s)**, atau jalankan:

```sh
./gradlew assembleRelease
```
