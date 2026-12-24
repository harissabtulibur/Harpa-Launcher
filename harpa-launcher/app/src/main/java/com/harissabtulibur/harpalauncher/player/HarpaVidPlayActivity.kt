package com.harissabtulibur.harpalauncher.player

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.harissabtulibur.harpalauncher.HarpaLauncherApp
import com.harissabtulibur.harpalauncher.MainActivity
import com.harissabtulibur.harpalauncher.data.FileCategory
import com.harissabtulibur.harpalauncher.data.IndexedFileItem
import com.harissabtulibur.harpalauncher.databinding.ActivityHarpaVidplayBinding
import com.harissabtulibur.harpalauncher.util.AccentColorHelper
import com.harissabtulibur.harpalauncher.util.ThemeManager
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File

class HarpaVidPlayActivity : AppCompatActivity() {

    private lateinit var binding: ActivityHarpaVidplayBinding
    private lateinit var currentFile: IndexedFileItem
    private var openSource: String = SOURCE_MANAGER

    private var activeMediaPlayer: MediaPlayer? = null
    private var isPrepared = false
    private var isFullscreen = false
    private var isUserSeeking = false
    private var baseSpeed: Float = 1.0f
    private var isHoldingFastSpeed = false
    private var accentColorInt: Int = Color.parseColor("#3B82F6")
    private var currentPalette: ThemeManager.ThemePalette = ThemeManager.getPalette("blue")

    private val handler = Handler(Looper.getMainLooper())
    private val hideBadgeRunnable = Runnable {
        binding.vidGestureBadge.visibility = View.GONE
    }
    private val hideFsControlsRunnable = Runnable {
        if (isFullscreen) {
            binding.vidFsTopBar.visibility = View.GONE
            binding.vidFsBottomBar.visibility = View.GONE
            applyImmersiveSystemBars(true)
        }
    }
    private val progressRunnable = object : Runnable {
        override fun run() {
            if (isPrepared && !isUserSeeking) {
                val cur = runCatching { binding.vidVideoView.currentPosition.toLong() }.getOrDefault(0L)
                val dur = runCatching { binding.vidVideoView.duration.toLong() }.getOrDefault(0L)
                val formattedCur = HarpaMediaTypes.formatDuration(cur)
                val formattedDur = HarpaMediaTypes.formatDuration(dur)
                binding.vidCurrentTime.text = formattedCur
                binding.vidTotalTime.text = formattedDur
                binding.vidFsCurrentTime.text = formattedCur
                binding.vidFsTotalTime.text = formattedDur
                val progress = if (dur > 0L) ((cur * 1000L) / dur).toInt().coerceIn(0, 1000) else 0
                binding.vidSeekBar.progress = progress
                binding.vidFsSeekBar.progress = progress
                updatePlayPauseLabels()
            }
            if (!isFinishing && !isDestroyed) {
                handler.postDelayed(this, 300L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityHarpaVidplayBinding.inflate(layoutInflater)
        setContentView(binding.root)

        openSource = intent.getStringExtra(EXTRA_SOURCE).orEmpty().ifBlank { SOURCE_MANAGER }
        currentFile = IndexedFileItem(
            id = intent.getLongExtra(EXTRA_ID, 0L),
            name = intent.getStringExtra(EXTRA_NAME).orEmpty().ifBlank { "Video" },
            path = intent.getStringExtra(EXTRA_PATH).orEmpty(),
            mimeType = intent.getStringExtra(EXTRA_MIME).orEmpty(),
            extension = intent.getStringExtra(EXTRA_EXT).orEmpty(),
            category = FileCategory.VIDEO,
            sizeBytes = intent.getLongExtra(EXTRA_SIZE, 0L),
            dateModified = intent.getLongExtra(EXTRA_DATE, 0L),
            folderName = intent.getStringExtra(EXTRA_FOLDER).orEmpty(),
            contentUri = intent.getStringExtra(EXTRA_URI).orEmpty()
        )
        LastOpenedFileStore.save(this, currentFile)

        val folderOnly = HarpaMediaTypes.folderPathOnly(currentFile)
        binding.vidTitleText.text = currentFile.name
        binding.vidFolderPathText.text = folderOnly
        binding.vidFsTitleText.text = currentFile.name
        binding.vidFsFolderText.text = folderOnly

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

        setupControls()
        setupVideoGestures()
        setupSeekBars()
        setupBackNavigation()
        startVideoPlayback()
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                handleExitOrBack()
            }
        })
    }

