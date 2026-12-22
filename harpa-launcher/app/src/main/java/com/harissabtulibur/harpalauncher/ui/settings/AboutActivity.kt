package com.harissabtulibur.harpalauncher.ui.settings

import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.harissabtulibur.harpalauncher.AppConstants
import com.harissabtulibur.harpalauncher.databinding.ActivityAboutBinding
import com.harissabtulibur.harpalauncher.util.ThemeManager
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class AboutActivity : AppCompatActivity() {

    private lateinit var binding: ActivityAboutBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityAboutBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.aboutToolbar.setNavigationOnClickListener { finish() }
        applyTheme(ThemeManager.getThemeColor(this))
        lifecycleScope.launch {
            ThemeManager.themeColorFlow.collectLatest { colorId ->
                applyTheme(colorId)
            }
        }

        binding.aboutAppName.text = "Nama Aplikasi: ${AppConstants.APP_NAME}"
        binding.aboutVersion.text = "Versi: ${AppConstants.VERSION_NAME} (${AppConstants.VERSION_CODE})"
        binding.aboutAuthor.text = "Author: ${AppConstants.AUTHOR}"
        binding.aboutDescription.text = "Deskripsi: ${AppConstants.DESCRIPTION}"
        binding.aboutCopyright.text = "Copyright: ${AppConstants.COPYRIGHT}"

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
                    "${AppConstants.APP_NAME} v${AppConstants.VERSION_NAME}\n${AppConstants.DESCRIPTION}\n${AppConstants.GITHUB_URL}"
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

    private fun applyTheme(colorId: String) {
        val p = ThemeManager.getPalette(colorId)
        binding.aboutRoot.setBackgroundColor(p.background)
        binding.aboutToolbar.setBackgroundColor(p.surface)
        binding.aboutToolbar.setTitleTextColor(p.textPrimary)
        binding.aboutToolbar.navigationIcon?.setTintList(ColorStateList.valueOf(p.iconTint))
        binding.aboutAppName.setTextColor(p.textPrimary)
        binding.aboutVersion.setTextColor(p.textPrimary)
        binding.aboutAuthor.setTextColor(p.textPrimary)
        binding.aboutDescription.setTextColor(p.textSecondary)
        binding.aboutCopyright.setTextColor(p.textSecondary)
        binding.btnCheckUpdate.backgroundTintList = ColorStateList.valueOf(p.primary)
        binding.btnCheckUpdate.setTextColor(ThemeManager.getContrastTextColor(p.primary))
        binding.btnOpenGithub.strokeColor = ColorStateList.valueOf(ThemeManager.getOutlineColor(p.id, 210))
        binding.btnOpenGithub.setTextColor(p.textPrimary)
        window.statusBarColor = p.surface
    }
}
