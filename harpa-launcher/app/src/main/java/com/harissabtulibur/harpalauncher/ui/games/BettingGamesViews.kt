package com.harissabtulibur.harpalauncher.ui.games

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

private const val DEFAULT_BET = 10_000L

@SuppressLint("ViewConstructor")
class ClassicSlotGameView(
    context: Context,
    private val accentColor: Int,
    private val onBalanceChanged: () -> Unit
) : ScrollView(context) {

    // Gates of Olympus inspired 5x5 grid with pay-anywhere clusters (8+ matching) & Scatter Free Spins
    private val symbols = arrayOf("💎", "🔮", "💍", "⏳", "👑", "🔺", "⚡")
    private val symbolColors = intArrayOf(
        Color.parseColor("#38BDF8"),
        Color.parseColor("#A855F7"),
        Color.parseColor("#2DD4BF"),
        Color.parseColor("#F59E0B"),
        Color.parseColor("#FACC15"),
        Color.parseColor("#F43F5E"),
        Color.parseColor("#FDE047")
    )
    private val scatterIdx = 6

    private val grid = Array(5) { IntArray(5) { (0..5).random() } }
    private val highlighted = Array(5) { BooleanArray(5) { false } }
    private val cells = Array(5) { Array(5) { TextView(context) } }

    private var selectedBet = DEFAULT_BET
    private var spinning = false
    private var fastSpin = false
    private var autoSpinsLeft = 0
    private var freeSpinsLeft = 0
    private var freeSpinTotalWin = 0L
    private var currentMultiplier = 1L

    private lateinit var bannerTv: TextView
    private lateinit var statusTv: TextView
    private lateinit var spinBtn: TextView
    private lateinit var autoBtn: TextView
    private lateinit var fastBtn: TextView
    private lateinit var buyBtn: TextView
    private val handler = Handler(Looper.getMainLooper())

    private val autoOptions = intArrayOf(0, 10, 25, 50, 100)
    private var autoOptionIdx = 0

    init {
        setBackgroundColor(Color.parseColor("#0B1120"))
        isFillViewport = true

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 20, 24, 28)
        }

        val title = TextView(context).apply {
            text = "⚡ OLYMPUS SLOT 5×5 ⚡"
            textSize = 18f
            setTextColor(Color.parseColor("#FDE047"))
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
        }
        root.addView(title)

        bannerTv = TextView(context).apply {
            text = "8+ simbol sama menang! 4+ ⚡ = 10 Free Spins"
            textSize = 12f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(16, 10, 16, 10)
            background = GradientDrawable().apply {
                cornerRadius = 14f
                setColor(Color.parseColor("#1E1B4B"))
                setStroke(2, Color.parseColor("#F59E0B"))
            }
        }
        root.addView(
            bannerTv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 10
                bottomMargin = 10
            }
        )

        // 5x5 grid container
        val gridWrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 10, 10, 10)
            background = GradientDrawable().apply {
                cornerRadius = 20f
                setColor(Color.parseColor("#0F172A"))
                setStroke(4, Color.parseColor("#F59E0B"))
            }
        }
        for (r in 0..4) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            for (c in 0..4) {
                val tv = TextView(context).apply {
                    text = symbols[grid[r][c]]
                    textSize = 23f
                    gravity = Gravity.CENTER
                    setPadding(0, 14, 0, 14)
                }
                cells[r][c] = tv
                row.addView(
                    tv,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(4, 4, 4, 4)
                    }
                )
            }
            gridWrap.addView(row)
        }
        root.addView(
            gridWrap,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        )
        refreshGridVisuals()

        statusTv = TextView(context).apply {
            text = "Siap memutar • Saldo memakai hpoint"
            textSize = 12.5f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 10)
        }
        root.addView(statusTv)

        root.addView(buildBetRow(context, accentColor) {
            if (!spinning && freeSpinsLeft == 0) {
                selectedBet = it
                updateBuyButtonLabel()
            }
        })

        // Primary spin + buy scatter row
        val mainRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        spinBtn = makeActionChip(context, "SPIN", accentColor) {
            if (!spinning) startSpin(forceScatter = false)
        }
        buyBtn = makeActionChip(context, "BELI SCATTER", Color.parseColor("#D97706")) {
            if (!spinning && freeSpinsLeft == 0) buyScatter()
        }
        mainRow.addView(spinBtn)
        mainRow.addView(buyBtn)
        root.addView(
            mainRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 14
            }
        )
        updateBuyButtonLabel()

        // Auto Spin + Fast Spin toggle row
        val subRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        autoBtn = makeActionChip(context, "AUTO: OFF", Color.parseColor("#334155")) {
            if (autoSpinsLeft > 0) {
                autoSpinsLeft = 0
                autoOptionIdx = 0
                updateAutoButton()
            } else {
                autoOptionIdx = (autoOptionIdx + 1) % autoOptions.size
                autoSpinsLeft = autoOptions[autoOptionIdx]
                updateAutoButton()
                if (autoSpinsLeft > 0 && !spinning) {
                    startSpin(forceScatter = false)
                }
            }
        }
        fastBtn = makeActionChip(context, "CEPAT: OFF", Color.parseColor("#334155")) {
            fastSpin = !fastSpin
            fastBtn.text = if (fastSpin) "CEPAT: ON ⚡" else "CEPAT: OFF"
            fastBtn.background = GradientDrawable().apply {
                cornerRadius = 18f
                setColor(if (fastSpin) Color.parseColor("#0284C7") else Color.parseColor("#334155"))
            }
        }
        subRow.addView(autoBtn)
        subRow.addView(fastBtn)
        root.addView(
            subRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 10
            }
        )

        addView(root)
    }

    private fun updateBuyButtonLabel() {
        val cost = selectedBet * 100L
        buyBtn.text = "BELI SCATTER\n${HarpaGamesStore.formatNumber(cost)}"
    }

    private fun updateAutoButton() {
        autoBtn.text = if (autoSpinsLeft > 0) "STOP AUTO ($autoSpinsLeft)" else "AUTO: OFF"
        autoBtn.background = GradientDrawable().apply {
            cornerRadius = 18f
            setColor(if (autoSpinsLeft > 0) Color.parseColor("#DC2626") else Color.parseColor("#334155"))
        }
    }

    private fun refreshGridVisuals() {
        for (r in 0..4) {
            for (c in 0..4) {
                val sym = grid[r][c]
                val tv = cells[r][c]
                tv.text = symbols[sym]
                val isWin = highlighted[r][c]
                val isScatter = sym == scatterIdx
                tv.background = GradientDrawable().apply {
                    cornerRadius = 12f
                    setColor(
                        when {
                            isWin -> Color.parseColor("#422006")
                            isScatter -> Color.parseColor("#312E81")
                            else -> Color.parseColor("#1E293B")
                        }
                    )
                    setStroke(
                        if (isWin || isScatter) 3 else 1,
                        when {
                            isWin -> Color.parseColor("#FACC15")
                            isScatter -> Color.parseColor("#FDE047")
                            else -> symbolColors[sym]
                        }
                    )
                }
            }
        }
    }

    private fun buyScatter() {
        val cost = selectedBet * 100L
        if (!HarpaGamesStore.spendPoints(context, cost)) {
            statusTv.setTextColor(Color.parseColor("#F87171"))
            statusTv.text = "hpoint tidak cukup untuk Beli Scatter (butuh ${HarpaGamesStore.formatHpoint(cost)})"
            return
        }
        onBalanceChanged()
        statusTv.setTextColor(Color.parseColor("#FDE047"))
        statusTv.text = "⚡ BELI SCATTER! Mengundang petir Olympus..."
        startSpin(forceScatter = true, alreadyPaid = true)
    }

    private fun randomSymbol(allowScatter: Boolean = true): Int {
        val roll = (0 until 100).random()
        if (allowScatter && roll < 7) return scatterIdx
        return when {
            roll < 26 -> 0
            roll < 44 -> 1
            roll < 60 -> 2
            roll < 74 -> 3
            roll < 87 -> 4
            else -> 5
        }
    }

    private fun startSpin(forceScatter: Boolean, alreadyPaid: Boolean = false) {
        if (spinning) return
        val isFree = freeSpinsLeft > 0
        if (!isFree && !alreadyPaid) {
            if (!HarpaGamesStore.spendPoints(context, selectedBet)) {
                autoSpinsLeft = 0
                updateAutoButton()
                statusTv.setTextColor(Color.parseColor("#F87171"))
                statusTv.text = "${HarpaGamesStore.CURRENCY} tidak cukup! Main Pinball dulu."
                return
            }
            onBalanceChanged()
        }
        if (isFree) {
            freeSpinsLeft--
            currentMultiplier = listOf(2L, 3L, 5L, 8L, 10L).random()
        } else {
            currentMultiplier = if ((0..9).random() == 0) listOf(2L, 3L, 5L).random() else 1L
        }

        spinning = true
        for (r in 0..4) for (c in 0..4) highlighted[r][c] = false
        spinBtn.text = if (isFree) "FREE (${freeSpinsLeft})" else "MEMUTAR..."
        statusTv.setTextColor(Color.parseColor("#CBD5E1"))
        statusTv.text = if (isFree) "⚡ FREE SPIN! Multiplier ${currentMultiplier}x" else "Memutar 5×5..."

        // Precompute final outcome
        val target = Array(5) { IntArray(5) { randomSymbol(allowScatter = true) } }
        if (forceScatter) {
            val spots = mutableSetOf<Int>()
            val count = if ((0..4).random() == 0) 5 else 4
            while (spots.size < count) {
                spots.add((0 until 25).random())
            }
            spots.forEach { idx -> target[idx / 5][idx % 5] = scatterIdx }
        }

        val frameDelay = if (fastSpin) 32L else 70L
        val totalTicks = if (fastSpin) 6 else 12
        var tick = 0

        val runnable = object : Runnable {
            override fun run() {
                tick++
                for (c in 0..4) {
                    val stopTick = ((c + 1) * totalTicks) / 5
                    if (tick >= stopTick) {
                        for (r in 0..4) grid[r][c] = target[r][c]
                    } else {
                        for (r in 0..4) grid[r][c] = randomSymbol(allowScatter = true)
                    }
                }
                refreshGridVisuals()
                if (tick < totalTicks) {
                    handler.postDelayed(this, frameDelay)
                } else {
                    evaluateOutcome(isFree)
                }
            }
        }
        handler.post(runnable)
    }

    private fun evaluateOutcome(wasFree: Boolean) {
        spinning = false
        val counts = IntArray(symbols.size)
        for (r in 0..4) for (c in 0..4) counts[grid[r][c]]++

        var baseWin = 0L
        for (sym in 0 until scatterIdx) {
            val cnt = counts[sym]
            if (cnt >= 8) {
                val tier = when {
                    cnt >= 12 -> 8.0
                    cnt >= 10 -> 3.0
                    else -> 1.2
                }
                val symWeight = 0.45 + sym * 0.28
                baseWin += (selectedBet * tier * symWeight).toLong()
                for (r in 0..4) for (c in 0..4) {
                    if (grid[r][c] == sym) highlighted[r][c] = true
                }
            }
        }

        val scatterCount = counts[scatterIdx]
        var triggeredFree = false
        if (scatterCount >= 4 || (wasFree && scatterCount >= 3)) {
            val addSpins = if (wasFree) 5 else 10
            freeSpinsLeft += addSpins
            triggeredFree = true
            baseWin += selectedBet * (if (scatterCount >= 5) 5L else 3L)
            for (r in 0..4) for (c in 0..4) {
                if (grid[r][c] == scatterIdx) highlighted[r][c] = true
            }
        }

        val finalWin = baseWin * currentMultiplier
        if (finalWin > 0L) {
            HarpaGamesStore.addPoints(context, finalWin)
            onBalanceChanged()
            if (wasFree) freeSpinTotalWin += finalWin
        }
        refreshGridVisuals()

        when {
            triggeredFree -> {
                bannerTv.text = "⚡ SCATTER x$scatterCount! Free Spins: $freeSpinsLeft tersisa!"
                statusTv.setTextColor(Color.parseColor("#FDE047"))
                statusTv.text = "⚡ BONUS FREE SPIN! +${HarpaGamesStore.formatHpoint(finalWin)}"
            }
            freeSpinsLeft > 0 -> {
                bannerTv.text = "⚡ FREE SPIN aktif ($freeSpinsLeft tersisa) • Total: ${HarpaGamesStore.formatNumber(freeSpinTotalWin)}"
                statusTv.setTextColor(if (finalWin > 0L) Color.parseColor("#34D399") else Color.parseColor("#CBD5E1"))
                statusTv.text = if (finalWin > 0L) {
                    "Menang ${currentMultiplier}x! (+${HarpaGamesStore.formatHpoint(finalWin)})"
                } else {
                    "Lanjut Free Spin..."
                }
            }
            wasFree && freeSpinsLeft == 0 -> {
                bannerTv.text = "🎉 Free Spin selesai! Total hadiah: ${HarpaGamesStore.formatHpoint(freeSpinTotalWin)}"
                freeSpinTotalWin = 0L
                statusTv.setTextColor(Color.parseColor("#FDE047"))
                statusTv.text = "Kembali ke putaran normal"
            }
            finalWin > 0L -> {
                bannerTv.text = "8+ simbol cocok! Multiplier: ${currentMultiplier}x"
                statusTv.setTextColor(Color.parseColor("#34D399"))
                statusTv.text = "🎉 Menang! +${HarpaGamesStore.formatHpoint(finalWin)}"
            }
            else -> {
                bannerTv.text = "8+ simbol sama menang! 4+ ⚡ = 10 Free Spins"
                statusTv.setTextColor(Color.parseColor("#F87171"))
                statusTv.text = "Belum kena (-${HarpaGamesStore.formatHpoint(selectedBet)})"
            }
        }

        spinBtn.text = if (freeSpinsLeft > 0) "FREE ($freeSpinsLeft)" else "SPIN"
        if (!wasFree && autoSpinsLeft > 0) {
            autoSpinsLeft--
            updateAutoButton()
        }

        if (freeSpinsLeft > 0 || autoSpinsLeft > 0) {
            val pause = if (fastSpin) 260L else 620L
            handler.postDelayed({ if (isAttachedToWindow && !spinning) startSpin(false) }, pause)
        }
    }

    override fun onDetachedFromWindow() {
        autoSpinsLeft = 0
        spinning = false
        handler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}

