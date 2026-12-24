package com.harissabtulibur.harpalauncher.ui.games

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

@SuppressLint("ViewConstructor")
class LudoGameView(
    context: Context,
    private val accentColor: Int
) : View(context) {

    // Simplified 4-player classic Ludo (Player 0 = Merah vs 3 AI bots), 40-step track + 4 home steps
    // progress: -1 = base, 0..39 = main track offset from player's start, 40..43 = home finish lane, 44 = WIN
    private val tokenColors = intArrayOf(
        Color.parseColor("#EF4444"),
        Color.parseColor("#22C55E"),
        Color.parseColor("#FACC15"),
        Color.parseColor("#3B82F6")
    )
    private val names = arrayOf("Merah (Anda)", "Hijau (AI)", "Kuning (AI)", "Biru (AI)")
    private val progress = Array(4) { IntArray(2) { -1 } } // 2 bidak/pemain agar cepat & seru di layar HP
    private var turn = 0
    private var diceValue = 1
    private var waitingForMove = false
    private var statusText = "Ketuk LEMPAR DADU (Giliran Anda)"
    private var winner = -1

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0B1120") }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private fun startOffset(player: Int): Int = player * 10

    private fun trackPoint(globalIdx: Int, rect: RectF): Pair<Float, Float> {
        val g = ((globalIdx % 40) + 40) % 40
        val side = g / 10
        val step = g % 10
        val pad = rect.width() * 0.08f
        val left = rect.left + pad
        val right = rect.right - pad
        val top = rect.top + pad
        val bottom = rect.bottom - pad
        val span = right - left
        val t = step / 10f
        return when (side) {
            0 -> (left + t * span) to top
            1 -> right to (top + t * span)
            2 -> (right - t * span) to bottom
            else -> left to (bottom - t * span)
        }
    }

    private fun tokenCenter(player: Int, idx: Int, rect: RectF): Pair<Float, Float> {
        val p = progress[player][idx]
        val cx = rect.centerX()
        val cy = rect.centerY()
        val q = rect.width() * 0.25f
        val d = rect.width() * 0.045f
        if (p < 0) {
            val bx = if (player == 0 || player == 3) cx - q else cx + q
            val by = if (player == 0 || player == 1) cy - q else cy + q
            return (bx + if (idx == 0) -d else d) to by
        }
        if (p >= 40) {
            val frac = ((p - 39).coerceAtMost(4) / 4f)
            val corner = trackPoint(startOffset(player), rect)
            return (corner.first + (cx - corner.first) * frac) to (corner.second + (cy - corner.second) * frac)
        }
        val pt = trackPoint(startOffset(player) + p, rect)
        return (pt.first + if (idx == 0) -6f else 6f) to pt.second
    }

    private fun rollDice() {
        if (winner >= 0 || waitingForMove) return
        diceValue = (1..6).random()
        val movable = (0..1).filter { canMove(turn, it, diceValue) }
        if (movable.isEmpty()) {
            statusText = "${names[turn]} dadu $diceValue — tidak ada langkah"
            invalidate()
            advanceTurn(rolledSix = false)
            return
        }
        if (turn == 0) {
            waitingForMove = true
            statusText = "Dadu: $diceValue! Ketuk bidak Merah Anda."
            invalidate()
        } else {
            statusText = "${names[turn]} melempar dadu $diceValue"
            invalidate()
            val pick = movable.maxByOrNull { progress[turn][it] } ?: movable.first()
            postDelayed({ moveToken(turn, pick) }, 420L)
        }
    }

    private fun canMove(player: Int, idx: Int, dice: Int): Boolean {
        val p = progress[player][idx]
        if (p >= 44) return false
        if (p < 0) return dice == 6
        return p + dice <= 44
    }

    private fun moveToken(player: Int, idx: Int) {
        val prev = progress[player][idx]
        val next = if (prev < 0) 0 else (prev + diceValue).coerceAtMost(44)
        progress[player][idx] = next
        waitingForMove = false

        // Capture opponent on main track
        if (next in 0..39) {
            val gPos = (startOffset(player) + next) % 40
            for (op in 0..3) {
                if (op == player) continue
                for (oi in 0..1) {
                    val opP = progress[op][oi]
                    if (opP in 0..39 && (startOffset(op) + opP) % 40 == gPos) {
                        progress[op][oi] = -1
                    }
                }
            }
        }

        if (progress[player].all { it >= 44 }) {
            winner = player
            statusText = "🏆 ${names[player]} MENANG!"
            invalidate()
            return
        }
        advanceTurn(rolledSix = (diceValue == 6))
    }

    private fun advanceTurn(rolledSix: Boolean) {
        if (!rolledSix) turn = (turn + 1) % 4
        if (turn == 0) {
            statusText = "Giliran Anda — ketuk LEMPAR DADU"
            invalidate()
        } else {
            statusText = "Giliran ${names[turn]}..."
            invalidate()
            postDelayed({ rollDice() }, 550L)
        }
    }

    private fun resetGame() {
        for (p in 0..3) for (i in 0..1) progress[p][i] = -1
        turn = 0
        diceValue = 1
        waitingForMove = false
        winner = -1
        statusText = "Ketuk LEMPAR DADU (Giliran Anda)"
        invalidate()
    }

    private fun boardRect(): RectF {
        val size = (width * 0.90f).coerceAtMost(height * 0.62f)
        val left = (width - size) / 2f
        val top = height * 0.14f
        return RectF(left, top, left + size, top + size)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        textPaint.textSize = w * 0.044f
        canvas.drawText(statusText, w / 2f, h * 0.07f, textPaint)

        val rect = boardRect()
        paint.color = Color.parseColor("#1E293B")
        canvas.drawRoundRect(rect, 28f, 28f, paint)

        // Draw track cells
        for (i in 0 until 40) {
            val (tx, ty) = trackPoint(i, rect)
            paint.color = when {
                i % 10 == 0 -> tokenColors[i / 10]
                else -> Color.parseColor("#475569")
            }
            canvas.drawCircle(tx, ty, rect.width() * 0.025f, paint)
        }

        // Draw center star
        paint.color = Color.parseColor("#FBBF24")
        canvas.drawCircle(rect.centerX(), rect.centerY(), rect.width() * 0.08f, paint)

        // Draw bases
        val q = rect.width() * 0.25f
        for (p in 0..3) {
            val bx = if (p == 0 || p == 3) rect.centerX() - q else rect.centerX() + q
            val by = if (p == 0 || p == 1) rect.centerY() - q else rect.centerY() + q
            paint.color = tokenColors[p]
            paint.alpha = 55
            canvas.drawCircle(bx, by, rect.width() * 0.11f, paint)
            paint.alpha = 255
        }

        // Draw tokens
        val tokR = rect.width() * 0.042f
        for (p in 0..3) {
            for (i in 0..1) {
                val (x, y) = tokenCenter(p, i, rect)
                paint.color = tokenColors[p]
                canvas.drawCircle(x, y, tokR, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4f
                paint.color = if (waitingForMove && p == 0 && canMove(0, i, diceValue)) Color.WHITE else Color.BLACK
                canvas.drawCircle(x, y, tokR, paint)
                paint.style = Paint.Style.FILL
            }
        }

        // Dice + Action buttons
        val diceRect = RectF(w * 0.22f, h * 0.80f, w * 0.78f, h * 0.90f)
        paint.color = if (winner >= 0) Color.parseColor("#16A34A") else accentColor
        canvas.drawRoundRect(diceRect, 24f, 24f, paint)
        textPaint.textSize = w * 0.048f
        val btnText = if (winner >= 0) "Main Lagi" else "LEMPAR DADU  [$diceValue]"
        canvas.drawText(btnText, w / 2f, diceRect.centerY() + textPaint.textSize * 0.35f, textPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_UP) return true
        val h = height.toFloat()
        if (event.y >= h * 0.78f) {
            if (winner >= 0) resetGame() else if (turn == 0 && !waitingForMove) rollDice()
            return true
        }
        if (waitingForMove && turn == 0) {
            val rect = boardRect()
            val hitR = rect.width() * 0.09f
            for (i in 0..1) {
                if (!canMove(0, i, diceValue)) continue
                val (x, y) = tokenCenter(0, i, rect)
                val dx = event.x - x
                val dy = event.y - y
                if (dx * dx + dy * dy <= hitR * hitR) {
                    moveToken(0, i)
                    return true
                }
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        handler?.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}
