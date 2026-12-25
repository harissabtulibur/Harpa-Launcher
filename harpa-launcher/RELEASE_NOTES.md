# Harpa Launcher v1.0.2 (Build 3)

Launcher Android **100% offline, gratis, dan open source** (tanpa iklan, tanpa monetisasi, tanpa tracking, dan tanpa upload file pengguna).

---

## Pembaruan & Perbaikan pada Rilis Ini (v1.0.2)

### Perbaikan Bug
- **Harpa Viewer — Word Viewer (`.DOCX`, `.DOCM`, `.DOC`, `.RTF`):** Diperbaiki menyeluruh agar dapat membuka dokumen Word layaknya aplikasi Word Viewer lainnya — memprioritaskan pembacaan XML agar dokumen bergambar besar tidak gagal terbuka, mendukung resolusi otomatis `officeDocument` dari `_rels/.rels`, pemformatan heading/tebal/miring/garis bawah/warna/highlight/indentasi/tabel/gambar/shape/superscript/subscript, zoom halus via `textZoom` tanpa reload halaman, fallback stream `content://` ↔ `File`, serta dukungan `.DOC` biner (UTF-16LE & ASCII), `.RTF`, dan HTML Word.
- **Perbaikan Default Dock & Posisi Jam:** Memperbaiki reset & inisialisasi default agar `default_dock_seeded` dijalankan sekali pada instalasi baru atau setelah *Reset ke Default* sehingga kustomisasi pengguna tidak tertimpa.

### Perubahan Pengaturan Default Baru (Semua Tetap Bisa Diubah)
- **Ukuran Jam Home:** `64 sp`
- **Ukuran Tanggal Home:** `16 sp`
- **Posisi Jam & Tanggal Home:** Custom `(124, 163)`
- **Transparansi Folder Home:** `60%`
- **Desktop Grid:** `5x6`
- **Posisi Search Bar Home:** **Bawah**
- **Posisi Search Bar App Drawer:** **Bawah**
- **Dark Mode:** **Auto**
- **Warna Tema:** **Biru** (`blue`)
- **Warna Aksen:** **Tosca** (`teal`)
- **Dock Icon:** **7 slot**, otomatis terisi **WhatsApp, Chrome, Camera, System Settings, YouTube, dan Telepon** (bila terpasang di perangkat).

### Riwayat Perbaikan Sebelumnya (v1.0.1)
- **Notesly → Harpa Manager (Tombol SIMPAN):** Tombol **SIMPAN** selalu muncul jelas di bilah bawah (aman dari overlap navigation bar & keyboard/IME) dan di toolbar atas Harpa Manager, termasuk saat dibuka ulang lewat `onNewIntent` (`singleTop`).
- **Pencarian File Penyimpanan Internal (Search Bar & Harpa Manager):** Fallback query **MediaStore SQL langsung** + penelusuran folder penyimpanan internal terbatas secara real-time, `ContentObserver` MediaStore aktif, auto-index ulang bila database kosong, dan fallback MediaStore di Harpa Manager.
- **Pencarian Instagram:** Menggunakan format hashtag (`https://www.instagram.com/explore/tags/<tag>/`).
- **Auto GitHub Release:** Setiap `push` ke branch `main`/`master`, tag `v*`, atau `workflow_dispatch` langsung membangun 3 APK release dan menerbitkan **GitHub Release** lengkap dengan catatan fitur ini.

---

## 3 Varian APK dalam Rilis Ini

| File APK | Varian | Minimal RAM | Rekomendasi RAM | Keterangan |
|---|---|---|---|---|
| **`HarpaLauncher.apk`** | **Utama** | 3 GB | 4 GB | Semua fitur lengkap termasuk floating overlay audio & batas cache/gambar penuh. |
| **`HarpaLauncherLite.apk`** | **Lite** | 2 GB | 3 GB | Optimasi memori lebih ringan (batas cache ikon, indeks, dan resolusi gambar lebih hemat RAM). |
| **`HarpaLauncherGo.apk`** | **Android Go** | 2 GB | 2 GB | Optimasi setara Lite tanpa izin overlay layar penuh yang tidak didukung Android Go. |

---

## Daftar Lengkap Fitur Harpa Launcher