/**
 * Custom left-to-right graph chart for Spaceman with glowing curved trajectory,
 * rotated rocket following the curve tangent, >=10x celebration stars, and crash boom.
 */
@SuppressLint("ViewConstructor")
private class SpacemanChartView(context: Context) : View(context) {
    var multiplier = 1.00
    var progress = 0f
    var state = "WAITING" // WAITING, FLYING, CRASHED
    var countdownSec = 4
    var bigWinAnim = 0f

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(40, 148, 163, 184)
        strokeWidth = 2f
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f
        strokeCap = Paint.Cap.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val path = Path()
    private val fillPath = Path()

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val isHigh = multiplier >= 10.0 && state == "FLYING"
        bgPaint.color = when {
            state == "CRASHED" -> Color.parseColor("#2A0B14")
            isHigh -> Color.parseColor("#1B1040")
            else -> Color.parseColor("#081121")
        }
        canvas.drawRoundRect(RectF(0f, 0f, w, h), 24f, 24f, bgPaint)

        // Subtle graph grid
        for (i in 1..4) {
            val gy = h * (i / 5f)
            canvas.drawLine(0f, gy, w, gy, gridPaint)
            val gx = w * (i / 5f)
            canvas.drawLine(gx, 0f, gx, h, gridPaint)
        }

