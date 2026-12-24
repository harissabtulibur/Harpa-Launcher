package com.harissabtulibur.harpalauncher.ui.games

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@SuppressLint("ViewConstructor")
class PinballGameView(
    context: Context,
    private val accentColor: Int,
    private val onPointsEarned: (Long) -> Unit,
    private val onRoundFinished: (Long) -> Unit = {}
) : View(context) {

    private data class Bumper(
        val rx: Float,
        val ry: Float,
        val rFrac: Float,
        val color: Int,
        val glyph: String,
        val reward: Long,
        var pulse: Float = 0f
    )

    private data class TargetLight(
        val rx: Float,
        val ry: Float,
        var lit: Boolean = false
    )

    private data class FloatingText(
        var x: Float,
        var y: Float,
        val text: String,
        val color: Int,
        var life: Float = 1f
    )

    private data class Star(val rx: Float, val ry: Float, val size: Float, val alpha: Int)

    private val stars = List(48) {
        Star(
            rx = ((it * 73) % 100) / 100f,
            ry = ((it * 41 + 17) % 100) / 100f,
            size = (1.2f + (it % 3) * 0.8f),
            alpha = 65 + (it * 19) % 140
        )
    }

    // Space Cadet-inspired upper cluster bumpers with simple icons
    private val bumpers = listOf(
        Bumper(0.45f, 0.23f, 0.068f, Color.parseColor("#F43F5E"), "★", 500L),
        Bumper(0.28f, 0.32f, 0.060f, Color.parseColor("#06B6D4"), "⚡", 500L),
        Bumper(0.62f, 0.32f, 0.060f, Color.parseColor("#A855F7"), "◆", 500L),
        Bumper(0.45f, 0.41f, 0.055f, Color.parseColor("#F59E0B"), "●", 400L)
    )

    private val topTargets = listOf(
        TargetLight(0.28f, 0.145f),
        TargetLight(0.45f, 0.130f),
        TargetLight(0.62f, 0.145f)
    )

    private data class TimeOrb(
        var rx: Float,
        var ry: Float,
        var pulse: Float = 0f
    )

    private data class PopParticle(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        val color: Int,
        var size: Float,
        var life: Float = 1f
    )

    private val timeOrbs = mutableListOf(
        TimeOrb(0.20f, 0.44f, 0f),
        TimeOrb(0.69f, 0.44f, 1.5f)
    )
    private val orbSpots = listOf(
        0.20f to 0.44f,
        0.69f to 0.44f,
        0.19f to 0.23f,
        0.70f to 0.23f,
        0.34f to 0.54f,
        0.55f to 0.54f,
        0.44f to 0.62f,
        0.24f to 0.60f
    )

    private val floatingTexts = mutableListOf<FloatingText>()
    private val popParticles = mutableListOf<PopParticle>()

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tablePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val railPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val starPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val bumperPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val slingshotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val flipperPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
    }
    private val ballPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        textAlign = Paint.Align.CENTER
    }
    private val btnPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tmpPath = Path()

    private var ballX = 0f
    private var ballY = 0f
    private var vx = 0f
    private var vy = 0f
    private var ballR = 16f
    private var ballActive = false
    private var inShooterLane = true
    private var plungerCharge = 0f

    private var leftFlipUp = false
    private var rightFlipUp = false
    private var leftAngle = 0.42f
    private var rightAngle = Math.PI.toFloat() - 0.42f

    private var score = 0L
    private var ballsLeft = 1
    private var combo = 1
    private var highScore = HarpaGamesStore.getPinballHighScore(context)

    private val roundDurationSec = 10.0f
    private var timeLeftSec = roundDurationSec
    private var roundRunning = false
    private var waitingPopup = false
    private var popping = false
    private var popProgress = 0f
    private var popX = 0f
    private var popY = 0f
    private var lastFrameMs = 0L

    private var cachedW = 0
    private var cachedH = 0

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
        cachedW = w
        cachedH = h
        ballR = (w.coerceAtMost(h) * 0.025f).coerceIn(11f, 20f)
        bgPaint.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(Color.parseColor("#040714"), Color.parseColor("#0E1535"), Color.parseColor("#050814")),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        resetBallToPlunger()
    }

    private fun resetBallToPlunger() {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)
        ballX = w * 0.865f
        ballY = h * 0.72f
        vx = 0f
        vy = 0f
        ballActive = false
        inShooterLane = true
        plungerCharge = 0f
    }

    fun resetRound() {
        score = 0L
        combo = 1
        ballsLeft = 1
        timeLeftSec = roundDurationSec
        roundRunning = false
        waitingPopup = false
        popping = false
        popProgress = 0f
        popParticles.clear()
        floatingTexts.clear()
        topTargets.forEach { it.lit = false }
        timeOrbs[0].rx = 0.20f; timeOrbs[0].ry = 0.44f
        timeOrbs[1].rx = 0.69f; timeOrbs[1].ry = 0.44f
        resetBallToPlunger()
        invalidate()
    }

    private fun launchBall() {
        if (width <= 0 || height <= 0 || popping || waitingPopup) return
        if (!roundRunning) {
            score = 0L
            combo = 1
            timeLeftSec = roundDurationSec
            topTargets.forEach { it.lit = false }
            roundRunning = true
            lastFrameMs = System.currentTimeMillis()
        }
        resetBallToPlunger()
        vx = -width * 0.002f
        vy = -height * (0.044f + Math.random().toFloat() * 0.006f)
        ballActive = true
        inShooterLane = true
        plungerCharge = 1f
        HarpaGameAudio.playSfx(context, "rocket_launch")
    }

    private fun triggerBalloonPop() {
        if (popping || waitingPopup) return
        popping = true
        popProgress = 0f
        popX = ballX
        popY = ballY
        ballActive = false
        roundRunning = false
        timeLeftSec = 0f
        popParticles.clear()
        val colors = intArrayOf(
            Color.parseColor("#F43F5E"),
            Color.parseColor("#FDE047"),
            Color.parseColor("#38BDF8"),
            Color.parseColor("#34D399"),
            Color.WHITE
        )
        for (i in 0 until 18) {
            val ang = (i.toFloat() / 18f) * (Math.PI.toFloat() * 2f) + (Math.random().toFloat() * 0.2f)
            val spd = 6f + Math.random().toFloat() * 14f
            popParticles.add(
                PopParticle(
                    x = popX,
                    y = popY,
                    vx = cos(ang) * spd,
                    vy = sin(ang) * spd,
                    color = colors[i % colors.size],
                    size = 7f + Math.random().toFloat() * 8f,
                    life = 1f
                )
            )
        }
        HarpaGameAudio.playSfx(context, "balloon_pop")
    }

    private fun awardPoints(amount: Long, x: Float, y: Float, color: Int) {
        val total = amount * combo.coerceAtMost(3)
        score += total
        onPointsEarned(total)
        if (score > highScore) {
            highScore = HarpaGamesStore.updatePinballHighScore(context, score)
        }
        if (floatingTexts.size < 16) {
            floatingTexts.add(FloatingText(x, y, "+$total", color))
        }
    }

    private fun stepPhysics() {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val targetLeft = if (leftFlipUp) -0.46f else 0.42f
        val targetRight = if (rightFlipUp) (Math.PI.toFloat() + 0.46f) else (Math.PI.toFloat() - 0.42f)
        leftAngle += (targetLeft - leftAngle) * 0.48f
        rightAngle += (targetRight - rightAngle) * 0.48f

        bumpers.forEach { if (it.pulse > 0f) it.pulse = (it.pulse - 0.08f).coerceAtLeast(0f) }
        timeOrbs.forEach { it.pulse += 0.14f }
        plungerCharge = (plungerCharge - 0.08f).coerceAtLeast(0f)

        val it = floatingTexts.iterator()
        while (it.hasNext()) {
            val ft = it.next()
            ft.y -= 2.4f
            ft.life -= 0.032f
            if (ft.life <= 0f) it.remove()
        }

        // Balloon-pop burst animation when timer expires
        if (popping) {
            popProgress += 0.038f
            val pit = popParticles.iterator()
            while (pit.hasNext()) {
                val p = pit.next()
                p.x += p.vx
                p.y += p.vy
                p.vy += 0.25f
                p.life -= 0.036f
                if (p.life <= 0f) pit.remove()
            }
            if (popProgress >= 1f) {
                popping = false
                waitingPopup = true
                onRoundFinished(score)
            }
            return
        }

        // Countdown 10-second round timer while actively playing
        val now = System.currentTimeMillis()
        val dt = if (lastFrameMs > 0L) ((now - lastFrameMs) / 1000f).coerceIn(0.008f, 0.08f) else 0.016f
        lastFrameMs = now
        if (roundRunning && !waitingPopup) {
            timeLeftSec = (timeLeftSec - dt).coerceAtLeast(0f)
            if (timeLeftSec <= 0f) {
                triggerBalloonPop()
                return
            }
        }

        if (!ballActive) return

        val gravity = h * 0.00068f
        vy += gravity
        vx *= 0.997f
        vy *= 0.997f

        ballX += vx
        ballY += vy

        val leftWall = w * 0.065f
        val rightOuter = w * 0.925f
        val laneDivider = w * 0.805f
        val topWall = h * 0.105f

        // Curved Space Cadet top arch deflection
        if (ballY < h * 0.24f && ballX > w * 0.72f && inShooterLane) {
            val archCx = w * 0.495f
            val archCy = h * 0.24f
            val archR = rightOuter - archCx
            val dx = ballX - archCx
            val dy = ballY - archCy
            val dist = hypot(dx, dy)
            if (dist + ballR > archR && dist > 1f) {
                val nx = dx / dist
                val ny = dy / dist
                ballX = archCx + nx * (archR - ballR)
                ballY = archCy + ny * (archR - ballR)
                val dot = vx * nx + vy * ny
                if (dot > 0f) {
                    vx -= 1.85f * dot * nx
                    vy -= 1.85f * dot * ny
                }
                if (ballX < laneDivider - ballR) {
                    inShooterLane = false
                }
            }
        }

        if (ballX < laneDivider - ballR * 1.1f && ballY < h * 0.25f) {
            inShooterLane = false
        }

        val effectiveRightWall = if (inShooterLane) rightOuter else laneDivider
        if (ballX - ballR < leftWall) {
            ballX = leftWall + ballR
            vx = kotlin.math.abs(vx) * 0.82f
        }
        if (ballX + ballR > effectiveRightWall) {
            ballX = effectiveRightWall - ballR
            vx = -kotlin.math.abs(vx) * 0.82f
        }
        if (!inShooterLane && ballX - ballR < laneDivider && ballX > laneDivider - ballR && ballY > h * 0.25f) {
            ballX = laneDivider - ballR
            vx = -kotlin.math.abs(vx) * 0.8f
        }
        if (ballY - ballR < topWall) {
            ballY = topWall + ballR
            vy = kotlin.math.abs(vy) * 0.82f
        }

        // Mission top target lights
        for (t in topTargets) {
            val tx = w * t.rx
            val ty = h * t.ry
            if (hypot(ballX - tx, ballY - ty) < ballR + w * 0.032f) {
                if (!t.lit) {
                    t.lit = true
                    awardPoints(300L, tx, ty, Color.parseColor("#FDE047"))
                    if (topTargets.all { target -> target.lit }) {
                        combo = (combo + 1).coerceAtMost(3)
                        topTargets.forEach { target -> target.lit = false }
                        awardPoints(1000L, w * 0.45f, h * 0.16f, Color.parseColor("#38BDF8"))
                    }
                }
                vy = kotlin.math.abs(vy).coerceAtLeast(6f)
            }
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
                val bounce = (w.coerceAtMost(h) * 0.022f).coerceAtLeast(12f)
                vx = nx * bounce
                vy = ny * bounce - 1.8f
                b.pulse = 1f
                HarpaGameAudio.playSfx(context, "bumper")
                awardPoints(b.reward, bx, by - br, b.color)
            }
        }

        // Extra time bonus orbs (+0.5s)
        val orbR = (w.coerceAtMost(h) * 0.044f).coerceAtLeast(22f)
        for (orb in timeOrbs) {
            val ox = w * orb.rx
            val oy = h * orb.ry
            if (hypot(ballX - ox, ballY - oy) < ballR + orbR) {
                timeLeftSec = (timeLeftSec + 0.5f).coerceAtMost(30.0f)
                HarpaGameAudio.playSfx(context, "bonus_time")
                if (floatingTexts.size < 16) {
                    floatingTexts.add(FloatingText(ox, oy - orbR, "+0.5d", Color.parseColor("#34D399")))
                }
                awardPoints(200L, ox, oy, Color.parseColor("#34D399"))
                val nextSpot = orbSpots.filter { (srx, sry) ->
                    hypot(srx - orb.rx, sry - orb.ry) > 0.12f
                }.randomOrNull() ?: orbSpots.random()
                orb.rx = nextSpot.first
                orb.ry = nextSpot.second
            }
        }

        // Slingshot walls (bottom left & right above flippers)
        collideSlingshot(w * 0.14f, h * 0.56f, w * 0.21f, h * 0.72f, 1f)
        collideSlingshot(w * 0.74f, h * 0.56f, w * 0.67f, h * 0.72f, -1f)

        // Flippers
        val flipY = h * 0.785f
        val flipLen = w * 0.215f
        collideFlipper(w * 0.195f, flipY, flipLen, leftAngle, leftFlipUp)
        collideFlipper(w * 0.685f, flipY, flipLen, rightAngle, rightFlipUp)

        // Drain: if time still remains, auto-relaunch smoothly into plunger so round continues until timer expires
        if (ballY - ballR > h * 0.89f) {
            combo = 1
            if (roundRunning && timeLeftSec > 0f) {
                resetBallToPlunger()
            } else {
                triggerBalloonPop()
            }
        }
    }

    private fun collideSlingshot(x1: Float, y1: Float, x2: Float, y2: Float, kickDirX: Float) {
        val dx = x2 - x1
        val dy = y2 - y1
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1f) return
        val t = (((ballX - x1) * dx + (ballY - y1) * dy) / lenSq).coerceIn(0f, 1f)
        val cx = x1 + t * dx
        val cy = y1 + t * dy
        val dist = hypot(ballX - cx, ballY - cy)
        val hitDist = ballR + 10f
        if (dist < hitDist && dist > 0.001f) {
            val nx = (ballX - cx) / dist
            val ny = (ballY - cy) / dist
            ballX = cx + nx * (hitDist + 1f)
            ballY = cy + ny * (hitDist + 1f)
            vx = kickDirX * 11f + nx * 5f
            vy = -height * 0.017f
            awardPoints(250L, cx, cy, Color.parseColor("#38BDF8"))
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
        val hitDist = ballR + 12f
        if (dist < hitDist && dist > 0.001f) {
            val nx = (ballX - cx) / dist
            val ny = (ballY - cy) / dist
            ballX = cx + nx * (hitDist + 1f)
            ballY = cy + ny * (hitDist + 1f)
            val kick = if (isUp) -height * 0.029f else -height * 0.014f
            vx += nx * 7.5f
            vy = kick.coerceAtMost(vy * -0.78f - 4f)
            awardPoints(150L, cx, cy - 18f, accentColor)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // Deep Space Cadet gradient backdrop
        canvas.drawRect(0f, 0f, w, h, bgPaint)

        // Subtle starfield
        for (s in stars) {
            starPaint.alpha = s.alpha
            canvas.drawCircle(s.rx * w, s.ry * h, s.size, starPaint)
        }

        // Top HUD Strip (classic LCD look with live 10s countdown timer)
        val hudRect = RectF(w * 0.04f, h * 0.015f, w * 0.96f, h * 0.090f)
        btnPaint.color = Color.parseColor("#0B1120")
        canvas.drawRoundRect(hudRect, 14f, 14f, btnPaint)
        val timerColor = when {
            timeLeftSec <= 3.0f -> Color.parseColor("#F43F5E")
            timeLeftSec <= 6.0f -> Color.parseColor("#FBBF24")
            else -> Color.parseColor("#34D399")
        }
        railPaint.strokeWidth = 3f
        railPaint.color = if (roundRunning && timeLeftSec <= 3.0f) timerColor else Color.parseColor("#38BDF8")
        canvas.drawRoundRect(hudRect, 14f, 14f, railPaint)

        textPaint.textSize = (w * 0.039f).coerceIn(22f, 42f)
        textPaint.color = Color.parseColor("#38BDF8")
        val timeText = String.format(java.util.Locale.US, "%.1fd", timeLeftSec)
        canvas.drawText(
            "SKOR ${HarpaGamesStore.formatNumber(score)}   •   x$combo   •   ⏱ $timeText",
            w / 2f,
            hudRect.centerY() - 2f,
            textPaint
        )
        // Thin glowing countdown progress bar inside HUD
        val barLeft = hudRect.left + 20f
        val barRight = hudRect.right - 20f
        val barTop = hudRect.bottom - 14f
        val barBot = hudRect.bottom - 7f
        btnPaint.color = Color.parseColor("#1E293B")
        canvas.drawRoundRect(RectF(barLeft, barTop, barRight, barBot), 4f, 4f, btnPaint)
        val barFrac = (timeLeftSec / roundDurationSec).coerceIn(0f, 1f)
        btnPaint.color = timerColor
        canvas.drawRoundRect(RectF(barLeft, barTop, barLeft + (barRight - barLeft) * barFrac, barBot), 4f, 4f, btnPaint)

        subPaint.textSize = (w * 0.025f).coerceIn(14f, 24f)
        subPaint.color = Color.parseColor("#94A3B8")
        canvas.drawText("REKOR: ${HarpaGamesStore.formatNumber(highScore)} hpoint", w / 2f, barTop - 4f, subPaint)

        // 3D Playfield surface with metallic bevel frame
        val tableRect = RectF(w * 0.055f, h * 0.10f, w * 0.935f, h * 0.885f)
        tablePaint.shader = RadialGradient(
            w * 0.45f, h * 0.34f, w * 0.65f,
            intArrayOf(Color.parseColor("#1E1B4B"), Color.parseColor("#0F172A"), Color.parseColor("#060A18")),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawRoundRect(tableRect, 36f, 36f, tablePaint)
        tablePaint.shader = null

        // Outer metallic rail glow
        railPaint.strokeWidth = 10f
        railPaint.color = Color.parseColor("#334155")
        canvas.drawRoundRect(tableRect, 36f, 36f, railPaint)
        railPaint.strokeWidth = 3f
        railPaint.color = Color.parseColor("#60A5FA")
        canvas.drawRoundRect(tableRect, 36f, 36f, railPaint)

        // Subtle Space Cadet deck chevron arrows
        slingshotPaint.color = Color.argb(42, 56, 189, 248)
        for (i in 0..2) {
            val cy = h * (0.52f + i * 0.06f)
            tmpPath.reset()
            tmpPath.moveTo(w * 0.44f, cy - 16f)
            tmpPath.lineTo(w * 0.38f, cy + 12f)
            tmpPath.lineTo(w * 0.50f, cy + 12f)
            tmpPath.close()
            canvas.drawPath(tmpPath, slingshotPaint)
        }

        // Shooter lane divider
        railPaint.strokeWidth = 7f
        railPaint.color = Color.parseColor("#475569")
        canvas.drawLine(w * 0.805f, h * 0.27f, w * 0.805f, h * 0.875f, railPaint)
        railPaint.strokeWidth = 2.5f
        railPaint.color = Color.parseColor("#94A3B8")
        canvas.drawLine(w * 0.805f, h * 0.27f, w * 0.805f, h * 0.875f, railPaint)

        // Shooter lane plunger spring
        val springTop = h * (0.76f + plungerCharge * 0.06f)
        railPaint.strokeWidth = 4f
        railPaint.color = Color.parseColor("#F59E0B")
        canvas.drawLine(w * 0.865f, springTop, w * 0.865f, h * 0.87f, railPaint)
        for (c in 0..4) {
            val sy = springTop + (h * 0.87f - springTop) * (c / 5f)
            canvas.drawLine(w * 0.84f, sy, w * 0.89f, sy, railPaint)
        }

        // Top Mission Target Lights
        for (t in topTargets) {
            val tx = w * t.rx
            val ty = h * t.ry
            val tr = w * 0.028f
            bumperPaint.shader = null
            bumperPaint.color = if (t.lit) Color.parseColor("#FDE047") else Color.parseColor("#1E293B")
            canvas.drawCircle(tx, ty, tr, bumperPaint)
            railPaint.strokeWidth = 3f
            railPaint.color = if (t.lit) Color.WHITE else Color.parseColor("#38BDF8")
            canvas.drawCircle(tx, ty, tr, railPaint)
        }

        // 3D Shaded Bumpers with simple icons
        for (b in bumpers) {
            val bx = w * b.rx
            val by = h * b.ry
            val br = w.coerceAtMost(h) * b.rFrac * (1f + b.pulse * 0.20f)
            // Soft outer neon halo
            bumperPaint.shader = null
            bumperPaint.color = b.color
            bumperPaint.alpha = if (b.pulse > 0f) 115 else 55
            canvas.drawCircle(bx, by, br * 1.38f, bumperPaint)
            // Base shadow
            bumperPaint.alpha = 180
            bumperPaint.color = Color.BLACK
            canvas.drawCircle(bx + 4f, by + 6f, br, bumperPaint)
            // 3D Metallic Dome gradient
            bumperPaint.alpha = 255
            bumperPaint.shader = RadialGradient(
                bx - br * 0.3f, by - br * 0.3f, br * 1.2f,
                intArrayOf(Color.WHITE, b.color, Color.parseColor("#0F172A")),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(bx, by, br, bumperPaint)
            bumperPaint.shader = null
            // Chrome rim
            railPaint.strokeWidth = 4f
            railPaint.color = if (b.pulse > 0f) Color.WHITE else Color.parseColor("#E2E8F0")
            canvas.drawCircle(bx, by, br, railPaint)
            // Simple icon inside bumper
            textPaint.color = Color.WHITE
            textPaint.textSize = br * 0.85f
            canvas.drawText(b.glyph, bx, by + br * 0.30f, textPaint)
        }

        // Left & Right 3D Slingshot Triangles
        drawSlingshot(canvas, w * 0.14f, h * 0.56f, w * 0.21f, h * 0.72f, w * 0.105f, h * 0.70f)
        drawSlingshot(canvas, w * 0.74f, h * 0.56f, w * 0.67f, h * 0.72f, w * 0.775f, h * 0.70f)

        // 3D Metallic Flippers
        val flipY = h * 0.785f
        val flipLen = w * 0.215f
        drawFlipper(canvas, w * 0.195f, flipY, flipLen, leftAngle)
        drawFlipper(canvas, w * 0.685f, flipY, flipLen, rightAngle)

        // Glowing "+0.5d" Extra Time Bonus Orbs
        val orbR = (w.coerceAtMost(h) * 0.044f).coerceAtLeast(22f)
        for (orb in timeOrbs) {
            val ox = w * orb.rx
            val oy = h * orb.ry
            val glowR = orbR * (1.22f + 0.14f * sin(orb.pulse))
            bumperPaint.shader = null
            bumperPaint.color = Color.parseColor("#10B981")
            bumperPaint.alpha = 85
            canvas.drawCircle(ox, oy, glowR, bumperPaint)
            bumperPaint.alpha = 255
            bumperPaint.color = Color.parseColor("#065F46")
            canvas.drawCircle(ox, oy, orbR, bumperPaint)
            railPaint.strokeWidth = 3.5f
            railPaint.color = Color.parseColor("#6EE7B7")
            canvas.drawCircle(ox, oy, orbR, railPaint)
            textPaint.color = Color.WHITE
            textPaint.textSize = orbR * 0.62f
            canvas.drawText("+0.5d", ox, oy + orbR * 0.22f, textPaint)
        }

        // 3D Chrome Pinball OR Balloon-Pop Burst Animation
        if (popping) {
            val burstR = ballR * (1.5f + popProgress * 5.2f)
            railPaint.strokeWidth = (10f * (1f - popProgress)).coerceAtLeast(1.5f)
            railPaint.color = Color.argb(
                ((1f - popProgress) * 255).toInt().coerceIn(0, 255),
                244, 63, 94
            )
            canvas.drawCircle(popX, popY, burstR, railPaint)
            for (p in popParticles) {
                bumperPaint.shader = null
                bumperPaint.color = Color.argb(
                    (p.life * 255).toInt().coerceIn(0, 255),
                    Color.red(p.color), Color.green(p.color), Color.blue(p.color)
                )
                canvas.drawCircle(p.x, p.y, p.size * p.life, bumperPaint)
            }
            textPaint.color = Color.parseColor("#FDE047")
            textPaint.textSize = (w * 0.068f).coerceIn(32f, 58f)
            canvas.drawText("💥 POP!", popX, popY - burstR * 0.5f, textPaint)
        } else if (!waitingPopup) {
            ballPaint.shader = RadialGradient(
                ballX - ballR * 0.35f, ballY - ballR * 0.35f, ballR * 1.2f,
                intArrayOf(Color.WHITE, Color.parseColor("#CBD5E1"), Color.parseColor("#334155")),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawCircle(ballX, ballY, ballR, ballPaint)
            ballPaint.shader = null
        }

        // Floating "+500" / "+0.5d" score popups
        for (ft in floatingTexts) {
            textPaint.textSize = (w * 0.042f).coerceIn(22f, 40f)
            textPaint.color = Color.argb(
                (ft.life * 255).toInt().coerceIn(0, 255),
                Color.red(ft.color), Color.green(ft.color), Color.blue(ft.color)
            )
            canvas.drawText(ft.text, ft.x, ft.y, textPaint)
        }

        // Bottom launch button or simple flipper hint
        if (!ballActive && !popping && !waitingPopup) {
            val btnRect = RectF(w * 0.16f, h * 0.902f, w * 0.84f, h * 0.978f)
            btnPaint.color = accentColor
            canvas.drawRoundRect(btnRect, 24f, 24f, btnPaint)
            railPaint.strokeWidth = 3f
            railPaint.color = Color.WHITE
            canvas.drawRoundRect(btnRect, 24f, 24f, railPaint)
            textPaint.color = Color.WHITE
            textPaint.textSize = (w * 0.044f).coerceIn(24f, 46f)
            canvas.drawText(
                if (roundRunning) "🚀 LUNCURKAN LAGI (${String.format(java.util.Locale.US, "%.1fd", timeLeftSec)})" else "🚀 MULAI 10 DETIK (+hpoint)",
                w / 2f,
                btnRect.centerY() + textPaint.textSize * 0.34f,
                textPaint
            )
        } else {
            subPaint.textSize = (w * 0.032f).coerceIn(17f, 32f)
            subPaint.color = Color.parseColor("#CBD5E1")
            canvas.drawText("◀ Tahan Kiri: Flipper   •   Ambil bola +0.5d   •   Kanan ▶", w / 2f, h * 0.95f, subPaint)
        }
    }

    private fun drawSlingshot(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
        tmpPath.reset()
        tmpPath.moveTo(x1, y1)
        tmpPath.lineTo(x2, y2)
        tmpPath.lineTo(x3, y3)
        tmpPath.close()
        slingshotPaint.color = Color.parseColor("#1E293B")
        canvas.drawPath(tmpPath, slingshotPaint)
        railPaint.strokeWidth = 5f
        railPaint.color = Color.parseColor("#38BDF8")
        canvas.drawPath(tmpPath, railPaint)
    }

    private fun drawFlipper(canvas: Canvas, px: Float, py: Float, len: Float, angle: Float) {
        val ex = px + cos(angle) * len
        val ey = py + sin(angle) * len
        // Shadow
        flipperPaint.strokeWidth = 26f
        flipperPaint.color = Color.argb(120, 0, 0, 0)
        canvas.drawLine(px, py + 6f, ex, ey + 6f, flipperPaint)
        // Chrome body
        flipperPaint.strokeWidth = 22f
        flipperPaint.color = Color.parseColor("#E2E8F0")
        canvas.drawLine(px, py, ex, ey, flipperPaint)
        // Accent core strip
        flipperPaint.strokeWidth = 10f
        flipperPaint.color = accentColor
        canvas.drawLine(px, py, ex, ey, flipperPaint)
        // Pivot cap
        bumperPaint.shader = null
        bumperPaint.color = Color.parseColor("#0F172A")
        canvas.drawCircle(px, py, 13f, bumperPaint)
        bumperPaint.color = Color.WHITE
        canvas.drawCircle(px, py, 6f, bumperPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.toFloat().coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_MOVE -> {
                if (waitingPopup || popping) return true
                if (!ballActive && event.actionMasked == MotionEvent.ACTION_DOWN && event.y >= height * 0.86f) {
                    launchBall()
                    return true
                }
                val prevL = leftFlipUp
                val prevR = rightFlipUp
                leftFlipUp = false
                rightFlipUp = false
                for (i in 0 until event.pointerCount) {
                    if (event.getX(i) < w / 2f) leftFlipUp = true else rightFlipUp = true
                }
                if ((leftFlipUp && !prevL) || (rightFlipUp && !prevR)) {
                    HarpaGameAudio.playSfx(context, "flipper")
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