### 1. Home Screen, Radial HUD & Kustomisasi
- **Grid Desktop Fleksibel:** Default `5x6` (bisa diubah ke `4x4`, `4x5`, `5x5`, `5x6`, `6x5`, `6x6`), indikator halaman di atas Dock, dan dukungan **halaman Home tambahan (`+`)** yang bisa dikelola/dihapus dari Pengaturan.
- **Jam & Tanggal Draggable & Resizable:** Default ukuran jam `64 sp`, tanggal `16 sp`, posisi `(124, 163)` (semua tetap bisa diubah). Ketuk untuk membuka aplikasi Jam/Alarm; tahan untuk memindahkan posisi atau mengubah ukuran melalui sudut kanan bawah (`◢`). Area klik & geser transparan penuh.
- **Dock Dinamis (default 7 ikon):** Otomatis terisi **WhatsApp, Chrome, Camera, System Settings, YouTube, dan Telepon** pada instalasi baru/reset. Ukuran ikon menyesuaikan jumlah slot, mendukung **drag-and-drop** urut ulang serta pin/unpin langsung.
- **Folder & Widget Home Screen:** Default transparansi folder `60%` (bisa diubah `0–100%`). Tahan dan seret ikon ke ikon lain untuk membuat folder. Mendukung **Widget Android asli (`AppWidgetHost` + `AppWidgetManager`)** dengan drag pindah halaman, resize bebas, dan hapus.
- **Radial HUD (Area Kosong Home Screen):** Tahan area kosong untuk membuka menu cepat melingkar: **My Apps**, **Harpa Mngr**, **Notes (Notesly)**, **Viewer (file terakhir)**, **Search**, **Settings**, **Wallpaper**, **Widgets**, dan roda **Actions**. Tahan lingkaran tengah 1 detik untuk kembali ke menu utama HUD.
- **Kontrol Sistem Cepat di HUD:** Slider **Kecerahan Layar**, slider **Volume Media**, serta toggle **WiFi**, **Bluetooth**, **Lokasi**, dan **Orientasi**.
- **Notification Badge Hijau:** Lingkaran hijau berisi jumlah notifikasi belum dibuka; otomatis hilang ketika aplikasi dibuka (toggle ON/OFF di Pengaturan).
- **Popup My Apps:** Posisi popup dapat diatur agar terjangkau ibu jari (`Bawah` / `Agak Bawah` / `Tengah`).
- **Menu Tahan Ikon Aplikasi:** `Buka`, `Split Screen`, `Info Aplikasi` (rincian APK/data/cache), `Uninstall`, `Tambah ke Home`, `Pin/Unpin Dock`, dan `Sembunyikan`.
- **10 Warna Tema & 10 Warna Aksen Terpisah:** Default Tema **Biru**, Aksen **Tosca**, Dark Mode **Auto** — langsung diterapkan real-time ke seluruh layar tanpa restart.

### 2. App Drawer Cepat, Mode Teks & A–Z Rail
- **Swipe Up / Swipe Down Instan:** Geser atas membuka App Drawer, geser bawah di paling atas kembali ke Home; tombol Home selalu mereset ke layar utama & membersihkan teks Search Bar.
- **Tab `[APPS] [WIDGETS] [SEARCH]`** dengan pilihan background blur/transparan/putih/hitam.
- **Mode Teks (Ultra Minimalis Hemat RAM):** Mengubah App Drawer menjadi daftar teks murni tanpa ikon asli; Home, folder, Dock, My Apps, dan Search Bar memakai *rounded square* berhuruf awal sesuai warna aksen.
- **Rel Huruf A–Z Interaktif:** Geser jari di sisi kanan App Drawer untuk lompat cepat dengan indikator huruf *zoom*.
- **Auto-Organize Kategori Aplikasi:** Kelompokkan otomatis (`Semua`, `Sosial`, `Media`, `Produktivitas`, `Belanja & Keuangan`, `Game`, `Utilitas`, `Lainnya`) serta edit kategori manual tiap aplikasi.

### 3. Unified Search Bar Universal & `hpcalc`
- **Filter Chip Lengkap:** `[Semua] [Apps] [Files] [Images] [Video] [Docs] [Audio] [Settings] [Contacts] [Activities]`.
- **Pencarian File Penyimpanan Internal, SD Card & USB OTG:** Database **Room + MediaStore + live fallback search** internal storage, SD Card, USB OTG, serta **SAF `OpenDocumentTree`**.
- **Fuzzy Search & Direct URL Launcher:** Mengetik domain/URL (contoh `xxx.xxxxx.xx`) langsung membuka situs di Chrome.
- **Kalkulator & Konverter Cepat Inline:** Evaluasi rumus matematika dan konversi langsung di hasil pencarian.
- **`hpcalc` (Popup Kalkulator & Konverter Mengambang):** Ketik `hpcalc` di awal Search Bar untuk membuka popup setengah layar dengan 4 mode:
  - Kalkulator **Basic** (default)
  - Kalkulator **Scientific** (`sin`, `cos`, `tan`, `log`, `ln`, `√`, `x²`, `xʸ`, `π`, `e`, `!`, `%`)
  - **Konversi Satuan Offline** (Berat, Panjang, Suhu, Luas, Volume, Kecepatan, Waktu, Data)
  - **Konversi Kurs** (offline default + pembaruan kurs online opsional saat tab Kurs dibuka)