        // >=10x golden pulse halo & twinkling dots
        if (isHigh) {
            fillPaint.color = Color.argb((60 + 40 * sin(bigWinAnim)).toInt().coerceIn(20, 120), 250, 204, 21)
            canvas.drawCircle(w * 0.5f, h * 0.45f, w * 0.36f, fillPaint)
            fillPaint.color = Color.parseColor("#FDE047")
            for (s in 0..7) {
                val sx = ((s * 83 + (bigWinAnim * 12).toInt()) % 96 + 2) / 100f * w
                val sy = ((s * 47 + 15) % 70 + 10) / 100f * h
                canvas.drawCircle(sx, sy, 3.5f + (s % 2) * 2f, fillPaint)
            }
        }

        val padX = w * 0.06f
        val startX = padX
        val startY = h * 0.86f
        val maxSpanX = w * 0.84f
        val endX = startX + maxSpanX * progress.coerceIn(0.02f, 1f)
        val normY = ((multiplier - 1.0) / 12.0).coerceIn(0.0, 1.0).toFloat()
        val curvedY = normY.pow(0.62f)
        val endY = startY - (h * 0.68f) * curvedY

        val strokeColor = when {
            state == "CRASHED" -> Color.parseColor("#F43F5E")
            isHigh -> Color.parseColor("#FDE047")
            else -> Color.parseColor("#38BDF8")
        }

