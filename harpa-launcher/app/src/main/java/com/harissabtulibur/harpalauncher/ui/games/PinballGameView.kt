package com.harissabtulibur.harpalauncher.ui.games

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@SuppressLint("ViewConstructor")
class PinballGameView(
    context: Context,
    private val accentColor: Int,
    private val onPointsEarned: (Long) -> Unit
) : View(context) {

    private data class Bumper(val rx: Float, val ry: Float, val rFrac: Float, val color: Int, var pulse: Float = 0f)

    private val bumpers = listOf(
        Bumper(0.50f, 0.24f, 0.075f, Color.parseColor("#F472B6")),
        Bumper(0.28f, 0.34f, 0.065f, Color.parseColor("#38BDF8")),
        Bumper(0.72f, 0.34f, 0.065f, Color.parseColor("#34D399")),
        Bumper(0.50f, 0.45f, 0.060f, Color.parseColor("#FBBF24")),
        Bumper(0.32f, 0.56f, 0.050f, Color.parseColor("#A78BFA"))
    )

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0B1120") }
    private val wallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#334155")
        style = Paint.Style.STROKE
        strokeWidth = 8f
    }
    private val bumperPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val flipperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth = 22f
        strokeCap = Paint.Cap.ROUND
    }
    private val ballPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 40f
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        textSize = 30f
        textAlign = Paint.Align.CENTER
    }
    private val btnPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var ballX = 0f
    private var ballY = 0f
    private var vx = 0f
    private var vy = 0f
    private var ballR = 18f
    private var ballActive = false

    private var leftFlipUp = false
    private var rightFlipUp = false
    private var leftAngle = 0.42f
    private var rightAngle = Math.PI.toFloat() - 0.42f

    private var score = 0L
    private var ballsLeft = 3
    private var highScore = HarpaGamesStore.getPinballHighScore(context)

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (isAttachedToWindow) {
                stepPhysics()
                invalidate()
                postDelayed(this, 16L)
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        post(frameRunnable)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(frameRunnable)
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        ballR = (w.coerceAtMost(h) * 0.028f).coerceIn(12f, 22f)
        resetBallToPlunger()
    }

    private fun resetBallToPlunger() {
        ballX = width * 0.88f
        ballY = height * 0.72f
        vx = 0f
        vy = 0f
        ballActive = false
    }

    private fun launchBall() {
        if (ballsLeft <= 0) {
            ballsLeft = 3
            score = 0L
        }
        resetBallToPlunger()
        vx = -width * 0.0085f - (Math.random().toFloat() * width * 0.005f)
        vy = -height * 0.036f - (Math.random().toFloat() * height * 0.006f)
        ballActive = true
    }

    private fun stepPhysics() {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val targetLeft = if (leftFlipUp) -0.45f else 0.42f
        val targetRight = if (rightFlipUp) (Math.PI.toFloat() + 0.45f) else (Math.PI.toFloat() - 0.42f)
        leftAngle += (targetLeft - leftAngle) * 0.45f
        rightAngle += (targetRight - rightAngle) * 0.45f

        bumpers.forEach { if (it.pulse > 0f) it.pulse = (it.pulse - 0.08f).coerceAtLeast(0f) }

        if (!ballActive) return

        val gravity = h * 0.00072f
        vy += gravity
        vx *= 0.996f
        vy *= 0.996f

        ballX += vx
        ballY += vy

        val pad = 26f
        val leftWall = pad
        val rightWall = w - pad
        val topWall = h * 0.10f

        if (ballX - ballR < leftWall) {
            ballX = leftWall + ballR
            vx = -vx * 0.82f
        }
        if (ballX + ballR > rightWall) {
            ballX = rightWall - ballR
            vx = -vx * 0.82f
        }
        if (ballY - ballR < topWall) {
            ballY = topWall + ballR
            vy = -vy * 0.82f
        }

        // Bumpers
        for (b in bumpers) {
            val bx = w * b.rx
            val by = h * b.ry
            val br = w.coerceAtMost(h) * b.rFrac
            val dx = ballX - bx
            val dy = ballY - by
            val dist = hypot(dx, dy)
            if (dist < ballR + br && dist > 0.001f) {
                val nx = dx / dist
                val ny = dy / dist
                ballX = bx + nx * (ballR + br + 1f)
                ballY = by + ny * (ballR + br + 1f)
                val bounce = (w.coerceAtMost(h) * 0.021f).coerceAtLeast(12f)
                vx = nx * bounce
                vy = ny * bounce - 2f
                b.pulse = 1f
                score += 500L
                onPointsEarned(500L)
                if (score > highScore) {
                    highScore = HarpaGamesStore.updatePinballHighScore(context, score)
                }
            }
        }

        // Flippers collision
        val flipY = h * 0.80f
        val flipLen = w * 0.25f
        collideFlipper(w * 0.22f, flipY, flipLen, leftAngle, leftFlipUp)
        collideFlipper(w * 0.78f, flipY, flipLen, rightAngle, rightFlipUp)

        // Drain bottom
        if (ballY - ballR > h * 0.90f) {
            ballsLeft = (ballsLeft - 1).coerceAtLeast(0)
            resetBallToPlunger()
        }
    }

    private fun collideFlipper(px: Float, py: Float, len: Float, angle: Float, isUp: Boolean) {
        val ex = px + cos(angle) * len
        val ey = py + sin(angle) * len
        val dx = ex - px
        val dy = ey - py
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1f) return
        val t = (((ballX - px) * dx + (ballY - py) * dy) / lenSq).coerceIn(0f, 1f)
        val cx = px + t * dx
        val cy = py + t * dy
        val dist = hypot(ballX - cx, ballY - cy)
        val hitDist = ballR + 13f
        if (dist < hitDist && dist > 0.001f) {
            val nx = (ballX - cx) / dist
            val ny = (ballY - cy) / dist
            ballX = cx + nx * (hitDist + 1f)
            ballY = cy + ny * (hitDist + 1f)
            val kick = if (isUp) -height * 0.028f else -height * 0.015f
            vx += nx * 8f
            vy = kick.coerceAtMost(vy * -0.75f - 4f)
            score += 150L
            onPointsEarned(150L)
            if (score > highScore) {
                highScore = HarpaGamesStore.updatePinballHighScore(context, score)
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Score HUD
        textPaint.textSize = w * 0.048f
        canvas.drawText("Skor: $score   •   Rekor: $highScore   •   Bola: $ballsLeft", w / 2f, h * 0.06f, textPaint)

        // Playfield borders
        val pad = 26f
        canvas.drawRoundRect(RectF(pad, h * 0.10f, w - pad, h * 0.89f), 28f, 28f, wallPaint)

        // Bumpers
        for (b in bumpers) {
            val bx = w * b.rx
            val by = h * b.ry
            val br = w.coerceAtMost(h) * b.rFrac * (1f + b.pulse * 0.22f)
            bumperPaint.color = b.color
            bumperPaint.alpha = if (b.pulse > 0f) 255 else 210
            canvas.drawCircle(bx, by, br, bumperPaint)
            bumperPaint.color = Color.WHITE
            bumperPaint.alpha = 90
            canvas.drawCircle(bx, by, br * 0.45f, bumperPaint)
        }

        // Flippers
        val flipY = h * 0.80f
        val flipLen = w * 0.25f
        flipperPaint.color = accentColor
        canvas.drawLine(w * 0.22f, flipY, w * 0.22f + cos(leftAngle) * flipLen, flipY + sin(leftAngle) * flipLen, flipperPaint)
        canvas.drawLine(w * 0.78f, flipY, w * 0.78f + cos(rightAngle) * flipLen, flipY + sin(rightAngle) * flipLen, flipperPaint)

        // Ball
        canvas.drawCircle(ballX, ballY, ballR, ballPaint)

        // Bottom control hint / Launch button
        if (!ballActive) {
            val btnRect = RectF(w * 0.25f, h * 0.905f, w * 0.75f, h * 0.975f)
            btnPaint.color = accentColor
            canvas.drawRoundRect(btnRect, 22f, 22f, btnPaint)
            textPaint.textSize = w * 0.044f
            canvas.drawText(
                if (ballsLeft > 0) "Luncurkan Bola (+hpoint!)" else "Main Lagi",
                w / 2f,
                btnRect.centerY() + textPaint.textSize * 0.35f,
                textPaint
            )
        } else {
            subPaint.textSize = w * 0.036f
            canvas.drawText("Tahan Kiri = Flipper Kiri   |   Tahan Kanan = Flipper Kanan", w / 2f, h * 0.95f, subPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.toFloat().coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_MOVE -> {
                if (!ballActive && event.actionMasked == MotionEvent.ACTION_DOWN && event.y >= height * 0.88f) {
                    launchBall()
                    return true
                }
                leftFlipUp = false
                rightFlipUp = false
                for (i in 0 until event.pointerCount) {
                    if (event.getX(i) < w / 2f) leftFlipUp = true else rightFlipUp = true
                }
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val upIdx = event.actionIndex
                leftFlipUp = false
                rightFlipUp = false
                for (i in 0 until event.pointerCount) {
                    if (i == upIdx) continue
                    if (event.getX(i) < w / 2f) leftFlipUp = true else rightFlipUp = true
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                leftFlipUp = false
                rightFlipUp = false
                return true
            }
        }
        return true
    }
}