- **Quick Actions:** App Drawer, Lock Screen, Expand Notifications, Expand Quick Settings, Recent Apps, Screenshot, Toggle WiFi, Toggle Bluetooth, Toggle Flashlight, Open Camera.
- **17 Preset Kata Kunci Aplikasi Bawaan:** `youtube` (`yt`), `gmail` (`email`/`mail`), `chatgpt` (`gpt`), `whatsapp` (`wa`), `chrome`, `google`, `shopee`, `tokopedia` (`tokped`), `maps`, `spotify`, `playstore`, `tiktok` (`tt`), `instagram` (`ig` — mode `#hashtag`), `telegram` (`tg`), `github` (`gh`), `lazada`, `blibli`.
- **Custom Kata Kunci → Ikon:** Tambahkan alias pencarian sendiri ke aplikasi terpasang + template URL opsional dari Pengaturan.
- **48+ System Setting Activity Map:** Pemetaan keyword langsung ke Intent halaman Setelan Android.
- **Activity Launcher Terintegrasi:** Telusuri activity per aplikasi, luncurkan langsung, atau buat pintasan ke Home Screen (Ekstra Redup, Penghemat Data, DPI, Opsi Developer, APN, Penggunaan Data, Baterai, Notifikasi, dll.).
- **Pencarian Kontak & WhatsApp:** Pencarian kontak perangkat dan pintasan chat langsung ke WhatsApp.
- **HUD Aksi Tahan Hasil File:** `Buka`, `Harpa Mngr`, `Buka dengan...`, dan `Detail path` (salin path).

### 4. Harpa Manager (File Explorer Bawaan)
- **Panel Penyimpanan ala Windows (*This PC*):** Progress bar kapasitas, sisa ruang, dan akses cepat ke `Internal`, `Download`, `DCIM`, `Dokumen`, `Gambar`, `Musik`, `Video`, `Android/data`, `Android/obb`, dan `WhatsApp`.
- **Dukungan Folder Terproteksi Sistem:** Integrasi **Shizuku / ADB** (Read & Write) dan **SAF** untuk `Android/data` & `Android/obb`.
- **Pencarian Rekursif + Fallback MediaStore:** Keyboard otomatis muncul saat menekan ikon cari; memindai subfolder penyimpanan aktif beserta fallback MediaStore untuk penyimpanan internal.
- **Operasi File Lengkap:** Buat folder/file baru, **Copy / Cut / Paste**, **Rename**, **Bagikan**, **Multi-select**, **Bookmark / Pin**, **Hidden Files**, mode **Grid / List**, berbagai opsi urutan (`Nama`, `Ukuran`, `Tanggal`, `Ekstensi`), dan **konfirmasi hapus 2 lapis**.
- **Radial HUD Long-Press** untuk aksi cepat file & folder.
- **Tombol Panah Atas Mengambang** dengan pengaturan transparansi.
- **Pemindaian Folder Besar Kooperatif** dengan dialog progress dan tombol Cancel.
- **Mode Simpan dari Notesly:** Bilah `SIMPAN` jelas di bawah (aman dari navigation bar & IME) dan tombol `SIMPAN` cepat di toolbar atas.
- **Pelestarian Posisi Terakhir:** Mengingat folder dan posisi scroll terakhir saat kembali dari Home.

### 5. Harpa Viewer (Dokumen, PDF, Gambar & Teks Read-Only)
- **Word (`.DOCX`, `.DOCM`, `.DOC`, `.RTF`):** Render tampilan halaman dokumen lengkap (heading, bold/italic/underline/strike/caps, warna teks, highlight, indentasi, tabel, shape, gambar tersemat, page break, superscript/subscript), zoom halus, serta pembacaan otomatis untuk `.DOC` biner (UTF-16LE/ASCII), `.RTF`, dan HTML Word.
- **Excel (`.XLSX`):** Dukungan **multi-sheet** dengan tab pindah sheet, warna tema/indexed fallback, format angka/tanggal/persentase rapi, merge cell, border jelas, dan gambar tersemat.
- **PowerPoint (`.PPTX`):** Tampilan slide rasio 16:9 dengan teks terformat, tabel, shape, dan gambar.
- **PDF & CSV:** Render halaman PDF lokal (`PdfRenderer`) dengan navigasi halaman & tabel CSV rapi.
- **Gambar (`.JPG`, `.PNG`, `.WEBP`, `.GIF`, `.BMP`):** Decode langsung di **RAM saja** tanpa menulis cache ke penyimpanan.
- **Teks & Kode (`.TXT`, `.MD`, `.JSON`, `.LOG`, `.XML`, `.HTML`, `.VCF`):** Pembaca teks ringan read-only.
- **Zoom Out hingga 10% (`10%–400%`):** Tombol `− / + / Reset` maupun cubit layar (*pinch-to-zoom*).
- **Preview Legacy `.PPT` / `.XLS`:** Ekstraksi teks fallback + tombol `App Lain`.
- **Popup Lokasi File:** Ketuk nama file di header untuk melihat path lengkap, menyalin path, atau langsung membuka foldernya di Harpa Manager.

