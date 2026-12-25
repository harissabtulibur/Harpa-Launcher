package com.harissabtulibur.harpalauncher.ui.settings

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.harissabtulibur.harpalauncher.AppConstants
import com.harissabtulibur.harpalauncher.BuildConfig
import com.harissabtulibur.harpalauncher.databinding.ActivityAboutBinding
import com.harissabtulibur.harpalauncher.util.ThemeManager
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.Locale

class AboutActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAboutBinding
    private var currentPalette: ThemeManager.ThemePalette = ThemeManager.getPalette("blue")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.aboutToolbar.setNavigationOnClickListener { finish() }
        currentPalette = ThemeManager.getPalette(ThemeManager.getThemeColor(this))
        applyTheme(currentPalette.id)
        lifecycleScope.launch {
            ThemeManager.themeColorFlow.collectLatest { colorId ->
                currentPalette = ThemeManager.getPalette(colorId)
                applyTheme(colorId)
                populateLists()
            }
        }

        binding.aboutAppName.text = "Nama Aplikasi: ${AppConstants.APP_NAME}"
        binding.aboutVersion.text = "Versi: ${AppConstants.VERSION_NAME} (${AppConstants.VERSION_CODE})"
        binding.aboutVariantBadge.text =
            "Varian: ${BuildConfig.FLAVOR_LABEL} · Min RAM ${BuildConfig.MIN_RAM_GB} GB (Rek. ${BuildConfig.REC_RAM_GB} GB)"
        binding.aboutAuthor.text = "Author: ${AppConstants.AUTHOR}"
        binding.aboutDescription.text = "Deskripsi: ${AppConstants.DESCRIPTION}"
        binding.aboutCopyright.text = "Copyright: ${AppConstants.COPYRIGHT}"
        binding.aboutSystemText.text = buildSystemInfoText()

        populateLists()

        binding.btnCheckUpdate.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Wajib Export Sebelum Update")
                .setMessage(
                    "Sebelum mengunduh atau menginstall ulang versi terbaru ${AppConstants.APP_NAME}, wajib Export backup pengaturan & layout terlebih dahulu melalui menu Pengaturan → Export Backup.\n\nSetelah versi baru terinstall, gunakan Import Backup agar seluruh layout dan pengaturan tetap sama."
                )
                .setPositiveButton("Sudah Export, Cek Update") { _, _ ->
                    runCatching {
                        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppConstants.GITHUB_RELEASES_URL)))
                    }.onFailure {
                        Toast.makeText(this, "Tidak dapat membuka halaman rilis GitHub.", Toast.LENGTH_SHORT).show()
                    }
                }
                .setNegativeButton("Buka Pengaturan Export") { _, _ ->
                    startActivity(Intent(this, LauncherSettingsActivity::class.java))
                    finish()
                }
                .show()
        }

        binding.btnShareApp.setOnClickListener {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(
                    Intent.EXTRA_TEXT,
                    "${AppConstants.APP_NAME} v${AppConstants.VERSION_NAME} (${BuildConfig.FLAVOR_LABEL})\n${AppConstants.DESCRIPTION}\n${AppConstants.GITHUB_URL}"
                )
            }
            startActivity(Intent.createChooser(shareIntent, "Bagikan ${AppConstants.APP_NAME}"))
        }

        binding.btnOpenGithub.setOnClickListener {
            runCatching {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppConstants.GITHUB_URL)))
            }.onFailure {
                Toast.makeText(this, "Browser tidak ditemukan.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun buildSystemInfoText(): String {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am?.getMemoryInfo(memInfo)
        val totalRamGb = if (memInfo.totalMem > 0L) {
            String.format(Locale.US, "%.1f GB", memInfo.totalMem / (1024.0 * 1024.0 * 1024.0))
        } else {
            "Tidak terbaca"
        }
        val availRamMb = (memInfo.availMem / (1024L * 1024L)).coerceAtLeast(0L)
        val abi = Build.SUPPORTED_ABIS.firstOrNull().orEmpty().ifBlank { "unknown" }
        val hw = Build.HARDWARE.orEmpty().ifBlank { Build.BOARD.orEmpty() }
        val modeNote = when {
            BuildConfig.IS_ANDROID_GO -> "Mode Android Go aktif (izin overlay dinonaktifkan)"
            BuildConfig.IS_LITE -> "Mode Lite aktif (cache & indeks lebih ringan)"
            else -> "Mode Utama penuh (seluruh fitur & overlay aktif)"
        }
        return buildString {
            append("• Android: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})\n")
            append("• RAM Perangkat: $totalRamGb (Tersedia ~${availRamMb} MB)\n")
            append("• Syarat Varian Ini: Min ${BuildConfig.MIN_RAM_GB} GB · Rek ${BuildConfig.REC_RAM_GB} GB\n")
            append("• CPU / ABI: $abi ($hw)\n")
            append("• Model: ${Build.MANUFACTURER} ${Build.MODEL}\n")
            append("• GPU / Render: Android Hardware Canvas & WebView Lokal\n")
            append("• Status Varian: $modeNote")
        }
    }

    private fun populateLists() {
        val p = currentPalette
        val features = listOf(
            "Radial HUD" to "Akses cepat lingkaran & toggle sistem dari Home Screen.",
            "Search Bar Universal" to "Cari aplikasi, file, activity, kontak, dan perintah cepat.",
            "hpcalc" to "Kalkulator basic/scientific & konverter satuan/kurs mengambang.",
            "App Drawer & Mode Teks" to "Grid/list kategori otomatis, mode hemat RAM, slider A–Z.",
            "Harpa Manager" to "File explorer Internal/SD/OTG, pencarian rekursif, Shizuku/ADB.",
            "Harpa Viewer" to "Read-only DOCX, XLSX multi-sheet, PPTX 16:9, PDF, gambar, teks.",
            "Notesly" to "Catatan offline auto-save dengan HUD aksi & simpan ke device.",
            "AudioPlayer & VidPlay" to "Pemutar media mengambang dengan kecepatan hingga 2x.",
            "Harpa Games" to "6 game offline ringan dengan saldo hpoint & sewa games.",
            "Backup & Cache Otomatis" to "Export/Import JSON & pembersihan cache harian pukul 03:00."
        )
        populateCardList(binding.aboutFeaturesCard, features, p)

        // Riwayat Pembaruan: tambahan baru di atas, item lama tetap dipertahankan di bawah.
        // Hanya mencantumkan fitur baru dan revisi (bukan daftar perbaikan error).
        val changelog = listOf(
            "v1.0.0 — Rilis Terbaru" to listOf(
                "• 3 varian APK resmi: HarpaLauncher.apk (Utama), HarpaLauncherLite.apk (Lite), dan HarpaLauncherGo.apk (Android Go).",
                "• Penambahan aturan versi 1.0.0 dengan batas digit revisi akhir maksimal 5 (setelah 1.0.5 lanjut ke 1.1.0).",
                "• Kalkulator & konverter mengambang 'hpcalc' setengah layar di bawah Search Bar (Basic, Scientific, Satuan offline, dan Kurs).",
                "• HUD tahan catatan di Notesly (Hapus, Rename ekstensi, Simpan ke Device via Harpa Manager).",
                "• Pencarian rekursif seluruh folder penyimpanan aktif dengan auto keyboard di Harpa Manager.",
                "• Peningkatan rendering bentuk/gambar DOCX, tata letak XLSX/PPTX, serta Zoom Out viewer hingga 10%.",
                "• Pembersihan cache otomatis setiap hari pukul 03:00 subuh.",
                "• Penyederhanaan pencarian Instagram menjadi pencarian dasar langsung tanpa hashtag/filter.",
                "• Pembaruan nama menu menjadi 'Panduan & Info' serta daftar fitur & riwayat pembaruan di menu Tentang."
            ),
            "Fitur Sebelumnya (Dipertahankan)" to listOf(
                "• Integrasi 6 game offline di Harpa Games (Pinball, Catur, Ludo, Slot Olympus 5×5, Spaceman, Dice Betting) & fitur Sewa Games.",
                "• Audio BGM & SFX prosedural bebas hak cipta di Harpa Games.",
                "• Pemutar media mengambang Harpa AudioPlayer (latar belakang + ikon overlay) & Harpa VidPlay (full screen + gestur).",
                "• Harpa Manager dengan panel kapasitas ala Windows, bookmark, multi-select, tombol panah atas, dan integrasi Shizuku/ADB.",
                "• Radial HUD dengan aksi cepat sistem, slider Kecerahan/Volume, dan Jam & Tanggal geser/resize.",
                "• Mode Teks Ultra Minimalis, 10 Warna Aksen & 10 Warna Tema terpisah, dan Backup/Restore JSON."
            )
        )

        val logCard = binding.aboutChangelogCard
        logCard.removeAllViews()
        changelog.forEachIndexed { sIdx, (heading, lines) ->
            val h = TextView(this).apply {
                text = heading
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(if (p.isLight) p.iconTint else p.primary)
                setPadding(0, if (sIdx == 0) 0 else dp(10), 0, dp(4))
            }
            logCard.addView(h)
            lines.forEach { line ->
                val tv = TextView(this).apply {
                    text = line
                    textSize = 12.2f
                    setTextColor(p.textSecondary)
                    setLineSpacing(2f, 1.15f)
                    setPadding(0, dp(2), 0, dp(2))
                }
                logCard.addView(tv)
            }
        }
    }

    private fun populateCardList(container: LinearLayout, items: List<Pair<String, String>>, p: ThemeManager.ThemePalette) {
        container.removeAllViews()
        items.forEachIndexed { idx, (name, desc) ->
            val row = TextView(this).apply {
                text = "• $name — $desc"
                textSize = 12.4f
                setTextColor(p.textSecondary)
                setLineSpacing(2f, 1.15f)
                setPadding(0, if (idx == 0) 0 else dp(4), 0, dp(2))
            }
            container.addView(row)
        }
    }

    private fun applyTheme(colorId: String) {
        val p = ThemeManager.getPalette(colorId)
        val density = resources.displayMetrics.density
        binding.aboutRoot.setBackgroundColor(p.background)
        binding.aboutScroll.setBackgroundColor(p.background)
        binding.aboutToolbar.setBackgroundColor(p.surface)
        binding.aboutToolbar.setTitleTextColor(p.textPrimary)
        binding.aboutToolbar.navigationIcon?.setTintList(ColorStateList.valueOf(p.iconTint))
        binding.aboutAppName.setTextColor(p.textPrimary)
        binding.aboutVersion.setTextColor(p.textPrimary)
        binding.aboutVariantBadge.setTextColor(if (p.isLight) p.iconTint else p.primary)
        binding.aboutAuthor.setTextColor(p.textPrimary)
        binding.aboutDescription.setTextColor(p.textSecondary)
        binding.aboutCopyright.setTextColor(p.textSecondary)
        binding.aboutSystemHeader.setTextColor(p.textPrimary)
        binding.aboutFeaturesHeader.setTextColor(p.textPrimary)
        binding.aboutChangelogHeader.setTextColor(p.textPrimary)
        binding.aboutSystemText.setTextColor(p.textSecondary)

        val cardBg = {
            ThemeManager.makeOutlinedDrawable(
                fillColor = p.cardBg,
                borderColor = ThemeManager.getOutlineColor(p.id, if (p.isLight) 160 else 110),
                cornerDp = 12f,
                strokeDp = 1f,
                density = density
            )
        }
        binding.aboutSystemCard.background = cardBg()
        binding.aboutFeaturesCard.background = cardBg()
        binding.aboutChangelogCard.background = cardBg()

        binding.btnCheckUpdate.backgroundTintList = ColorStateList.valueOf(p.primary)
        binding.btnCheckUpdate.setTextColor(ThemeManager.getContrastTextColor(p.primary))
        binding.btnOpenGithub.strokeColor = ColorStateList.valueOf(ThemeManager.getOutlineColor(p.id, 210))
        binding.btnOpenGithub.setTextColor(p.textPrimary)
        window.statusBarColor = p.surface
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