        // Draw smooth trajectory curve left -> right
        if (state != "WAITING") {
            path.reset()
            fillPath.reset()
            path.moveTo(startX, startY)
            fillPath.moveTo(startX, startY)
            val ctrlX = startX + (endX - startX) * 0.58f
            val ctrlY = startY - (startY - endY) * 0.14f
            path.quadTo(ctrlX, ctrlY, endX, endY)
            fillPath.quadTo(ctrlX, ctrlY, endX, endY)
            fillPath.lineTo(endX, startY)
            fillPath.close()

            fillPaint.shader = LinearGradient(
                0f, endY, 0f, startY,
                Color.argb(95, Color.red(strokeColor), Color.green(strokeColor), Color.blue(strokeColor)),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(fillPath, fillPaint)
            fillPaint.shader = null

            linePaint.color = strokeColor
            canvas.drawPath(path, linePaint)

            // Draw rocket or explosion at tip
            if (state == "CRASHED") {
                textPaint.textSize = 46f
                textPaint.color = Color.WHITE
                canvas.drawText("💥", endX, endY + 14f, textPaint)
            } else {
                val angle = Math.toDegrees(atan2((endY - ctrlY).toDouble(), (endX - ctrlX).toDouble())).toFloat()
                canvas.save()
                canvas.translate(endX, endY)
                canvas.rotate(angle + 45f)
                textPaint.textSize = if (isHigh) 44f else 36f
                textPaint.color = Color.WHITE
                canvas.drawText("🚀", 0f, 12f, textPaint)
                canvas.restore()
            }
        }

        // Center multiplier or 4s countdown
        if (state == "WAITING") {
            textPaint.textSize = 36f
            textPaint.color = Color.parseColor("#FDE047")
            canvas.drawText("MULAI DALAM ${countdownSec}d", w / 2f, h * 0.48f, textPaint)
            textPaint.textSize = 22f
            textPaint.color = Color.parseColor("#94A3B8")
            canvas.drawText("Pasang bet sekarang sebelum lepas landas!", w / 2f, h * 0.62f, textPaint)
        } else {
            textPaint.textSize = if (isHigh) 58f else 48f
            textPaint.color = strokeColor
            canvas.drawText(String.format(Locale.US, "%.2fx", multiplier), w / 2f, h * 0.36f, textPaint)
            if (isHigh) {
                textPaint.textSize = 22f
                textPaint.color = Color.parseColor("#FDE047")
                canvas.drawText("✨ BIG WIN ZONE ≥ 10x! ✨", w / 2f, h * 0.47f, textPaint)
            } else if (state == "CRASHED") {
                textPaint.textSize = 22f
                textPaint.color = Color.parseColor("#FDA4AF")
                canvas.drawText("TERJATUH!", w / 2f, h * 0.47f, textPaint)
            }
        }
    }
}

