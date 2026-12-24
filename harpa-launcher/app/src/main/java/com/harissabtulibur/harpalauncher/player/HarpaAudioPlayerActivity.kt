package com.harissabtulibur.harpalauncher.player

import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.View
import android.widget.SeekBar
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.harissabtulibur.harpalauncher.HarpaLauncherApp
import com.harissabtulibur.harpalauncher.data.FileCategory
import com.harissabtulibur.harpalauncher.data.IndexedFileItem
import com.harissabtulibur.harpalauncher.databinding.ActivityHarpaAudioPlayerBinding
import com.harissabtulibur.harpalauncher.util.AccentColorHelper
import com.harissabtulibur.harpalauncher.util.ThemeManager
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class HarpaAudioPlayerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHarpaAudioPlayerBinding
    private var isUserSeeking = false
    private var accentColorInt: Int = Color.parseColor("#3B82F6")
    private var currentPalette: ThemeManager.ThemePalette = ThemeManager.getPalette("blue")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHarpaAudioPlayerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        currentPalette = ThemeManager.getPalette(ThemeManager.getThemeColor(this))
        applyTheme()
        lifecycleScope.launch {
            runCatching {
                val app = application as HarpaLauncherApp
                accentColorInt = AccentColorHelper.getColorInt(app.preferences.getSettings().accentColor)
                applyTheme()
            }
        }
        lifecycleScope.launch {
            ThemeManager.themeColorFlow.collectLatest { id ->
                currentPalette = ThemeManager.getPalette(id)
                applyTheme()
            }
        }

        handlePlayIntentIfProvided(intent)

        // Tap outside card hides popup (music keeps playing in background!)
        binding.audioBackdrop.setOnClickListener { finish() }
        binding.btnAudioClose.setOnClickListener { finish() }
        binding.btnAudioStop.setOnClickListener {
            HarpaAudioService.sendAction(this, HarpaAudioService.ACTION_STOP)
            finish()
        }
        binding.btnAudioPlayPause.setOnClickListener {
            HarpaAudioService.sendAction(this, HarpaAudioService.ACTION_TOGGLE_PLAY)
        }
        binding.btnAudioBack10.setOnClickListener {
            HarpaAudioService.sendAction(this, HarpaAudioService.ACTION_SEEK_BY) {
                putExtra(HarpaAudioService.EXTRA_SEEK_DELTA_MS, -10_000L)
            }
        }
        binding.btnAudioFwd10.setOnClickListener {
            HarpaAudioService.sendAction(this, HarpaAudioService.ACTION_SEEK_BY) {
                putExtra(HarpaAudioService.EXTRA_SEEK_DELTA_MS, 10_000L)
            }
        }
        binding.btnAudioSpeed.setOnClickListener {
            HarpaAudioService.sendAction(this, HarpaAudioService.ACTION_CYCLE_SPEED)
        }
        binding.audioOverlayHint.setOnClickListener {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
                runCatching {
                    startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
            }
        }

        binding.audioSeekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    val dur = HarpaAudioService.state.value.durationMs
                    val target = (dur * progress) / 1000L
                    binding.audioCurrentTime.text = HarpaMediaTypes.formatDuration(target)
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isUserSeeking = true
            }
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val dur = HarpaAudioService.state.value.durationMs
                val target = (dur * (seekBar?.progress ?: 0)) / 1000L
                isUserSeeking = false
                HarpaAudioService.sendAction(this@HarpaAudioPlayerActivity, HarpaAudioService.ACTION_SEEK_TO) {
                    putExtra(HarpaAudioService.EXTRA_SEEK_MS, target)
                }
            }
        })

        lifecycleScope.launch {
            HarpaAudioService.state.collectLatest { st ->
                renderState(st)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePlayIntentIfProvided(intent)
    }

    override fun onResume() {
        super.onResume()
        updateOverlayHint()
        HarpaAudioService.sendAction(this, HarpaAudioService.ACTION_REFRESH_OVERLAY)
    }

    private fun handlePlayIntentIfProvided(intent: Intent?) {
        if (intent == null) return
        val path = intent.getStringExtra(EXTRA_PATH).orEmpty()
        val uri = intent.getStringExtra(EXTRA_URI).orEmpty()
        if (path.isBlank() && uri.isBlank()) return
        val item = IndexedFileItem(
            id = intent.getLongExtra(EXTRA_ID, 0L),
            name = intent.getStringExtra(EXTRA_NAME).orEmpty().ifBlank { "Audio" },
            path = path,
            mimeType = intent.getStringExtra(EXTRA_MIME).orEmpty(),
            extension = intent.getStringExtra(EXTRA_EXT).orEmpty(),
            category = FileCategory.AUDIO,
            sizeBytes = intent.getLongExtra(EXTRA_SIZE, 0L),
            dateModified = intent.getLongExtra(EXTRA_DATE, 0L),
            folderName = intent.getStringExtra(EXTRA_FOLDER).orEmpty(),
            contentUri = uri
        )
        HarpaAudioService.startItem(this, item)
    }

    private fun renderState(st: HarpaAudioService.PlaybackState) {
        binding.audioTitleText.text = st.title.ifBlank { "Harpa AudioPlayer" }
        binding.audioFolderPathText.text = st.folderPath.ifBlank { "Tidak ada audio aktif" }
        binding.btnAudioSpeed.text = HarpaMediaTypes.speedLabel(st.speed)
        binding.btnAudioPlayPause.text = if (st.isPlaying) "⏸" else "▶"
        binding.audioTotalTime.text = HarpaMediaTypes.formatDuration(st.durationMs)
        if (!isUserSeeking) {
            binding.audioCurrentTime.text = HarpaMediaTypes.formatDuration(st.positionMs)
            val progress = if (st.durationMs > 0L) {
                ((st.positionMs * 1000L) / st.durationMs).toInt().coerceIn(0, 1000)
            } else 0
            binding.audioSeekBar.progress = progress
        }
        if (st.errorMessage.isNotBlank()) {
            Toast.makeText(this, st.errorMessage, Toast.LENGTH_SHORT).show()
        }
        updateOverlayHint()
    }

    private fun updateOverlayHint() {
        val canOverlay = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(this)
        binding.audioOverlayHint.text = if (canOverlay) {
            "Tutup popup tetap memutar di latar belakang • Tahan ikon overlay untuk buka lagi"
        } else {
            "Ketuk di sini untuk izinkan Ikon Overlay Mengambang di atas aplikasi lain"
        }
    }

    private fun applyTheme() {
        val p = currentPalette
        val density = resources.displayMetrics.density
        binding.audioPopupCard.background = ThemeManager.makeOutlinedDrawable(
            fillColor = p.surface,
            borderColor = accentColorInt,
            cornerDp = 18f,
            strokeDp = 1.5f,
            density = density
        )
        binding.audioIconBadge.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(accentColorInt)
        }
        binding.audioIconBadge.imageTintList = ColorStateList.valueOf(Color.WHITE)
        binding.audioTitleText.setTextColor(p.textPrimary)
        binding.audioFolderPathText.setTextColor(p.textSecondary)
        binding.audioCurrentTime.setTextColor(p.textSecondary)
        binding.audioTotalTime.setTextColor(p.textSecondary)
        binding.audioOverlayHint.setTextColor(p.textSecondary)
        binding.btnAudioClose.imageTintList = ColorStateList.valueOf(p.iconTint)

        binding.audioSeekBar.progressTintList = ColorStateList.valueOf(accentColorInt)
        binding.audioSeekBar.thumbTintList = ColorStateList.valueOf(accentColorInt)

        binding.btnAudioPlayPause.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(22).toFloat()
            setColor(accentColorInt)
        }
        binding.btnAudioPlayPause.setTextColor(Color.WHITE)

        val chipBg = ThemeManager.makeOutlinedDrawable(
            fillColor = p.cardBg,
            borderColor = ThemeManager.getOutlineColor(p.id, 130),
            cornerDp = 10f,
            strokeDp = 1f,
            density = density
        )
        binding.btnAudioSpeed.background = chipBg
        binding.btnAudioSpeed.setTextColor(p.textPrimary)
        binding.btnAudioBack10.background = chipBg.constantState?.newDrawable()?.mutate() ?: chipBg
        binding.btnAudioBack10.setTextColor(p.textPrimary)
        binding.btnAudioFwd10.background = chipBg.constantState?.newDrawable()?.mutate() ?: chipBg
        binding.btnAudioFwd10.setTextColor(p.textPrimary)
        binding.btnAudioStop.background = chipBg.constantState?.newDrawable()?.mutate() ?: chipBg
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    companion object {
        private const val EXTRA_ID = "id"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_PATH = "path"
        private const val EXTRA_MIME = "mime"
        private const val EXTRA_EXT = "ext"
        private const val EXTRA_SIZE = "size"
        private const val EXTRA_DATE = "date"
        private const val EXTRA_FOLDER = "folder"
        private const val EXTRA_URI = "uri"

        fun createIntent(context: Context, item: IndexedFileItem): Intent {
            return Intent(context, HarpaAudioPlayerActivity::class.java).apply {
                putExtra(EXTRA_ID, item.id)
                putExtra(EXTRA_NAME, item.name)
                putExtra(EXTRA_PATH, item.path)
                putExtra(EXTRA_MIME, item.mimeType)
                putExtra(EXTRA_EXT, item.extension)
                putExtra(EXTRA_SIZE, item.sizeBytes)
                putExtra(EXTRA_DATE, item.dateModified)
                putExtra(EXTRA_FOLDER, item.folderName)
                putExtra(EXTRA_URI, item.contentUri)
            }
        }
    }
}
