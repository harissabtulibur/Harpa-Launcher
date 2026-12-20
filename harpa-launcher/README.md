# Harpa Launcher

Launcher Android ringan dan cepat dengan integrasi **Unified Search**, **File Search (Room + MediaStore)**, **System Setting Activity (48 mapping Intent)**, **Notification Badge hijau**, **Custom Keyword → Ikon**, **Clock & Dock Draggable**, dan **Backup/Restore JSON**.

- **Nama Aplikasi:** Harpa Launcher
- **Versi:** 1.0.3 (4)
- **Author:** harissabtulibur
- **Min SDK:** Android 9.0 (API 28)
- **Target SDK:** Android 14 (API 34)
- **Teknologi:** Kotlin, XML (ViewBinding), RecyclerView, ViewPager2, Room Database, DataStore Preferences, Kotlin Coroutines

---

## Fitur Utama

### 1. Home Screen Ringan & Kustomisasi
- **Grid Desktop:** Pilihan `4x4`, `5x5`, `6x5`, `6x6`, `6x7`, indikator halaman titik di atas Dock, Search Bar pill di atas atau bawah layar.
- **Jam & Tanggal Draggable:** Geser bebas posisi jam/tanggal di Home Screen; tekan-tahan untuk resize ukuran individual; tombol reset posisi tersedia di Settings.
- **Dock Dinamis (hingga 7 ikon):** Ukuran ikon otomatis menyesuaikan jumlah slot, bisa **drag-and-drop** untuk mengurutkan ulang, serta pin/unpin langsung.
- **App Drawer Cepat:** Gesture swipe up (tanpa animasi berat), background blur/transparan/putih/hitam, Tab `[APPS] [WIDGETS] [SEARCH]`.
- **Notification Badge Hijau:** Lingkaran hijau berisi angka notifikasi yang belum dibuka; otomatis hilang ketika aplikasi dibuka (toggle tersedia di Settings).
- **Menu Home & Aplikasi:**
  - Area kosong Home: HUD Radial (tahan lalu geser) — `[Wallpaper]`, `[Widgets]`, `[Settings]`, `[Quick Actions]`, `[Search]`, `[My Apps]`
  - Popup **My Apps**: Posisi bisa diatur agar terjangkau ibu jari (`Bawah` / `Agak Bawah` / `Tengah`)
  - Ikon Aplikasi: `[Buka]`, `[Split Screen]`, `[Info Aplikasi]`, `[Uninstall]`, `[Tambah ke Home]`, `[Pin/Unpin Dock]`, `[Sembunyikan]`

### 2. Unified Search + Custom Keyword → Ikon
Filter Chip: `[Semua] [Apps] [Files] [Images] [Video] [Docs] [Audio] [Settings] [Contacts] [Activities]`

- **Quick Actions:** App Drawer, Lock Screen, Expand Notifications, Expand Quick Settings, Recent Apps, Screenshot, Toggle WiFi, Toggle Bluetooth, Toggle Flashlight, Open Camera.
- **Installed App & Activity Launcher:** Membuka aplikasi normal atau **Split Screen**, daftar seluruh activity lengkap dengan nama paket & kelas (`Luncurkan Aktifitas` / `Buat Pintasan ke Home`).
- **Custom Kata → Ikon (Settings):** Tambahkan kata kunci baru (misalnya `chatgpt`, `discord`, dll.) dan hubungkan ke aplikasi terpasang + template URL opsional tanpa perlu ubah kode.
- **Auto-Index Otomatis:** Begitu izin media/penyimpanan atau kontak diberikan pertama kali, proses indexing file & kontak berjalan otomatis di background dengan Coroutines.
- **System Setting Activity:** `SystemSettingMap.kt` berisi 48+ mapping keyword ke `Intent` setelan Android.
- **File Search (Room + MediaStore):** Indexing `.jpg`, `.png`, `.mp4`, `.mp3`, `.pdf`, `.docx`, `.xlsx`, `.pptx`, `.apk`, `.zip` (melewati `Android/data`).

### 3. Settings Lengkap, Cek Update Wajib Export & Backup JSON
- **Cek Update Wajib Export:** Saat menekan **Cek Update**, aplikasi mewajibkan/mengingatkan export backup terlebih dahulu agar seluruh layout Home, Dock, folder, ukuran jam, custom keyword, dan pengaturan aman saat install ulang versi baru.
- **Export / Import JSON (v2):** Menyimpan dan memulihkan `harpa-launcher-backup.json` lengkap (kompatibel mundur dengan backup v1).

---

## Cara Build Manual

Pastikan sudah memasang **JDK 17** dan **Android SDK Platform 34**.

```bash
git clone https://github.com/harissabtulibur/Harpa-Launcher.git
cd Harpa-Launcher/harpa-launcher
chmod +x gradlew
./gradlew assembleRelease
```

File APK hasil build berada di:
```
app/build/outputs/apk/release/harpalauncher.apk
```

