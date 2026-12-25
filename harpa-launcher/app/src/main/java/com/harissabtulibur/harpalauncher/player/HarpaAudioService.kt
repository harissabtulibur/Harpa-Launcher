package com.harissabtulibur.harpalauncher.player

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.PlaybackParams
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.Toast
import com.harissabtulibur.harpalauncher.HarpaLauncherApp
import com.harissabtulibur.harpalauncher.R
import com.harissabtulibur.harpalauncher.data.FileCategory
import com.harissabtulibur.harpalauncher.data.IndexedFileItem
import com.harissabtulibur.harpalauncher.util.AccentColorHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

class HarpaAudioService : Service() {

    data class PlaybackState(
        val isActive: Boolean = false,
        val isPlaying: Boolean = false,
        val isPrepared: Boolean = false,
        val title: String = "",
        val folderPath: String = "",
        val filePath: String = "",
        val contentUri: String = "",
        val durationMs: Long = 0L,
        val positionMs: Long = 0L,
        val speed: Float = 1.0f,
        val errorMessage: String = ""
    )

    private var mediaPlayer: MediaPlayer? = null
    private var currentItem: IndexedFileItem? = null
    private var isPrepared: Boolean = false
    private var currentSpeed: Float = 1.0f
    private var overlayAlphaPercent: Int = 85
    private var overlayAccentColor: Int = Color.parseColor("#3B82F6")

    private val handler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var windowManager: WindowManager? = null
    private var overlayView: View? = null
    private var overlayIconView: ImageView? = null
    private var overlayParams: WindowManager.LayoutParams? = null
    private var longPressTriggered: Boolean = false

