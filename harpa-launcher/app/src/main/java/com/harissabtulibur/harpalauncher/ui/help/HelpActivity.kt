package com.harissabtulibur.harpalauncher.ui.help

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.harissabtulibur.harpalauncher.AppConstants
import com.harissabtulibur.harpalauncher.data.contacts.ContactSearchRepository
import com.harissabtulibur.harpalauncher.databinding.ActivityHelpBinding
import com.harissabtulibur.harpalauncher.util.ThemeManager
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class HelpActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHelpBinding
    private var currentPalette: ThemeManager.ThemePalette = ThemeManager.getPalette("blue")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHelpBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.helpToolbar.setNavigationOnClickListener { finish() }
        currentPalette = ThemeManager.getPalette(ThemeManager.getThemeColor(this))
        applyTheme()
        populateHelpContent()

        lifecycleScope.launch {
            ThemeManager.themeColorFlow.collectLatest { colorId ->
                currentPalette = ThemeManager.getPalette(colorId)
                applyTheme()
                populateHelpContent()
            }
        }
    }

    private fun applyTheme() {
        val p = currentPalette
        binding.helpRoot.setBackgroundColor(p.background)
        binding.helpScroll.setBackgroundColor(p.background)
        binding.helpToolbar.setBackgroundColor(p.surface)
        binding.helpToolbar.setTitleTextColor(p.textPrimary)
        binding.helpToolbar.navigationIcon?.setTintList(ColorStateList.valueOf(p.iconTint))
        window.statusBarColor = p.surface
    }

    private fun populateHelpContent() {
        val container = binding.helpContentContainer
        container.removeAllViews()

        addSectionHeader("1. Cara Penggunaan Dasar & Gesture")
        addCard(
            listOf(
                "Radial HUD (Khusus Area Kosong Home Screen)" to "Radial HUD hanya berfungsi ketika Anda menahan area kosong di Home Screen (tidak berlaku di atas jam/tanggal, dock, atau ikon). Mengarahkan jari keluar lingkaran HUD akan menjaga HUD tetap aktif; ketuk area luar untuk menutup HUD.",
                "Slider Kecerahan, Volume & Toggle Cepat di HUD" to "Saat HUD terbuka di Home Screen, kartu slider Kecerahan, Volume Media, serta toggle cepat WiFi, Bluetooth, dan Lokasi muncul di atas/bawah HUD. Menggeser slider tidak akan menutup HUD. Toggle WiFi/BT/Lokasi membutuhkan izin Device Admin (jika belum aktif, popup 'Izinkan Sekarang' akan membuka shortcut izin sistem).",
                "Jam & Tanggal Home (Drag Move & Resize seperti Widget)" to "Ketuk sekali di area jam/tanggal untuk membuka aplikasi Jam/Alarm Android. Tahan pada jam, tanggal, padding, atau marginnya (tidak memicu Radial HUD) untuk masuk mode edit: geser langsung untuk memindahkan posisi, atau tarik handle sudut kanan bawah (◢) untuk memperbesar/memperkecil ukuran jam & tanggal secara live. Ketuk ✓ atau area kosong Home untuk selesai.",
                "Swipe Up / Swipe Down" to "Geser ke atas di Home membuka App Drawer. Geser ke bawah di bagian paling atas App Drawer kembali ke Home Screen.",
                "Tombol Home Navigasi" to "Menekan tombol Home selalu kembali ke layar utama, termasuk saat sedang mengetik di Search Bar atau membuka menu lain.",
                "Folder, Dock & Widget" to "Tahan dan geser ikon ke atas ikon lain untuk membuat folder. Tahan ikon di Dock untuk mengurutkan ulang (maks. 7 ikon). Widget di Home dapat dipindah dan diubah ukurannya (drag & resize).",
                "Pencarian Cepat (Klik vs Tahan)" to "Ketuk aplikasi di hasil pencarian untuk langsung membukanya secara normal. Tahan (long-press) aplikasi di Search, Drawer, Home, atau Dock untuk membuka Radial HUD aksi aplikasi (Buka, Split Screen, Pin/Unpin Dock, Tambah Home, Info, Sembunyikan, Uninstall).",
                "Geser Hasil Search & Tombol Enter" to "Geser layar hasil pencarian ke kiri atau kanan untuk berpindah tab filter. Jika mengetik domain seperti example.com maka langsung membuka Chrome. Jika sudah ada hasil yang cocok, Enter hanya menyembunyikan keyboard."
            )
        )

        addSectionHeader("2. App Drawer, Mode Teks, Warna Aksen & Warna Tema")
        addCard(
            listOf(
                "Mode Ultra Minimalis (Mode Teks — Tanpa Ikon & Hemat RAM)" to "Saat aktif: App Drawer menjadi daftar teks murni tanpa ikon sama sekali, sedangkan Home Screen (termasuk folder), Dock, My Apps, dan Search Bar berubah menjadi rounded square berhuruf awal sesuai Warna Aksen. Ikon asli tidak dimuat ke RAM saat Mode Teks aktif. Pergantian mode menampilkan popup loading lingkaran sampai selesai.",
                "Warna Aksen & Warna Tema (10 Pilihan Terpisah)" to "Buka Pengaturan → Dock & Tampilan. Warna Aksen dan Warna Tema adalah 2 setting terpisah dengan 10 pilihan warna yang sama (Merah, Oranye, Kuning, Hijau, Tosca, Biru, Ungu, Pink, Putih, Hitam). Warna Tema langsung diterapkan ke File Viewer, Notesly, Outline HUD, Search Bar, Panduan, dan ikon Pengaturan tanpa restart.",
                "Auto-Organize Kategori Aplikasi" to "Saat aktif di Pengaturan → App Drawer, bilah kategori (Semua, Sosial, Media, Produktivitas, Belanja & Keuangan, Game, Utilitas, Lainnya) tampil di dalam App Drawer. Tekan tombol Edit atau Pengaturan untuk mengubah kategori tiap aplikasi.",
                "A–Z Quick Scroll Rail (Zoom Huruf Khusus Mode Teks)" to "Pada Mode Normal, rel huruf A–Z di kanan App Drawer hanya melompat cepat tanpa animasi. Saat Mode Teks aktif, menggeser jari di rel kanan akan memperbesar ukuran huruf yang sedang dipilih secara halus (tanpa bubble terpisah)."
            )
        )

        addSectionHeader("3. Simple Read-Only File Viewer & Quick Notes")
        addCard(
            listOf(
                "Viewer File Bawaan (Read-only & Tanpa Cache Gambar)" to "Mendukung PDF, DOC/DOCX, PPT/PPTX, XLS/XLSX/CSV, gambar (PNG/JPG/WEBP/GIF/BMP), dan teks (TXT/MD/JSON/LOG/XML/HTML/VCF). Dilengkapi tombol Zoom In (+), Zoom Out (−), Reset, cubit layar (pinch-to-zoom), serta lokasi file lengkap di bawah ukuran/ekstensi. Background dan teks otomatis mengikuti Warna Tema dengan kontras tinggi.",
                "Klik Nama File untuk Jendela Lokasi" to "Ketuk nama file di bagian atas File Viewer untuk memunculkan floating window berisi nama folder, path lengkap, tombol Salin Path, dan Buka Folder.",
                "Buka Folder Universal (Semua Merk HP)" to "Tombol Folder kini memakai sistem 4 lapis: mencoba 22 file manager populer (Google Files, Solid, CX, Mi File Manager, Samsung My Files, Total Commander, Amaze, OPPO/Vivo/iQOO/Transsion/ASUS/OnePlus/Huawei), chooser sistem, SAF Document Tree, lalu Folder View bawaan Launcher jika diperlukan.",
                "Quick Notes (Notesly Auto-Save)" to "Buka dari Radial HUD → Notes. Catatan otomatis tersimpan saat mengetik dan saat keluar aplikasi. Jika belum diberi judul, nama catatan otomatis memakai kata pertama dari isi catatan."
            )
        )

        addSectionHeader("4. Perintah Kata Kunci → Ikon (Search Bar)")
        addCard(
            ContactSearchRepository.PRESET_KEYWORDS.map { preset ->
                val aliasesText = preset.aliases.joinToString(" / ") { "$it <kata kunci>" }
                "${preset.label} ($aliasesText)" to "${preset.description}\nContoh: \"${preset.exampleQuery}\""
            }
        )
        addNote(
            "Anda dapat mencentang aplikasi terinstall mana saja yang ingin dijadikan perintah kata kunci di Pengaturan → Search & Ikon, atau menambahkan template URL kustom sendiri."
        )

        addSectionHeader("5. Daftar Activity Launcher Penting & Fungsinya")
        addCard(
            listOf(
                "Ekstra Redup (.Settings\$ReduceBrightColorsSettingsActivity)" to "Mengurangi kecerahan layar lebih rendah dari batas minimum agar nyaman di ruangan gelap.",
                "Penghemat Data (.Settings\$DataSaverSummaryActivity)" to "Membatasi pemakaian data latar belakang agar kuota internet lebih hemat.",
                "Ukuran Layar (.display.ScreenZoomActivity)" to "Mengatur kerapatan/skala DPI tampilan ikon, teks, dan antarmuka sistem.",
                "WebView DevTools (.devui.MainActivity)" to "Memeriksa versi, flag eksperimen, dan log error Android System WebView.",
                "Opsi Developer (.DevelopmentSettingsDashboardActivity)" to "Membuka pengaturan lanjutan USB Debugging, skala animasi, batas proses latar belakang, dll.",
                "Penggunaan Data (.Settings\$DataUsageSummaryActivity)" to "Melihat statistik pemakaian kuota seluler dan Wi-Fi per aplikasi.",
                "Akses Notifikasi (.Settings\$NotificationAccessSettingsActivity)" to "Mengaktifkan izin pembacaan notifikasi agar Badge Hijau & riwayat chat WhatsApp berfungsi.",
                "Baterai & Penghemat Daya (.Settings\$PowerUsageSummaryActivity)" to "Memantau konsumsi baterai aplikasi dan mengatur mode hemat daya.",
                "Tampilan & Kecerahan (.Settings\$DisplaySettingsActivity)" to "Mengatur mode gelap, refresh rate layar, timeout layar, dan ukuran font.",
                "Aplikasi Default (.Settings\$ManageDefaultAppsActivity)" to "Mengganti aplikasi Launcher utama, browser, telepon, atau SMS default.",
                "Akses Semua File (.Settings\$ManageAppAllFilesAccessActivity)" to "Memberi izin penuh agar pencarian file bisa memindai memori internal, SD Card, dan USB OTG.",
                "Pengaturan Jaringan / APN (.Settings\$ApnSettingsActivity)" to "Mengedit konfigurasi APN operator dan jaringan seluler."
            )
        )

        addSectionHeader("6. Harpa AudioPlayer & Harpa VidPlay")
        addCard(
            listOf(
                "Harpa AudioPlayer (Default untuk Audio)" to "Mendukung MP3, M4A, WAV, FLAC, OGG, AAC, OPUS, WMA, AMR, MID, dan lainnya. Terbuka sebagai floating popup dengan judul lagu, path folder saja (tanpa nama file), slider durasi, tombol -10s / Play-Pause / +10s, pilihan kecepatan 1x / 1.5x / 2x, tombol Close, dan tombol Stop.",
                "Putar Latar Belakang & Ikon Overlay Mengambang" to "Musik tetap berjalan di latar belakang dengan notifikasi media (berisi tombol Jeda/Putar & Tutup). Saat izin Overlay aktif, ikon kecil mengambang tampil di Home, App Drawer, bahkan di atas aplikasi lain. Ikon dapat digeser (drag), transparansinya diatur di Pengaturan → Dock & Tampilan → Transparansi Overlay Musik, dan menahan/ketuk ikon akan membuka ulang popup player.",
                "Harpa VidPlay (Default untuk Video)" to "Mendukung MP4, MKV, AVI, 3GP, MOV, M4V, WEBM, TS, FLV, WMV, dan format codec perangkat. Tampil sebagai floating popup dengan judul, path folder saja, tombol Close, durasi, slider, kecepatan 1x / 1.5x / 2x, dan tombol Full Screen.",
                "Gestur & Full Screen Harpa VidPlay" to "Ketuk sisi kiri layar untuk mundur 10 detik, sisi kanan untuk maju 10 detik, dan tahan layar untuk mempercepat sementara ke 2x (lepas untuk kembali normal). Mode Full Screen menyembunyikan navigation bar & status bar; kontrol otomatis hilang setelah 2 detik dan muncul lagi saat layar diketuk sekali. Tombol Back kembali ke Home jika dibuka dari Search Bar, atau ke posisi terakhir Harpa Manager jika dibuka dari sana."
            )
        )

        addSectionHeader("7. Harpa Manager, Shizuku/ADB, HUD & Notesly")
        addCard(
            listOf(
                "Harpa Manager & Akses Folder Sistem (Shizuku/ADB)" to "Buka dari Radial HUD → Harpa Mngr. Mendukung copy/move/rename/hapus konfirmasi 2x, penyimpanan Internal & SD Card, tombol panah ke atas dengan transparansi, dan auto-refresh saat ada file baru/terhapus. Folder terproteksi seperti Android/data & Android/obb menampilkan popup sinkronisasi Shizuku/ADB untuk akses R/W.",
                "Radial HUD Baru (Viewer & Actions Roda)" to "Menu Wallpaper telah dipindah ke Pengaturan → Dock & Tampilan → Ganti Wallpaper. Wedge penggantinya di HUD adalah Viewer untuk langsung membuka file terakhir yang pernah dibuka. Memilih wedge Actions akan langsung mengubah roda HUD menjadi daftar tombol aksi cepat (WiFi, BT, Lokasi, Mode Teks, Fokus, Kunci Layout, Lock Screen, Screenshot, Recents, Senter, Kamera, Notif).",
                "Notesly — Tombol '+' Kanan Bawah" to "Tombol catatan baru kini berupa tombol ikon '+' bulat mengambang di kanan bawah yang otomatis mengikuti Warna Aksen launcher.",
                "Refresh Instan Aplikasi & Preset Search" to "Aplikasi yang di-uninstall langsung dibersihkan dari Search Bar, App Drawer, Home, Folder, dan Dock (juga diverifikasi otomatis saat kembali ke Home). Preset pencarian TikTok mendukung paket regional (Asia/Indonesia & Global) dengan deep link pencarian langsung, dan preset Instagram tidak lagi menambahkan '#' hashtag di depan."
            )
        )

        addSectionHeader("8. Harpa Games & Saldo hpoint")
        addCard(
            listOf(
                "Cara Membuka Harpa Games" to "Buka Radial HUD → My Apps, lalu ketuk tombol 'Harpa Games' di pojok kanan bawah.",
                "6 Game Ringan Bawaan" to "Tersedia Pinball (tambah hpoint secara pasti!), Catur (vs AI), Ludo (4 pemain vs 3 AI), Slot Klasik (3 reel jackpot 777), Spaceman (crash multiplier), dan Dice Betting (2 dadu <7, =7, >7).",
                "Saldo Awal 1.000.000 hpoint" to "Setiap pengguna mulai dengan 1.000.000 hpoint. Saldo bertambah/berkurang sesuai hasil menang atau kalah di Slot Klasik, Spaceman, dan Dice Betting, serta selalu dapat ditambah secara pasti melalui Pinball.",
                "Navigasi Aman di Dalam Game" to "Tombol Back menampilkan dialog konfirmasi untuk kembali ke menu pilihan game. Tombol Home di pojok kanan atas menampilkan dialog konfirmasi sebelum kembali ke Home Screen."
            )
        )

        addSectionHeader("9. Performa, Stabilitas & Backup")
        addCard(
            listOf(
                "Indeks File Latar Belakang (WorkManager)" to "Indexing file (Internal, SD Card, dan USB OTG) berjalan periodik di background melalui WorkManager sehingga tidak memicu layar blank 5 detik saat Clear Recent.",
                "Cache Ikon (LruCache) & State ViewModel" to "Seluruh ikon aplikasi di-cache di memori dengan LruCache dan tata letak Home/Dock disimpan di ViewModel agar pemulihan setelah Clear Recent instan dan ikon yang sudah di-pin tetap aman.",
                "Spesifikasi RAM & Optimasi" to "Minimal RAM 3 GB · Rekomendasi 4 GB. Mode Teks melepaskan cache ikon asli sehingga penggunaan RAM jauh lebih rendah.",
                "Mode Performa & Loading Lingkaran (>200ms)" to "Operasi yang memakan waktu lebih dari 200ms (backup/restore, file picker, perpindahan Mode Teks) otomatis menampilkan floating popup loading lingkaran sampai proses selesai.",
                "Badge Notifikasi Hijau" to "Menampilkan lingkaran hijau dan jumlah notifikasi belum terbaca langsung pada ikon aplikasi.",
                "Wajib Export Sebelum Update" to "Selalu Export backup JSON (sudah mencakup seluruh pengaturan, kategori aplikasi, dan Quick Notes) sebelum memasang pembaruan dari ${AppConstants.GITHUB_URL}."
            )
        )
    }

    private fun addSectionHeader(title: String) {
        val tv = TextView(this).apply {
            text = title
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (currentPalette.isLight) currentPalette.iconTint else currentPalette.primary)
            setPadding(dp(4), dp(14), dp(4), dp(8))
        }
        binding.helpContentContainer.addView(tv)
    }

    private fun addCard(items: List<Pair<String, String>>) {
        val density = resources.displayMetrics.density
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = ThemeManager.makeOutlinedDrawable(
                fillColor = currentPalette.cardBg,
                borderColor = ThemeManager.getOutlineColor(currentPalette.id, if (currentPalette.isLight) 160 else 110),
                cornerDp = 12f,
                strokeDp = 1f,
                density = density
            )
            setPadding(dp(14), dp(10), dp(14), dp(10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(8) }
        }
        items.forEachIndexed { idx, (heading, body) ->
            val h = TextView(this).apply {
                text = heading
                textSize = 13.5f
                setTypeface(null, Typeface.BOLD)
                setTextColor(currentPalette.textPrimary)
                setPadding(0, if (idx == 0) 0 else dp(10), 0, dp(2))
            }
            val b = TextView(this).apply {
                text = body
                textSize = 12.5f
                setTextColor(currentPalette.textSecondary)
                setLineSpacing(2f, 1.15f)
            }
            card.addView(h)
            card.addView(b)
        }
        binding.helpContentContainer.addView(card)
    }

    private fun addNote(text: String) {
        val tv = TextView(this).apply {
            this.text = text
            textSize = 12f
            setTextColor(currentPalette.textSecondary)
            setPadding(dp(6), dp(2), dp(6), dp(8))
        }
        binding.helpContentContainer.addView(tv)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