    private fun handleExitOrBack() {
        if (openSource == SOURCE_SEARCH) {
            val homeIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(homeIntent)
            finish()
        } else {
            finish()
        }
    }

    private fun setupControls() {
        binding.vidBackdrop.setOnClickListener {
            if (!isFullscreen) handleExitOrBack()
        }
        binding.btnVidClose.setOnClickListener { handleExitOrBack() }
        binding.btnVidFsBack.setOnClickListener { handleExitOrBack() }
        binding.btnVidFullscreen.setOnClickListener { setFullscreen(true) }
        binding.btnVidFsMinimize.setOnClickListener { setFullscreen(false) }

        val togglePlay: (View) -> Unit = {
            if (isPrepared) {
                runCatching {
                    if (binding.vidVideoView.isPlaying) {
                        binding.vidVideoView.pause()
                    } else {
                        applySpeed(baseSpeed)
                        binding.vidVideoView.start()
                    }
                    updatePlayPauseLabels()
                    if (isFullscreen) scheduleHideFsControls()
                }
            }
        }
        binding.btnVidPlayPause.setOnClickListener(togglePlay)
        binding.btnVidFsPlayPause.setOnClickListener(togglePlay)

        val cycleSpeed: (View) -> Unit = {
            baseSpeed = HarpaMediaTypes.nextSpeed(baseSpeed)
            applySpeed(baseSpeed)
            val lbl = HarpaMediaTypes.speedLabel(baseSpeed)
            binding.btnVidSpeed.text = lbl
            binding.btnVidFsSpeed.text = lbl
            showGestureBadge("Kecepatan $lbl")
            if (isFullscreen) scheduleHideFsControls()
        }
        binding.btnVidSpeed.setOnClickListener(cycleSpeed)
        binding.btnVidFsSpeed.setOnClickListener(cycleSpeed)
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupVideoGestures() {
        val holdRunnable = Runnable {
            if (isPrepared) {
                isHoldingFastSpeed = true
                applySpeed(2.0f)
                showGestureBadge("⏩ 2x (Tahan)", autoHide = false)
            }
        }

        binding.vidTouchOverlay.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    isHoldingFastSpeed = false
                    handler.postDelayed(holdRunnable, 280L)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    handler.removeCallbacks(holdRunnable)
                    if (isHoldingFastSpeed) {
                        isHoldingFastSpeed = false
                        applySpeed(baseSpeed)
                        showGestureBadge("Kembali ${HarpaMediaTypes.speedLabel(baseSpeed)}")
                    } else {
                        val width = v.width.coerceAtLeast(1)
                        val xRatio = event.x / width.toFloat()
                        if (isFullscreen) {
                            val controlsHidden = binding.vidFsTopBar.visibility != View.VISIBLE
                            if (controlsHidden) {
                                showFsControlsTemporarily()
                            } else {
                                if (xRatio < 0.35f) {
                                    seekBy(-10_000)
                                    showGestureBadge("⏪ -10d")
                                } else if (xRatio > 0.65f) {
                                    seekBy(10_000)
                                    showGestureBadge("⏩ +10d")
                                } else {
                                    scheduleHideFsControls()
                                }
                            }
                        } else {
                            if (xRatio < 0.45f) {
                                seekBy(-10_000)
                                showGestureBadge("⏪ -10d")
                            } else if (xRatio > 0.55f) {
                                seekBy(10_000)
                                showGestureBadge("⏩ +10d")
                            } else {
                                if (isPrepared) {
                                    if (binding.vidVideoView.isPlaying) binding.vidVideoView.pause()
                                    else binding.vidVideoView.start()
                                    updatePlayPauseLabels()
                                }
                            }
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(holdRunnable)
                    if (isHoldingFastSpeed) {
                        isHoldingFastSpeed = false
                        applySpeed(baseSpeed)
                        binding.vidGestureBadge.visibility = View.GONE
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun setupSeekBars() {
        val listener = object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && isPrepared) {
                    val dur = runCatching { binding.vidVideoView.duration.toLong() }.getOrDefault(0L)
                    val target = (dur * progress) / 1000L
                    val lbl = HarpaMediaTypes.formatDuration(target)
                    binding.vidCurrentTime.text = lbl
                    binding.vidFsCurrentTime.text = lbl
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isUserSeeking = true
                if (isFullscreen) handler.removeCallbacks(hideFsControlsRunnable)
            }
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                isUserSeeking = false
                if (isPrepared) {
                    val dur = runCatching { binding.vidVideoView.duration }.getOrDefault(0)
                    val target = (dur * (seekBar?.progress ?: 0)) / 1000
                    runCatching { binding.vidVideoView.seekTo(target) }
                }
                if (isFullscreen) scheduleHideFsControls()
            }
        }
        binding.vidSeekBar.setOnSeekBarChangeListener(listener)
        binding.vidFsSeekBar.setOnSeekBarChangeListener(listener)
    }

    private fun startVideoPlayback() {
        val file = if (currentFile.path.isNotBlank()) File(currentFile.path) else null
        val videoUri: Uri? = when {
            file != null && file.exists() && file.canRead() -> Uri.fromFile(file)
            currentFile.contentUri.startsWith("content://") -> Uri.parse(currentFile.contentUri)
            currentFile.path.isNotBlank() -> Uri.parse(currentFile.path)
            else -> null
        }

        if (videoUri == null) {
            Toast.makeText(this, "File video tidak ditemukan.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        binding.vidVideoView.setOnPreparedListener { mp ->
            activeMediaPlayer = mp
            isPrepared = true
            mp.isLooping = false
            applySpeed(baseSpeed)
            val dur = mp.duration.toLong().coerceAtLeast(0L)
            binding.vidTotalTime.text = HarpaMediaTypes.formatDuration(dur)
            binding.vidFsTotalTime.text = HarpaMediaTypes.formatDuration(dur)
            binding.vidVideoView.start()
            updatePlayPauseLabels()
            handler.removeCallbacks(progressRunnable)
            handler.post(progressRunnable)
        }
        binding.vidVideoView.setOnCompletionListener {
            updatePlayPauseLabels()
            if (isFullscreen) showFsControlsTemporarily()
        }
        binding.vidVideoView.setOnErrorListener { _, _, _ ->
            Toast.makeText(this, "Format video tidak didukung oleh codec perangkat ini.", Toast.LENGTH_LONG).show()
            true
        }

        binding.vidVideoView.setVideoURI(videoUri)
        binding.vidVideoView.requestFocus()
    }

    private fun seekBy(deltaMs: Int) {
        if (!isPrepared) return
        val cur = runCatching { binding.vidVideoView.currentPosition }.getOrDefault(0)
        val dur = runCatching { binding.vidVideoView.duration }.getOrDefault(0)
        val target = (cur + deltaMs).coerceIn(0, dur.coerceAtLeast(0))
        runCatching { binding.vidVideoView.seekTo(target) }
    }

    private fun applySpeed(speed: Float) {
        val mp = activeMediaPlayer ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching {
                val wasPlaying = runCatching { mp.isPlaying }.getOrDefault(false)
                val params = runCatching { mp.playbackParams }.getOrNull() ?: PlaybackParams()
                params.speed = speed
                mp.playbackParams = params
                if (!wasPlaying && runCatching { mp.isPlaying }.getOrDefault(false)) {
                    mp.pause()
                }
            }
        }
    }

    private fun setFullscreen(enable: Boolean) {
        isFullscreen = enable
        val cardLp = binding.vidPopupCard.layoutParams as FrameLayout.LayoutParams
        val surfLp = binding.vidSurfaceContainer.layoutParams as LinearLayout.LayoutParams

        if (enable) {
            binding.vidBackdrop.setBackgroundColor(Color.BLACK)
            cardLp.width = ViewGroup.LayoutParams.MATCH_PARENT
            cardLp.height = ViewGroup.LayoutParams.MATCH_PARENT
            cardLp.setMargins(0, 0, 0, 0)
            cardLp.gravity = Gravity.CENTER
            binding.vidPopupCard.setPadding(0, 0, 0, 0)
            binding.vidPopupCard.setBackgroundColor(Color.BLACK)

            binding.vidHeaderRow.visibility = View.GONE
            binding.vidControlsRow.visibility = View.GONE
            binding.vidBottomButtonsRow.visibility = View.GONE

            surfLp.width = ViewGroup.LayoutParams.MATCH_PARENT
            surfLp.height = 0
            surfLp.weight = 1f

            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            applyImmersiveSystemBars(true)
            showFsControlsTemporarily()
        } else {
            handler.removeCallbacks(hideFsControlsRunnable)
            binding.vidFsTopBar.visibility = View.GONE
            binding.vidFsBottomBar.visibility = View.GONE

            binding.vidBackdrop.setBackgroundColor(Color.parseColor("#AA000000"))
            cardLp.width = ViewGroup.LayoutParams.MATCH_PARENT
            cardLp.height = ViewGroup.LayoutParams.WRAP_CONTENT
            val m = dp(14)
            cardLp.setMargins(m, m, m, m)
            cardLp.gravity = Gravity.CENTER
            val p = dp(12)
            binding.vidPopupCard.setPadding(p, p, p, p)

            binding.vidHeaderRow.visibility = View.VISIBLE
            binding.vidControlsRow.visibility = View.VISIBLE
            binding.vidBottomButtonsRow.visibility = View.VISIBLE

            surfLp.width = ViewGroup.LayoutParams.MATCH_PARENT
            surfLp.height = dp(220)
            surfLp.weight = 0f

            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            applyImmersiveSystemBars(false)
            applyTheme()
        }
        binding.vidPopupCard.layoutParams = cardLp
        binding.vidSurfaceContainer.layoutParams = surfLp
    }

    private fun showFsControlsTemporarily() {
        binding.vidFsTopBar.visibility = View.VISIBLE
        binding.vidFsBottomBar.visibility = View.VISIBLE
        scheduleHideFsControls()
    }

    private fun scheduleHideFsControls() {
        handler.removeCallbacks(hideFsControlsRunnable)
        handler.postDelayed(hideFsControlsRunnable, 2000L)
    }

    private fun applyImmersiveSystemBars(hide: Boolean) {
        WindowCompat.setDecorFitsSystemWindows(window, !hide)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (hide) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun showGestureBadge(text: String, autoHide: Boolean = true) {
        handler.removeCallbacks(hideBadgeRunnable)
        binding.vidGestureBadge.text = text
        binding.vidGestureBadge.visibility = View.VISIBLE
        if (autoHide) {
            handler.postDelayed(hideBadgeRunnable, 850L)
        }
    }

    private fun updatePlayPauseLabels() {
        val playing = isPrepared && runCatching { binding.vidVideoView.isPlaying }.getOrDefault(false)
        val glyph = if (playing) "⏸" else "▶"
        binding.btnVidPlayPause.text = glyph
        binding.btnVidFsPlayPause.text = glyph
    }

    private fun applyTheme() {
        val p = currentPalette
        val density = resources.displayMetrics.density
        if (!isFullscreen) {
            binding.vidPopupCard.background = ThemeManager.makeOutlinedDrawable(
                fillColor = p.surface,
                borderColor = accentColorInt,
                cornerDp = 16f,
                strokeDp = 1.5f,
                density = density
            )
        }
        binding.vidTitleText.setTextColor(p.textPrimary)
        binding.vidFolderPathText.setTextColor(p.textSecondary)
        binding.vidCurrentTime.setTextColor(p.textSecondary)
        binding.vidTotalTime.setTextColor(p.textSecondary)
        binding.btnVidClose.imageTintList = ColorStateList.valueOf(p.iconTint)

        binding.vidSeekBar.progressTintList = ColorStateList.valueOf(accentColorInt)
        binding.vidSeekBar.thumbTintList = ColorStateList.valueOf(accentColorInt)
        binding.vidFsSeekBar.progressTintList = ColorStateList.valueOf(accentColorInt)
        binding.vidFsSeekBar.thumbTintList = ColorStateList.valueOf(accentColorInt)

        val chipBg = ThemeManager.makeOutlinedDrawable(
            fillColor = p.cardBg,
            borderColor = ThemeManager.getOutlineColor(p.id, 130),
            cornerDp = 8f,
            strokeDp = 1f,
            density = density
        )
        binding.btnVidPlayPause.background = chipBg
        binding.btnVidPlayPause.setTextColor(p.textPrimary)
        binding.btnVidSpeed.background = chipBg.constantState?.newDrawable()?.mutate() ?: chipBg
        binding.btnVidSpeed.setTextColor(p.textPrimary)

        binding.btnVidFullscreen.background = ThemeManager.makeOutlinedDrawable(
            fillColor = accentColorInt,
            borderColor = accentColorInt,
            cornerDp = 8f,
            strokeDp = 1f,
            density = density
        )
        binding.btnVidFullscreen.setTextColor(Color.WHITE)
    }

    override fun onPause() {
        handler.removeCallbacks(progressRunnable)
        runCatching {
            if (binding.vidVideoView.isPlaying) {
                binding.vidVideoView.pause()
            }
        }
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        if (isFullscreen) applyImmersiveSystemBars(true)
        if (isPrepared) {
            handler.removeCallbacks(progressRunnable)
            handler.post(progressRunnable)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacks(progressRunnable)
        handler.removeCallbacks(hideBadgeRunnable)
        handler.removeCallbacks(hideFsControlsRunnable)
        runCatching { binding.vidVideoView.stopPlayback() }
        activeMediaPlayer = null
        super.onDestroy()
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    companion object {
        const val SOURCE_SEARCH = "search"
        const val SOURCE_MANAGER = "manager"
        const val SOURCE_VIEWER = "viewer"

        private const val EXTRA_ID = "id"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_PATH = "path"
        private const val EXTRA_MIME = "mime"
        private const val EXTRA_EXT = "ext"
        private const val EXTRA_SIZE = "size"
        private const val EXTRA_DATE = "date"
        private const val EXTRA_FOLDER = "folder"
        private const val EXTRA_URI = "uri"
        private const val EXTRA_SOURCE = "source"

        fun createIntent(context: Context, item: IndexedFileItem, source: String = SOURCE_MANAGER): Intent {
            return Intent(context, HarpaVidPlayActivity::class.java).apply {
                putExtra(EXTRA_ID, item.id)
                putExtra(EXTRA_NAME, item.name)
                putExtra(EXTRA_PATH, item.path)
                putExtra(EXTRA_MIME, item.mimeType)
                putExtra(EXTRA_EXT, item.extension)
                putExtra(EXTRA_SIZE, item.sizeBytes)
                putExtra(EXTRA_DATE, item.dateModified)
                putExtra(EXTRA_FOLDER, item.folderName)
                putExtra(EXTRA_URI, item.contentUri)
                putExtra(EXTRA_SOURCE, source)
            }
        }
    }
}