@SuppressLint("ViewConstructor")
class SpacemanGameView(
    context: Context,
    private val accentColor: Int,
    private val onBalanceChanged: () -> Unit
) : ScrollView(context) {

    private var selectedBet = DEFAULT_BET
    private var activeStake = 0L
    private var betPlacedThisRound = false
    private var halfCashedOut = false
    private var fullCashedOut = false
    private var securedWin = 0L

    private var multiplier = 1.00
    private var crashAt = 2.00
    private var flightTicks = 0
    private var countdownSec = 4
    private var phase = "WAITING" // WAITING, FLYING, CRASHED

    // Semi-predictable analyzable wave state
    private val history = ArrayDeque<Double>()
    private var cooldownRounds = 0
    private var lowStreak = 0

    private lateinit var chartView: SpacemanChartView
    private lateinit var statusTv: TextView
    private lateinit var primaryBtn: TextView
    private lateinit var cashoutHalfBtn: TextView
    private lateinit var historyRow: LinearLayout
    private lateinit var trendTv: TextView

    private val handler = Handler(Looper.getMainLooper())
    private val flightRunnable: Runnable
    private val countdownRunnable: Runnable

    init {
        setBackgroundColor(Color.parseColor("#0B1120"))
        isFillViewport = true

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 20, 24, 28)
        }

        val title = TextView(context).apply {
            text = "🚀 SPACEMAN (1.20x – 120.00x)"
            textSize = 17f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
        }
        root.addView(title)

        chartView = SpacemanChartView(context)
        root.addView(
            chartView,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 460).apply {
                topMargin = 12
            }
        )

        statusTv = TextView(context).apply {
            text = "Pasang bet dalam 4 detik, atau tonton ronde otomatis!"
            textSize = 12.5f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 8)
        }
        root.addView(statusTv)

        root.addView(buildBetRow(context, accentColor) {
            if (phase == "WAITING" && !betPlacedThisRound) {
                selectedBet = it
            }
        })

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        cashoutHalfBtn = makeActionChip(context, "CASH OUT 50%", Color.parseColor("#F59E0B")) {
            cashOutHalf()
        }
        primaryBtn = makeActionChip(context, "PASANG BET", accentColor) {
            when {
                phase == "WAITING" && !betPlacedThisRound -> placeBet()
                phase == "FLYING" && betPlacedThisRound && !fullCashedOut -> cashOutFull()
            }
        }
        btnRow.addView(cashoutHalfBtn)
        btnRow.addView(primaryBtn)
        root.addView(
            btnRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 14
            }
        )

        // History analysis strip
        val histLabel = TextView(context).apply {
            text = "Riwayat Perkalian (Merah <2x • Biru 2–9.9x • Emas ≥10x):"
            textSize = 11.5f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(4, 18, 4, 6)
        }
        root.addView(histLabel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val hScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        historyRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 4, 0, 4)
        }
        hScroll.addView(historyRow)
        root.addView(hScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        trendTv = TextView(context).apply {
            text = "Analisis: belum ada riwayat ronde."
            textSize = 11.5f
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(4, 8, 4, 4)
        }
        root.addView(trendTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        addView(root)

        countdownRunnable = object : Runnable {
            override fun run() {
                if (!isAttachedToWindow || phase != "WAITING") return
                chartView.state = "WAITING"
                chartView.countdownSec = countdownSec
                chartView.invalidate()
                if (countdownSec <= 0) {
                    launchFlight()
                } else {
                    countdownSec--
                    handler.postDelayed(this, 1000L)
                }
            }
        }

        flightRunnable = object : Runnable {
            override fun run() {
                if (!isAttachedToWindow || phase != "FLYING") return
                flightTicks++
                val step = when {
                    multiplier < 2.0 -> 0.025
                    multiplier < 10.0 -> 0.055 + (multiplier - 2.0) * 0.008
                    else -> 0.22 + (multiplier - 10.0) * 0.025
                }
                multiplier = (multiplier + step).coerceAtMost(120.0)
                chartView.multiplier = multiplier
                chartView.progress = (1f - (1f / (1f + flightTicks * 0.024f))).coerceIn(0.03f, 0.96f)
                chartView.bigWinAnim += 0.28f
                chartView.invalidate()

                updateButtons()

                if (multiplier >= crashAt || multiplier >= 120.0) {
                    handleCrash(crashAt.coerceIn(1.20, 120.0))
                } else {
                    handler.postDelayed(this, 60L)
                }
            }
        }

        seedInitialHistory()
        startWaitingRound()
    }

    private fun seedInitialHistory() {
        val seed = listOf(1.85, 3.40, 1.42, 12.60, 1.55, 2.15)
        seed.forEach { history.addLast(it) }
        renderHistory()
    }

    /**
     * Semi-predictable analyzable wave algorithm (min 1.20x, max 120.00x):
     * - After a big round (>=10x), next 1–2 rounds dip small first (cooldown).
     * - After a streak of low rounds (<2.5x), rebound probability for medium/high rises noticeably.
     */
    private fun computeNextCrash(): Double {
        val r = Math.random()
        val result = when {
            cooldownRounds > 0 -> {
                cooldownRounds--
                1.20 + r * 1.15 // Dip kecil dulu setelah perkalian besar
            }
            lowStreak >= 3 -> {
                // Rebound zone! Users can watch 3+ low rounds and anticipate a higher wave
                if (r < 0.22) 12.0 + Math.random() * 108.0
                else if (r < 0.62) 4.0 + Math.random() * 7.5
                else 2.2 + Math.random() * 2.8
            }
            else -> {
                val base = 1.20 + (1.0 - r).pow(-0.62) * 0.85
                if (r > 0.93) 10.0 + Math.random() * 110.0 else base
            }
        }
        val clamped = result.coerceIn(1.20, 120.0)
        if (clamped >= 10.0) {
            cooldownRounds = if (Math.random() < 0.55) 2 else 1
            lowStreak = 0
        } else if (clamped < 2.50) {
            lowStreak++
        } else {
            lowStreak = (lowStreak - 1).coerceAtLeast(0)
        }
        return clamped
    }

    private fun startWaitingRound() {
        handler.removeCallbacks(flightRunnable)
        handler.removeCallbacks(countdownRunnable)
        phase = "WAITING"
        countdownSec = 4
        multiplier = 1.00
        flightTicks = 0
        betPlacedThisRound = false
        activeStake = 0L
        halfCashedOut = false
        fullCashedOut = false
        securedWin = 0L
        chartView.state = "WAITING"
        chartView.multiplier = 1.00
        chartView.progress = 0f
        chartView.countdownSec = 4
        chartView.invalidate()
        statusTv.setTextColor(Color.parseColor("#CBD5E1"))
        statusTv.text = "Waktu 4 detik — pasang bet sekarang!"
        updateButtons()
        handler.post(countdownRunnable)
    }

    private fun placeBet() {
        if (phase != "WAITING" || betPlacedThisRound) return
        if (!HarpaGamesStore.spendPoints(context, selectedBet)) {
            statusTv.setTextColor(Color.parseColor("#F87171"))
            statusTv.text = "${HarpaGamesStore.CURRENCY} tidak cukup! Main Pinball dulu."
            return
        }
        onBalanceChanged()
        betPlacedThisRound = true
        activeStake = selectedBet
        statusTv.setTextColor(Color.parseColor("#34D399"))
        statusTv.text = "Bet ${HarpaGamesStore.formatHpoint(activeStake)} masuk! Siap terbang..."
        updateButtons()
    }

    private fun launchFlight() {
        phase = "FLYING"
        multiplier = 1.00
        flightTicks = 0
        crashAt = computeNextCrash()
        chartView.state = "FLYING"
        chartView.multiplier = 1.00
        chartView.progress = 0.03f
        chartView.invalidate()
        statusTv.setTextColor(Color.parseColor(if (betPlacedThisRound) "#38BDF8" else "#94A3B8"))
        statusTv.text = if (betPlacedThisRound) {
            "Terbang! Bisa Cash Out 50% atau 100% kapan saja."
        } else {
            "Mode pantau (tidak masuk bet) — tunggu ronde berikutnya!"
        }
        updateButtons()
        handler.post(flightRunnable)
    }

    private fun cashOutHalf() {
        if (phase != "FLYING" || !betPlacedThisRound || halfCashedOut || fullCashedOut) return
        halfCashedOut = true
        val halfStake = (activeStake / 2L).coerceAtLeast(1L)
        activeStake -= halfStake
        val won = (halfStake * multiplier).toLong().coerceAtLeast(1L)
        securedWin += won
        HarpaGamesStore.addPoints(context, won)
        onBalanceChanged()
        statusTv.setTextColor(Color.parseColor("#FDE047"))
        statusTv.text = "Cash Out 50% di ${String.format(Locale.US, "%.2fx", multiplier)} (+${HarpaGamesStore.formatHpoint(won)}) • Sisa masih terbang!"
        updateButtons()
    }

    private fun cashOutFull() {
        if (phase != "FLYING" || !betPlacedThisRound || fullCashedOut) return
        fullCashedOut = true
        val won = (activeStake * multiplier).toLong().coerceAtLeast(1L)
        securedWin += won
        activeStake = 0L
        HarpaGamesStore.addPoints(context, won)
        onBalanceChanged()
        statusTv.setTextColor(Color.parseColor("#34D399"))
        statusTv.text = "Cash Out 100% di ${String.format(Locale.US, "%.2fx", multiplier)}! Total: +${HarpaGamesStore.formatHpoint(securedWin)}"
        updateButtons()
    }

    private fun handleCrash(finalMult: Double) {
        phase = "CRASHED"
        chartView.state = "CRASHED"
        chartView.multiplier = finalMult
        chartView.invalidate()

        history.addLast(finalMult)
        while (history.size > 14) history.removeFirst()
        renderHistory()

        if (betPlacedThisRound && !fullCashedOut) {
            if (securedWin > 0L) {
                statusTv.setTextColor(Color.parseColor("#FBBF24"))
                statusTv.text = "CRASH di ${String.format(Locale.US, "%.2fx", finalMult)}! Untung 50% aman: +${HarpaGamesStore.formatHpoint(securedWin)}"
            } else {
                statusTv.setTextColor(Color.parseColor("#F87171"))
                statusTv.text = "CRASH di ${String.format(Locale.US, "%.2fx", finalMult)}! Bet hangus."
            }
        } else {
            statusTv.setTextColor(Color.parseColor("#FDA4AF"))
            statusTv.text = "Ronde berakhir di ${String.format(Locale.US, "%.2fx", finalMult)} — timer 4d diulang!"
        }
        updateButtons()
        handler.postDelayed({ if (isAttachedToWindow) startWaitingRound() }, 1800L)
    }

    private fun updateButtons() {
        when (phase) {
            "WAITING" -> {
                cashoutHalfBtn.isEnabled = false
                cashoutHalfBtn.alpha = 0.35f
                cashoutHalfBtn.text = "CASH OUT 50%"
                primaryBtn.isEnabled = !betPlacedThisRound
                primaryBtn.alpha = if (betPlacedThisRound) 0.55f else 1f
                primaryBtn.text = if (betPlacedThisRound) "BET MASUK (${countdownSec + 1}d)" else "PASANG BET (${countdownSec + 1}d)"
            }
            "FLYING" -> {
                val canHalf = betPlacedThisRound && !halfCashedOut && !fullCashedOut
                val canFull = betPlacedThisRound && !fullCashedOut
                cashoutHalfBtn.isEnabled = canHalf
                cashoutHalfBtn.alpha = if (canHalf) 1f else 0.35f
                cashoutHalfBtn.text = if (canHalf) "50%\n${String.format(Locale.US, "%.2fx", multiplier)}" else "50% TERPAKAI"
                primaryBtn.isEnabled = canFull
                primaryBtn.alpha = if (canFull) 1f else 0.4f
                primaryBtn.text = if (canFull) "CASH OUT\n${String.format(Locale.US, "%.2fx", multiplier)}" else "MENUNGGU CRASH"
            }
            else -> {
                cashoutHalfBtn.isEnabled = false
                cashoutHalfBtn.alpha = 0.35f
                primaryBtn.isEnabled = false
                primaryBtn.alpha = 0.4f
                primaryBtn.text = "RESTART..."
            }
        }
    }

    private fun renderHistory() {
        historyRow.removeAllViews()
        history.reversed().forEach { mult ->
            val chipColor = when {
                mult >= 10.0 -> "#CA8A04"
                mult >= 2.0 -> "#0284C7"
                else -> "#BE123C"
            }
            val tv = TextView(context).apply {
                text = String.format(Locale.US, "%.2fx", mult)
                textSize = 11.5f
                setTextColor(Color.WHITE)
                setPadding(18, 10, 18, 10)
                background = GradientDrawable().apply {
                    cornerRadius = 14f
                    setColor(Color.parseColor(chipColor))
                }
            }
            historyRow.addView(
                tv,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 8, 0) }
            )
        }
        trendTv.text = when {
            cooldownRounds > 0 -> "Pola: Habis tinggi ≥10x → fase turun kecil dulu ($cooldownRounds ronde lagi)."
            lowStreak >= 3 -> "Pola: Streak rendah $lowStreak× berturut → peluang rebound tinggi meningkat!"
            else -> "Pola: Fase netral (rendah beruntun: $lowStreak/3)."
        }
    }

    override fun onDetachedFromWindow() {
        phase = "CRASHED"
        handler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}

