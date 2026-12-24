package com.harissabtulibur.harpalauncher.ui.games

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.pow

@SuppressLint("ViewConstructor")
class ColorBetGameView(
    context: Context,
    private val accentColor: Int,
    private val onBalanceChanged: () -> Unit
) : LinearLayout(context) {

    private var selectedBet = 50L
    private val statusTv: TextView
    private val wheelTv: TextView

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding(40, 40, 40, 40)
        setBackgroundColor(Color.parseColor("#0B1120"))

        wheelTv = TextView(context).apply {
            text = "🎯"
            textSize = 56f
            gravity = Gravity.CENTER
            setPadding(0, 20, 0, 20)
        }
        addView(wheelTv)

        statusTv = TextView(context).apply {
            text = "Pilih warna & taruhan (Merah/Hitam 2x • Emas 5x)"
            textSize = 14f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 24)
        }
        addView(statusTv)

        addView(buildBetRow(context) { selectedBet = it })

        val choicesRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 26, 0, 0)
        }
        choicesRow.addView(makeActionChip(context, "Merah 2x", Color.parseColor("#DC2626")) { play("RED") })
        choicesRow.addView(makeActionChip(context, "Hitam 2x", Color.parseColor("#334155")) { play("BLACK") })
        choicesRow.addView(makeActionChip(context, "Emas 5x", Color.parseColor("#CA8A04")) { play("GOLD") })
        addView(choicesRow)
    }

    private fun play(pick: String) {
        if (!HarpaGamesStore.spendPoints(context, selectedBet)) {
            statusTv.text = "Poin tidak cukup! Main Pinball untuk tambah poin."
            return
        }
        onBalanceChanged()
        val roll = (0 until 10).random()
        val result = when {
            roll == 0 -> "GOLD"
            roll % 2 == 0 -> "RED"
            else -> "BLACK"
        }
        wheelTv.text = when (result) {
            "GOLD" -> "🟡"
            "RED" -> "🔴"
            else -> "⚫"
        }
        if (pick == result) {
            val mult = if (result == "GOLD") 5L else 2L
            val won = selectedBet * mult
            HarpaGamesStore.addPoints(context, won)
            onBalanceChanged()
            statusTv.text = "Menang! Keluar $result (+$won Poin)"
            statusTv.setTextColor(Color.parseColor("#34D399"))
        } else {
            statusTv.text = "Keluar $result — coba lagi (-$selectedBet Poin)"
            statusTv.setTextColor(Color.parseColor("#F87171"))
        }
    }
}