    private val progressRunnable = object : Runnable {
        override fun run() {
            val mp = mediaPlayer
            if (mp != null && isPrepared) {
                val pos = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L)
                val dur = runCatching { mp.duration.toLong() }.getOrDefault(0L)
                val playing = runCatching { mp.isPlaying }.getOrDefault(false)
                _state.value = _state.value.copy(
                    isActive = true,
                    isPrepared = true,
                    isPlaying = playing,
                    positionMs = pos.coerceAtLeast(0L),
                    durationMs = dur.coerceAtLeast(0L),
                    speed = currentSpeed
                )
            }
            if (mediaPlayer != null) {
                handler.postDelayed(this, 350L)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        createNotificationChannel()
        observeSettings()
    }

    private fun observeSettings() {
        val app = application as? HarpaLauncherApp ?: return
        serviceScope.launch {
            runCatching {
                app.preferences.settingsFlow.collectLatest { settings ->
                    overlayAlphaPercent = settings.audioOverlayAlphaPercent.coerceIn(15, 100)
                    overlayAccentColor = AccentColorHelper.getColorInt(settings.accentColor)
                    applyOverlayAppearance()
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PLAY_ITEM -> {
                val item = IndexedFileItem(
                    id = intent.getLongExtra(EXTRA_ID, 0L),
                    name = intent.getStringExtra(EXTRA_NAME).orEmpty().ifBlank { "Audio" },
                    path = intent.getStringExtra(EXTRA_PATH).orEmpty(),
                    mimeType = intent.getStringExtra(EXTRA_MIME).orEmpty(),
                    extension = intent.getStringExtra(EXTRA_EXT).orEmpty(),
                    category = FileCategory.AUDIO,
                    sizeBytes = intent.getLongExtra(EXTRA_SIZE, 0L),
                    dateModified = intent.getLongExtra(EXTRA_DATE, 0L),
                    folderName = intent.getStringExtra(EXTRA_FOLDER).orEmpty(),
                    contentUri = intent.getStringExtra(EXTRA_URI).orEmpty()
                )
                startAudioItem(item)
            }
            ACTION_TOGGLE_PLAY -> togglePlayPause()
            ACTION_SEEK_TO -> {
                val targetMs = intent.getLongExtra(EXTRA_SEEK_MS, 0L)
                seekTo(targetMs)
            }
            ACTION_SEEK_BY -> {
                val deltaMs = intent.getLongExtra(EXTRA_SEEK_DELTA_MS, 0L)
                seekBy(deltaMs)
            }
            ACTION_SET_SPEED -> {
                val spd = intent.getFloatExtra(EXTRA_SPEED, 1.0f).coerceIn(0.5f, 2.5f)
                setSpeed(spd)
            }
            ACTION_CYCLE_SPEED -> setSpeed(HarpaMediaTypes.nextSpeed(currentSpeed))
            ACTION_REFRESH_OVERLAY -> updateOverlayVisibility()
            ACTION_STOP -> {
                stopPlaybackAndSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startAudioItem(item: IndexedFileItem) {
        currentItem = item
        LastOpenedFileStore.save(this, item)
        releasePlayer()
        isPrepared = false

        val folderOnly = HarpaMediaTypes.folderPathOnly(item)
        _state.value = PlaybackState(
            isActive = true,
            isPlaying = false,
            isPrepared = false,
            title = item.name,
            folderPath = folderOnly,
            filePath = item.path,
            contentUri = item.contentUri,
            durationMs = 0L,
            positionMs = 0L,
            speed = currentSpeed,
            errorMessage = ""
        )

        startForegroundWithNotification()
        showOrUpdateOverlay()

        val mp = MediaPlayer()
        mediaPlayer = mp
        mp.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        )
        mp.setOnPreparedListener { player ->
            isPrepared = true
            runCatching { applyPlaybackSpeed(player, currentSpeed) }
            runCatching { player.start() }
            val dur = runCatching { player.duration.toLong() }.getOrDefault(0L)
            _state.value = _state.value.copy(
                isActive = true,
                isPrepared = true,
                isPlaying = true,
                durationMs = dur.coerceAtLeast(0L),
                positionMs = 0L,
                speed = currentSpeed,
                errorMessage = ""
            )
            updateNotification()
            startProgressTicker()
            showOrUpdateOverlay()
        }
        mp.setOnCompletionListener {
            _state.value = _state.value.copy(
                isPlaying = false,
                positionMs = _state.value.durationMs
            )
            updateNotification()
            applyOverlayAppearance()
        }
        mp.setOnErrorListener { _, _, _ ->
            _state.value = _state.value.copy(
                isPlaying = false,
                isPrepared = false,
                errorMessage = "Format audio tidak didukung perangkat ini."
            )
            updateNotification()
            Toast.makeText(this, "Gagal memutar audio: format tidak didukung.", Toast.LENGTH_SHORT).show()
            true
        }

        val dataSourceOk = runCatching {
            val file = if (item.path.isNotBlank()) File(item.path) else null
            when {
                file != null && file.exists() && file.canRead() -> {
                    mp.setDataSource(file.absolutePath)
                }
                item.contentUri.startsWith("content://") -> {
                    mp.setDataSource(this, Uri.parse(item.contentUri))
                }
                item.path.isNotBlank() -> {
                    mp.setDataSource(item.path)
                }
                else -> error("Sumber audio kosong")
            }
            true
        }.getOrDefault(false)

        if (!dataSourceOk) {
            _state.value = _state.value.copy(
                isPlaying = false,
                isPrepared = false,
                errorMessage = "File audio tidak dapat dibaca."
            )
            updateNotification()
            return
        }

        runCatching { mp.prepareAsync() }.onFailure {
            _state.value = _state.value.copy(
                isPlaying = false,
                isPrepared = false,
                errorMessage = "Tidak dapat menyiapkan audio."
            )
            updateNotification()
        }
    }

    private fun togglePlayPause() {
        val mp = mediaPlayer ?: return
        if (!isPrepared) return
        runCatching {
            if (mp.isPlaying) {
                mp.pause()
                _state.value = _state.value.copy(isPlaying = false)
            } else {
                applyPlaybackSpeed(mp, currentSpeed)
                mp.start()
                _state.value = _state.value.copy(isPlaying = true)
            }
            updateNotification()
            applyOverlayAppearance()
        }
    }

    private fun seekTo(targetMs: Long) {
        val mp = mediaPlayer ?: return
        if (!isPrepared) return
        val dur = runCatching { mp.duration }.getOrDefault(0)
        val clamped = targetMs.toInt().coerceIn(0, dur.coerceAtLeast(0))
        runCatching {
            mp.seekTo(clamped)
            _state.value = _state.value.copy(positionMs = clamped.toLong())
        }
    }

    private fun seekBy(deltaMs: Long) {
        val mp = mediaPlayer ?: return
        if (!isPrepared) return
        val cur = runCatching { mp.currentPosition.toLong() }.getOrDefault(0L)
        seekTo(cur + deltaMs)
    }

    private fun setSpeed(speed: Float) {
        currentSpeed = speed
        val mp = mediaPlayer
        if (mp != null && isPrepared) {
            runCatching { applyPlaybackSpeed(mp, speed) }
        }
        _state.value = _state.value.copy(speed = currentSpeed)
        updateNotification()
    }

    private fun applyPlaybackSpeed(mp: MediaPlayer, speed: Float) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val wasPlaying = runCatching { mp.isPlaying }.getOrDefault(false)
            val params = runCatching { mp.playbackParams }.getOrNull() ?: PlaybackParams()
            params.speed = speed
            mp.playbackParams = params
            if (!wasPlaying && runCatching { mp.isPlaying }.getOrDefault(false)) {
                mp.pause()
            }
        }
    }

    private fun startProgressTicker() {
        handler.removeCallbacks(progressRunnable)
        handler.post(progressRunnable)
    }

    private fun stopPlaybackAndSelf() {
        handler.removeCallbacks(progressRunnable)
        removeOverlay()
        releasePlayer()
        _state.value = PlaybackState(isActive = false)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        stopSelf()
    }

    private fun releasePlayer() {
        handler.removeCallbacks(progressRunnable)
        val mp = mediaPlayer
        mediaPlayer = null
        isPrepared = false
        if (mp != null) {
            runCatching { mp.stop() }
            runCatching { mp.reset() }
            runCatching { mp.release() }
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Harpa AudioPlayer",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Kontrol pemutaran audio latar belakang Harpa AudioPlayer"
                setShowBadge(false)
                setSound(null, null)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val st = _state.value
        val openPopupIntent = Intent(this, HarpaAudioPlayerActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val contentPi = PendingIntent.getActivity(
            this, 1001, openPopupIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val togglePi = PendingIntent.getService(
            this, 1002,
            Intent(this, HarpaAudioService::class.java).setAction(ACTION_TOGGLE_PLAY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val closePi = PendingIntent.getService(
            this, 1003,
            Intent(this, HarpaAudioService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val playLabel = if (st.isPlaying) "Jeda" else "Putar"
        val speedLabel = HarpaMediaTypes.speedLabel(st.speed)
        val subText = "${st.folderPath.ifBlank { "Harpa AudioPlayer" }} · $speedLabel"

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        builder
            .setSmallIcon(R.drawable.ic_file_audio)
            .setContentTitle(st.title.ifBlank { "Harpa AudioPlayer" })
            .setContentText(subText)
            .setContentIntent(contentPi)
            .setOngoing(st.isPlaying)
            .setOnlyAlertOnce(true)
            .addAction(
                Notification.Action.Builder(
                    if (st.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    playLabel,
                    togglePi
                ).build()
            )
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Tutup",
                    closePi
                ).build()
            )

        val mediaStyle = Notification.MediaStyle()
            .setShowActionsInCompactView(0, 1)
        builder.setStyle(mediaStyle)

        return builder.build()
    }

    private fun startForegroundWithNotification() {
        runCatching {
            val notif = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notif,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notif)
            }
        }
    }

    private fun updateNotification() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.notify(NOTIFICATION_ID, buildNotification()) }
    }

    private fun updateOverlayVisibility() {
        if (_state.value.isActive) {
            showOrUpdateOverlay()
        } else {
            removeOverlay()
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showOrUpdateOverlay() {
        if (!com.harissabtulibur.harpalauncher.BuildConfig.ALLOW_OVERLAY) {
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            removeOverlay()
            return
        }
        val wm = windowManager ?: return
        if (overlayView != null) {
            applyOverlayAppearance()
            return
        }

        val sizePx = dp(48)
        val icon = ImageView(this).apply {
            setImageResource(R.drawable.ic_file_audio)
            setPadding(dp(11), dp(11), dp(11), dp(11))
            scaleType = ImageView.ScaleType.FIT_CENTER
            setColorFilter(Color.WHITE)
        }
        overlayIconView = icon

        val params = WindowManager.LayoutParams(
            sizePx,
            sizePx,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            },
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - sizePx - dp(16)
            y = resources.displayMetrics.heightPixels / 3
        }

        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        val longPressRunnable = Runnable {
            if (!moved) {
                longPressTriggered = true
                openAudioPlayerPopup()
            }
        }

        icon.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    moved = false
                    longPressTriggered = false
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = params.x
                    startY = params.y
                    handler.postDelayed(longPressRunnable, 380L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downRawX).toInt()
                    val dy = (event.rawY - downRawY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) {
                        moved = true
                        handler.removeCallbacks(longPressRunnable)
                    }
                    if (moved) {
                        val maxW = (resources.displayMetrics.widthPixels - sizePx).coerceAtLeast(0)
                        val maxH = (resources.displayMetrics.heightPixels - sizePx).coerceAtLeast(0)
                        params.x = (startX + dx).coerceIn(0, maxW)
                        params.y = (startY + dy).coerceIn(0, maxH)
                        runCatching { wm.updateViewLayout(icon, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    handler.removeCallbacks(longPressRunnable)
                    if (!moved && !longPressTriggered && event.actionMasked == MotionEvent.ACTION_UP) {
                        // Ketuk singkat juga membuka popup agar mudah dijangkau, sementara hold pasti membuka popup
                        openAudioPlayerPopup()
                    }
                    true
                }
                else -> false
            }
        }

        overlayView = icon
        overlayParams = params
        applyOverlayAppearance()
        runCatching { wm.addView(icon, params) }
    }

    private fun applyOverlayAppearance() {
        val icon = overlayIconView ?: return
        val alpha = (overlayAlphaPercent.coerceIn(15, 100) / 100f)
        val isPlaying = _state.value.isPlaying
        icon.alpha = alpha
        icon.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(if (isPlaying) overlayAccentColor else Color.parseColor("#CC1E293B"))
            setStroke(dp(2), if (isPlaying) Color.WHITE else overlayAccentColor)
        }
    }

    private fun removeOverlay() {
        val v = overlayView ?: return
        runCatching { windowManager?.removeView(v) }
        overlayView = null
        overlayIconView = null
        overlayParams = null
    }

    private fun openAudioPlayerPopup() {
        val intent = Intent(this, HarpaAudioPlayerActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { startActivity(intent) }
    }

    private fun dp(v: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics
    ).toInt()

    override fun onDestroy() {
        removeOverlay()
        releasePlayer()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "harpa_audio_player_channel"
        private const val NOTIFICATION_ID = 4401

        const val ACTION_PLAY_ITEM = "com.harissabtulibur.harpalauncher.action.AUDIO_PLAY_ITEM"
        const val ACTION_TOGGLE_PLAY = "com.harissabtulibur.harpalauncher.action.AUDIO_TOGGLE_PLAY"
        const val ACTION_SEEK_TO = "com.harissabtulibur.harpalauncher.action.AUDIO_SEEK_TO"
        const val ACTION_SEEK_BY = "com.harissabtulibur.harpalauncher.action.AUDIO_SEEK_BY"
        const val ACTION_SET_SPEED = "com.harissabtulibur.harpalauncher.action.AUDIO_SET_SPEED"
        const val ACTION_CYCLE_SPEED = "com.harissabtulibur.harpalauncher.action.AUDIO_CYCLE_SPEED"
        const val ACTION_REFRESH_OVERLAY = "com.harissabtulibur.harpalauncher.action.AUDIO_REFRESH_OVERLAY"
        const val ACTION_STOP = "com.harissabtulibur.harpalauncher.action.AUDIO_STOP"

        const val EXTRA_ID = "audio_id"
        const val EXTRA_NAME = "audio_name"
        const val EXTRA_PATH = "audio_path"
        const val EXTRA_MIME = "audio_mime"
        const val EXTRA_EXT = "audio_ext"
        const val EXTRA_SIZE = "audio_size"
        const val EXTRA_DATE = "audio_date"
        const val EXTRA_FOLDER = "audio_folder"
        const val EXTRA_URI = "audio_uri"
        const val EXTRA_SEEK_MS = "audio_seek_ms"
        const val EXTRA_SEEK_DELTA_MS = "audio_seek_delta_ms"
        const val EXTRA_SPEED = "audio_speed"

        private val _state = MutableStateFlow(PlaybackState())
        val state: StateFlow<PlaybackState> = _state.asStateFlow()

        fun startItem(context: Context, item: IndexedFileItem) {
            val intent = Intent(context, HarpaAudioService::class.java).apply {
                action = ACTION_PLAY_ITEM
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
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { context.startForegroundService(intent) }
                    .onFailure { runCatching { context.startService(intent) } }
            } else {
                runCatching { context.startService(intent) }
            }
        }

        fun sendAction(context: Context, action: String, block: (Intent.() -> Unit)? = null) {
            val intent = Intent(context, HarpaAudioService::class.java).apply {
                this.action = action
                block?.invoke(this)
            }
            runCatching { context.startService(intent) }
        }
    }
}