/**
 * Custom Canvas view that throws two dice upward, spins them rapidly in mid-air,
 * bounces them down onto the table, and settles on final pip values.
 */
@SuppressLint("ViewConstructor")
private class DiceArenaView(context: Context) : View(context) {
    var d1 = 3
    var d2 = 4
    var offsetY = 0f
    var angle = 0f
    var scaleFactor = 1f

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
    private val diePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 5f
        color = Color.parseColor("#38BDF8")
    }
    private val pipPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val floorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(60, 148, 163, 184)
        strokeWidth = 3f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRoundRect(RectF(0f, 0f, w, h), 24f, 24f, bgPaint)
        val floorY = h * 0.80f
        canvas.drawLine(w * 0.12f, floorY, w * 0.88f, floorY, floorPaint)

        val size = (w * 0.22f).coerceAtMost(h * 0.44f).coerceAtLeast(80f)
        val cy = h * 0.60f - offsetY
        drawDie(canvas, w * 0.34f, cy, size, d1, angle, scaleFactor)
        drawDie(canvas, w * 0.66f, cy, size, d2, -angle * 1.15f, scaleFactor)
    }

    private fun drawDie(canvas: Canvas, cx: Float, cy: Float, size: Float, value: Int, deg: Float, sc: Float) {
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(deg)
        canvas.scale(sc, sc)
        val half = size / 2f
        val rect = RectF(-half, -half, half, half)
        canvas.drawRoundRect(rect, half * 0.26f, half * 0.26f, diePaint)
        canvas.drawRoundRect(rect, half * 0.26f, half * 0.26f, strokePaint)

        val d = half * 0.44f
        val r = half * 0.17f
        pipPaint.color = if (value == 1) Color.parseColor("#DC2626") else Color.parseColor("#0F172A")
        val pips = when (value) {
            1 -> listOf(0f to 0f)
            2 -> listOf(-d to -d, d to d)
            3 -> listOf(-d to -d, 0f to 0f, d to d)
            4 -> listOf(-d to -d, d to -d, -d to d, d to d)
            5 -> listOf(-d to -d, d to -d, 0f to 0f, -d to d, d to d)
            else -> listOf(-d to -d, d to -d, -d to 0f, d to 0f, -d to d, d to d)
        }
        pips.forEach { (px, py) -> canvas.drawCircle(px, py, r, pipPaint) }
        canvas.restore()
    }
}