@SuppressLint("ViewConstructor")
class ClassicSlotGameView(
    context: Context,
    private val accentColor: Int,
    private val onBalanceChanged: () -> Unit
) : LinearLayout(context) {

    private val symbols = arrayOf("🍒", "🍋", "🔔", "⭐", "💎", "7️⃣")
    private var selectedBet = 50L
    private val reelViews = Array(3) { TextView(context) }
    private val statusTv: TextView
    private val handler = Handler(Looper.getMainLooper())
    private var spinning = false

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding(40, 40, 40, 40)
        setBackgroundColor(Color.parseColor("#0B1120"))

        val title = TextView(context).apply {
            text = "Slot Klasik"
            textSize = 20f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        addView(title)

        val reelRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 32, 0, 32)
        }
        reelViews.forEach { tv ->
            tv.text = "7️⃣"
            tv.textSize = 44f
            tv.gravity = Gravity.CENTER
            tv.background = GradientDrawable().apply {
                cornerRadius = 18f
                setColor(Color.parseColor("#1E293B"))
                setStroke(3, accentColor)
            }
            val lp = LayoutParams(160, 160).apply { setMargins(12, 0, 12, 0) }
            reelRow.addView(tv, lp)
        }
        addView(reelRow)

        statusTv = TextView(context).apply {
            text = "3 sama = Jackpot 10x (7️⃣ = 20x) • 2 sama = 2x"
            textSize = 13f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 20)
        }
        addView(statusTv)
        addView(buildBetRow(context) { selectedBet = it })

        val spinBtn = makeActionChip(context, "PUTAR SLOT", accentColor) { spin() }
        addView(spinBtn, LayoutParams(LayoutParams.MATCH_PARENT, 130).apply { topMargin = 28 })
    }

    private fun spin() {
        if (spinning) return
        if (!HarpaGamesStore.spendPoints(context, selectedBet)) {
            statusTv.text = "Poin tidak cukup! Main Pinball dulu."
            return
        }
        onBalanceChanged()
        spinning = true
        statusTv.setTextColor(Color.parseColor("#CBD5E1"))
        statusTv.text = "Memutar..."

        var ticks = 0
        val runnable = object : Runnable {
            override fun run() {
                ticks++
                val r0 = symbols.indices.random()
                val r1 = symbols.indices.random()
                val r2 = symbols.indices.random()
                reelViews[0].text = symbols[r0]
                reelViews[1].text = symbols[r1]
                reelViews[2].text = symbols[r2]
                if (ticks < 10) {
                    handler.postDelayed(this, 85L)
                } else {
                    spinning = false
                    val winMult = when {
                        r0 == r1 && r1 == r2 && symbols[r0] == "7️⃣" -> 20L
                        r0 == r1 && r1 == r2 -> 10L
                        r0 == r1 || r1 == r2 || r0 == r2 -> 2L
                        else -> 0L
                    }
                    if (winMult > 0L) {
                        val won = selectedBet * winMult
                        HarpaGamesStore.addPoints(context, won)
                        onBalanceChanged()
                        statusTv.text = "🎉 Menang ${winMult}x! (+$won Poin)"
                        statusTv.setTextColor(Color.parseColor("#34D399"))
                    } else {
                        statusTv.text = "Belum beruntung (-$selectedBet Poin)"
                        statusTv.setTextColor(Color.parseColor("#F87171"))
                    }
                }
            }
        }
        handler.post(runnable)
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}

@SuppressLint("ViewConstructor")
class SpacemanGameView(
    context: Context,
    private val accentColor: Int,
    private val onBalanceChanged: () -> Unit
) : LinearLayout(context) {

    private var selectedBet = 50L
    private var multiplier = 1.00
    private var crashAt = 2.00
    private var flying = false
    private val rocketTv: TextView
    private val multTv: TextView
    private val statusTv: TextView
    private val actionBtn: TextView
    private val handler = Handler(Looper.getMainLooper())

    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!flying) return
            multiplier += 0.03 + (multiplier * 0.015)
            multTv.text = String.format("%.2fx", multiplier)
            rocketTv.translationY = -((multiplier - 1.0) * 38.0).coerceAtMost(140.0).toFloat()
            if (multiplier >= crashAt) {
                flying = false
                rocketTv.text = "💥"
                statusTv.text = "CRASH di ${String.format("%.2fx", crashAt)}! Taruhan hangus."
                statusTv.setTextColor(Color.parseColor("#F87171"))
                actionBtn.text = "MULAI TERBANG"
            } else {
                handler.postDelayed(this, 65L)
            }
        }
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding(40, 40, 40, 40)
        setBackgroundColor(Color.parseColor("#0B1120"))

        rocketTv = TextView(context).apply {
            text = "🚀"
            textSize = 52f
            gravity = Gravity.CENTER
        }
        addView(rocketTv)

        multTv = TextView(context).apply {
            text = "1.00x"
            textSize = 38f
            setTextColor(Color.parseColor("#38BDF8"))
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 12)
        }
        addView(multTv)

        statusTv = TextView(context).apply {
            text = "Tarik (Cash Out) sebelum roket meledak!"
            textSize = 13.5f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 20)
        }
        addView(statusTv)
        addView(buildBetRow(context) { if (!flying) selectedBet = it })

        actionBtn = makeActionChip(context, "MULAI TERBANG", accentColor) {
            if (!flying) startFlight() else cashOut()
        }
        addView(actionBtn, LayoutParams(LayoutParams.MATCH_PARENT, 130).apply { topMargin = 28 })
    }

    private fun startFlight() {
        if (!HarpaGamesStore.spendPoints(context, selectedBet)) {
            statusTv.text = "Poin tidak cukup! Main Pinball dulu."
            return
        }
        onBalanceChanged()
        multiplier = 1.00
        // Weighted crash curve so small multipliers & occasional big runs feel authentic
        val r = Math.random()
        crashAt = (1.05 + (1.0 - r).pow(-0.55) * 0.45).coerceIn(1.10, 12.0)
        flying = true
        rocketTv.text = "🚀"
        rocketTv.translationY = 0f
        statusTv.setTextColor(Color.parseColor("#CBD5E1"))
        statusTv.text = "Terbang... Ketuk CASH OUT sekarang!"
        actionBtn.text = "CASH OUT"
        handler.post(tickRunnable)
    }

    private fun cashOut() {
        if (!flying) return
        flying = false
        handler.removeCallbacks(tickRunnable)
        val won = (selectedBet * multiplier).toLong().coerceAtLeast(1L)
        HarpaGamesStore.addPoints(context, won)
        onBalanceChanged()
        statusTv.setTextColor(Color.parseColor("#34D399"))
        statusTv.text = "Cash Out ${String.format("%.2fx", multiplier)}! (+$won Poin)"
        actionBtn.text = "MULAI TERBANG"
    }

    override fun onDetachedFromWindow() {
        flying = false
        handler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}

