# Barcode Pet Shop — starter project

Ini adalah proyek awal Android untuk Bliss OS 16 / Android x86.

## Fitur yang sudah disiapkan
- Form nomor barcode, nama barang, dan jumlah cetak.
- Pemindaian daftar perangkat USB melalui Android USB Host API.
- Pemilihan perangkat USB dari daftar.
- Permintaan izin USB Android.
- Antarmuka dasar untuk pengembangan lebih lanjut.

## Penting: status cetak
Versi 0.1.0 **belum mengirim perintah PPLB dan belum siap mencetak**. USB device detection saja belum membuktikan bahwa printer menerima data. Sebelum mengaktifkan cetak, perlu mengetahui USB interface, endpoint bulk OUT, VID/PID printer, dan menguji bahasa PPLB/format label secara fisik.

## Konfigurasi label sasaran
- Printer: Argox CP-2140
- Language: PPLB
- Page: 108 × 16 mm
- 3 kolom, label 33.8 × 16 mm
- Horizontal gap: 2 mm
- Code 128 (target)

## Build APK
1. Buka folder ini dengan Android Studio versi yang mendukung Android Gradle Plugin 8.7.3.
2. Gunakan JDK 17 atau 21 dan Android SDK Platform 35.
3. Tunggu Gradle Sync.
4. Pilih Build > Build Bundle(s) / APK(s) > Build APK(s).
5. Pasang APK hasil build pada Bliss OS 16.

Jika Bliss OS tidak dapat menjalankan aplikasi hasil build, uji dahulu di perangkat Android biasa dan periksa dukungan USB Host pada Bliss OS.

## Catatan kompatibilitas
USB host pada Bliss OS, izin USB, interface printer, serta endpoint komunikasi perlu diuji pada komputer kasir yang sebenarnya. Jangan menganggap printer siap cetak hanya karena muncul dalam daftar USB.

## Membuat APK tanpa Android Studio (GitHub Actions)
1. Buat repository GitHub baru dan unggah seluruh isi folder proyek ini (termasuk folder `.github`).
2. Buka tab **Actions** pada repository.
3. Pilih workflow **Build Barcode Pet Shop APK**. Jika diminta, aktifkan workflow.
4. Tekan **Run workflow** (atau tunggu build otomatis setelah push ke branch `main`).
5. Setelah status build hijau, buka hasil run dan unduh artifact **BarcodePetShop-debug-APK**.
6. Ekstrak ZIP artifact untuk mendapatkan `app-debug.apk`, lalu pindahkan ke Bliss OS dan instal.

Catatan: APK dari workflow ini masih merupakan APK starter untuk uji antarmuka/deteksi USB. Fitur cetak PPLB belum diimplementasikan dan belum boleh dianggap siap produksi.