@SuppressLint("ViewConstructor")
class DiceBetGameView(
    context: Context,
    private val accentColor: Int,
    private val onBalanceChanged: () -> Unit
) : ScrollView(context) {

    private var selectedBet = DEFAULT_BET
    private var selectedPick: String? = null
    private var rolling = false

    private val history = ArrayDeque<Triple<Int, Int, Int>>() // d1, d2, sum
    private lateinit var arenaView: DiceArenaView
    private lateinit var statusTv: TextView
    private lateinit var startBtn: TextView
    private lateinit var historyRow: LinearLayout
    private lateinit var trendTv: TextView
    private val pickButtons = mutableMapOf<String, TextView>()
    private val handler = Handler(Looper.getMainLooper())

    init {
        setBackgroundColor(Color.parseColor("#0B1120"))
        isFillViewport = true

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(28, 22, 28, 28)
        }

        val title = TextView(context).apply {
            text = "🎲 DICE BETTING"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
        }
        root.addView(title)

        arenaView = DiceArenaView(context)
        root.addView(
            arenaView,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 340).apply {
                topMargin = 14
            }
        )

        statusTv = TextView(context).apply {
            text = "Pilih bet & tebakan (< 7, = 7, atau > 7), lalu tekan MULAI!"
            textSize = 12.5f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(0, 14, 0, 12)
        }
        root.addView(statusTv)

        root.addView(buildBetRow(context, accentColor) { if (!rolling) selectedBet = it })

        // Prediction buttons row
        val pickRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 0)
        }
        val lowBtn = makeActionChip(context, "< 7 (2x)", Color.parseColor("#1E293B")) { selectPick("LOW") }
        val sevenBtn = makeActionChip(context, "= 7 (5x)", Color.parseColor("#1E293B")) { selectPick("SEVEN") }
        val highBtn = makeActionChip(context, "> 7 (2x)", Color.parseColor("#1E293B")) { selectPick("HIGH") }
        pickButtons["LOW"] = lowBtn
        pickButtons["SEVEN"] = sevenBtn
        pickButtons["HIGH"] = highBtn
        pickRow.addView(lowBtn)
        pickRow.addView(sevenBtn)
        pickRow.addView(highBtn)
        root.addView(pickRow, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        // Explicit MULAI button
        startBtn = makeActionChip(context, "🎲 MULAI LEMPAR", accentColor) { startRoll() }
        root.addView(
            startBtn,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 16
            }
        )

        val hLabel = TextView(context).apply {
            text = "Riwayat Dadu (Biru <7 • Emas =7 • Ungu >7):"
            textSize = 11.5f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(4, 20, 4, 6)
        }
        root.addView(hLabel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val hScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        historyRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 4, 0, 4)
        }
        hScroll.addView(historyRow)
        root.addView(hScroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        trendTv = TextView(context).apply {
            text = "Statistik 10 ronde terakhir: -"
            textSize = 11.5f
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(4, 8, 4, 4)
        }
        root.addView(trendTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        addView(root)
        refreshPickButtons()
    }

    private fun selectPick(pick: String) {
        if (rolling) return
        selectedPick = pick
        refreshPickButtons()
        statusTv.setTextColor(Color.parseColor("#CBD5E1"))
        val label = when (pick) {
            "LOW" -> "< 7 (2x)"
            "SEVEN" -> "= 7 (5x)"
            else -> "> 7 (2x)"
        }
        statusTv.text = "Tebakan $label siap — tekan MULAI LEMPAR!"
    }

    private fun refreshPickButtons() {
        val activeColors = mapOf(
            "LOW" to "#0284C7",
            "SEVEN" to "#CA8A04",
            "HIGH" to "#7C3AED"
        )
        pickButtons.forEach { (key, tv) ->
            val active = selectedPick == key
            tv.background = GradientDrawable().apply {
                cornerRadius = 18f
                setColor(Color.parseColor(if (active) activeColors[key] else "#1E293B"))
                setStroke(if (active) 4 else 1, if (active) Color.WHITE else Color.parseColor("#475569"))
            }
        }
    }

    /**
     * Slightly mean-reverting dice algorithm so users can analyze history counts
     * while preserving genuine randomness.
     */
    private fun rollBalancedDice(): Pair<Int, Int> {
        val recent = history.takeLast(8)
        val lowCount = recent.count { it.third < 7 }
        val highCount = recent.count { it.third > 7 }
        val sevenCount = recent.count { it.third == 7 }

        var d1 = (1..6).random()
        var d2 = (1..6).random()
        // Mildly rebalance toward under-represented side if heavily skewed
        if (recent.size >= 5) {
            val roll = Math.random()
            val sum = d1 + d2
            if (lowCount - highCount >= 3 && sum < 7 && roll < 0.45) {
                d1 = (4..6).random(); d2 = (3..6).random()
            } else if (highCount - lowCount >= 3 && sum > 7 && roll < 0.45) {
                d1 = (1..3).random(); d2 = (1..3).random()
            } else if (sevenCount == 0 && recent.size >= 7 && roll < 0.28) {
                d1 = (1..6).random(); d2 = 7 - d1
            }
        }
        return d1 to d2
    }

    private fun startRoll() {
        if (rolling) return
        val pick = selectedPick
        if (pick == null) {
            statusTv.setTextColor(Color.parseColor("#FBBF24"))
            statusTv.text = "Pilih tebakan (< 7, = 7, atau > 7) terlebih dahulu!"
            return
        }
        if (!HarpaGamesStore.spendPoints(context, selectedBet)) {
            statusTv.setTextColor(Color.parseColor("#F87171"))
            statusTv.text = "${HarpaGamesStore.CURRENCY} tidak cukup! Main Pinball dulu."
            return
        }
        onBalanceChanged()
        rolling = true
        startBtn.text = "MELEMPAR..."
        statusTv.setTextColor(Color.parseColor("#CBD5E1"))
        statusTv.text = "Dadu dilempar ke atas..."

        val (finalD1, finalD2) = rollBalancedDice()
        val totalFrames = 18
        var frame = 0

        val runnable = object : Runnable {
            override fun run() {
                if (!isAttachedToWindow) return
                frame++
                val t = frame.toFloat() / totalFrames.toFloat()
                // Toss up (0..0.48), fall & bounce down (0.48..1.0)
                val heightFrac = when {
                    t < 0.72f -> sin((t / 0.72f) * PI).toFloat()
                    else -> abs(sin(((t - 0.72f) / 0.28f) * PI)).toFloat() * 0.24f
                }
                arenaView.offsetY = heightFrac * 155f
                arenaView.angle = if (frame < totalFrames) frame * 48f else 0f
                arenaView.scaleFactor = 1f + heightFrac * 0.16f
                arenaView.d1 = if (frame < totalFrames) (1..6).random() else finalD1
                arenaView.d2 = if (frame < totalFrames) (1..6).random() else finalD2
                arenaView.invalidate()

                if (frame < totalFrames) {
                    handler.postDelayed(this, 48L)
                } else {
                    rolling = false
                    startBtn.text = "🎲 MULAI LEMPAR"
                    finishRoll(pick, finalD1, finalD2)
                }
            }
        }
        handler.post(runnable)
    }

    private fun finishRoll(pick: String, d1: Int, d2: Int) {
        val sum = d1 + d2
        history.addLast(Triple(d1, d2, sum))
        while (history.size > 14) history.removeFirst()
        renderHistory()

        val won = when {
            pick == "LOW" && sum < 7 -> selectedBet * 2L
            pick == "SEVEN" && sum == 7 -> selectedBet * 5L
            pick == "HIGH" && sum > 7 -> selectedBet * 2L
            else -> 0L
        }
        if (won > 0L) {
            HarpaGamesStore.addPoints(context, won)
            onBalanceChanged()
            statusTv.setTextColor(Color.parseColor("#34D399"))
            statusTv.text = "🎉 [$d1]+[$d2] = $sum! Menang +${HarpaGamesStore.formatHpoint(won)}"
        } else {
            statusTv.setTextColor(Color.parseColor("#F87171"))
            statusTv.text = "[$d1]+[$d2] = $sum — belum cocok (-${HarpaGamesStore.formatHpoint(selectedBet)})"
        }
    }

    private fun renderHistory() {
        historyRow.removeAllViews()
        history.reversed().forEach { (d1, d2, sum) ->
            val bg = when {
                sum < 7 -> "#0284C7"
                sum == 7 -> "#CA8A04"
                else -> "#7C3AED"
            }
            val tv = TextView(context).apply {
                text = "$sum ($d1+$d2)"
                textSize = 11.5f
                setTextColor(Color.WHITE)
                setPadding(16, 10, 16, 10)
                background = GradientDrawable().apply {
                    cornerRadius = 14f
                    setColor(Color.parseColor(bg))
                }
            }
            historyRow.addView(
                tv,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { setMargins(0, 0, 8, 0) }
            )
        }
        val recent = history.takeLast(10)
        val low = recent.count { it.third < 7 }
        val sev = recent.count { it.third == 7 }
        val high = recent.count { it.third > 7 }
        trendTv.text = "10 ronde terakhir → <7: $low×  |  =7: $sev×  |  >7: $high×"
    }

    override fun onDetachedFromWindow() {
        rolling = false
        handler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}

private fun buildBetRow(
    context: Context,
    accentColor: Int,
    onSelect: (Long) -> Unit
): LinearLayout {
    val amounts = listOf(1_000L, 5_000L, 10_000L, 50_000L)
    var current = DEFAULT_BET
    val row = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
    }
    val chips = mutableListOf<TextView>()
    fun refresh() {
        chips.forEachIndexed { idx, tv ->
            val active = amounts[idx] == current
            tv.background = GradientDrawable().apply {
                cornerRadius = 16f
                setColor(if (active) accentColor else Color.parseColor("#1E293B"))
            }
            tv.setTextColor(Color.WHITE)
        }
    }
    amounts.forEach { amt ->
        val tv = TextView(context).apply {
            text = HarpaGamesStore.formatNumber(amt)
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(20, 14, 20, 14)
            setOnClickListener {
                current = amt
                onSelect(amt)
                refresh()
            }
        }
        chips.add(tv)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { setMargins(8, 0, 8, 0) }
        row.addView(tv, lp)
    }
    refresh()
    return row
}

private fun makeActionChip(context: Context, label: String, color: Int, onClick: () -> Unit): TextView {
    return TextView(context).apply {
        text = label
        textSize = 12.5f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setPadding(16, 22, 16, 22)
        background = GradientDrawable().apply {
            cornerRadius = 18f
            setColor(color)
        }
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(8, 0, 8, 0)
        }
        setOnClickListener { onClick() }
    }
}