@SuppressLint("ViewConstructor")
class DiceBetGameView(
    context: Context,
    private val accentColor: Int,
    private val onBalanceChanged: () -> Unit
) : LinearLayout(context) {

    private var selectedBet = 50L
    private val diceTv: TextView
    private val statusTv: TextView

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        setPadding(40, 40, 40, 40)
        setBackgroundColor(Color.parseColor("#0B1120"))

        diceTv = TextView(context).apply {
            text = "🎲  🎲"
            textSize = 52f
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 16)
        }
        addView(diceTv)

        statusTv = TextView(context).apply {
            text = "Tebak total 2 dadu: Bawah 7 (2x) • Tepat 7 (5x) • Atas 7 (2x)"
            textSize = 13f
            setTextColor(Color.parseColor("#CBD5E1"))
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 22)
        }
        addView(statusTv)
        addView(buildBetRow(context) { selectedBet = it })

        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 0)
        }
        row.addView(makeActionChip(context, "< 7 (2x)", Color.parseColor("#38BDF8")) { roll("LOW") })
        row.addView(makeActionChip(context, "= 7 (5x)", Color.parseColor("#F59E0B")) { roll("SEVEN") })
        row.addView(makeActionChip(context, "> 7 (2x)", Color.parseColor("#A78BFA")) { roll("HIGH") })
        addView(row)
    }

    private fun roll(pick: String) {
        if (!HarpaGamesStore.spendPoints(context, selectedBet)) {
            statusTv.text = "Poin tidak cukup! Main Pinball dulu."
            return
        }
        onBalanceChanged()
        val d1 = (1..6).random()
        val d2 = (1..6).random()
        val sum = d1 + d2
        diceTv.text = "[$d1]  +  [$d2]  =  $sum"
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
            statusTv.text = "Tebakan benar! Total $sum (+$won Poin)"
        } else {
            statusTv.setTextColor(Color.parseColor("#F87171"))
            statusTv.text = "Total $sum — belum cocok (-$selectedBet Poin)"
        }
    }
}

private fun buildBetRow(context: Context, onSelect: (Long) -> Unit): LinearLayout {
    val amounts = listOf(25L, 50L, 100L, 250L)
    var current = 50L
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
                setColor(Color.parseColor(if (active) "#2563EB" else "#1E293B"))
            }
            tv.setTextColor(Color.WHITE)
        }
    }
    amounts.forEach { amt ->
        val tv = TextView(context).apply {
            text = "$amt"
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(24, 16, 24, 16)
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
        textSize = 13f
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setPadding(20, 26, 20, 26)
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
