# Kas & Iuran RT/RW  (Android Kotlin + backend Node.js)

Package / applicationId: **id.tugasakhirandi.com**

Tidak lagi memakai Firebase, jadi **tidak perlu google-services.json**.
Aplikasi Android berbicara ke server Node.js di komputer Anda lewat kabel USB.

## A. Siapkan server (sekali saja)
1. Install **Node.js LTS** dari https://nodejs.org (pilih versi 18 atau lebih baru).
2. Buka folder `backend`.
3. Colok HP lewat USB, aktifkan **Debugging USB** (Opsi pengembang), izinkan di HP.
4. Klik dua kali **`start.bat`**. Pertama kali ia menjalankan `npm install` otomatis, lalu
   menjalankan `adb reverse` (menghubungkan HP ke server lewat kabel USB), lalu menyalakan server.
   **Jangan tutup jendelanya selama aplikasi dipakai.**

> Setiap HP dicabut-colok, jalankan `start.bat` lagi (atau cukup `adb reverse tcp:3000 tcp:3000`).

## B. Jalankan aplikasi di HP
1. Android Studio: **File > Open** dan pilih folder ini (yang berisi `settings.gradle.kts`).
2. Tunggu **Gradle Sync** selesai. Setelah itu konfigurasi **app** dan nama HP muncul di toolbar.
3. Klik tombol hijau **Run**. Aplikasi terpasang dan terbuka otomatis di HP.

Tanpa kabel (Wi-Fi): di layar login ketuk **Atur alamat server**, isi `http://IP-KOMPUTER:3000`
(HP dan komputer harus satu Wi-Fi, dan firewall Windows mengizinkan port 3000).

## C. Pemakaian
- Daftar akun **RT** dengan kode `RTRW2026` (ubah di `backend/.env`, variabel `KODE_RT`).
- Alur RT: Iuran Warga > + > Kelola jenis iuran, lalu Data Warga (isi No. KK sama untuk satu keluarga,
  email kepala keluarga = email login warga), lalu Iuran Warga > + > Buat tagihan.
- Tagihan dibuat **per keluarga** (bukan per orang). Warga dalam satu KK melihat tagihan yang sama.
- Daftar akun **Warga** dengan email yang sama seperti di Data Warga.

## D. Virtual Account & QRIS (opsional, butuh akun Midtrans)
Tanpa langkah ini, menu VA/QRIS tetap tampil tetapi memberi pesan "belum dikonfigurasi". Tidak ada QR palsu.
1. Daftar gratis di https://dashboard.sandbox.midtrans.com, ambil **Server Key** (Settings > Access Keys).
2. Di folder `backend`, salin `.env.example` menjadi `.env`, isi `MIDTRANS_SERVER_KEY=...`.
3. Restart `start.bat`.
Status pembayaran dicek otomatis oleh aplikasi tiap beberapa detik. Webhook Midtrans butuh URL publik
(mis. ngrok) dan bersifat opsional. Mode sandbox hanya untuk uji coba, uang tidak sungguhan.

## E. Keamanan
- Hak akses RT/Warga dipaksa di server (token JWT, peran dicek di tiap endpoint), bukan hanya disembunyikan di layar.
- Password disimpan ter-hash (bcrypt). Kunci Midtrans hanya ada di server (`.env`), tidak pernah di APK.
- Aplikasi memakai HTTP tanpa enkripsi karena server berjalan lokal. Untuk dipakai sungguhan di internet,
  pasang server di hosting dengan HTTPS.