Untuk build dari Android Studio:
1. Buka folder `harpa-launcher` melalui **File → Open**.
2. Tunggu Gradle Sync selesai.
3. Pilih **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

---

## GitHub Actions Auto Build Release APK

Setiap `push` atau `pull_request` ke branch `main` atau `master`, workflow `.github/workflows/build-apk.yml` otomatis membangun **Release APK** bertanda tangan dan mengunggah artifact **`harpalauncher-apk`** berisi **`harpalauncher.apk`**.

Jika push tag versi (contoh: `git tag v1.0.3 && git push origin v1.0.3`), workflow juga otomatis membuat **GitHub Release** berisi `harpalauncher.apk`.

### Update Langsung Tanpa Uninstall (`1.0.x`)
Agar versi baru (`1.0.3`, `1.0.4`, dst.) selalu bisa di-install menimpa versi sebelumnya tanpa bentrok signature di GitHub Actions, tambahkan secret repositori:
- **`ANDROID_KEYSTORE_BASE64`**: base64 dari file release keystore (`.jks` / `.keystore`)
- **`ANDROID_KEYSTORE_PASSWORD`**: password keystore
- **`ANDROID_KEY_ALIAS`**: alias key (default: `harpalauncher`)
- **`ANDROID_KEY_PASSWORD`**: password key

Jika secret belum diatur, workflow otomatis membuat release keystore sementara dengan `keytool` agar build tetap sukses.

### Catatan Perubahan v1.0.3 (4)
- **Rename Folder & Package**: Folder Android dipindah ke `harpa-launcher/` dan package ke `com.harissabtulibur.harpalauncher`.
- **Release APK & Ikon Baru**: Output GitHub Actions kini berupa signed release **`harpalauncher.apk`** dengan ikon kustom Harpa Launcher (adaptive vector + fallback PNG `mipmap-mdpi` s.d. `xxxhdpi`).
- **Fitur Lengkap Terintegrasi**: Slider kecerahan & volume cepat, A–Z Quick Scroll Index Rail di App Drawer, Ultra-Minimalist Mode Teks, Auto-Organize Folder Kategori ON/OFF, Widget Home drag-pindah & drag-resize bebas, Fuzzy Search, dan Direct URL Launcher (`xxx.xxxxx.xx` → Chrome).

### Catatan Perubahan v1.0.2 (3)
- **Kotak Padding Jam Transparan**: Area klik & geser dari jam sampai tanggal tetap luas dan bisa diklik untuk membuka aplikasi Jam, namun kini **transparan penuh** dan hanya menampilkan bingkai saat ditahan/digeser.
- **Pencarian File SD Card & USB OTG Diperbaiki**: Mengindeks seluruh file yang terlihat di SD/OTG (tanpa membatasi ekstensi), fallback proyeksi MediaStore untuk ROM OEM, deteksi mount `/mnt/media_rw` & `/mnt/usb`, pencarian SQL mencakup `path` & memprioritaskan hasil SD/OTG, serta **live search fallback** langsung ke SD/OTG + SAF tree saat mencari.
- **Widget Home Screen Berfungsi Penuh**: Menggunakan `AppWidgetHost` + `AppWidgetManager` asli dengan alur bind, konfigurasi widget, penyimpanan layout, ubah tinggi, pindah halaman, dan hapus widget.
- **Halaman Home Tambahan (`+`) & Pengaturan Hapus**: Geser ke kanan di Home Screen untuk membuka slide kosong bertanda **`+`** besar guna menambah halaman baru; halaman dapat dikelola dan dihapus kapan saja di **Pengaturan → Desktop & Jam → Kelola / Hapus Halaman Home**.

### Catatan Perubahan v1.0.1 (2)
- Sinkronisasi jam & tanggal widget real-time dengan sistem Android (`ACTION_TIME_TICK`, `ACTION_TIME_CHANGED`, `ACTION_TIMEZONE_CHANGED`, format 12/24 jam otomatis).
- Area kotak padded klik & geser menyatu dari jam sampai tanggal untuk membuka aplikasi Jam Android.
- Perbaikan pembacaan file SD Card & USB OTG: dukungan multi-volume MediaStore (`RELATIVE_PATH` fallback), deteksi `/storage/*` & `getExternalFilesDirs`, **SAF `OpenDocumentTree`** permanen di Pengaturan → File & SD/OTG, dan `FileProvider` `<root-path>`.

---

## Cara Export / Import & Update

1. Buka **Settings → Backup & Restore → Export Backup** untuk menyimpan `harpa-launcher-backup.json`.
2. Atau tekan **Cek Update** (aplikasi akan mengingatkan untuk export terlebih dahulu).
3. Setelah install ulang versi baru, buka **Settings → Import Backup** dan pilih `harpa-launcher-backup.json`.

---

## Lisensi & Hak Cipta

© 2026 harissabtulibur — Dibuat untuk kebutuhan pribadi.
