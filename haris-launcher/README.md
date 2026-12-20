# Haris Launcher

Launcher Android ringan bergaya **Nova Launcher** dengan integrasi **Unified Search**, **File Search (Room + MediaStore)**, **System Setting Activity (48 mapping Intent)**, dan **Installed App Activity**.

- **Nama Aplikasi:** Haris Launcher
- **Versi:** 1.0.0 (1)
- **Author:** harissabtulibur
- **Min SDK:** Android 9.0 (API 28)
- **Target SDK:** Android 14 (API 34)
- **Teknologi:** Kotlin, XML (ViewBinding), RecyclerView, ViewPager2, Room Database, DataStore Preferences, Kotlin Coroutines

---

## Fitur Utama

### 1. Tampilan 1:1 Mirip Nova Launcher
- **Home Screen:** Grid desktop kustomisasi (`4x4`, `5x5`, `6x5`, `6x6`), indikator halaman titik di atas Dock, Search Bar pill di atas Home (gaya Nova atau Pixel).
- **Dock Transparan:** Hingga 5 slot default (1–7 ikon, 1–3 halaman scrollable), opsi background `Rect`, `Rounded`, atau `None`.
- **App Drawer:** Dibuka dengan gesture swipe up, background blur/transparan/putih/hitam, Tab `[APPS] [WIDGETS] [SEARCH]`, Search Bar selalu di atas, footer versi aplikasi.
- **Long-Press Menu:**
  - Area kosong Home: `[Wallpaper]`, `[Widgets]`, `[Settings]`, `[Nova Actions]`
  - Ikon Aplikasi: `[Buka]`, `[Info Aplikasi]`, `[Uninstall]`, `[Tambah ke Home]`, `[Sembunyikan]`

### 2. Unified Search + Filter Chip
Saat mengetik, hasil dikelompokkan otomatis dengan Filter Chip:
`[Semua] [Apps] [Files] [Images] [Video] [Docs] [Audio] [Settings]`

- **Nova Actions:** App Drawer, Lock Screen, Expand Notifications, Expand Quick Settings, Recent Apps, Screenshot, Toggle WiFi, Toggle Bluetooth, Toggle Flashlight, Open Camera.
- **Installed App Activity:** Semua aplikasi terpasang via `PackageManager`, tombol panah ke App Info shortcut (`[Uninstall] [Force Stop] [Clear Cache] [Buka]`) dan dukungan App Shortcuts (Android 7.1+).
- **System Setting Activity:** `SystemSettingMap.kt` berisi **48 mapping keyword** ke `Intent` setelan Android (`wifi`, `bluetooth`, `battery`, `display`, `sound`, `wallpaper`, `apps`, `storage`, `location`, `developer`, `home`, `notification`, `security`, `language`, `date`, dan lainnya).
- **File Search (Room + MediaStore):** Indexing file Internal Storage di background dengan Coroutines + `ContentObserver` otomatis. Mendukung `.jpg`, `.png`, `.mp4`, `.mp3`, `.pdf`, `.docx`, `.xlsx`, `.pptx`, `.apk`, `.zip`. Melewati folder `Android/data`. Klik untuk membuka via `FileProvider` + `ACTION_VIEW`, long-press untuk `[Bagikan] [Hapus] [Ganti Nama] [Detail] [Buka Folder]`.
- **Fallback Web Search:** Jika tidak ada hasil lokal, tampilkan tombol **Cari di Google: [keyword]**.

### 3. Settings Lengkap & Export/Import JSON
- Pengaturan **Desktop**, **App Drawer**, **Dock**, **Look & Feel**, **Gestures & Input**, **File Search**, **Permissions Check**, dan halaman **Tentang**.
- **Export Settings:** Menyimpan seluruh konfigurasi ke `haris-launcher-backup.json` menggunakan SAF (`ActivityResultContracts.CreateDocument`).
- **Import Settings:** Memilih file JSON via `ActivityResultContracts.GetContent`, memvalidasi struktur versi, menerapkan setting, dan me-restart launcher.
- **Reset ke Default** tersedia langsung di menu Settings.

---

## Cara Build Manual

Pastikan sudah memasang **JDK 17** dan **Android SDK Platform 34**.

```bash
git clone https://github.com/harissabtulibur/haris-launcher.git
cd haris-launcher
chmod +x gradlew
./gradlew assembleDebug
```

File APK hasil build akan berada di:
```
app/build/outputs/apk/debug/app-debug.apk
```

Untuk build dari Android Studio:
1. Buka folder `haris-launcher` melalui **File → Open**.
2. Tunggu Gradle Sync selesai.
3. Pilih menu **Build → Build Bundle(s) / APK(s) → Build APK(s)**.

---

## GitHub Actions Auto Build APK

Setiap `push` atau `pull_request` ke branch `main` atau `master`, workflow `.github/workflows/build-apk.yml` otomatis memasang JDK 17 + Android SDK 34 + Gradle 8.7, membangun APK debug, dan mengunggah artifact **`haris-launcher-debug-apk`**.

Jika kamu melakukan push tag versi (contoh: `git tag v1.0.0 && git push origin v1.0.0`), workflow juga otomatis membuat **GitHub Release** dan melampirkan `app-debug.apk`.

Unduh APK otomatis melalui:
- https://github.com/harissabtulibur/haris-launcher/actions

---

## Cara Jadikan Default Launcher

1. Install `app-debug.apk` di perangkat Android (API 28+).
2. Buka **Haris Launcher**.
3. Pada dialog perizinan atau menu **Settings → Permissions → Set Default Launcher**, pilih **Buka Setelan**.
4. Di halaman **Default Home App** (`Settings.ACTION_HOME_SETTINGS`), pilih **Haris Launcher**.

---

## Cara Export / Import Settings

1. Buka **Settings → Backup & Restore**.
2. Pilih **Export Settings** untuk menyimpan `haris-launcher-backup.json` ke folder **Download**.
3. Untuk memulihkan, pilih **Import Settings**, arahkan ke file `.json`, dan launcher akan otomatis menerapkan pengaturan serta memuat ulang tampilan.

Contoh format JSON:
```json
{
  "version": 1,
  "desktopGrid": "5x5",
  "iconSize": 100,
  "showLabels": true,
  "wallpaperScrolling": true,
  "addNewAppsToHome": true,
  "drawerStyle": "vertical",
  "drawerGrid": 5,
  "drawerSearchBar": true,
  "drawerTabBar": true,
  "hiddenApps": [],
  "dockEnabled": true,
  "dockPages": 1,
  "dockIcons": 5,
  "dockBackground": "rounded",
  "iconTheme": "rounded",
  "darkMode": "auto",
  "drawerBackground": "blur",
  "searchBarStyle": "nova"
}
```

---

## Lisensi & Hak Cipta

© 2026 harissabtulibur — Dibuat untuk kebutuhan pribadi.
