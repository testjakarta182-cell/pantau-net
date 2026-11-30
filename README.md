# NetPantau — Aplikasi Pemantau Jaringan Android

Fitur:
1. **Status**: jenis koneksi (WiFi/Seluler), status internet, nama WiFi (SSID), kekuatan sinyal (dBm & %), kecepatan link, frekuensi & channel, IP lokal, gateway, DNS, IP publik, serta grafik bandwidth download/upload real-time 60 detik.
2. **Speed**: tes ping, download, dan upload (server Cloudflare), lengkap dengan riwayat tes.
3. **Perangkat**: memindai semua IP yang terhubung ke WiFi yang sama, dengan hostname, jenis perangkat (tebakan dari port), port terbuka, latensi, dan MAC (jika diizinkan Android). Daftarnya bisa dibagikan ke WhatsApp dan aplikasi lain.
4. **Topologi**: peta jaringan Internet → Router → semua perangkat. Bisa di-zoom (cubit), digeser, dan setiap node bisa diketuk untuk melihat detailnya.

Persyaratan: Android 7.0 ke atas.

---

## Cara A — Bikin APK lewat GitHub (tanpa install apa pun)
1. Buat akun di github.com, lalu klik **New repository** (misalnya diberi nama `NetPantau`).
2. Klik **uploading an existing file**, lalu seret **semua isi** folder NetPantau ini (termasuk folder `.github`), kemudian klik **Commit**.
   - Kalau folder `.github` tidak ikut terunggah, buat file baru bernama `.github/workflows/build-apk.yml` lalu salin isinya dari proyek ini.
3. Buka tab **Actions** dan tunggu proses "Build APK" sampai muncul centang hijau (±5 menit).
4. Klik proses tersebut, lalu unduh **NetPantau-APK** di bagian *Artifacts*. Ekstrak file ZIP-nya untuk mendapatkan `app-debug.apk`.
5. Kirim APK ke HP, lalu pasang (izinkan "Instal dari sumber tidak dikenal").

## Cara B — Pakai Android Studio
1. Install Android Studio (gratis) dari developer.android.com/studio.
2. Pilih **File → Open**, lalu pilih folder `NetPantau`. Tunggu sampai proses Gradle sync selesai.
3. Sambungkan HP (aktifkan USB debugging), lalu klik ▶ **Run**.
   Atau pilih **Build → Build APK(s)** untuk menghasilkan file APK.

---

## Catatan penting
- Saat aplikasi pertama kali dibuka, **izinkan akses Lokasi** dan **nyalakan GPS**. Android mewajibkan ini untuk menampilkan nama WiFi (SSID). Aplikasi ini tidak melacak lokasi Kakak.
- Android 10 ke atas memblokir pembacaan alamat MAC perangkat lain, jadi kolom MAC biasanya kosong. IP, hostname, dan jenis perangkat tetap tampil.
- Pemindaian dibatasi ke 254 alamat (/24) supaya cepat, yaitu sekitar 10–20 detik.
- Perangkat yang memblokir semua koneksi (misalnya HP yang layarnya mati) kadang tidak terdeteksi. Coba pindai ulang.
- Gunakan fitur pemindaian hanya di jaringan milik sendiri atau jaringan yang Kakak kelola.
- Satu kali tes kecepatan memakai kuota sekitar 50–200 MB, tergantung kecepatan internet.

## Struktur kode
```
app/src/main/java/com/ivana/netpantau/
  MainActivity.kt      → tema & navigasi 4 tab
  NetViewModel.kt      → pusat data (status, bandwidth, speed test, scan)
  NetInfo.kt           → membaca info WiFi/IP/gateway/DNS
  SpeedTester.kt       → tes ping/download/upload
  LanScanner.kt        → pemindai IP + tebakan jenis perangkat
  ui/DashboardScreen.kt, SpeedScreen.kt, DevicesScreen.kt, TopologyScreen.kt
```
