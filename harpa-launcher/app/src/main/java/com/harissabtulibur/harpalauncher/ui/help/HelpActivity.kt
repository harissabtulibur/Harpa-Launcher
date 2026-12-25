package com.harissabtulibur.harpalauncher.ui.help

import android.content.res.ColorStateList
import android.graphics.Typeface
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.harissabtulibur.harpalauncher.AppConstants
import com.harissabtulibur.harpalauncher.BuildConfig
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

        binding.helpToolbar.title = "Panduan & Info"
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

        addSectionHeader("1. Prinsip Aplikasi & 3 Varian APK")
        addCard(
            listOf(
                "100% Offline, Gratis & Open Source" to "Harpa Launcher tidak mengunggah/mengunduh file pengguna ke internet, tanpa iklan, tanpa monetisasi, dan tanpa tracking. Satu-satunya permintaan internet opsional adalah pengambilan kurs mata uang terbaru saat Anda membuka tab Konversi Kurs di hpcalc.",
                "3 Varian Rilis (v${AppConstants.VERSION_NAME})" to "• HarpaLauncher.apk (Utama): semua fitur lengkap, minimal RAM 3 GB (rekomendasi 4 GB).\n• HarpaLauncherLite.apk (Lite): dioptimalkan untuk minimal RAM 2 GB dengan batas cache ikon, indeks & gambar lebih ringan.\n• HarpaLauncherGo.apk (Android Go): optimasi setara Lite tanpa izin overlay layar penuh yang tidak didukung Android Go.",
                "Varian Terpasang Saat Ini" to "${BuildConfig.FLAVOR_LABEL} · Minimal RAM ${BuildConfig.MIN_RAM_GB} GB (Rekomendasi ${BuildConfig.REC_RAM_GB} GB).",
                "Pembersihan Cache Otomatis (03:00 Subuh)" to "Cache sementara aplikasi (cacheDir, codeCacheDir, cache ikon RAM) dibersihkan otomatis setiap hari pukul 03:00 waktu lokal melalui WorkManager tanpa menghapus catatan, database, backup, atau pengaturan."
            )
        )

        addSectionHeader("2. Cara Penggunaan Dasar, Radial HUD & Gesture")
        addCard(
            listOf(
                "Radial HUD (Area Kosong Home Screen)" to "Tahan area kosong di Home Screen untuk membuka Radial HUD berisi akses cepat ke My Apps, Harpa Mngr, Notes, Viewer (file terakhir), Search, Pengaturan, dan roda Actions. Tahan lingkaran tengah HUD 1 detik untuk kembali ke menu utama HUD.",
                "Slider Kecerahan, Volume & Toggle Sistem" to "Saat HUD terbuka di Home Screen, slider Kecerahan, Volume Media, dan toggle WiFi, Bluetooth, Lokasi, serta Orientasi tersedia langsung.",
                "Jam & Tanggal Home (Drag & Resize)" to "Ketuk untuk membuka aplikasi Jam/Alarm. Tahan untuk memindahkan posisi atau mengubah ukuran melalui sudut kanan bawah (◢).",
                "Swipe Up / Swipe Down & Tombol Home" to "Geser atas di Home membuka App Drawer, geser bawah di paling atas Drawer kembali ke Home. Menekan tombol Home selalu kembali ke layar utama dan membersihkan teks Search Bar.",
                "Folder, Dock & Widget" to "Tahan dan seret ikon ke ikon lain untuk membuat folder. Dock mendukung hingga 7 ikon. Widget dapat dipindah dan diubah ukurannya."
            )
        )

        addSectionHeader("3. App Drawer, Mode Teks, Slider A–Z & Tema")
        addCard(
            listOf(
                "Mode Teks (Ultra Minimalis Hemat RAM)" to "App Drawer menjadi daftar teks murni tanpa ikon asli. Home Screen, folder, Dock, My Apps, dan Search Bar memakai rounded square berhuruf awal sesuai Warna Aksen.",
                "Slider A–Z App Drawer (RoundedSquare Zoom)" to "Saat Mode Teks aktif dan Anda menggeser jari di rel huruf A–Z kanan, indikator RoundedSquare berborder aksen tampil dengan animasi zoom huruf yang sedang dipilih.",
                "Warna Aksen & Warna Tema (10 Pilihan Terpisah)" to "Pengaturan → Dock & Tampilan menyediakan 10 pilihan Warna Aksen dan 10 Warna Tema terpisah yang langsung diterapkan ke seluruh layar tanpa restart.",
                "Auto-Organize Kategori Aplikasi" to "Kelompokkan aplikasi otomatis ke kategori (Semua, Sosial, Media, Produktivitas, Belanja & Keuangan, Game, Utilitas, Lainnya) dan atur manual tiap aplikasi dari Pengaturan."
            )
        )

        addSectionHeader("4. Search Bar Universal & hpcalc (Kalkulator + Konverter)")
        addCard(
            listOf(
                "hpcalc (Kalkulator & Konverter Mengambang)" to "Ketik 'hpcalc' di awal Search Bar untuk membuka popup mengambang setinggi setengah layar tepat di bawah Search Bar. Tersedia menu kanan untuk berpindah antara: Kalkulator Basic (default), Kalkulator Scientific (sin, cos, tan, log, ln, √, x², xʸ, π, e, !, %), Konversi Satuan offline (Berat, Panjang, Suhu, Luas, Volume, Kecepatan, Waktu, Data), dan Konversi Kurs (offline default + pembaruan kurs opsional saat tab Kurs dibuka).",
                "Hasil File & Pencarian Aplikasi" to "Ketuk untuk membuka langsung dengan viewer/player bawaan. Tahan hasil file untuk membuka HUD aksi: Buka, Harpa Mngr, Buka dengan..., dan Detail path (bisa disalin). Jika teks dicari di Search Bar lalu kembali ke Home, teks otomatis dibersihkan.",
                "Preset Kata Kunci Cepat (Termasuk Instagram Dasar)" to "Mendukung preset kata kunci aplikasi seperti youtube, gmail, wa, chrome, google, shopee, tokopedia, maps, spotify, playstore, tiktok, instagram (pencarian dasar langsung tanpa hashtag '#' dan tanpa filter akun/postingan), telegram, github, lazada, blibli."
            )
        )

        addCard(
            ContactSearchRepository.PRESET_KEYWORDS.map { preset ->
                val aliasesText = preset.aliases.joinToString(" / ") { "$it <kata kunci>" }
                "${preset.label} ($aliasesText)" to "${preset.description}\nContoh: \"${preset.exampleQuery}\""
            }
        )

        addSectionHeader("5. Harpa Manager (File Explorer Bawaan)")
        addCard(
            listOf(
                "Penyimpanan Internal, SD Card & USB OTG" to "Menampilkan panel kapasitas penyimpanan ala Windows (This PC) lengkap dengan progress bar, sisa kapasitas, dan akses cepat ke folder penting termasuk Android/data dan Android/obb.",
                "Pencarian Rekursif & Keyboard Otomatis" to "Saat menekan tombol Pencarian di Internal, Eksternal/SD Card, maupun USB OTG, keyboard otomatis muncul agar bisa langsung mengetik. Pencarian memindai seluruh subfolder di dalam penyimpanan yang sedang dibuka.",
                "Operasi File & HUD Long-Press" to "Tahan file/folder untuk membuka Radial HUD aksi (Buka, Salin, Pindah, Rename, Bagikan, Detail, Hapus konfirmasi 2 lapis). Mendukung multi-select, bookmark, hidden files, mode Grid/List, dan tombol panah atas mengambang dengan transparansi yang dapat diatur.",
                "Simpan Posisi Terakhir & Shizuku/ADB" to "Posisi folder terakhir selalu dipertahankan saat kembali dari Home. Folder sistem terproteksi (Android/data & Android/obb) mendukung integrasi Shizuku/ADB dan SAF.",
                "Mode Simpan dari Notesly" to "Ketika memilih 'Simpan ke Device' dari Notesly, Harpa Manager terbuka dengan bilah 'SIMPAN' di bagian bawah untuk memilih folder tujuan penyimpanan catatan."
            )
        )

        addSectionHeader("6. Harpa Viewer (Office, PDF, Gambar & Teks)")
        addCard(
            listOf(
                "Word (.DOCX) — Bentuk, Textbox & Banyak Gambar" to "Mendukung rendering paragraf, heading, tabel, merge cell, highlight, warna teks, page break, textbox/shape (txbxContent, v:textbox, wps:txbx), serta banyak gambar inline dan anchored per halaman.",
                "Excel (.XLSX) & PowerPoint (.PPTX)" to "XLSX mendukung banyak sheet dengan tab pindah sheet, warna tema/indexed fallback, format angka/tanggal/mata uang rapi, border jelas, header beku, dan gambar tersemat. PPTX menampilkan slide rasio 16:9 lengkap dengan latar, teks terformat, tabel, shape, dan gambar.",
                "Zoom Out hingga 10%" to "Seluruh mode pratinjau (Gambar, PDF, Teks, CSV, dan Office Viewer) mendukung Zoom Out hingga 10% menggunakan tombol − / + / Reset maupun cubit layar (pinch-to-zoom).",
                "Read-Only & Lokasi File" to "Gambar dibuka langsung di RAM tanpa membuat cache disk. Ketuk nama file di header untuk melihat path lengkap, menyalin path, atau membuka foldernya di Harpa Manager."
            )
        )

        addSectionHeader("7. Notesly (Quick Notes)")
        addCard(
            listOf(
                "HUD Long-Press Notesly" to "Di beranda Notesly, tahan judul atau kartu catatan untuk membuka HUD dengan 3 pilihan: Hapus, Rename (bisa mengubah ekstensi manual seperti .txt, .md, .json), dan Simpan ke Device.",
                "Simpan ke Device via Harpa Manager" to "Pilih 'Simpan ke Device' untuk membuka Harpa Manager. Setelah mengetuk tombol SIMPAN dan file berhasil ditulis, aplikasi otomatis kembali ke beranda Notesly.",
                "Auto-Save & Nama Otomatis" to "Catatan tersimpan otomatis saat mengetik dan saat keluar aplikasi. Bila judul kosong, nama file memakai kata pertama isi catatan dengan ekstensi bawaan .txt."
            )
        )

        addSectionHeader("8. Harpa AudioPlayer & Harpa VidPlay")
        addCard(
            listOf(
                "Harpa AudioPlayer (Floating Media Player)" to "Default pemutar audio (MP3, M4A, WAV, FLAC, OGG, AAC, OPUS, WMA, dll) berupa floating popup dengan judul, path folder saja, slider, kontrol -10s / Play-Pause / +10s, kecepatan 1x / 1.5x / 2x, dan tombol Close.",
                "Latar Belakang & Overlay Musik" to "Musik tetap berjalan di latar belakang dengan kontrol notifikasi (Jeda/Putar & Tutup). Pada varian Utama & Lite (dengan izin Overlay), ikon mengambang kecil bisa digeser dan diatur transparansinya.",
                "Harpa VidPlay (Floating Video Player)" to "Default pemutar video (MP4, MKV, AVI, 3GP, MOV, M4V, WEBM, dll) dengan kecepatan 1x / 1.5x / 2x, gestur kiri/kanan ±10 detik, tahan layar 2x sementara, dan mode layar penuh."
            )
        )

        addSectionHeader("9. Harpa Games & Sewa Games (hpoint)")
        addCard(
            listOf(
                "6 Game Ringan Offline" to "Akses dari Radial HUD → My Apps → Harpa Games. Tersedia Pinball (timer 10 detik, bola +0.5d, tambah hpoint pasti), Catur (vs AI, Undo −5000 hpoint), Ludo (4 pemain + animasi langkah & dadu), Slot Olympus 5×5 (spin otomatis/cepat & beli scatter), Spaceman (grafik roket & history), dan Dice Betting (2 dadu <7, =7, >7).",
                "Saldo Awal & Sewa Games" to "Saldo awal 1.000.000 hpoint dengan animasi pergantian digit. Tersedia opsi 'sewa games 8640 hpoint/12 jam' (12 hpoint/menit) langsung di bawah Dice Betting.",
                "Audio BGM & SFX Bebas Hak Cipta" to "Seluruh musik latar dan efek suara dibuat secara prosedural lokal (100% offline, bebas royalti) dengan tombol bisu (🔊/🔇)."
            )
        )

        addSectionHeader("10. Activity Launcher & Backup")
        addCard(
            listOf(
                "Activity Launcher Penting" to "Akses cepat ke Ekstra Redup, Penghemat Data, Ukuran Layar (DPI), Opsi Developer, Penggunaan Data, Akses Notifikasi, Baterai, Tampilan, Aplikasi Default, Akses Semua File, dan Pengaturan APN.",
                "Wajib Export Backup Sebelum Update" to "Selalu Export backup JSON di Pengaturan → Export Backup (mencakup pengaturan, layout, kategori aplikasi, dan catatan Notesly) sebelum memasang versi terbaru dari ${AppConstants.GITHUB_URL}."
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

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
