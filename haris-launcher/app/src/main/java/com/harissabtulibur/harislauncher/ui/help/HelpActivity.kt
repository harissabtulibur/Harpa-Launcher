package com.harissabtulibur.harislauncher.ui.help

import android.graphics.Typeface
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.harissabtulibur.harislauncher.AppConstants
import com.harissabtulibur.harislauncher.R
import com.harissabtulibur.harislauncher.data.contacts.ContactSearchRepository
import com.harissabtulibur.harislauncher.databinding.ActivityHelpBinding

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

        addSectionHeader("1. Cara Penggunaan Dasar")
        addCard(
            listOf(
                "Tahan Area Kosong Home" to "Membuka HUD Radial — tahan lalu langsung geser ke pilihan (Pengaturan, Widget, My Apps, Search, Quick Actions, Wallpaper).",
                "Jam & Tanggal Home" to "Ketuk sekali untuk membuka aplikasi Jam/Alarm Android. Tahan untuk menggeser (drag) posisi jam tanpa terganggu HUD.",
                "Swipe Up / Swipe Down" to "Geser ke atas membuka App Drawer. Geser ke bawah di dalam App Drawer kembali ke Home Screen.",
                "Tombol Home Navigasi" to "Menekan tombol Home selalu kembali ke layar utama, termasuk saat sedang mengetik di Search Bar atau membuka menu lain.",
                "Folder & Drag Ikon" to "Tahan dan geser ikon ke atas ikon lain untuk membuat folder. Tahan ikon di Dock untuk mengurutkan ulang (maks. 7 ikon).",
                "Geser Hasil Search" to "Geser layar hasil pencarian ke kiri atau kanan untuk berpindah tab filter (Semua, Apps, Activities, Kontak, Files, dll.).",
                "Tombol Enter di Search" to "Jika sudah ada hasil yang cocok, Enter hanya menyembunyikan keyboard (tidak membuka Chrome). Chrome hanya dibuka jika tidak ada hasil sama sekali."
            )
        )

        addSectionHeader("2. Perintah Kata Kunci → Ikon (Search Bar)")
        addCard(
            ContactSearchRepository.PRESET_KEYWORDS.map { preset ->
                val aliasesText = preset.aliases.joinToString(" / ") { "$it <kata kunci>" }
                "${preset.label} ($aliasesText)" to "${preset.description}\nContoh: \"${preset.exampleQuery}\""
            }
        )
        addNote(
            "Anda dapat mencentang aplikasi terinstall mana saja yang ingin dijadikan perintah kata kunci di Pengaturan → Search & Ikon, atau menambahkan template URL kustom sendiri."
        )

        addSectionHeader("3. Daftar Activity Launcher Penting & Fungsinya")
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

        addSectionHeader("4. Fitur Tambahan & Optimasi")
        addCard(
            listOf(
                "Indeks Semua File (SD Card & OTG)" to "Harpa Launcher memindai file di memori internal, SD Card, dan USB OTG yang terhubung secara otomatis saat izin diberikan.",
                "Mode Performa (Normal / Hemat RAM)" to "Atur di Pengaturan → Performa & Loading. Mode Hemat RAM menjaga penggunaan memori tetap rendah dengan layar loading pemulihan jika sistem me-refresh RAM.",
                "Indikator Loading (Bar / Popup)" to "Pilih tampilan loading berupa garis tipis (Bar) di bawah Search Bar atau popup mengambang untuk proses yang memerlukan waktu.",
                "Pengaturan Grid ala Windows" to "Menu Pengaturan dikelompokkan dalam grid kategori 2 kolom agar cepat dicari tanpa perlu menggulir panjang.",
                "Badge Notifikasi Hijau" to "Menampilkan lingkaran hijau dan jumlah notifikasi belum terbaca langsung pada ikon aplikasi.",
                "Wajib Export Sebelum Update" to "Selalu Export backup JSON sebelum memasang pembaruan dari ${AppConstants.GITHUB_URL} agar tata letak tetap aman."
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
