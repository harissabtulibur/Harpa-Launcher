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
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.pow
import kotlin.math.sin

private const val DEFAULT_BET = 10_000L

@SuppressLint("ViewConstructor")
class ClassicSlotGameView(
    context: Context,
    private val accentColor: Int,
    private val onBalanceChanged: () -> Unit
) : FrameLayout(context) {

    // Gates of Olympus inspired full-screen 5x5 grid with row-by-row downward drop animation,
    // fixed 10 Free Spins on Buy Scatter, controlled +3 Scatter retriggers, and 3-second floating win popup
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
    private val rowLayouts = Array(5) { LinearLayout(context) }
    private val cells = Array(5) { Array(5) { TextView(context) } }

    private var selectedBet = DEFAULT_BET
    private var spinning = false
    private var fastSpin = false
    private var autoSpinsLeft = 0
    private var freeSpinsLeft = 0
    private var freeSpinTotalWin = 0L
    private var freeSpinRetriggers = 0
    private var currentMultiplier = 1L

    private lateinit var bannerTv: TextView
    private lateinit var statusTv: TextView
    private lateinit var spinBtn: TextView
    private lateinit var autoBtn: TextView
    private lateinit var fastBtn: TextView
    private lateinit var buyBtn: TextView

    // Floating 3-second win popup overlay
    private lateinit var winPopupCard: LinearLayout
    private lateinit var winPopupTitleTv: TextView
    private lateinit var winPopupSubTv: TextView
    private lateinit var winPopupAmountTv: TextView

    private val handler = Handler(Looper.getMainLooper())
    private val hideWinPopupRunnable = Runnable {
        if (isAttachedToWindow) {
            winPopupCard.animate().cancel()
            winPopupCard.animate()
                .alpha(0f)
                .scaleX(0.88f)
                .scaleY(0.88f)
                .setDuration(220L)
                .withEndAction { winPopupCard.visibility = View.GONE }
                .start()
        }
    }

    private val autoOptions = intArrayOf(0, 10, 25, 50, 100)
    private var autoOptionIdx = 0

    init {
        setBackgroundColor(Color.parseColor("#0B1120"))

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(18, 14, 18, 16)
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
            text = "Bet dulu untuk SPIN • 4+ ⚡ = 10 Free Spins"
            textSize = 12.5f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(14, 9, 14, 9)
            background = GradientDrawable().apply {
                cornerRadius = 14f
                setColor(Color.parseColor("#1E1B4B"))
                setStroke(2, Color.parseColor("#F59E0B"))
            }
        }
        root.addView(
            bannerTv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 8
                bottomMargin = 8
            }
        )

        // Full-screen weighted 5x5 grid container (fills available screen height like Pinball!)
        val gridWrap = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 10, 10, 10)
            clipChildren = true
            clipToPadding = true
            background = GradientDrawable().apply {
                cornerRadius = 22f
                setColor(Color.parseColor("#0F172A"))
                setStroke(4, Color.parseColor("#F59E0B"))
            }
        }
        for (r in 0..4) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            rowLayouts[r] = row
            for (c in 0..4) {
                val tv = TextView(context).apply {
                    text = symbols[grid[r][c]]
                    textSize = 30f
                    gravity = Gravity.CENTER
                }
                cells[r][c] = tv
                row.addView(
                    tv,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        setMargins(5, 5, 5, 5)
                    }
                )
            }
            gridWrap.addView(
                row,
                LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
            )
        }
        root.addView(
            gridWrap,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        refreshGridVisuals()

        statusTv = TextView(context).apply {
            text = "Siap memutar • Saldo memakai hpoint"
            textSize = 12f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 6)
        }
        root.addView(statusTv)

        root.addView(buildBetRow(context, accentColor) {
            if (!spinning && freeSpinsLeft == 0) {
                selectedBet = it
                updateBuyButtonLabel()
            }
        })

        // Primary SPIN + BELI SCATTER row
        val mainRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        spinBtn = makeActionChip(context, "🎰 SPIN", accentColor, textSizeSp = 15.5f, padV = 30) {
            if (!spinning) startSpin(forceScatter = false)
        }
        buyBtn = makeActionChip(context, "BELI SCATTER", Color.parseColor("#D97706"), textSizeSp = 13.5f, padV = 30) {
            if (!spinning && freeSpinsLeft == 0) buyScatter()
        }
        mainRow.addView(spinBtn)
        mainRow.addView(buyBtn)
        root.addView(
            mainRow,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = 12
            }
        )
        updateBuyButtonLabel()

        // Auto Spin + Fast Spin toggle row
        val subRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        autoBtn = makeActionChip(context, "AUTO: OFF", Color.parseColor("#334155"), textSizeSp = 13.5f, padV = 24) {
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
        fastBtn = makeActionChip(context, "CEPAT: OFF", Color.parseColor("#334155"), textSizeSp = 13.5f, padV = 24) {
            fastSpin = !fastSpin
            fastBtn.text = if (fastSpin) "CEPAT: ON ⚡" else "CEPAT: OFF"
            fastBtn.background = GradientDrawable().apply {
                cornerRadius = 20f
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

        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // Centered 3-second floating win popup overlay
        winPopupCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(44, 32, 44, 32)
            visibility = View.GONE
            elevation = 24f
            background = GradientDrawable().apply {
                cornerRadius = 28f
                setColor(Color.parseColor("#EE1E1B4B"))
                setStroke(6, Color.parseColor("#FDE047"))
            }
        }
        winPopupTitleTv = TextView(context).apply {
            textSize = 20f
            setTextColor(Color.parseColor("#FDE047"))
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
        }
        winPopupSubTv = TextView(context).apply {
            textSize = 13f
            setTextColor(Color.parseColor("#E2E8F0"))
            gravity = Gravity.CENTER
            setPadding(0, 6, 0, 8)
        }
        winPopupAmountTv = TextView(context).apply {
            textSize = 24f
            setTextColor(Color.parseColor("#34D399"))
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
        }
        winPopupCard.addView(winPopupTitleTv)
        winPopupCard.addView(winPopupSubTv)
        winPopupCard.addView(winPopupAmountTv)
        addView(
            winPopupCard,
            LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )
    }

    private fun showWinPopup(title: String, subtitle: String, amount: Long) {
        handler.removeCallbacks(hideWinPopupRunnable)
        winPopupTitleTv.text = title
        winPopupSubTv.text = subtitle
        winPopupAmountTv.text = "+${HarpaGamesStore.formatHpoint(amount)}"
        winPopupCard.visibility = View.VISIBLE
        winPopupCard.alpha = 0f
        winPopupCard.scaleX = 0.72f
        winPopupCard.scaleY = 0.72f
        winPopupCard.animate().cancel()
        winPopupCard.animate()
            .alpha(1f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(240L)
            .start()
        handler.postDelayed(hideWinPopupRunnable, 3000L)
    }

    private fun updateBuyButtonLabel() {
        val cost = selectedBet * 100L
        buyBtn.text = "BELI SCATTER (${HarpaGamesStore.formatNumber(cost)})"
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
                    cornerRadius = 14f
                    setColor(
                        when {
                            isWin -> Color.parseColor("#422006")
                            isScatter -> Color.parseColor("#312E81")
                            else -> Color.parseColor("#1E293B")
                        }
                    )
                    setStroke(
                        if (isWin || isScatter) 4 else 1,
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
            statusTv.text = "hpoint tidak cukup untuk Beli Scatter (${HarpaGamesStore.formatHpoint(cost)})"
            return
        }
        onBalanceChanged()
        // Reset cleanly so Buy Scatter always starts with fixed 10 Free Spins
        freeSpinsLeft = 0
        freeSpinTotalWin = 0L
        freeSpinRetriggers = 0
        statusTv.setTextColor(Color.parseColor("#FDE047"))
        statusTv.text = "⚡ BELI SCATTER! Menurunkan 10 Free Spins..."
        startSpin(forceScatter = true, alreadyPaid = true)
    }

    private fun randomNonScatterSymbol(): Int {
        val roll = (0 until 100).random()
        return when {
            roll < 22 -> 0
            roll < 41 -> 1
            roll < 58 -> 2
            roll < 73 -> 3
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
            freeSpinTotalWin = 0L
            freeSpinRetriggers = 0
        }
        if (isFree) {
            freeSpinsLeft--
            currentMultiplier = listOf(2L, 3L, 5L, 8L, 10L).random()
        } else {
            currentMultiplier = if ((0..9).random() == 0) listOf(2L, 3L, 5L).random() else 1L
        }

        spinning = true
        for (r in 0..4) for (c in 0..4) highlighted[r][c] = false
        spinBtn.text = if (isFree) "FREE ($freeSpinsLeft)" else "MEMUTAR..."
        statusTv.setTextColor(Color.parseColor("#CBD5E1"))
        statusTv.text = if (isFree) "⚡ FREE SPIN! Multiplier ${currentMultiplier}x" else "Menurunkan simbol..."

        // Precompute final outcome cleanly so scatter rate never loops endlessly
        val target = Array(5) { IntArray(5) { randomNonScatterSymbol() } }
        when {
            forceScatter -> {
                // Guarantee EXACTLY 4 scatters on Buy Scatter trigger -> fixed 10 Free Spins
                val spots = mutableSetOf<Int>()
                while (spots.size < 4) spots.add((0 until 25).random())
                spots.forEach { idx -> target[idx / 5][idx % 5] = scatterIdx }
            }
            isFree -> {
                // Controlled random retrigger: 14% chance per free spin (max 2 retriggers) to drop 3 scatters (+3 FS)
                if (freeSpinRetriggers < 2 && Math.random() < 0.14) {
                    val spots = mutableSetOf<Int>()
                    while (spots.size < 3) spots.add((0 until 25).random())
                    spots.forEach { idx -> target[idx / 5][idx % 5] = scatterIdx }
                } else if (Math.random() < 0.30) {
                    val count = if (Math.random() < 0.5) 1 else 2
                    val spots = mutableSetOf<Int>()
                    while (spots.size < count) spots.add((0 until 25).random())
                    spots.forEach { idx -> target[idx / 5][idx % 5] = scatterIdx }
                }
            }
            else -> {
                // Base game: organic scatter chance (~5% for 4+ scatters)
                val roll = Math.random()
                val scatterCount = when {
                    roll < 0.05 -> 4
                    roll < 0.22 -> 2
                    roll < 0.45 -> 1
                    else -> 0
                }
                val spots = mutableSetOf<Int>()
                while (spots.size < scatterCount) spots.add((0 until 25).random())
                spots.forEach { idx -> target[idx / 5][idx % 5] = scatterIdx }
            }
        }

        // Row-by-row downward drop animation (top row 0 -> bottom row 4, like real online slots!)
        val rowDelayMs = if (fastSpin) 65L else 155L
        val dropDurMs = if (fastSpin) 110L else 220L
        for (r in 0..4) {
            val rowView = rowLayouts[r]
            rowView.animate().cancel()
            rowView.animate()
                .translationY(34f)
                .alpha(0.35f)
                .setDuration(if (fastSpin) 55L else 100L)
                .start()

            handler.postDelayed({
                if (!isAttachedToWindow) return@postDelayed
                for (c in 0..4) {
                    grid[r][c] = target[r][c]
                }
                refreshGridVisuals()
                HarpaGameAudio.playSfx(context, "slot_drop")
                rowView.translationY = -46f
                rowView.alpha = 0.2f
                rowView.animate().cancel()
                rowView.animate()
                    .translationY(0f)
                    .alpha(1f)
                    .setDuration(dropDurMs)
                    .start()

                if (r == 4) {
                    handler.postDelayed({
                        if (isAttachedToWindow) evaluateOutcome(isFree, forceScatter)
                    }, dropDurMs + 40L)
                }
            }, (if (fastSpin) 70L else 130L) + r * rowDelayMs)
        }
    }

    private fun evaluateOutcome(wasFree: Boolean, wasBuyTrigger: Boolean) {
        spinning = false
        val counts = IntArray(symbols.size)
        for (r in 0..4) for (c in 0..4) counts[grid[r][c]]++

        var baseWin = 0L
        var matchedCluster = false
        for (sym in 0 until scatterIdx) {
            val cnt = counts[sym]
            if (cnt >= 8) {
                matchedCluster = true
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
        var triggeredBaseFree = false
        var triggeredRetrigger = false
        if (!wasFree && (wasBuyTrigger || scatterCount >= 4)) {
            // Fixed 10 Free Spins!
            freeSpinsLeft = 10
            freeSpinTotalWin = 0L
            freeSpinRetriggers = 0
            triggeredBaseFree = true
            baseWin += selectedBet * 3L
            for (r in 0..4) for (c in 0..4) {
                if (grid[r][c] == scatterIdx) highlighted[r][c] = true
            }
        } else if (wasFree && scatterCount >= 3 && freeSpinRetriggers < 2) {
            // Random scatter inside Free Spins adds +3 Free Spins!
            freeSpinsLeft += 3
            freeSpinRetriggers++
            triggeredRetrigger = true
            baseWin += selectedBet * 2L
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

        // Floating 3-second win popup for EVERY win (single, multiplier, scatter, or free-spin total)
        when {
            triggeredBaseFree -> {
                HarpaGameAudio.playSfx(context, "scatter")
                bannerTv.text = "⚡ SCATTER x$scatterCount! Fixed 10 Free Spins dimulai!"
                statusTv.setTextColor(Color.parseColor("#FDE047"))
                statusTv.text = "⚡ 10 FREE SPINS • +${HarpaGamesStore.formatHpoint(finalWin)}"
                showWinPopup(
                    "⚡ SCATTER BONUS!",
                    "Mendapat FIXED 10 Free Spins" + if (currentMultiplier > 1L) " • ${currentMultiplier}x" else "",
                    finalWin
                )
            }
            triggeredRetrigger -> {
                HarpaGameAudio.playSfx(context, "scatter")
                bannerTv.text = "⚡ +3 FREE SPIN! Tersisa: $freeSpinsLeft spin"
                statusTv.setTextColor(Color.parseColor("#FDE047"))
                statusTv.text = "Retrigger +3 Free Spin! +${HarpaGamesStore.formatHpoint(finalWin)}"
                showWinPopup(
                    "⚡ +3 FREE SPIN!",
                    "Scatter x$scatterCount • Total sisa $freeSpinsLeft spin",
                    finalWin
                )
            }
            wasFree && freeSpinsLeft == 0 -> {
                HarpaGameAudio.playSfx(context, if (freeSpinTotalWin > 0L) "slot_win" else "lose")
                bannerTv.text = "🎉 Free Spin selesai! Total: ${HarpaGamesStore.formatHpoint(freeSpinTotalWin)}"
                statusTv.setTextColor(Color.parseColor("#FDE047"))
                statusTv.text = "Kembali ke putaran normal"
                if (freeSpinTotalWin > 0L) {
                    showWinPopup(
                        "🎉 TOTAL FREE SPIN!",
                        "Seluruh putaran gratis selesai",
                        freeSpinTotalWin
                    )
                }
                freeSpinTotalWin = 0L
            }
            finalWin > 0L -> {
                HarpaGameAudio.playSfx(context, "slot_win")
                val popupTitle = when {
                    currentMultiplier >= 5L -> "🔥 MEGA MULTIPLIER ${currentMultiplier}x!"
                    currentMultiplier > 1L -> "✨ MENANG ${currentMultiplier}x!"
                    matchedCluster -> "🎉 MENANG!"
                    else -> "🎉 MENANG!"
                }
                val popupSub = if (currentMultiplier > 1L) "Hadiah dikali ${currentMultiplier}x" else "Kombinasi 8+ simbol cocok"
                bannerTv.text = if (freeSpinsLeft > 0) {
                    "⚡ FREE SPIN ($freeSpinsLeft sisa) • Total: ${HarpaGamesStore.formatNumber(freeSpinTotalWin)}"
                } else {
                    "Bet dulu untuk SPIN • Multiplier: ${currentMultiplier}x"
                }
                statusTv.setTextColor(Color.parseColor("#34D399"))
                statusTv.text = "Menang! +${HarpaGamesStore.formatHpoint(finalWin)}"
                showWinPopup(popupTitle, popupSub, finalWin)
            }
            else -> {
                bannerTv.text = if (freeSpinsLeft > 0) {
                    "⚡ FREE SPIN ($freeSpinsLeft sisa) • Total: ${HarpaGamesStore.formatNumber(freeSpinTotalWin)}"
                } else {
                    "Bet dulu untuk SPIN • 4+ ⚡ = 10 Free Spins"
                }
                statusTv.setTextColor(if (wasFree) Color.parseColor("#CBD5E1") else Color.parseColor("#F87171"))
                statusTv.text = if (wasFree) "Lanjut Free Spin..." else "Belum kena (-${HarpaGamesStore.formatHpoint(selectedBet)})"
            }
        }

        spinBtn.text = if (freeSpinsLeft > 0) "FREE ($freeSpinsLeft)" else "SPIN"
        if (!wasFree && !wasBuyTrigger && autoSpinsLeft > 0) {
            autoSpinsLeft--
            updateAutoButton()
        }

        if (freeSpinsLeft > 0 || autoSpinsLeft > 0) {
            val pause = when {
                triggeredBaseFree || triggeredRetrigger -> 1600L
                fastSpin -> 340L
                else -> 780L
            }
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
 * Custom full-screen left-to-right graph chart for Spaceman with glowing curved trajectory,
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
        strokeWidth = 8f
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

        for (i in 1..5) {
            val gy = h * (i / 6f)
            canvas.drawLine(0f, gy, w, gy, gridPaint)
            val gx = w * (i / 6f)
            canvas.drawLine(gx, 0f, gx, h, gridPaint)
        }

        if (isHigh) {
            fillPaint.color = Color.argb((65 + 45 * sin(bigWinAnim)).toInt().coerceIn(25, 130), 250, 204, 21)
            canvas.drawCircle(w * 0.5f, h * 0.45f, w * 0.40f, fillPaint)
            fillPaint.color = Color.parseColor("#FDE047")
            for (s in 0..10) {
                val sx = ((s * 83 + (bigWinAnim * 12).toInt()) % 96 + 2) / 100f * w
                val sy = ((s * 47 + 15) % 72 + 10) / 100f * h
                canvas.drawCircle(sx, sy, 4f + (s % 2) * 2.5f, fillPaint)
            }
        }

        val padX = w * 0.06f
        val startX = padX
        val startY = h * 0.88f
        val maxSpanX = w * 0.84f
        val endX = startX + maxSpanX * progress.coerceIn(0.02f, 1f)
        val normY = ((multiplier - 1.0) / 12.0).coerceIn(0.0, 1.0).toFloat()
        val curvedY = normY.pow(0.62f)
        val endY = startY - (h * 0.72f) * curvedY

        val strokeColor = when {
            state == "CRASHED" -> Color.parseColor("#F43F5E")
            isHigh -> Color.parseColor("#FDE047")
            else -> Color.parseColor("#38BDF8")
        }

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
                Color.argb(105, Color.red(strokeColor), Color.green(strokeColor), Color.blue(strokeColor)),
                Color.TRANSPARENT,
                Shader.TileMode.CLAMP
            )
            canvas.drawPath(fillPath, fillPaint)
            fillPaint.shader = null

            linePaint.color = strokeColor
            canvas.drawPath(path, linePaint)

            if (state == "CRASHED") {
                textPaint.textSize = (w * 0.09f).coerceIn(44f, 68f)
                textPaint.color = Color.WHITE
                canvas.drawText("💥", endX, endY + 18f, textPaint)
            } else {
                val angle = Math.toDegrees(atan2((endY - ctrlY).toDouble(), (endX - ctrlX).toDouble())).toFloat()
                canvas.save()
                canvas.translate(endX, endY)
                canvas.rotate(angle + 45f)
                textPaint.textSize = if (isHigh) 54f else 44f
                textPaint.color = Color.WHITE
                canvas.drawText("🚀", 0f, 14f, textPaint)
                canvas.restore()
            }
        }

        if (state == "WAITING") {
            textPaint.textSize = (w * 0.07f).coerceIn(34f, 56f)
            textPaint.color = Color.parseColor("#FDE047")
            canvas.drawText("MULAI DALAM ${countdownSec}d", w / 2f, h * 0.48f, textPaint)
            textPaint.textSize = (w * 0.036f).coerceIn(18f, 30f)
            textPaint.color = Color.parseColor("#94A3B8")
            canvas.drawText("Pasang bet sekarang sebelum lepas landas!", w / 2f, h * 0.58f, textPaint)
        } else {
            textPaint.textSize = if (isHigh) (w * 0.115f).coerceIn(54f, 92f) else (w * 0.10f).coerceIn(46f, 78f)
            textPaint.color = strokeColor
            canvas.drawText(String.format(Locale.US, "%.2fx", multiplier), w / 2f, h * 0.36f, textPaint)
            if (isHigh) {
                textPaint.textSize = (w * 0.04f).coerceIn(20f, 34f)
                textPaint.color = Color.parseColor("#FDE047")
                canvas.drawText("✨ BIG WIN ZONE ≥ 10x! ✨", w / 2f, h * 0.45f, textPaint)
            } else if (state == "CRASHED") {
                textPaint.textSize = (w * 0.042f).coerceIn(20f, 34f)
                textPaint.color = Color.parseColor("#FDA4AF")
                canvas.drawText("TERJATUH!", w / 2f, h * 0.45f, textPaint)
            }
        }
    }
}

@SuppressLint("ViewConstructor")
class SpacemanGameView(
    context: Context,
    private val accentColor: Int,
    private val onBalanceChanged: () -> Unit
) : FrameLayout(context) {

    private var selectedBet = DEFAULT_BET
    private var totalStakePlaced = 0L
    private var activeStake = 0L
    private var betPlacedThisRound = false
    private var halfCashedOut = false
    private var fullCashedOut = false
    private var securedWin = 0L
    private var awaitingResultAck = false

    private var multiplier = 1.00
    private var crashAt = 2.00
    private var flightTicks = 0
    private var countdownSec = 4
    private var phase = "WAITING" // WAITING, FLYING, CRASHED

    // Keep up to 30 rounds; render wrapped in rows of MAX 10 chips, newest FIRST (top-left)
    private val history = ArrayDeque<Double>()
    private var cooldownRounds = 0
    private var lowStreak = 0

    private lateinit var chartView: SpacemanChartView
    private lateinit var statusTv: TextView
    private lateinit var betNominalTv: TextView
    private lateinit var primaryBtn: TextView
    private lateinit var cashoutHalfBtn: TextView
    private lateinit var historyContainer: LinearLayout
    private lateinit var trendTv: TextView

    // Centered floating result popup (gates 4s timer reset until user taps OKE, LANJUTKAN)
    private lateinit var resultOverlay: FrameLayout
    private lateinit var resultTitleTv: TextView
    private lateinit var resultDetailTv: TextView
    private lateinit var resultAmountTv: TextView

    private val handler = Handler(Looper.getMainLooper())
    private val flightRunnable: Runnable
    private val countdownRunnable: Runnable

    init {
        setBackgroundColor(Color.parseColor("#0B1120"))

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(18, 12, 18, 14)
        }

        val title = TextView(context).apply {
            text = "🚀 SPACEMAN (1.20x – 120.00x)"
            textSize = 17f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
        }
        root.addView(title)

        // Full-screen weighted chart filling available height like Pinball!
        chartView = SpacemanChartView(context)
        root.addView(
            chartView,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = 10
            }
        )

        statusTv = TextView(context).apply {
            text = "Pasang bet dalam 4 detik, atau tonton ronde otomatis!"
            textSize = 12.5f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 6)
        }
        root.addView(statusTv)

        betNominalTv = TextView(context).apply {
            text = "NOMINAL BET: ${HarpaGamesStore.formatHpoint(selectedBet)}"
            textSize = 15.5f
            setTextColor(Color.parseColor("#FDE047"))
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
            setPadding(18, 10, 18, 10)
            background = GradientDrawable().apply {
                cornerRadius = 16f
                setColor(Color.parseColor("#1E293B"))
                setStroke(2, Color.parseColor("#FBBF24"))
            }
        }
        root.addView(
            betNominalTv,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = 8
            }
        )

        root.addView(buildBetRow(context, accentColor) {
            if (phase == "WAITING" && !betPlacedThisRound) {
                selectedBet = it
                updateBetNominalDisplay()
            }
        })

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        cashoutHalfBtn = makeActionChip(context, "CASH OUT 50%", Color.parseColor("#F59E0B"), textSizeSp = 14.5f, padV = 30) {
            cashOutHalf()
        }
        primaryBtn = makeActionChip(context, "PASANG BET", accentColor, textSizeSp = 14.5f, padV = 30) {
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
                topMargin = 10
            }
        )

        // Wrapped History Grid (max 10 items per row, newest ALWAYS first)
        val histLabel = TextView(context).apply {
            text = "Riwayat (Maks 10/baris • Terbaru di kiri atas):"
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(4, 10, 4, 4)
        }
        root.addView(histLabel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        historyContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(historyContainer, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        trendTv = TextView(context).apply {
            text = "Analisis: belum ada riwayat ronde."
            textSize = 11f
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(4, 4, 4, 2)
        }
        root.addView(trendTv, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        addView(root, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        // Floating Result Popup Overlay
        resultOverlay = FrameLayout(context).apply {
            setBackgroundColor(Color.argb(170, 2, 6, 23))
            visibility = View.GONE
            isClickable = true
            isFocusable = true
        }
        val popupCard = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(48, 38, 48, 36)
            background = GradientDrawable().apply {
                cornerRadius = 28f
                setColor(Color.parseColor("#111827"))
                setStroke(5, Color.parseColor("#38BDF8"))
            }
        }
        resultTitleTv = TextView(context).apply {
            textSize = 22f
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
        }
        resultDetailTv = TextView(context).apply {
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#CBD5E1"))
            setPadding(0, 10, 0, 10)
        }
        resultAmountTv = TextView(context).apply {
            textSize = 24f
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
            setPadding(0, 0, 0, 20)
        }
        val okBtn = TextView(context).apply {
            text = "OKE, LANJUTKAN"
            textSize = 15f
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
            setTextColor(Color.WHITE)
            setPadding(44, 24, 44, 24)
            background = GradientDrawable().apply {
                cornerRadius = 20f
                setColor(accentColor)
            }
            setOnClickListener {
                resultOverlay.visibility = View.GONE
                awaitingResultAck = false
                if (isAttachedToWindow) startWaitingRound()
            }
        }
        popupCard.addView(resultTitleTv)
        popupCard.addView(resultDetailTv)
        popupCard.addView(resultAmountTv)
        popupCard.addView(okBtn, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        resultOverlay.addView(
            popupCard,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER).apply {
                leftMargin = 48
                rightMargin = 48
            }
        )
        addView(resultOverlay, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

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

    private fun computeNextCrash(): Double {
        val r = Math.random()
        val result = when {
            cooldownRounds > 0 -> {
                cooldownRounds--
                1.20 + r * 1.15
            }
            lowStreak >= 3 -> {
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

    private fun updateBetNominalDisplay() {
        if (betPlacedThisRound) {
            betNominalTv.text = "BET MASUK: ${HarpaGamesStore.formatHpoint(totalStakePlaced)}"
            betNominalTv.setTextColor(Color.parseColor("#34D399"))
            betNominalTv.background = GradientDrawable().apply {
                cornerRadius = 16f
                setColor(Color.parseColor("#064E3B"))
                setStroke(2, Color.parseColor("#34D399"))
            }
        } else {
            betNominalTv.text = "NOMINAL BET: ${HarpaGamesStore.formatHpoint(selectedBet)}"
            betNominalTv.setTextColor(Color.parseColor("#FDE047"))
            betNominalTv.background = GradientDrawable().apply {
                cornerRadius = 16f
                setColor(Color.parseColor("#1E293B"))
                setStroke(2, Color.parseColor("#FBBF24"))
            }
        }
    }

    private fun startWaitingRound() {
        handler.removeCallbacks(flightRunnable)
        handler.removeCallbacks(countdownRunnable)
        resultOverlay.visibility = View.GONE
        awaitingResultAck = false
        phase = "WAITING"
        countdownSec = 4
        multiplier = 1.00
        flightTicks = 0
        betPlacedThisRound = false
        totalStakePlaced = 0L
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
        updateBetNominalDisplay()
        updateButtons()
        handler.post(countdownRunnable)
    }

    private fun placeBet() {
        if (phase != "WAITING" || betPlacedThisRound || awaitingResultAck) return
        if (!HarpaGamesStore.spendPoints(context, selectedBet)) {
            statusTv.setTextColor(Color.parseColor("#F87171"))
            statusTv.text = "${HarpaGamesStore.CURRENCY} tidak cukup! Main Pinball dulu."
            return
        }
        onBalanceChanged()
        betPlacedThisRound = true
        totalStakePlaced = selectedBet
        activeStake = selectedBet
        statusTv.setTextColor(Color.parseColor("#34D399"))
        statusTv.text = "Bet ${HarpaGamesStore.formatHpoint(activeStake)} masuk! Siap terbang..."
        HarpaGameAudio.playSfx(context, "click")
        updateBetNominalDisplay()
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
        HarpaGameAudio.playSfx(context, "rocket_launch")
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
        HarpaGameAudio.playSfx(context, "cashout")
        onBalanceChanged()
        statusTv.setTextColor(Color.parseColor("#FDE047"))
        statusTv.text = "Cash Out 50% di ${String.format(Locale.US, "%.2fx", multiplier)} (+${HarpaGamesStore.formatHpoint(won)})"
        updateButtons()
    }

    private fun cashOutFull() {
        if (phase != "FLYING" || !betPlacedThisRound || fullCashedOut) return
        fullCashedOut = true
        val won = (activeStake * multiplier).toLong().coerceAtLeast(1L)
        securedWin += won
        activeStake = 0L
        HarpaGamesStore.addPoints(context, won)
        HarpaGameAudio.playSfx(context, "cashout")
        onBalanceChanged()
        statusTv.setTextColor(Color.parseColor("#34D399"))
        statusTv.text = "Cash Out 100% di ${String.format(Locale.US, "%.2fx", multiplier)}! Total: +${HarpaGamesStore.formatHpoint(securedWin)}"
        updateButtons()
    }

    private fun showResultPopup(title: String, detail: String, amountText: String, accent: Int) {
        awaitingResultAck = true
        resultTitleTv.text = title
        resultTitleTv.setTextColor(accent)
        resultDetailTv.text = detail
        resultAmountTv.text = amountText
        resultAmountTv.setTextColor(accent)
        resultOverlay.visibility = View.VISIBLE
        resultOverlay.alpha = 0f
        resultOverlay.animate().alpha(1f).setDuration(200L).start()
    }

    private fun handleCrash(finalMult: Double) {
        phase = "CRASHED"
        chartView.state = "CRASHED"
        chartView.multiplier = finalMult
        chartView.invalidate()
        HarpaGameAudio.playSfx(context, "crash")

        history.addLast(finalMult)
        while (history.size > 30) history.removeFirst()
        renderHistory()
        updateButtons()

        val crashStr = String.format(Locale.US, "%.2fx", finalMult)
        if (betPlacedThisRound) {
            val netDelta = securedWin - totalStakePlaced
            if (securedWin > 0L && netDelta >= 0L) {
                HarpaGameAudio.playSfx(context, "win")
                statusTv.setTextColor(Color.parseColor("#34D399"))
                statusTv.text = "MENANG! Rocket crash di $crashStr"
                showResultPopup(
                    "🎉 MENANG!",
                    "Rocket berhenti di $crashStr\nBet: ${HarpaGamesStore.formatHpoint(totalStakePlaced)}",
                    "+${HarpaGamesStore.formatHpoint(securedWin)}",
                    Color.parseColor("#34D399")
                )
            } else if (securedWin > 0L) {
                statusTv.setTextColor(Color.parseColor("#FBBF24"))
                statusTv.text = "Crash di $crashStr • Cashout 50% aman"
                showResultPopup(
                    "⚡ CASHOUT 50% AMAN",
                    "Rocket crash di $crashStr\nKembali: ${HarpaGamesStore.formatHpoint(securedWin)}",
                    "${HarpaGamesStore.formatHpoint(netDelta)}",
                    Color.parseColor("#FBBF24")
                )
            } else {
                HarpaGameAudio.playSfx(context, "lose")
                statusTv.setTextColor(Color.parseColor("#F87171"))
                statusTv.text = "CRASH di $crashStr! Bet hangus."
                showResultPopup(
                    "💥 KALAH!",
                    "Rocket crash di $crashStr sebelum Cash Out\nBet: ${HarpaGamesStore.formatHpoint(totalStakePlaced)}",
                    "-${HarpaGamesStore.formatHpoint(totalStakePlaced)}",
                    Color.parseColor("#F87171")
                )
            }
            // Timer ONLY restarts after user taps "OKE, LANJUTKAN"
            return
        }

        statusTv.setTextColor(Color.parseColor("#FDA4AF"))
        statusTv.text = "Ronde berakhir di $crashStr — timer 4d diulang!"
        handler.postDelayed({ if (isAttachedToWindow && !awaitingResultAck) startWaitingRound() }, 1800L)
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
                cashoutHalfBtn.text = if (canHalf) "50% (${String.format(Locale.US, "%.2fx", multiplier)})" else "50% TERPAKAI"
                primaryBtn.isEnabled = canFull
                primaryBtn.alpha = if (canFull) 1f else 0.4f
                primaryBtn.text = if (canFull) "CASH OUT (${String.format(Locale.US, "%.2fx", multiplier)})" else "MENUNGGU CRASH"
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
        historyContainer.removeAllViews()
        // Newest FIRST, wrapped into neat rows of at most 10 chips per row
        val chunks = history.reversed().chunked(10)
        chunks.forEach { rowItems ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.START
            }
            rowItems.forEach { mult ->
                val chipColor = when {
                    mult >= 10.0 -> "#CA8A04"
                    mult >= 2.0 -> "#0284C7"
                    else -> "#BE123C"
                }
                val tv = TextView(context).apply {
                    text = String.format(Locale.US, "%.2fx", mult)
                    textSize = 9.5f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    setPadding(4, 7, 4, 7)
                    background = GradientDrawable().apply {
                        cornerRadius = 10f
                        setColor(Color.parseColor(chipColor))
                    }
                }
                row.addView(
                    tv,
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(2, 2, 2, 2)
                    }
                )
            }
            // Pad empty slots so chips keep uniform 10-column width
            repeat(10 - rowItems.size) {
                row.addView(
                    View(context),
                    LinearLayout.LayoutParams(0, 1, 1f).apply { setMargins(2, 2, 2, 2) }
                )
            }
            historyContainer.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        trendTv.text = when {
            cooldownRounds > 0 -> "Pola: Habis tinggi ≥10x → fase turun kecil ($cooldownRounds ronde lagi)."
            lowStreak >= 3 -> "Pola: Streak rendah $lowStreak× → peluang rebound tinggi naik!"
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
 * Custom full-screen Canvas arena that throws two dice upward, spins them rapidly in mid-air,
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
        strokeWidth = 6f
        color = Color.parseColor("#38BDF8")
    }
    private val pipPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val floorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(70, 148, 163, 184)
        strokeWidth = 4f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRoundRect(RectF(0f, 0f, w, h), 26f, 26f, bgPaint)
        val floorY = h * 0.80f
        canvas.drawLine(w * 0.10f, floorY, w * 0.90f, floorY, floorPaint)

        val size = (w * 0.25f).coerceAtMost(h * 0.36f).coerceAtLeast(88f)
        val cy = h * 0.66f - offsetY * (h / 520f)
        drawDie(canvas, w * 0.33f, cy, size, d1, angle, scaleFactor)
        drawDie(canvas, w * 0.67f, cy, size, d2, -angle * 1.15f, scaleFactor)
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
) : LinearLayout(context) {

    private var selectedBet = DEFAULT_BET
    private var selectedPick: String? = null
    private var rolling = false

    private val history = ArrayDeque<Triple<Int, Int, Int>>() // d1, d2, sum
    private lateinit var resultBannerTv: TextView
    private lateinit var arenaView: DiceArenaView
    private lateinit var statusTv: TextView
    private lateinit var startBtn: TextView
    private lateinit var historyContainer: LinearLayout
    private lateinit var trendTv: TextView
    private val pickButtons = mutableMapOf<String, TextView>()
    private val handler = Handler(Looper.getMainLooper())

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setBackgroundColor(Color.parseColor("#0B1120"))
        setPadding(18, 12, 18, 14)

        val title = TextView(context).apply {
            text = "🎲 DICE BETTING"
            textSize = 18f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
        }
        addView(title)

        // Result banner right ABOVE the dice (hidden while rolling!)
        resultBannerTv = TextView(context).apply {
            text = " "
            textSize = 18f
            gravity = Gravity.CENTER
            paint.isFakeBoldText = true
            setPadding(24, 14, 24, 14)
            visibility = View.INVISIBLE
            background = GradientDrawable().apply {
                cornerRadius = 18f
                setColor(Color.parseColor("#1E293B"))
            }
        }
        addView(
            resultBannerTv,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = 10
            }
        )

        // Full-screen weighted dice arena filling available height like Pinball!
        arenaView = DiceArenaView(context)
        addView(
            arenaView,
            LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = 8
            }
        )

        statusTv = TextView(context).apply {
            text = "Pilih bet & tebakan (< 7, = 7, atau > 7), lalu tekan MULAI!"
            textSize = 12f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 6)
        }
        addView(statusTv)

        addView(buildBetRow(context, accentColor) { if (!rolling) selectedBet = it })

        val pickRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 10, 0, 0)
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
        addView(pickRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        startBtn = makeActionChip(context, "🎲 MULAI LEMPAR", accentColor, textSizeSp = 15f, padV = 28) { startRoll() }
        addView(
            startBtn,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = 10
            }
        )

        val hLabel = TextView(context).apply {
            text = "Riwayat (Maks 10/baris • Terbaru di kiri atas):"
            textSize = 11f
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(4, 10, 4, 4)
        }
        addView(hLabel, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        historyContainer = LinearLayout(context).apply {
            orientation = VERTICAL
        }
        addView(historyContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        trendTv = TextView(context).apply {
            text = "Statistik 10 ronde terakhir: -"
            textSize = 11f
            setTextColor(Color.parseColor("#38BDF8"))
            setPadding(4, 4, 4, 2)
        }
        addView(trendTv, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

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

    private fun rollBalancedDice(): Pair<Int, Int> {
        val recent = history.takeLast(8)
        val lowCount = recent.count { it.third < 7 }
        val highCount = recent.count { it.third > 7 }
        val sevenCount = recent.count { it.third == 7 }

        var d1 = (1..6).random()
        var d2 = (1..6).random()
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
        // Hide previous WIN/LOSE banner immediately when dice start rolling!
        resultBannerTv.visibility = View.INVISIBLE
        HarpaGameAudio.playSfx(context, "dice_roll")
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
                val heightFrac = when {
                    t < 0.72f -> sin((t / 0.72f) * PI).toFloat()
                    else -> abs(sin(((t - 0.72f) / 0.28f) * PI)).toFloat() * 0.24f
                }
                arenaView.offsetY = heightFrac * 185f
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
        while (history.size > 20) history.removeFirst()
        renderHistory()

        val won = when {
            pick == "LOW" && sum < 7 -> selectedBet * 2L
            pick == "SEVEN" && sum == 7 -> selectedBet * 5L
            pick == "HIGH" && sum > 7 -> selectedBet * 2L
            else -> 0L
        }
        if (won > 0L) {
            HarpaGamesStore.addPoints(context, won)
            HarpaGameAudio.playSfx(context, "win")
            onBalanceChanged()
            resultBannerTv.text = "🎉 MENANG +${HarpaGamesStore.formatHpoint(won)}"
            resultBannerTv.setTextColor(Color.parseColor("#34D399"))
            resultBannerTv.background = GradientDrawable().apply {
                cornerRadius = 18f
                setColor(Color.parseColor("#064E3B"))
                setStroke(3, Color.parseColor("#34D399"))
            }
            statusTv.setTextColor(Color.parseColor("#34D399"))
            statusTv.text = "[$d1]+[$d2] = $sum! Tebakan tepat!"
        } else {
            HarpaGameAudio.playSfx(context, "lose")
            resultBannerTv.text = "KALAH -${HarpaGamesStore.formatHpoint(selectedBet)}"
            resultBannerTv.setTextColor(Color.parseColor("#F87171"))
            resultBannerTv.background = GradientDrawable().apply {
                cornerRadius = 18f
                setColor(Color.parseColor("#450A0A"))
                setStroke(3, Color.parseColor("#F87171"))
            }
            statusTv.setTextColor(Color.parseColor("#F87171"))
            statusTv.text = "[$d1]+[$d2] = $sum — belum cocok"
        }
        resultBannerTv.visibility = View.VISIBLE
        resultBannerTv.scaleX = 0.84f
        resultBannerTv.scaleY = 0.84f
        resultBannerTv.alpha = 0f
        resultBannerTv.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(220L).start()
    }

    private fun renderHistory() {
        historyContainer.removeAllViews()
        val chunks = history.reversed().chunked(10)
        chunks.forEach { rowItems ->
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.START
            }
            rowItems.forEach { (_, _, sum) ->
                val bg = when {
                    sum < 7 -> "#0284C7"
                    sum == 7 -> "#CA8A04"
                    else -> "#7C3AED"
                }
                val tv = TextView(context).apply {
                    text = "$sum"
                    textSize = 10.5f
                    gravity = Gravity.CENTER
                    setTextColor(Color.WHITE)
                    setPadding(4, 7, 4, 7)
                    background = GradientDrawable().apply {
                        cornerRadius = 10f
                        setColor(Color.parseColor(bg))
                    }
                }
                row.addView(
                    tv,
                    LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                        setMargins(2, 2, 2, 2)
                    }
                )
            }
            repeat(10 - rowItems.size) {
                row.addView(View(context), LayoutParams(0, 1, 1f).apply { setMargins(2, 2, 2, 2) })
            }
            historyContainer.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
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
                cornerRadius = 18f
                setColor(if (active) accentColor else Color.parseColor("#1E293B"))
                setStroke(if (active) 3 else 1, if (active) Color.WHITE else Color.parseColor("#475569"))
            }
            tv.setTextColor(Color.WHITE)
        }
    }
    amounts.forEach { amt ->
        val tv = TextView(context).apply {
            text = HarpaGamesStore.formatNumber(amt)
            textSize = 14f
            paint.isFakeBoldText = true
            gravity = Gravity.CENTER
            setPadding(14, 20, 14, 20)
            setOnClickListener {
                current = amt
                onSelect(amt)
                refresh()
            }
        }
        chips.add(tv)
        val lp = LinearLayout.LayoutParams(
            0,
            LinearLayout.LayoutParams.WRAP_CONTENT,
            1f
        ).apply { setMargins(6, 0, 6, 0) }
        row.addView(tv, lp)
    }
    refresh()
    return row
}

private fun makeActionChip(
    context: Context,
    label: String,
    color: Int,
    textSizeSp: Float = 13.5f,
    padV: Int = 24,
    onClick: () -> Unit
): TextView {
    return TextView(context).apply {
        text = label
        textSize = textSizeSp
        paint.isFakeBoldText = true
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setPadding(16, padV, 16, padV)
        background = GradientDrawable().apply {
            cornerRadius = 20f
            setColor(color)
        }
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
            setMargins(8, 0, 8, 0)
        }
        setOnClickListener { onClick() }
    }
}
