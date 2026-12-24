package com.harissabtulibur.harpalauncher.ui.games

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

@SuppressLint("ViewConstructor")
class ChessGameView(
    context: Context,
    private val accentColor: Int
) : View(context) {

    // Pieces: uppercase = White (Player), lowercase = Black (AI)
    private val board = Array(8) { CharArray(8) { '.' } }
    private var selectedR = -1
    private var selectedC = -1
    private var legalTargets: List<Pair<Int, Int>> = emptyList()
    private var whiteTurn = true
    private var statusText = "Giliran Anda (Putih)"
    private var gameOver = false

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0B1120") }
    private val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val piecePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    init {
        resetBoard()
    }

    private fun resetBoard() {
        val rows = arrayOf(
            "rnbqkbnr", "pppppppp", "........", "........",
            "........", "........", "PPPPPPPP", "RNBQKBNR"
        )
        for (r in 0..7) for (c in 0..7) board[r][c] = rows[r][c]
        selectedR = -1
        selectedC = -1
        legalTargets = emptyList()
        whiteTurn = true
        gameOver = false
        statusText = "Giliran Anda (Putih)"
        invalidate()
    }

    private fun glyph(ch: Char): String = when (ch) {
        'K' -> "♔"; 'Q' -> "♕"; 'R' -> "♖"; 'B' -> "♗"; 'N' -> "♘"; 'P' -> "♙"
        'k' -> "♚"; 'q' -> "♛"; 'r' -> "♜"; 'b' -> "♝"; 'n' -> "♞"; 'p' -> "♟"
        else -> ""
    }

    private fun isWhite(ch: Char) = ch in 'A'..'Z'
    private fun isBlack(ch: Char) = ch in 'a'..'z'

    private fun genMoves(r: Int, c: Int): List<Pair<Int, Int>> {
        val p = board[r][c]
        if (p == '.') return emptyList()
        val w = isWhite(p)
        val out = mutableListOf<Pair<Int, Int>>()

        fun addSlide(dr: Int, dc: Int) {
            var nr = r + dr
            var nc = c + dc
            while (nr in 0..7 && nc in 0..7) {
                val t = board[nr][nc]
                if (t == '.') out.add(nr to nc)
                else {
                    if ((w && isBlack(t)) || (!w && isWhite(t))) out.add(nr to nc)
                    break
                }
                nr += dr
                nc += dc
            }
        }

        when (p.lowercaseChar()) {
            'p' -> {
                val dir = if (w) -1 else 1
                val startRow = if (w) 6 else 1
                if (r + dir in 0..7 && board[r + dir][c] == '.') {
                    out.add((r + dir) to c)
                    if (r == startRow && board[r + dir * 2][c] == '.') out.add((r + dir * 2) to c)
                }
                for (dc in listOf(-1, 1)) {
                    val nr = r + dir
                    val nc = c + dc
                    if (nr in 0..7 && nc in 0..7) {
                        val t = board[nr][nc]
                        if (t != '.' && ((w && isBlack(t)) || (!w && isWhite(t)))) out.add(nr to nc)
                    }
                }
            }
            'n' -> {
                val jumps = listOf(-2 to -1, -2 to 1, -1 to -2, -1 to 2, 1 to -2, 1 to 2, 2 to -1, 2 to 1)
                for ((dr, dc) in jumps) {
                    val nr = r + dr; val nc = c + dc
                    if (nr in 0..7 && nc in 0..7) {
                        val t = board[nr][nc]
                        if (t == '.' || (w && isBlack(t)) || (!w && isWhite(t))) out.add(nr to nc)
                    }
                }
            }
            'b' -> { addSlide(-1, -1); addSlide(-1, 1); addSlide(1, -1); addSlide(1, 1) }
            'r' -> { addSlide(-1, 0); addSlide(1, 0); addSlide(0, -1); addSlide(0, 1) }
            'q' -> {
                addSlide(-1, -1); addSlide(-1, 1); addSlide(1, -1); addSlide(1, 1)
                addSlide(-1, 0); addSlide(1, 0); addSlide(0, -1); addSlide(0, 1)
            }
            'k' -> {
                for (dr in -1..1) for (dc in -1..1) {
                    if (dr == 0 && dc == 0) continue
                    val nr = r + dr; val nc = c + dc
                    if (nr in 0..7 && nc in 0..7) {
                        val t = board[nr][nc]
                        if (t == '.' || (w && isBlack(t)) || (!w && isWhite(t))) out.add(nr to nc)
                    }
                }
            }
        }
        return out
    }

    private fun performMove(sr: Int, sc: Int, tr: Int, tc: Int) {
        val moved = board[sr][sc]
        val captured = board[tr][tc]
        board[tr][tc] = when {
            moved == 'P' && tr == 0 -> 'Q'
            moved == 'p' && tr == 7 -> 'q'
            else -> moved
        }
        board[sr][sc] = '.'
        selectedR = -1
        selectedC = -1
        legalTargets = emptyList()

        if (captured == 'k') {
            gameOver = true
            statusText = "Anda Menang! Raja Hitam tertangkap!"
            invalidate()
            return
        }
        if (captured == 'K') {
            gameOver = true
            statusText = "AI Menang! Ketuk Ulangi."
            invalidate()
            return
        }

        whiteTurn = !whiteTurn
        statusText = if (whiteTurn) "Giliran Anda (Putih)" else "AI sedang berpikir..."
        invalidate()

        if (!whiteTurn && !gameOver) {
            postDelayed({ makeAiMove() }, 350L)
        }
    }

    private fun pieceValue(ch: Char): Int = when (ch.lowercaseChar()) {
        'k' -> 1000; 'q' -> 90; 'r' -> 50; 'b' -> 32; 'n' -> 30; 'p' -> 10; else -> 0
    }

    private fun makeAiMove() {
        if (gameOver || whiteTurn) return
        val candidates = mutableListOf<Triple<Pair<Int, Int>, Pair<Int, Int>, Int>>()
        for (r in 0..7) for (c in 0..7) {
            if (isBlack(board[r][c])) {
                for ((tr, tc) in genMoves(r, c)) {
                    val capVal = pieceValue(board[tr][tc])
                    val centerBonus = (4 - abs(3.5 - tr)).toInt() + (4 - abs(3.5 - tc)).toInt()
                    candidates.add(Triple(r to c, tr to tc, capVal * 10 + centerBonus + (Math.random() * 6).toInt()))
                }
            }
        }
        val best = candidates.maxByOrNull { it.third }
        if (best == null) {
            gameOver = true
            statusText = "Permainan Selesai (Seri)"
            invalidate()
            return
        }
        performMove(best.first.first, best.first.second, best.second.first, best.second.second)
    }

    private fun boardBounds(): RectF {
        val size = (width * 0.94f).coerceAtMost(height * 0.72f)
        val left = (width - size) / 2f
        val top = (height - size) / 2f
        return RectF(left, top, left + size, top + size)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        textPaint.textSize = w * 0.048f
        canvas.drawText(statusText, w / 2f, h * 0.08f, textPaint)

        val rect = boardBounds()
        val cell = rect.width() / 8f
        piecePaint.textSize = cell * 0.72f

        for (r in 0..7) for (c in 0..7) {
            val l = rect.left + c * cell
            val t = rect.top + r * cell
            val isLight = (r + c) % 2 == 0
            cellPaint.color = when {
                r == selectedR && c == selectedC -> accentColor
                isLight -> Color.parseColor("#CBD5E1")
                else -> Color.parseColor("#334155")
            }
            canvas.drawRect(l, t, l + cell, t + cell, cellPaint)

            if (legalTargets.any { it.first == r && it.second == c }) {
                cellPaint.color = Color.argb(145, 52, 211, 153)
                canvas.drawCircle(l + cell / 2f, t + cell / 2f, cell * 0.22f, cellPaint)
            }

            val p = board[r][c]
            if (p != '.') {
                piecePaint.color = if (isWhite(p)) Color.WHITE else Color.parseColor("#0B1120")
                canvas.drawText(glyph(p), l + cell / 2f, t + cell * 0.74f, piecePaint)
            }
        }

        // Reset button
        val btnRect = RectF(w * 0.30f, h * 0.89f, w * 0.70f, h * 0.96f)
        cellPaint.color = accentColor
        canvas.drawRoundRect(btnRect, 20f, 20f, cellPaint)
        textPaint.textSize = w * 0.042f
        canvas.drawText("Ulangi Catur", w / 2f, btnRect.centerY() + textPaint.textSize * 0.35f, textPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_UP) return true
        if (event.y >= height * 0.87f) {
            resetBoard()
            return true
        }
        if (gameOver || !whiteTurn) return true

        val rect = boardBounds()
        if (!rect.contains(event.x, event.y)) return true
        val cell = rect.width() / 8f
        val c = ((event.x - rect.left) / cell).toInt().coerceIn(0, 7)
        val r = ((event.y - rect.top) / cell).toInt().coerceIn(0, 7)

        if (selectedR >= 0 && legalTargets.any { it.first == r && it.second == c }) {
            performMove(selectedR, selectedC, r, c)
            return true
        }
        if (isWhite(board[r][c])) {
            selectedR = r
            selectedC = c
            legalTargets = genMoves(r, c)
        } else {
            selectedR = -1
            selectedC = -1
            legalTargets = emptyList()
        }
        invalidate()
        return true
    }

    override fun onDetachedFromWindow() {
        handler?.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }
}
