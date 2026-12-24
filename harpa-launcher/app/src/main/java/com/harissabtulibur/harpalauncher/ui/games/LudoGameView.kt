package com.harissabtulibur.harpalauncher.ui.games

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.sin

@SuppressLint("ViewConstructor")
class LudoGameView(
    context: Context,
    private val accentColor: Int
) : View(context) {

    // Ludo King-style 15x15 grid board with 4 players (0 = Merah/Anda, 1 = Hijau, 2 = Kuning, 3 = Biru)
    // 52-cell main track + 5-cell colored home lane + center finish (56)
    private val tokenColors = intArrayOf(
        Color.parseColor("#EF4444"),
        Color.parseColor("#16A34A"),
        Color.parseColor("#EAB308"),
        Color.parseColor("#2563EB")
    )
    private val lightTints = intArrayOf(
        Color.parseColor("#FEE2E2"),
        Color.parseColor("#DCFCE7"),
        Color.parseColor("#FEF9C3"),
        Color.parseColor("#DBEAFE")
    )
    private val names = arrayOf("Merah (Anda)", "Hijau (AI)", "Kuning (AI)", "Biru (AI)")

    // 52 main loop coordinates on 15x15 grid (row, col), clockwise starting at Red's entry (6,1)
    private val mainPath: List<Pair<Int, Int>> = listOf(
        6 to 1, 6 to 2, 6 to 3, 6 to 4, 6 to 5,
        5 to 6, 4 to 6, 3 to 6, 2 to 6, 1 to 6, 0 to 6,
        0 to 7,
        0 to 8, 1 to 8, 2 to 8, 3 to 8, 4 to 8, 5 to 8,
        6 to 9, 6 to 10, 6 to 11, 6 to 12, 6 to 13, 6 to 14,
        7 to 14,
        8 to 14, 8 to 13, 8 to 12, 8 to 11, 8 to 10, 8 to 9,
        9 to 8, 10 to 8, 11 to 8, 12 to 8, 13 to 8, 14 to 8,
        14 to 7,
        14 to 6, 13 to 6, 12 to 6, 11 to 6, 10 to 6, 9 to 6,
        8 to 5, 8 to 4, 8 to 3, 8 to 2, 8 to 1, 8 to 0,
        7 to 0,
        6 to 0
    )

    private val startOffsets = intArrayOf(0, 13, 26, 39)
    private val safeCells = setOf(0, 8, 13, 21, 26, 34, 39, 47)

    // 4 tokens per player for authentic Ludo King feel
    // progress: -1 = home yard, 0..50 = main track offset, 51..55 = home stretch lane, 56 = WIN
    private val progress = Array(4) { IntArray(4) { -1 } }

    // Smooth animation state for active token hop, exit-from-yard, and capture-return-to-yard
    private data class TokenAnim(
        val player: Int,
        val idx: Int,
        val fromProgress: Int,
        val toProgress: Int,
        var frac: Float = 0f,
        val isCaptureReturn: Boolean = false
    )

    private var activeAnim: TokenAnim? = null
    private var isAnimatingMove = false

    private var turn = 0
    private var diceValue = 1
    private var displayDice = 1
    private var isRolling = false
    private var rollAngle = 0f
    private var rollScale = 1f
    private var rollTick = 0
    private var waitingForMove = false
    private var statusText = "Giliran Anda — Ketuk DADU untuk lempar!"
    private var winner = -1

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0B1120") }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val triPath = Path()

    private fun homeLaneCell(player: Int, laneStep: Int): Pair<Int, Int> = when (player) {
        0 -> 7 to (1 + laneStep)       // Red left -> center
        1 -> (1 + laneStep) to 7       // Green top -> center
        2 -> 7 to (13 - laneStep)      // Yellow right -> center
        else -> (13 - laneStep) to 7   // Blue bottom -> center
    }

    private fun yardSlot(player: Int, idx: Int, board: RectF): Pair<Float, Float> {
        val cell = board.width() / 15f
        val ox = when (player) { 0, 3 -> 0f; else -> 9f }
        val oy = when (player) { 0, 1 -> 0f; else -> 9f }
        val sx = if (idx % 2 == 0) 2.1f else 3.9f
        val sy = if (idx < 2) 2.1f else 3.9f
        return (board.left + (ox + sx) * cell) to (board.top + (oy + sy) * cell)
    }

    private fun positionForProgress(player: Int, idx: Int, p: Int, board: RectF): Pair<Float, Float> {
        val cell = board.width() / 15f
        if (p < 0) return yardSlot(player, idx, board)
        if (p >= 56) {
            val angleOffset = when (player) {
                0 -> -0.6f to 0f
                1 -> 0f to -0.6f
                2 -> 0.6f to 0f
                else -> 0f to 0.6f
            }
            val spread = (idx - 1.5f) * cell * 0.22f
            val cx = board.centerX() + angleOffset.first * cell + if (player % 2 == 1) spread else 0f
            val cy = board.centerY() + angleOffset.second * cell + if (player % 2 == 0) spread else 0f
            return cx to cy
        }
        val rc = if (p <= 50) {
            mainPath[(startOffsets[player] + p) % 52]
        } else {
            homeLaneCell(player, (p - 51).coerceIn(0, 4))
        }
        val nudge = (idx - 1.5f) * (cell * 0.08f)
        return (board.left + (rc.second + 0.5f) * cell + nudge) to (board.top + (rc.first + 0.5f) * cell)
    }

    private fun tokenCenter(player: Int, idx: Int, board: RectF): Pair<Float, Float> {
        val anim = activeAnim
        if (anim != null && anim.player == player && anim.idx == idx) {
            val (fx, fy) = positionForProgress(player, idx, anim.fromProgress, board)
            val (tx, ty) = positionForProgress(player, idx, anim.toProgress, board)
            val f = anim.frac.coerceIn(0f, 1f)
            val cell = board.width() / 15f
            val arcLift = when {
                anim.isCaptureReturn -> sin(f * PI).toFloat() * cell * 1.4f
                anim.fromProgress < 0 -> sin(f * PI).toFloat() * cell * 1.15f
                else -> sin(f * PI).toFloat() * cell * 0.52f
            }
            return (fx + (tx - fx) * f) to (fy + (ty - fy) * f - arcLift)
        }
        return positionForProgress(player, idx, progress[player][idx], board)
    }

    private fun startDiceRoll() {
        if (winner >= 0 || waitingForMove || isRolling || isAnimatingMove) return
        HarpaGameAudio.playSfx(context, "dice_roll")
        isRolling = true
        rollTick = 0
        val finalDice = (1..6).random()
        val runnable = object : Runnable {
            override fun run() {
                if (!isAttachedToWindow) return
                rollTick++
                displayDice = if (rollTick < 9) (1..6).random() else finalDice
                rollAngle = if (rollTick < 9) (rollTick * 42f) else 0f
                rollScale = if (rollTick < 9) (1f + 0.22f * sin(rollTick * 0.8).toFloat()) else 1f
                invalidate()
                if (rollTick < 9) {
                    postDelayed(this, 65L)
                } else {
                    isRolling = false
                    diceValue = finalDice
                    onDiceSettled()
                }
            }
        }
        post(runnable)
    }

    private fun onDiceSettled() {
        val movable = (0..3).filter { canMove(turn, it, diceValue) }
        if (movable.isEmpty()) {
            statusText = "${names[turn]} dadu $diceValue — tidak ada langkah"
            invalidate()
            postDelayed({ advanceTurn(rolledSix = false) }, 450L)
            return
        }
        if (turn == 0) {
            if (movable.size == 1 && progress[0][movable.first()] >= 0) {
                waitingForMove = false
                statusText = "Dadu $diceValue — melangkah..."
                invalidate()
                postDelayed({ startMoveAnimation(0, movable.first()) }, 200L)
            } else {
                waitingForMove = true
                statusText = "Dadu $diceValue! Ketuk bidak Merah yang menyala."
                invalidate()
            }
        } else {
            statusText = "${names[turn]} dadu $diceValue"
            invalidate()
            val pick = movable.maxByOrNull { progress[turn][it] } ?: movable.first()
            postDelayed({ startMoveAnimation(turn, pick) }, 280L)
        }
    }

    private fun canMove(player: Int, idx: Int, dice: Int): Boolean {
        val p = progress[player][idx]
        if (p >= 56) return false
        if (p < 0) return dice == 6
        return p + dice <= 56
    }

    private fun animateSegment(
        player: Int,
        idx: Int,
        fromProgress: Int,
        toProgress: Int,
        durationMs: Long,
        isCaptureReturn: Boolean = false,
        onComplete: () -> Unit
    ) {
        val frames = ((durationMs / 16L).toInt()).coerceAtLeast(6)
        var frame = 0
        activeAnim = TokenAnim(player, idx, fromProgress, toProgress, 0f, isCaptureReturn)
        val runnable = object : Runnable {
            override fun run() {
                if (!isAttachedToWindow) return
                frame++
                val frac = (frame.toFloat() / frames.toFloat()).coerceIn(0f, 1f)
                activeAnim = activeAnim?.copy(frac = frac)
                invalidate()
                if (frame < frames) {
                    postDelayed(this, 16L)
                } else {
                    activeAnim = null
                    progress[player][idx] = toProgress
                    invalidate()
                    onComplete()
                }
            }
        }
        post(runnable)
    }

    private fun startMoveAnimation(player: Int, idx: Int) {
        if (isAnimatingMove) return
        waitingForMove = false
        isAnimatingMove = true
        val prev = progress[player][idx]

        // Special smooth arc exit from Home Yard box onto start cell
        if (prev < 0) {
            statusText = "${names[player]} keluar kotak!"
            animateSegment(player, idx, -1, 0, durationMs = 340L) {
                finishMoveLanding(player, idx, finalProgress = 0)
            }
            return
        }

        // Step-by-step cell hop animation
        val target = (prev + diceValue).coerceAtMost(56)
        fun hopNext(current: Int) {
            if (current >= target) {
                finishMoveLanding(player, idx, finalProgress = target)
                return
            }
            HarpaGameAudio.playSfx(context, "ludo_hop")
            animateSegment(player, idx, current, current + 1, durationMs = 155L) {
                hopNext(current + 1)
            }
        }
        hopNext(prev)
    }

    private fun finishMoveLanding(player: Int, idx: Int, finalProgress: Int) {
        // Check opponent captures on non-safe main track cells
        val captures = mutableListOf<Triple<Int, Int, Int>>() // op, opIdx, opProgress
        if (finalProgress in 0..50) {
            val gPos = (startOffsets[player] + finalProgress) % 52
            if (gPos !in safeCells) {
                for (op in 0..3) {
                    if (op == player) continue
                    for (oi in 0..3) {
                        val opP = progress[op][oi]
                        if (opP in 0..50 && (startOffsets[op] + opP) % 52 == gPos) {
                            captures.add(Triple(op, oi, opP))
                        }
                    }
                }
            }
        }

        fun afterCaptures(capturedAny: Boolean) {
            isAnimatingMove = false
            if (progress[player].all { it >= 56 }) {
                winner = player
                statusText = "🏆 ${names[player]} MENANG!"
                HarpaGameAudio.playSfx(context, if (player == 0) "win" else "lose")
                invalidate()
                return
            }
            advanceTurn(rolledSix = (diceValue == 6 || capturedAny || finalProgress == 56))
        }

        if (captures.isEmpty()) {
            afterCaptures(false)
            return
        }

        // Animate captured opponent token sliding smoothly from outside back into its Home Yard box
        fun animateNextCapture(pos: Int) {
            if (pos >= captures.size) {
                afterCaptures(true)
                return
            }
            val (op, oi, opP) = captures[pos]
            statusText = "💥 ${names[player]} memakan bidak ${names[op].substringBefore(" ")}!"
            HarpaGameAudio.playSfx(context, "ludo_capture")
            animateSegment(op, oi, opP, -1, durationMs = 420L, isCaptureReturn = true) {
                animateNextCapture(pos + 1)
            }
        }
        animateNextCapture(0)
    }

    private fun advanceTurn(rolledSix: Boolean) {
        if (!rolledSix) turn = (turn + 1) % 4
        if (turn == 0) {
            statusText = if (rolledSix) "Bonus lempar lagi! Ketuk DADU." else "Giliran Anda — Ketuk DADU"
            invalidate()
        } else {
            statusText = "Giliran ${names[turn]}..."
            invalidate()
            postDelayed({ startDiceRoll() }, 450L)
        }
    }

    private fun resetGame() {
        handler?.removeCallbacksAndMessages(null)
        for (p in 0..3) for (i in 0..3) progress[p][i] = -1
        activeAnim = null
        isAnimatingMove = false
        turn = 0
        diceValue = 1
        displayDice = 1
        isRolling = false
        rollAngle = 0f
        rollScale = 1f
        waitingForMove = false
        winner = -1
        statusText = "Giliran Anda — Ketuk DADU untuk lempar!"
        invalidate()
    }

    private fun boardRect(): RectF {
        val size = (width * 0.94f).coerceAtMost(height * 0.60f)
        val left = (width - size) / 2f
        val top = height * 0.115f
        return RectF(left, top, left + size, top + size)
    }

    private fun diceBoxRect(): RectF {
        val size = (width * 0.18f).coerceAtLeast(110f).coerceAtMost(175f)
        val cx = width / 2f
        val cy = height * 0.855f
        return RectF(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Top turn banner
        textPaint.textSize = (w * 0.042f).coerceIn(20f, 40f)
        textPaint.color = tokenColors[turn]
        canvas.drawText(statusText, w / 2f, h * 0.068f, textPaint)

        val board = boardRect()
        val cell = board.width() / 15f

        // Crisp white Ludo King board background
        paint.color = Color.WHITE
        canvas.drawRoundRect(
            RectF(board.left - 8f, board.top - 8f, board.right + 8f, board.bottom + 8f),
            16f, 16f, paint
        )

        // Draw 4 Corner Yards
        drawYard(canvas, board, cell, 0, 0f, 0f)
        drawYard(canvas, board, cell, 1, 9f, 0f)
        drawYard(canvas, board, cell, 2, 9f, 9f)
        drawYard(canvas, board, cell, 3, 0f, 9f)

        // Draw main 52-cell path
        for (i in 0 until 52) {
            val (r, c) = mainPath[i]
            val l = board.left + c * cell
            val t = board.top + r * cell
            paint.color = when (i) {
                0 -> tokenColors[0]
                13 -> tokenColors[1]
                26 -> tokenColors[2]
                39 -> tokenColors[3]
                else -> Color.WHITE
            }
            canvas.drawRect(l, t, l + cell, t + cell, paint)
            strokePaint.color = Color.parseColor("#CBD5E1")
            strokePaint.strokeWidth = 2f
            canvas.drawRect(l, t, l + cell, t + cell, strokePaint)

            if (i in safeCells) {
                textPaint.color = if (i % 13 == 0) Color.WHITE else Color.parseColor("#64748B")
                textPaint.textSize = cell * 0.62f
                canvas.drawText("★", l + cell / 2f, t + cell * 0.72f, textPaint)
            }
        }

        // Draw 4 colored home stretch lanes
        for (p in 0..3) {
            for (step in 0..4) {
                val (r, c) = homeLaneCell(p, step)
                val l = board.left + c * cell
                val t = board.top + r * cell
                paint.color = tokenColors[p]
                canvas.drawRect(l, t, l + cell, t + cell, paint)
                strokePaint.color = Color.WHITE
                strokePaint.strokeWidth = 2f
                canvas.drawRect(l, t, l + cell, t + cell, strokePaint)
            }
        }

        // Draw Center Home Triangles (6..9, 6..9)
        val cx = board.centerX()
        val cy = board.centerY()
        val hl = board.left + 6f * cell
        val hr = board.left + 9f * cell
        val ht = board.top + 6f * cell
        val hb = board.top + 9f * cell
        drawHomeTri(canvas, hl, ht, hl, hb, cx, cy, tokenColors[0])
        drawHomeTri(canvas, hl, ht, hr, ht, cx, cy, tokenColors[1])
        drawHomeTri(canvas, hr, ht, hr, hb, cx, cy, tokenColors[2])
        drawHomeTri(canvas, hl, hb, hr, hb, cx, cy, tokenColors[3])

        // Draw tokens (draw currently animating token LAST so it flies above all others)
        val tokR = cell * 0.36f
        val anim = activeAnim
        for (p in 0..3) {
            for (i in 0..3) {
                if (anim != null && anim.player == p && anim.idx == i) continue
                drawSingleToken(canvas, p, i, board, tokR, isAnimated = false)
            }
        }
        if (anim != null) {
            drawSingleToken(canvas, anim.player, anim.idx, board, tokR * 1.12f, isAnimated = true)
        }

        // Bottom Dice Arena
        val diceRect = diceBoxRect()
        val panelRect = RectF(w * 0.08f, h * 0.745f, w * 0.92f, h * 0.965f)
        paint.color = Color.parseColor("#1E293B")
        canvas.drawRoundRect(panelRect, 26f, 26f, paint)
        strokePaint.strokeWidth = 3f
        strokePaint.color = tokenColors[turn]
        canvas.drawRoundRect(panelRect, 26f, 26f, strokePaint)

        textPaint.color = Color.WHITE
        textPaint.textSize = (w * 0.036f).coerceIn(18f, 32f)
        canvas.drawText(
            if (winner >= 0) "Selesai" else names[turn].substringBefore(" "),
            w * 0.24f,
            diceRect.centerY() + textPaint.textSize * 0.2f,
            textPaint
        )

        canvas.save()
        canvas.translate(diceRect.centerX(), diceRect.centerY())
        canvas.rotate(rollAngle)
        canvas.scale(rollScale, rollScale)
        val half = diceRect.width() / 2f
        val dLocal = RectF(-half, -half, half, half)
        paint.color = Color.WHITE
        canvas.drawRoundRect(dLocal, half * 0.28f, half * 0.28f, paint)
        strokePaint.strokeWidth = 5f
        strokePaint.color = tokenColors[turn]
        canvas.drawRoundRect(dLocal, half * 0.28f, half * 0.28f, strokePaint)
        drawDicePips(canvas, displayDice, half * 0.85f)
        canvas.restore()

        textPaint.color = if (winner >= 0) Color.parseColor("#34D399") else Color.parseColor("#CBD5E1")
        textPaint.textSize = (w * 0.032f).coerceIn(16f, 28f)
        canvas.drawText(
            if (winner >= 0) "MAIN LAGI" else if (turn == 0 && !waitingForMove && !isAnimatingMove) "KETUK DADU" else if (waitingForMove) "PILIH BIDAK" else "JALAN...",
            w * 0.76f,
            diceRect.centerY() + textPaint.textSize * 0.2f,
            textPaint
        )
    }

    private fun drawSingleToken(
        canvas: Canvas,
        p: Int,
        i: Int,
        board: RectF,
        tokR: Float,
        isAnimated: Boolean
    ) {
        val (x, y) = tokenCenter(p, i, board)
        val isMovable = waitingForMove && p == 0 && canMove(0, i, diceValue)
        if (isMovable || isAnimated) {
            paint.color = Color.argb(if (isAnimated) 95 else 130, 255, 255, 255)
            canvas.drawCircle(x, y, tokR * 1.48f, paint)
        }
        paint.color = Color.argb(105, 0, 0, 0)
        canvas.drawCircle(x, y + if (isAnimated) 10f else 3f, tokR, paint)
        paint.color = tokenColors[p]
        canvas.drawCircle(x, y, tokR, paint)
        strokePaint.strokeWidth = if (isMovable || isAnimated) 5f else 3f
        strokePaint.color = Color.WHITE
        canvas.drawCircle(x, y, tokR, strokePaint)
        paint.color = Color.WHITE
        canvas.drawCircle(x, y, tokR * 0.34f, paint)
    }

    private fun drawYard(canvas: Canvas, board: RectF, cell: Float, player: Int, ox: Float, oy: Float) {
        val outer = RectF(
            board.left + ox * cell,
            board.top + oy * cell,
            board.left + (ox + 6f) * cell,
            board.top + (oy + 6f) * cell
        )
        paint.color = tokenColors[player]
        canvas.drawRect(outer, paint)
        val inner = RectF(
            outer.left + cell * 0.9f,
            outer.top + cell * 0.9f,
            outer.right - cell * 0.9f,
            outer.bottom - cell * 0.9f
        )
        paint.color = lightTints[player]
        canvas.drawRoundRect(inner, cell * 0.4f, cell * 0.4f, paint)
        for (i in 0..3) {
            val (sx, sy) = yardSlot(player, i, board)
            paint.color = Color.WHITE
            canvas.drawCircle(sx, sy, cell * 0.56f, paint)
            strokePaint.strokeWidth = 3f
            strokePaint.color = tokenColors[player]
            canvas.drawCircle(sx, sy, cell * 0.56f, strokePaint)
        }
    }

    private fun drawHomeTri(
        canvas: Canvas,
        x1: Float, y1: Float,
        x2: Float, y2: Float,
        cx: Float, cy: Float,
        color: Int
    ) {
        triPath.reset()
        triPath.moveTo(x1, y1)
        triPath.lineTo(x2, y2)
        triPath.lineTo(cx, cy)
        triPath.close()
        paint.color = color
        canvas.drawPath(triPath, paint)
        strokePaint.strokeWidth = 2f
        strokePaint.color = Color.WHITE
        canvas.drawPath(triPath, strokePaint)
    }

    private fun drawDicePips(canvas: Canvas, value: Int, spread: Float) {
        val r = spread * 0.19f
        val d = spread * 0.48f
        paint.color = if (value == 1) Color.parseColor("#DC2626") else Color.parseColor("#0F172A")
        val pips = when (value) {
            1 -> listOf(0f to 0f)
            2 -> listOf(-d to -d, d to d)
            3 -> listOf(-d to -d, 0f to 0f, d to d)
            4 -> listOf(-d to -d, d to -d, -d to d, d to d)
            5 -> listOf(-d to -d, d to -d, 0f to 0f, -d to d, d to d)
            else -> listOf(-d to -d, d to -d, -d to 0f, d to 0f, -d to d, d to d)
        }
        for ((px, py) in pips) {
            canvas.drawCircle(px, py, r, paint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_UP) return true
        if (isAnimatingMove) return true
        if (event.y >= height * 0.74f) {
            if (winner >= 0) resetGame()
            else if (turn == 0 && !waitingForMove && !isRolling) startDiceRoll()
            return true
        }
        if (waitingForMove && turn == 0) {
            val board = boardRect()
            val hitR = board.width() / 15f * 0.95f
            for (i in 0..3) {
                if (!canMove(0, i, diceValue)) continue
                val (x, y) = tokenCenter(0, i, board)
                val dx = event.x - x
                val dy = event.y - y
                if (dx * dx + dy * dy <= hitR * hitR) {
                    startMoveAnimation(0, i)
                    return true
                }
            }
        }
        return true
    }

    override fun onDetachedFromWindow() {
        activeAnim = null
        isAnimatingMove = false
        handler?.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}
