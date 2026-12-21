package com.harissabtulibur.harpalauncher.ui.help

import android.graphics.Typeface
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.harissabtulibur.harpalauncher.AppConstants
import com.harissabtulibur.harpalauncher.R
import com.harissabtulibur.harpalauncher.data.contacts.ContactSearchRepository
import com.harissabtulibur.harpalauncher.databinding.ActivityHelpBinding

class HelpActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHelpBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHelpBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.helpToolbar.setNavigationOnClickListener { finish() }
        populateHelpContent()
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

        addSectionHeader("2. App Drawer, Mode Teks & Warna Aksen")
        addCard(
            listOf(
                "Mode Ultra Minimalis (Mode Teks — Tanpa Ikon & Hemat RAM)" to "Saat aktif: App Drawer menjadi daftar teks murni tanpa ikon sama sekali, sedangkan Home Screen (termasuk folder), Dock, My Apps, dan Search Bar berubah menjadi rounded square berhuruf awal sesuai Warna Aksen. Ikon asli tidak dimuat ke RAM saat Mode Teks aktif. Pergantian mode menampilkan popup loading lingkaran sampai selesai.",
                "Warna Aksen (6 Pilihan)" to "Buka Pengaturan → Dock & Tampilan → Warna Aksen. Default Biru, ditambah 5 pilihan lain: Hijau, Ungu, Oranye, Merah Rose, dan Toska.",
                "Auto-Organize Kategori Aplikasi" to "Saat aktif di Pengaturan → App Drawer, bilah kategori (Semua, Sosial, Media, Produktivitas, Belanja & Keuangan, Game, Utilitas, Lainnya) tampil di dalam App Drawer. Tekan tombol Edit atau Pengaturan untuk mengubah kategori tiap aplikasi.",
                "A–Z Quick Scroll Rail (Zoom Huruf Khusus Mode Teks)" to "Pada Mode Normal, rel huruf A–Z di kanan App Drawer hanya melompat cepat tanpa animasi. Saat Mode Teks aktif, menggeser jari di rel kanan akan memperbesar ukuran huruf yang sedang dipilih secara halus (tanpa bubble terpisah)."
            )
        )

        addSectionHeader("3. Simple Read-Only File Viewer & Quick Notes")
        addCard(
            listOf(
                "Viewer File Bawaan (Read-only & Tanpa Cache Gambar)" to "Mendukung PDF, DOC/DOCX, PPT/PPTX, XLS/XLSX/CSV, gambar (PNG/JPG/WEBP/GIF/BMP), dan teks (TXT/MD/JSON/LOG/XML/HTML/VCF). Dilengkapi tombol Zoom In (+), Zoom Out (−), Reset, cubit layar (pinch-to-zoom), serta lokasi file lengkap di bawah ukuran/ekstensi. Gambar dibuka murni di RAM dan tidak disimpan ke cache maupun penyimpanan.",
                "Klik Nama File untuk Jendela Lokasi" to "Ketuk nama file di bagian atas File Viewer untuk memunculkan floating window berisi nama folder, path lengkap, tombol Salin Path, dan Buka Folder.",
                "Buka Folder & Aplikasi Lain (Mi File Manager)" to "Gunakan tombol Folder untuk menuju direktori file atau tombol App Lain untuk membuka file dengan aplikasi eksternal, termasuk dukungan penuh untuk Mi File Manager (com.mi.android.globalFileexplorer) pada semua jenis file.",
                "Quick Notes (Notesly)" to "Buka dari Radial HUD → Notes. Beranda menampilkan grid catatan berisi judul dan cuplikan 3–5 kata pertama. Editor mendukung tab nama file, nomor baris, font monospace, status bar (jumlah baris/kata/karakter), simpan lokal dengan database Room, serta otomatis ikut di backup & restore JSON v3."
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

        addSectionHeader("6. Performa, Stabilitas & Backup")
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
            setTextColor(ContextCompat.getColor(context, R.color.accent_blue))
            setPadding(dp(4), dp(14), dp(4), dp(8))
        }
        binding.helpContentContainer.addView(tv)
    }

    private fun addCard(items: List<Pair<String, String>>) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_settings_row)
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
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                setPadding(0, if (idx == 0) 0 else dp(10), 0, dp(2))
            }
            val b = TextView(this).apply {
                text = body
                textSize = 12.5f
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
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
            setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
            setPadding(dp(6), dp(2), dp(6), dp(8))
        }
        binding.helpContentContainer.addView(tv)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
