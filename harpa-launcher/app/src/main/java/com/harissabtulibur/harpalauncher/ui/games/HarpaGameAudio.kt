package com.harissabtulibur.harpalauncher.ui.games

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/**
 * 100% original, royalty-free, copyright-free procedural audio engine for Harpa Games.
 * Synthesizes looping chiptune/ambient BGM tracks and crisp SFX using native AudioTrack
 * (zero external assets, zero network calls, zero extra Gradle dependencies).
 */
object HarpaGameAudio {
    private const val SAMPLE_RATE = 22050

    @Volatile
    private var muted = false

    @Volatile
    private var initialized = false

    @Volatile
    private var activeBgmId: String? = null

    private var bgmRunning = AtomicBoolean(false)
    private var bgmThread: Thread? = null
    private var bgmTrack: AudioTrack? = null

    private val sfxExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "harpa-game-sfx").apply { isDaemon = true }
    }

    private fun ensureInit(context: Context) {
        if (!initialized) {
            muted = HarpaGamesStore.isAudioMuted(context.applicationContext)
            initialized = true
        }
    }

    fun isMuted(context: Context): Boolean {
        ensureInit(context)
        return muted
    }

    fun toggleMute(context: Context): Boolean {
        ensureInit(context)
        muted = !muted
        HarpaGamesStore.setAudioMuted(context.applicationContext, muted)
        if (muted) {
            stopBgmOnly()
        } else {
            activeBgmId?.let { startBgmLoop(it) }
        }
        return muted
    }

    fun startBgm(context: Context, gameId: String) {
        ensureInit(context)
        activeBgmId = gameId
        if (muted) {
            stopBgmOnly()
            return
        }
        startBgmLoop(gameId)
    }

    fun pauseBgm() {
        stopBgmOnly()
    }

    fun resumeBgm(context: Context) {
        ensureInit(context)
        if (!muted && activeBgmId != null) {
            startBgmLoop(activeBgmId!!)
        }
    }

    fun stopBgm() {
        activeBgmId = null
        stopBgmOnly()
    }

    private fun stopBgmOnly() {
        bgmRunning.set(false)
        val t = bgmThread
        bgmThread = null
        runCatching {
            bgmTrack?.pause()
            bgmTrack?.flush()
            bgmTrack?.stop()
            bgmTrack?.release()
        }
        bgmTrack = null
        runCatching { t?.interrupt() }
    }

    private fun startBgmLoop(gameId: String) {
        stopBgmOnly()
        val running = AtomicBoolean(true)
        bgmRunning = running
        val thread = Thread({
            runCatching {
                val loopSamples = buildBgmLoop(gameId)
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(4096)

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf.coerceAtLeast(SAMPLE_RATE))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()

                if (!running.get()) {
                    track.release()
                    return@Thread
                }
                bgmTrack = track
                track.play()

                val chunkSize = 2048
                var offset = 0
                while (running.get() && !Thread.currentThread().isInterrupted) {
                    val count = (loopSamples.size - offset).coerceAtMost(chunkSize)
                    val written = track.write(loopSamples, offset, count)
                    if (written < 0) break
                    offset += count
                    if (offset >= loopSamples.size) offset = 0
                }

                runCatching {
                    track.stop()
                    track.release()
                }
                if (bgmTrack === track) bgmTrack = null
            }
        }, "harpa-game-bgm-$gameId").apply { isDaemon = true }
        bgmThread = thread
        thread.start()
    }

    fun playSfx(context: Context, sfx: String) {
        ensureInit(context)
        if (muted) return
        sfxExecutor.execute {
            runCatching {
                val pcm = buildSfx(sfx)
                if (pcm.isEmpty()) return@execute
                val byteLen = pcm.size * 2
                val minBuf = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                ).coerceAtLeast(byteLen)

                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                track.write(pcm, 0, pcm.size)
                track.play()
                val durationMs = (pcm.size * 1000L / SAMPLE_RATE) + 40L
                Thread.sleep(durationMs)
                track.stop()
                track.release()
            }
        }
    }

    private fun midiToHz(note: Int): Double = 440.0 * 2.0.pow((note - 69) / 12.0)

    private fun wave(phase: Double, shape: Int): Double {
        return when (shape) {
            1 -> if (sin(phase) >= 0.0) 0.55 else -0.55 // Soft square
            2 -> { // Triangle
                val norm = (phase / (2.0 * PI)) % 1.0
                val p = if (norm < 0) norm + 1.0 else norm
                if (p < 0.5) (p * 4.0 - 1.0) else (3.0 - p * 4.0)
            }
            3 -> { // Warm saw-lite
                val s = sin(phase)
                val h2 = sin(phase * 2.0) * 0.35
                val h3 = sin(phase * 3.0) * 0.15
                (s + h2 + h3) * 0.72
            }
            else -> sin(phase) // Sine
        }
    }

    private fun buildBgmLoop(gameId: String): ShortArray {
        val (bpm, melody, bass, melShape, bassShape, gain) = when (gameId) {
            "pinball" -> BgmSpec(
                bpm = 138,
                // Energetic retro space-arcade arpeggio
                melody = intArrayOf(64, 67, 71, 76, 74, 71, 67, 71, 60, 64, 67, 72, 71, 67, 64, 67),
                bass = intArrayOf(40, 40, 47, 40, 36, 36, 43, 36, 38, 38, 45, 38, 40, 40, 47, 43),
                melShape = 1, bassShape = 2, gain = 0.075
            )
            "chess" -> BgmSpec(
                bpm = 72,
                // Calm minimalist ambient harp chords
                melody = intArrayOf(69, -1, 72, -1, 76, -1, 74, -1, 67, -1, 71, -1, 74, -1, 72, -1),
                bass = intArrayOf(45, 45, 45, 45, 41, 41, 41, 41, 43, 43, 43, 43, 48, 48, 43, 43),
                melShape = 0, bassShape = 0, gain = 0.065
            )
            "ludo" -> BgmSpec(
                bpm = 118,
                // Cheerful playful marimba-style loop
                melody = intArrayOf(72, 76, 79, 76, 77, 74, 72, -1, 74, 77, 79, 81, 79, 76, 74, -1),
                bass = intArrayOf(48, -1, 55, -1, 53, -1, 48, -1, 50, -1, 55, -1, 48, -1, 55, -1),
                melShape = 2, bassShape = 0, gain = 0.08
            )
            "slot" -> BgmSpec(
                bpm = 128,
                // Bright shimmering Olympus bell loop
                melody = intArrayOf(76, 79, 83, 79, 81, 79, 76, 74, 72, 76, 79, 84, 83, 79, 76, -1),
                bass = intArrayOf(52, 52, 47, 52, 48, 48, 55, 48, 50, 50, 45, 50, 47, 47, 52, 47),
                melShape = 3, bassShape = 2, gain = 0.075
            )
            "spaceman" -> BgmSpec(
                bpm = 96,
                // Sci-fi atmospheric space pulse
                melody = intArrayOf(64, -1, 71, 72, 67, -1, 74, 71, 60, -1, 67, 69, 64, -1, 62, 64),
                bass = intArrayOf(40, 40, 40, 40, 43, 43, 43, 43, 36, 36, 36, 36, 38, 38, 40, 40),
                melShape = 0, bassShape = 3, gain = 0.07
            )
            else -> BgmSpec(
                bpm = 112,
                // Bouncy lounge/casino chime loop for Dice Betting
                melody = intArrayOf(72, -1, 75, 79, 77, -1, 75, 72, 70, -1, 74, 77, 75, -1, 74, 70),
                bass = intArrayOf(48, 48, 55, 48, 53, 53, 48, 53, 46, 46, 53, 46, 51, 51, 55, 50),
                melShape = 2, bassShape = 0, gain = 0.075
            )
        }

        val stepSeconds = (60.0 / bpm) / 2.0 // Eighth-note grid
        val stepSamples = (SAMPLE_RATE * stepSeconds).toInt().coerceAtLeast(1)
        val totalSamples = stepSamples * melody.size
        val out = ShortArray(totalSamples)

        for (step in melody.indices) {
            val mNote = melody[step]
            val bNote = bass[step % bass.size]
            val mFreq = if (mNote >= 0) midiToHz(mNote) else 0.0
            val bFreq = if (bNote >= 0) midiToHz(bNote) else 0.0
            val baseIdx = step * stepSamples
            for (i in 0 until stepSamples) {
                val t = i.toDouble() / SAMPLE_RATE
                val progress = i.toDouble() / stepSamples
                val envMel = (1.0 - progress).coerceIn(0.0, 1.0) * (1.0 - exp(-t * 95.0))
                val envBass = (1.0 - progress * 0.55).coerceIn(0.0, 1.0) * (1.0 - exp(-t * 70.0))

                var sample = 0.0
                if (mFreq > 0.0) {
                    sample += wave(2.0 * PI * mFreq * t, melShape) * envMel * 0.62
                }
                if (bFreq > 0.0) {
                    sample += wave(2.0 * PI * bFreq * t, bassShape) * envBass * 0.48
                }
                val v = (sample * gain * Short.MAX_VALUE).toInt().coerceIn(-32000, 32000)
                out[baseIdx + i] = v.toShort()
            }
        }
        return out
    }

    private fun tone(
        durationMs: Int,
        startHz: Double,
        endHz: Double,
        shape: Int = 0,
        volume: Double = 0.24,
        decay: Double = 4.5
    ): ShortArray {
        val count = (SAMPLE_RATE * durationMs / 1000.0).toInt().coerceAtLeast(1)
        val out = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val p = i.toDouble() / count
            val freq = startHz + (endHz - startHz) * p
            phase += 2.0 * PI * freq / SAMPLE_RATE
            val env = exp(-p * decay) * (1.0 - exp(-i.toDouble() / 16.0))
            val v = (wave(phase, shape) * env * volume * Short.MAX_VALUE).toInt().coerceIn(-32000, 32000)
            out[i] = v.toShort()
        }
        return out
    }

    private fun concat(vararg parts: ShortArray): ShortArray {
        val total = parts.sumOf { it.size }
        val out = ShortArray(total)
        var pos = 0
        for (part in parts) {
            System.arraycopy(part, 0, out, pos, part.size)
            pos += part.size
        }
        return out
    }

    private fun buildSfx(sfx: String): ShortArray {
        return when (sfx) {
            "bumper" -> tone(95, 520.0, 980.0, shape = 1, volume = 0.20, decay = 5.0)
            "flipper" -> tone(65, 240.0, 420.0, shape = 2, volume = 0.16, decay = 6.0)
            "bonus_time" -> concat(
                tone(70, 660.0, 880.0, shape = 0, volume = 0.22, decay = 3.5),
                tone(110, 990.0, 1320.0, shape = 0, volume = 0.22, decay = 3.5)
            )
            "balloon_pop" -> {
                val count = (SAMPLE_RATE * 0.22).toInt()
                val out = ShortArray(count)
                var seed = 1337
                for (i in 0 until count) {
                    val p = i.toDouble() / count
                    seed = seed * 1664525 + 1013904223
                    val noise = ((seed ushr 16) and 0xFFFF) / 32768.0 - 1.0
                    val boom = sin(2.0 * PI * (180.0 - 130.0 * p) * i / SAMPLE_RATE)
                    val env = exp(-p * 9.0)
                    out[i] = ((noise * 0.65 + boom * 0.55) * env * 0.34 * Short.MAX_VALUE)
                        .toInt().coerceIn(-32000, 32000).toShort()
                }
                out
            }
            "chess_move" -> tone(55, 340.0, 220.0, shape = 2, volume = 0.22, decay = 7.0)
            "chess_undo" -> tone(120, 460.0, 260.0, shape = 0, volume = 0.20, decay = 4.5)
            "dice_roll" -> concat(
                tone(42, 420.0, 680.0, shape = 2, volume = 0.18, decay = 6.0),
                tone(42, 540.0, 360.0, shape = 2, volume = 0.18, decay = 6.0),
                tone(48, 620.0, 480.0, shape = 2, volume = 0.18, decay = 6.0)
            )
            "ludo_hop" -> tone(60, 440.0, 620.0, shape = 0, volume = 0.16, decay = 5.0)
            "ludo_capture" -> concat(
                tone(80, 680.0, 320.0, shape = 1, volume = 0.22, decay = 4.0),
                tone(120, 520.0, 880.0, shape = 0, volume = 0.22, decay = 3.5)
            )
            "slot_drop" -> tone(48, 280.0, 170.0, shape = 2, volume = 0.14, decay = 7.0)
            "slot_win" -> concat(
                tone(85, 523.25, 523.25, shape = 3, volume = 0.22, decay = 3.0),
                tone(85, 659.25, 659.25, shape = 3, volume = 0.22, decay = 3.0),
                tone(140, 783.99, 1046.5, shape = 3, volume = 0.24, decay = 2.8)
            )
            "scatter" -> concat(
                tone(90, 587.33, 880.0, shape = 3, volume = 0.24, decay = 2.5),
                tone(90, 880.0, 1174.66, shape = 3, volume = 0.24, decay = 2.5),
                tone(190, 1174.66, 1567.98, shape = 0, volume = 0.25, decay = 2.4)
            )
            "rocket_launch" -> tone(240, 180.0, 760.0, shape = 3, volume = 0.20, decay = 2.5)
            "cashout" -> concat(
                tone(75, 659.25, 783.99, shape = 0, volume = 0.24, decay = 3.0),
                tone(150, 987.77, 1318.5, shape = 0, volume = 0.24, decay = 2.8)
            )
            "crash" -> concat(
                tone(160, 260.0, 70.0, shape = 1, volume = 0.26, decay = 4.0),
                tone(140, 110.0, 48.0, shape = 3, volume = 0.26, decay = 4.5)
            )
            "win" -> concat(
                tone(80, 523.25, 523.25, shape = 0, volume = 0.22, decay = 3.0),
                tone(80, 659.25, 659.25, shape = 0, volume = 0.22, decay = 3.0),
                tone(160, 783.99, 1046.5, shape = 0, volume = 0.24, decay = 2.8)
            )
            "lose" -> concat(
                tone(110, 329.63, 293.66, shape = 2, volume = 0.22, decay = 3.2),
                tone(180, 261.63, 196.0, shape = 2, volume = 0.22, decay = 3.0)
            )
            else -> tone(40, 600.0, 720.0, shape = 0, volume = 0.14, decay = 6.0)
        }
    }

    private data class BgmSpec(
        val bpm: Int,
        val melody: IntArray,
        val bass: IntArray,
        val melShape: Int,
        val bassShape: Int,
        val gain: Double
    )
}