### 6. Notesly (Quick Notes)
- **Beranda Grid 2 Kolom** dengan judul otomatis dari kata pertama jika judul kosong (ekstensi bawaan `.txt`).
- **Editor Bernomor Baris** dengan penghitung baris, kata, dan karakter serta **Auto-Save** otomatis saat mengetik & keluar.
- **HUD Long-Press Notesly:** `Hapus`, `Rename` (bebas ubah ekstensi manual seperti `.txt`, `.md`, `.json`, `.log`), dan **`Simpan ke Device`** via Harpa Manager.
- **Terintegrasi Backup JSON v3:** Seluruh catatan ikut tersimpan & dipulihkan lewat Export/Import Backup.

### 7. Harpa AudioPlayer & Harpa VidPlay
- **Harpa AudioPlayer (Floating Popup):** Pemutar default (`MP3`, `M4A`, `WAV`, `FLAC`, `OGG`, `AAC`, `OPUS`, `WMA`, dll.) dengan slider, `-10s / Play-Pause / +10s`, kecepatan `1x / 1.5x / 2x`, serta pemutaran **latar belakang** via Foreground Service & kontrol notifikasi.
- **Floating Audio Overlay:** Pada varian **Utama** dan **Lite** (dengan izin Overlay), ikon kontrol mengambang dapat digeser dan diatur transparansinya.
- **Harpa VidPlay (Floating & Fullscreen):** Pemutar default (`MP4`, `MKV`, `AVI`, `3GP`, `MOV`, `M4V`, `WEBM`, dll.) dengan kecepatan `1x / 1.5x / 2x`, gestur kiri/kanan `±10 detik`, tahan layar `2x` sementara, dan mode layar penuh.

### 8. Harpa Games (6 Game Ringan Offline)
- Akses dari **Radial HUD → My Apps → Harpa Games**:
  1. **Pinball** (timer 10 detik, bola `+0.5d`, tambah `hpoint` pasti)
  2. **Catur** (vs AI, Undo `−5000 hpoint`)
  3. **Ludo** (4 pemain + animasi langkah & dadu)
  4. **Slot Olympus 5×5** (spin otomatis/cepat & beli scatter)
  5. **Spaceman** (grafik roket & history)
  6. **Dice Betting** (2 dadu `<7`, `=7`, `>7`)
- **Saldo Awal 1.000.000 hpoint** dengan animasi digit dan opsi **sewa games 8640 hpoint/12 jam** (`12 hpoint/menit`).
- **Audio BGM & SFX Prosedural Lokal** (100% offline, bebas royalti) dengan tombol bisu (`🔊/🔇`).

### 9. Pemeliharaan Sistem, Privasi & Backup JSON v3
- **Pembersihan Cache Otomatis (03:00 Subuh):** WorkManager membersihkan `cacheDir`, `codeCacheDir`, dan cache ikon RAM tanpa menghapus catatan, database, backup, atau pengaturan.
- **Backup & Restore JSON v3 (`harpa-launcher-backup.json`):** Mencakup layout Home, halaman tambahan, Dock, folder, ukuran/posisi jam, kategori aplikasi, custom keyword, pengaturan, serta catatan Notesly (kompatibel mundur dengan v1 & v2).
- **Cek Update Wajib Export:** Mengingatkan export backup sebelum install ulang versi baru.
- **Onboarding & Pemeriksaan Izin Terpadu:** Default Launcher, All Files Access, Display Over Other Apps, Device Admin (Lock Screen), Notification Access, Akses Penggunaan (Info Penyimpanan), serta SD Card & USB OTG.

---

## Panduan Update & Instalasi

1. **Wajib sebelum update:** Buka **Pengaturan → Backup & Restore → Export Backup** untuk menyimpan `harpa-launcher-backup.json`.
2. Unduh APK sesuai kebutuhan RAM perangkat (`HarpaLauncher.apk`, `HarpaLauncherLite.apk`, atau `HarpaLauncherGo.apk`).
3. Install APK (jika terjadi perbedaan signature keystore sementara, uninstall versi lama terlebih dahulu lalu install versi baru).
4. Buka **Pengaturan → Import Backup** dan pilih `harpa-launcher-backup.json` untuk memulihkan seluruh tata letak dan catatan Anda.

> © 2026 harissabtulibur — https://github.com/harissabtulibur/Harpa-Launcher
