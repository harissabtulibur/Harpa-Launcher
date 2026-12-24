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
import kotlin.math.abs

@SuppressLint("ViewConstructor")
class ChessGameView(
    context: Context,
    private val accentColor: Int,
    private val onBalanceChanged: () -> Unit = {}
) : View(context) {

    private data class BoardSnapshot(
        val cells: Array<CharArray>,
        val whiteTurn: Boolean,
        val gameOver: Boolean,
        val statusText: String
    )

    // Pieces: uppercase = White (Player), lowercase = Black (AI)
    private val board = Array(8) { CharArray(8) { '.' } }
    private val undoStack = ArrayDeque<BoardSnapshot>()
    private var selectedR = -1
    private var selectedC = -1
    private var legalTargets: List<Pair<Int, Int>> = emptyList()
    private var whiteTurn = true
    private var statusText = "Giliran Anda (Putih)"
    private var gameOver = false

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0B1120") }
    private val cellPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pieceFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val pieceStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val path = Path()

    init {
        resetBoard()
    }

    private fun saveSnapshot() {
        val copy = Array(8) { r -> board[r].copyOf() }
        undoStack.addLast(BoardSnapshot(copy, whiteTurn, gameOver, statusText))
        if (undoStack.size > 40) undoStack.removeFirst()
    }

    private fun undoLastMove() {
        if (undoStack.isEmpty()) {
            statusText = "Belum ada langkah untuk di-undo"
            invalidate()
            return
        }
        if (!HarpaGamesStore.spendPoints(context, UNDO_COST)) {
            statusText = "${HarpaGamesStore.CURRENCY} tidak cukup (butuh 5.000 ${HarpaGamesStore.CURRENCY})"
            invalidate()
            return
        }
        handler?.removeCallbacksAndMessages(null)
        val snap = undoStack.removeLast()
        for (r in 0..7) for (c in 0..7) board[r][c] = snap.cells[r][c]
        whiteTurn = true
        gameOver = false
        selectedR = -1
        selectedC = -1
        legalTargets = emptyList()
        statusText = "Undo berhasil (-5.000 ${HarpaGamesStore.CURRENCY})"
        HarpaGameAudio.playSfx(context, "chess_undo")
        onBalanceChanged()
        invalidate()
    }

    private fun resetBoard() {
        handler?.removeCallbacksAndMessages(null)
        val rows = arrayOf(
            "rnbqkbnr", "pppppppp", "........", "........",
            "........", "........", "PPPPPPPP", "RNBQKBNR"
        )
        for (r in 0..7) for (c in 0..7) board[r][c] = rows[r][c]
        undoStack.clear()
        selectedR = -1
        selectedC = -1
        legalTargets = emptyList()
        whiteTurn = true
        gameOver = false
        statusText = "Giliran Anda (Putih)"
        invalidate()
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
        if (isWhite(moved)) {
            saveSnapshot()
        }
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
            HarpaGameAudio.playSfx(context, "win")
            invalidate()
            return
        }
        if (captured == 'K') {
            gameOver = true
            statusText = "AI Menang! Undo (-5.000) atau Ulangi."
            HarpaGameAudio.playSfx(context, "lose")
            invalidate()
            return
        }

        HarpaGameAudio.playSfx(context, "chess_move")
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
        val size = (width * 0.94f).coerceAtMost(height * 0.70f)
        val left = (width - size) / 2f
        val top = (height - size) / 2f - height * 0.02f
        return RectF(left, top, left + size, top + size)
    }

    private fun undoBtnRect(): RectF = RectF(width * 0.06f, height * 0.885f, width * 0.56f, height * 0.962f)
    private fun resetBtnRect(): RectF = RectF(width * 0.60f, height * 0.885f, width * 0.94f, height * 0.962f)

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRect(0f, 0f, w, h, bgPaint)

        textPaint.textSize = (w * 0.045f).coerceIn(22f, 44f)
        textPaint.color = Color.WHITE
        canvas.drawText(statusText, w / 2f, h * 0.075f, textPaint)

        val rect = boardBounds()
        val cell = rect.width() / 8f

        // Outer frame
        cellPaint.color = Color.parseColor("#1E293B")
        canvas.drawRoundRect(
            RectF(rect.left - 8f, rect.top - 8f, rect.right + 8f, rect.bottom + 8f),
            12f, 12f, cellPaint
        )

        for (r in 0..7) for (c in 0..7) {
            val l = rect.left + c * cell
            val t = rect.top + r * cell
            val isLight = (r + c) % 2 == 0
            cellPaint.color = when {
                r == selectedR && c == selectedC -> accentColor
                isLight -> Color.parseColor("#CBD5E1")
                else -> Color.parseColor("#475569")
            }
            canvas.drawRect(l, t, l + cell, t + cell, cellPaint)

            if (legalTargets.any { it.first == r && it.second == c }) {
                cellPaint.color = Color.argb(165, 16, 185, 129)
                canvas.drawCircle(l + cell / 2f, t + cell / 2f, cell * 0.21f, cellPaint)
            }

            val p = board[r][c]
            if (p != '.') {
                drawSolidChessPiece(canvas, p, l + cell / 2f, t + cell / 2f, cell)
            }
        }

        // Undo button (-5.000 hpoint)
        val uRect = undoBtnRect()
        val canUndo = undoStack.isNotEmpty()
        cellPaint.color = if (canUndo) Color.parseColor("#D97706") else Color.parseColor("#334155")
        canvas.drawRoundRect(uRect, 20f, 20f, cellPaint)
        textPaint.textSize = (w * 0.036f).coerceIn(18f, 36f)
        textPaint.color = if (canUndo) Color.WHITE else Color.parseColor("#94A3B8")
        canvas.drawText("↩ Undo (-5.000)", uRect.centerX(), uRect.centerY() + textPaint.textSize * 0.34f, textPaint)

        // Reset button
        val rRect = resetBtnRect()
        cellPaint.color = accentColor
        canvas.drawRoundRect(rRect, 20f, 20f, cellPaint)
        textPaint.color = Color.WHITE
        canvas.drawText("Ulangi", rRect.centerX(), rRect.centerY() + textPaint.textSize * 0.34f, textPaint)
    }

    /**
     * Draws solid filled geometric chess pieces (never hollow outlines or emoji variants).
     * White pieces are filled pure WHITE with a crisp dark border.
     * Black pieces are filled dark obsidian with a crisp light border.
     */
    private fun drawSolidChessPiece(canvas: Canvas, piece: Char, cx: Float, cy: Float, cell: Float) {
        val white = isWhite(piece)
        pieceFillPaint.color = if (white) Color.WHITE else Color.parseColor("#0F172A")
        pieceStrokePaint.color = if (white) Color.parseColor("#1E293B") else Color.parseColor("#E2E8F0")
        pieceStrokePaint.strokeWidth = (cell * 0.048f).coerceAtLeast(2.2f)

        val baseBottom = cy + cell * 0.37f
        val baseTop = cy + cell * 0.24f
        val baseHalf = cell * 0.30f

        path.reset()
        when (piece.lowercaseChar()) {
            'p' -> {
                // Solid pawn: head + flared body + pedestal
                canvas.drawCircle(cx, cy - cell * 0.14f, cell * 0.145f, pieceFillPaint)
                canvas.drawCircle(cx, cy - cell * 0.14f, cell * 0.145f, pieceStrokePaint)
                path.moveTo(cx - cell * 0.10f, cy - cell * 0.02f)
                path.lineTo(cx + cell * 0.10f, cy - cell * 0.02f)
                path.lineTo(cx + cell * 0.24f, baseTop)
                path.lineTo(cx + baseHalf * 0.85f, baseBottom)
                path.lineTo(cx - baseHalf * 0.85f, baseBottom)
                path.lineTo(cx - cell * 0.24f, baseTop)
                path.close()
                canvas.drawPath(path, pieceFillPaint)
                canvas.drawPath(path, pieceStrokePaint)
            }
            'r' -> {
                // Solid rook with crenellations
                val rw = cell * 0.23f
                val topY = cy - cell * 0.30f
                path.moveTo(cx - rw, topY)
                path.lineTo(cx - rw * 0.55f, topY)
                path.lineTo(cx - rw * 0.55f, topY + cell * 0.09f)
                path.lineTo(cx - rw * 0.22f, topY + cell * 0.09f)
                path.lineTo(cx - rw * 0.22f, topY)
                path.lineTo(cx + rw * 0.22f, topY)
                path.lineTo(cx + rw * 0.22f, topY + cell * 0.09f)
                path.lineTo(cx + rw * 0.55f, topY + cell * 0.09f)
                path.lineTo(cx + rw * 0.55f, topY)
                path.lineTo(cx + rw, topY)
                path.lineTo(cx + rw, cy - cell * 0.12f)
                path.lineTo(cx + cell * 0.17f, cy - cell * 0.05f)
                path.lineTo(cx + cell * 0.22f, baseTop)
                path.lineTo(cx + baseHalf, baseBottom)
                path.lineTo(cx - baseHalf, baseBottom)
                path.lineTo(cx - cell * 0.22f, baseTop)
                path.lineTo(cx - cell * 0.17f, cy - cell * 0.05f)
                path.lineTo(cx - rw, cy - cell * 0.12f)
                path.close()
                canvas.drawPath(path, pieceFillPaint)
                canvas.drawPath(path, pieceStrokePaint)
            }
            'n' -> {
                // Solid knight silhouette
                path.moveTo(cx - baseHalf * 0.90f, baseBottom)
                path.lineTo(cx + baseHalf * 0.90f, baseBottom)
                path.lineTo(cx + cell * 0.24f, baseTop)
                path.lineTo(cx + cell * 0.22f, cy - cell * 0.10f)
                path.lineTo(cx + cell * 0.08f, cy - cell * 0.28f)
                path.lineTo(cx - cell * 0.05f, cy - cell * 0.34f)
                path.lineTo(cx - cell * 0.08f, cy - cell * 0.23f)
                path.lineTo(cx - cell * 0.28f, cy - cell * 0.08f)
                path.lineTo(cx - cell * 0.22f, cy + cell * 0.04f)
                path.lineTo(cx - cell * 0.05f, cy - cell * 0.01f)
                path.lineTo(cx - cell * 0.14f, baseTop)
                path.close()
                canvas.drawPath(path, pieceFillPaint)
                canvas.drawPath(path, pieceStrokePaint)
                // Eye dot
                val dotColor = pieceStrokePaint.color
                val oldFill = pieceFillPaint.color
                pieceFillPaint.color = dotColor
                canvas.drawCircle(cx - cell * 0.08f, cy - cell * 0.13f, cell * 0.032f, pieceFillPaint)
                pieceFillPaint.color = oldFill
            }
            'b' -> {
                // Solid bishop mitre + collar + base
                path.moveTo(cx, cy - cell * 0.30f)
                path.lineTo(cx + cell * 0.18f, cy - cell * 0.05f)
                path.lineTo(cx + cell * 0.12f, cy + cell * 0.10f)
                path.lineTo(cx + cell * 0.24f, baseTop)
                path.lineTo(cx + baseHalf * 0.9f, baseBottom)
                path.lineTo(cx - baseHalf * 0.9f, baseBottom)
                path.lineTo(cx - cell * 0.24f, baseTop)
                path.lineTo(cx - cell * 0.12f, cy + cell * 0.10f)
                path.lineTo(cx - cell * 0.18f, cy - cell * 0.05f)
                path.close()
                canvas.drawPath(path, pieceFillPaint)
                canvas.drawPath(path, pieceStrokePaint)
                canvas.drawCircle(cx, cy - cell * 0.32f, cell * 0.055f, pieceFillPaint)
                canvas.drawCircle(cx, cy - cell * 0.32f, cell * 0.055f, pieceStrokePaint)
            }
            'q' -> {
                // Solid queen 5-point crown + body
                path.moveTo(cx - baseHalf, baseBottom)
                path.lineTo(cx + baseHalf, baseBottom)
                path.lineTo(cx + cell * 0.26f, baseTop)
                path.lineTo(cx + cell * 0.32f, cy - cell * 0.20f)
                path.lineTo(cx + cell * 0.14f, cy - cell * 0.04f)
                path.lineTo(cx, cy - cell * 0.30f)
                path.lineTo(cx - cell * 0.14f, cy - cell * 0.04f)
                path.lineTo(cx - cell * 0.32f, cy - cell * 0.20f)
                path.lineTo(cx - cell * 0.26f, baseTop)
                path.close()
                canvas.drawPath(path, pieceFillPaint)
                canvas.drawPath(path, pieceStrokePaint)
                for (dx in listOf(-0.32f, 0f, 0.32f)) {
                    val py = if (dx == 0f) cy - cell * 0.31f else cy - cell * 0.21f
                    canvas.drawCircle(cx + cell * dx, py, cell * 0.048f, pieceFillPaint)
                    canvas.drawCircle(cx + cell * dx, py, cell * 0.048f, pieceStrokePaint)
                }
            }
            'k' -> {
                // Solid king crown + top cross
                path.moveTo(cx - baseHalf, baseBottom)
                path.lineTo(cx + baseHalf, baseBottom)
                path.lineTo(cx + cell * 0.25f, baseTop)
                path.lineTo(cx + cell * 0.29f, cy - cell * 0.10f)
                path.lineTo(cx + cell * 0.12f, cy - cell * 0.20f)
                path.lineTo(cx, cy - cell * 0.10f)
                path.lineTo(cx - cell * 0.12f, cy - cell * 0.20f)
                path.lineTo(cx - cell * 0.29f, cy - cell * 0.10f)
                path.lineTo(cx - cell * 0.25f, baseTop)
                path.close()
                canvas.drawPath(path, pieceFillPaint)
                canvas.drawPath(path, pieceStrokePaint)
                // Cross
                val cw = pieceStrokePaint.strokeWidth * 1.4f
                pieceStrokePaint.strokeWidth = cw
                canvas.drawLine(cx, cy - cell * 0.18f, cx, cy - cell * 0.38f, pieceStrokePaint)
                canvas.drawLine(cx - cell * 0.09f, cy - cell * 0.30f, cx + cell * 0.09f, cy - cell * 0.30f, pieceStrokePaint)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked != MotionEvent.ACTION_UP) return true
        if (undoBtnRect().contains(event.x, event.y)) {
            undoLastMove()
            return true
        }
        if (resetBtnRect().contains(event.x, event.y)) {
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

    companion object {
        private const val UNDO_COST = 5_000L
    }
}
