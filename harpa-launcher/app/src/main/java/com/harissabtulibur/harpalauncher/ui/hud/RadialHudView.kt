package com.harissabtulibur.harpalauncher.ui.hud

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.AttributeSet
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

class RadialHudView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    data class HudWedge(
        val id: String,
        val label: String,
        val subtitle: String,
        val accentColor: Int
    )

    private val defaultHomeWedges = listOf(
        HudWedge("settings", "Pengaturan", "Setelan Launcher", Color.parseColor("#38BDF8")),
        HudWedge("widgets", "Widget", "Daftar Widget", Color.parseColor("#A78BFA")),
        HudWedge("search", "Search", "Cari Cepat", Color.parseColor("#34D399")),
        HudWedge("my_apps", "My Apps", "Grid Popup", Color.parseColor("#FBBF24")),
        HudWedge("harpa_manager", "Harpa Mngr", "File Explorer", Color.parseColor("#60A5FA")),
        HudWedge("quick_notes", "Notes", "Quick Notes", Color.parseColor("#2DD4BF")),
        HudWedge("harpa_viewer", "Viewer", "File Terakhir", Color.parseColor("#F472B6")),
        HudWedge("quick_actions", "Actions", "Tahan 0.7d → Aksi", Color.parseColor("#FB923C"))
    )

    private var wedges: List<HudWedge> = defaultHomeWedges
    private var centerTitle: String = "HUD MENU"
    private var centerSubtitle: String = "Pilih Opsi"

    private var selectedIndex: Int = -1
    private var isInCenter: Boolean = false
    private var anchorX: Float = -1f
    private var anchorY: Float = -1f
    private var openedByLongPress: Boolean = false
    private var downOutsideWheel: Boolean = false
    private var hudSizePercent: Int = 100
    private var hudColorMode: String = "random"
    private var accentColorInt: Int = Color.parseColor("#3B82F6")
    private var themeOutlineColorInt: Int = Color.parseColor("#3B82F6")

    // Nested 700ms hover-to-switch state (Actions -> System -> Center to Home)
    var enableNestedHold: Boolean = false
    var allowCenterHoldBack: Boolean = false
    var holdTriggerWedgeIds: Set<String> = setOf("quick_actions", "hud_system")

    var onWedgeSelected: ((HudWedge) -> Unit)? = null
    var onWedgeHoldTriggered: ((HudWedge) -> Unit)? = null
    var onCenterHoldTriggered: (() -> Unit)? = null
    var onDismissRequested: (() -> Unit)? = null
    var onBoundsComputed: ((cx: Float, cy: Float, outerRadius: Float) -> Unit)? = null

    private val holdHandler = Handler(Looper.getMainLooper())
    private var holdTargetKey: String? = null // "center" or wedge.id
    private var holdStartMs: Long = 0L
    private var holdProgress: Float = 0f

    private val holdTickRunnable = object : Runnable {
        override fun run() {
            val key = holdTargetKey ?: return
            val requiredMs = if (key == "center") CENTER_HOLD_BACK_MS else HOLD_SWITCH_MS
            val elapsed = SystemClock.uptimeMillis() - holdStartMs
            holdProgress = (elapsed.toFloat() / requiredMs).coerceIn(0f, 1f)
            invalidate()
            if (elapsed >= requiredMs) {
                holdTargetKey = null
                holdProgress = 0f
                performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                if (key == "center") {
                    onCenterHoldTriggered?.invoke()
                } else {
                    val wedge = wedges.firstOrNull { it.id == key }
                    if (wedge != null) {
                        onWedgeHoldTriggered?.invoke(wedge)
                    }
                }
                invalidate()
            } else {
                holdHandler.postDelayed(this, 30L)
            }
        }
    }

    private var lastReportedCx: Float = -1f
    private var lastReportedCy: Float = -1f
    private var lastReportedRadius: Float = -1f

    private val bgDimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#BB070B14")
        style = Paint.Style.FILL
    }
    private val wedgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.parseColor("#44FFFFFF")
    }
    private val activeRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f
    }
    private val holdArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 8f
        strokeCap = Paint.Cap.ROUND
        color = Color.parseColor("#FDE047")
    }
    private val centerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F0111827")
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val subLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        textSize = sp(9.5f)
        textAlign = Paint.Align.CENTER
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
    }

    private val outerRect = RectF()
    private val centerRect = RectF()
    private var cx = 0f
    private var cy = 0f
    private var outerRadius = 0f
    private var innerRadius = 0f

    fun resetToHomeWedges() {
        cancelHoldTimer()
        wedges = defaultHomeWedges
        centerTitle = "HUD MENU"
        centerSubtitle = "Pilih Opsi"
        selectedIndex = -1
        isInCenter = false
        allowCenterHoldBack = false
        lastReportedCx = -1f
        invalidate()
    }

    fun setCustomWedges(
        customWedges: List<HudWedge>,
        title: String,
        subtitle: String
    ) {
        cancelHoldTimer()
        wedges = customWedges.ifEmpty { defaultHomeWedges }
        centerTitle = if (title.length > 12) title.take(11) + "…" else title
        centerSubtitle = if (subtitle.length > 16) subtitle.take(15) + "…" else subtitle
        selectedIndex = -1
        lastReportedCx = -1f
        invalidate()
    }

    fun setAnchorPoint(x: Float, y: Float) {
        anchorX = x
        anchorY = y
        selectedIndex = -1
        isInCenter = false
        cancelHoldTimer()
        lastReportedCx = -1f
        invalidate()
    }

    fun setHudAppearance(sizePercent: Int, colorMode: String, accentColor: Int) {
        val nextSize = sizePercent.coerceIn(70, 130)
        val nextMode = if (colorMode == "accent") "accent" else "random"
        if (hudSizePercent != nextSize || hudColorMode != nextMode || accentColorInt != accentColor) {
            hudSizePercent = nextSize
            hudColorMode = nextMode
            accentColorInt = accentColor
            lastReportedCx = -1f
            invalidate()
        }
    }

    fun setThemeOutlineColor(outlineColor: Int) {
        if (themeOutlineColorInt != outlineColor) {
            themeOutlineColorInt = outlineColor
            invalidate()
        }
    }

    fun setOpenedByLongPress(active: Boolean) {
        openedByLongPress = active
        downOutsideWheel = false
    }

    fun clearSelection() {
        cancelHoldTimer()
        if (selectedIndex != -1 || isInCenter) {
            selectedIndex = -1
            isInCenter = false
            invalidate()
        }
    }

    fun cancelHoldTimer() {
        holdTargetKey = null
        holdProgress = 0f
        holdHandler.removeCallbacks(holdTickRunnable)
    }

    private fun updateHoverTarget(localX: Float, localY: Float) {
        val nextIndex = hitTestWedge(localX, localY)
        val nowInCenter = isPointInCenter(localX, localY)

        if (nextIndex != selectedIndex || nowInCenter != isInCenter) {
            selectedIndex = nextIndex
            isInCenter = nowInCenter
            if (nextIndex >= 0) {
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
            invalidate()
        }

        if (!enableNestedHold) {
            cancelHoldTimer()
            return
        }

        val desiredKey: String? = when {
            nextIndex >= 0 && wedges[nextIndex].id in holdTriggerWedgeIds -> wedges[nextIndex].id
            nowInCenter && allowCenterHoldBack -> "center"
            else -> null
        }

        if (desiredKey != holdTargetKey) {
            holdHandler.removeCallbacks(holdTickRunnable)
            holdTargetKey = desiredKey
            holdProgress = 0f
            if (desiredKey != null) {
                holdStartMs = SystemClock.uptimeMillis()
                holdHandler.postDelayed(holdTickRunnable, 30L)
            }
            invalidate()
        }
    }

    /**
     * Handles ongoing touch events forwarded from MainActivity.dispatchTouchEvent
     * so long-press -> immediately slide -> hold 700ms switches submenus seamlessly
     * and lift finger executes selected wedge OR dismisses HUD if nothing is selected.
     */
    fun handleForwardedTouch(rawX: Float, rawY: Float, actionMasked: Int): Boolean {
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        val localX = rawX - loc[0]
        val localY = rawY - loc[1]

        when (actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val nextIndex = hitTestWedge(localX, localY)
                downOutsideWheel = nextIndex < 0 && !isPointInCenter(localX, localY)
                updateHoverTarget(localX, localY)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                updateHoverTarget(localX, localY)
                return true
            }

            MotionEvent.ACTION_UP -> {
                val hit = hitTestWedge(localX, localY)
                cancelHoldTimer()
                openedByLongPress = false
                downOutsideWheel = false
                selectedIndex = -1
                isInCenter = false
                if (hit >= 0) {
                    onWedgeSelected?.invoke(wedges[hit])
                } else {
                    onDismissRequested?.invoke()
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelHoldTimer()
                openedByLongPress = false
                downOutsideWheel = false
                selectedIndex = -1
                isInCenter = false
                invalidate()
                onDismissRequested?.invoke()
                return true
            }
        }
        return false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgDimPaint)

        val scale = (hudSizePercent.coerceIn(70, 130) / 100f)
        val densityBoost = if (wedges.size > 10) 1.12f else 1.0f
        val maxSafeRadius = (min(width, height) * 0.46f).coerceAtLeast(1f)
        outerRadius = (min(width, height) * 0.34f * scale * densityBoost).coerceAtMost(maxSafeRadius)
        innerRadius = outerRadius * if (wedges.size > 10) 0.36f else 0.42f

        val pad = dp(18f)
        val minCx = (paddingLeft + outerRadius + pad).coerceAtMost(width / 2f)
        val maxCx = (width - paddingRight - outerRadius - pad).coerceAtLeast(width / 2f)
        val minCy = (paddingTop + outerRadius + pad).coerceAtMost(height / 2f)
        val maxCy = (height - paddingBottom - outerRadius - dp(38f)).coerceAtLeast(height / 2f)

        cx = if (anchorX >= 0f) anchorX.coerceIn(minCx, maxCx) else width / 2f
        cy = if (anchorY >= 0f) anchorY.coerceIn(minCy, maxCy) else height / 2f

        if (cx != lastReportedCx || cy != lastReportedCy || outerRadius != lastReportedRadius) {
            lastReportedCx = cx
            lastReportedCy = cy
            lastReportedRadius = outerRadius
            onBoundsComputed?.invoke(cx, cy, outerRadius)
        }

        outerRect.set(cx - outerRadius, cy - outerRadius, cx + outerRadius, cy + outerRadius)
        centerRect.set(cx - innerRadius, cy - innerRadius, cx + innerRadius, cy + innerRadius)

        val sweep = 360f / wedges.size
        val startOffset = -90f - sweep / 2f

        wedges.forEachIndexed { index, wedge ->
            val startAngle = startOffset + index * sweep
            val isSelected = index == selectedIndex
            val effectiveAccent = if (hudColorMode == "accent") accentColorInt else wedge.accentColor
            wedgePaint.color = if (isSelected) {
                Color.argb(
                    238,
                    Color.red(effectiveAccent),
                    Color.green(effectiveAccent),
                    Color.blue(effectiveAccent)
                )
            } else if (hudColorMode == "accent") {
                Color.argb(
                    168,
                    Color.red(effectiveAccent) / 3,
                    Color.green(effectiveAccent) / 3,
                    Color.blue(effectiveAccent) / 3
                )
            } else {
                Color.parseColor("#CC1E293B")
            }

            canvas.drawArc(outerRect, startAngle, sweep - 2f, true, wedgePaint)
            strokePaint.color = if (isSelected) {
                Color.argb(255, Color.red(themeOutlineColorInt), Color.green(themeOutlineColorInt), Color.blue(themeOutlineColorInt))
            } else {
                Color.argb(190, Color.red(themeOutlineColorInt), Color.green(themeOutlineColorInt), Color.blue(themeOutlineColorInt))
            }
            canvas.drawArc(outerRect, startAngle, sweep - 2f, true, strokePaint)

            if (isSelected) {
                activeRingPaint.color = themeOutlineColorInt
                canvas.drawArc(outerRect, startAngle, sweep - 2f, false, activeRingPaint)
            }

            // 700ms hold progress arc on submenu-triggering wedges
            if (holdTargetKey == wedge.id && holdProgress > 0f) {
                canvas.drawArc(outerRect, startAngle, (sweep - 2f) * holdProgress, false, holdArcPaint)
            }

            val midRad = Math.toRadians((startAngle + sweep / 2f).toDouble())
            val textR = (outerRadius + innerRadius) * if (wedges.size > 10) 0.56f else 0.54f
            val tx = cx + (cos(midRad) * textR).toFloat()
            val ty = cy + (sin(midRad) * textR).toFloat() + sp(3.5f)
            labelPaint.textSize = when {
                wedges.size >= 12 -> sp(8.5f)
                wedges.size >= 10 -> sp(9.5f)
                else -> sp(11f)
            }
            labelPaint.color = if (isSelected) Color.parseColor("#0B0F17") else Color.WHITE
            canvas.drawText(wedge.label, tx, ty, labelPaint)
        }
        labelPaint.textSize = sp(11f)

        // Inner hub
        strokePaint.color = if (isInCenter && allowCenterHoldBack) {
            Color.parseColor("#FDE047")
        } else {
            Color.argb(
                220,
                Color.red(themeOutlineColorInt),
                Color.green(themeOutlineColorInt),
                Color.blue(themeOutlineColorInt)
            )
        }
        canvas.drawCircle(cx, cy, innerRadius, centerFillPaint)
        canvas.drawCircle(cx, cy, innerRadius, strokePaint)

        // 700ms hold-back progress ring on center circle
        if (holdTargetKey == "center" && holdProgress > 0f) {
            canvas.drawArc(centerRect, -90f, 360f * holdProgress, false, holdArcPaint)
        }

        val current = wedges.getOrNull(selectedIndex)
        labelPaint.color = Color.WHITE
        if (current != null) {
            canvas.drawText(current.label, cx, cy - dp(3f), labelPaint)
            canvas.drawText(current.subtitle, cx, cy + dp(13f), subLabelPaint)
        } else if (isInCenter && allowCenterHoldBack) {
            canvas.drawText("KEMBALI", cx, cy - dp(3f), labelPaint)
            canvas.drawText("Tahan 1d → Home", cx, cy + dp(13f), subLabelPaint)
        } else {
            canvas.drawText(centerTitle, cx, cy - dp(3f), labelPaint)
            canvas.drawText(centerSubtitle, cx, cy + dp(13f), subLabelPaint)
        }

        val hintY = if (cy >= height / 2f) {
            (cy + outerRadius + dp(20f)).coerceAtMost(height - paddingBottom - dp(10f))
        } else {
            (cy - outerRadius - dp(12f)).coerceAtLeast(paddingTop + dp(18f))
        }
        val hintText = if (allowCenterHoldBack) {
            "Tahan tengah 1d untuk kembali • Lepas di luar untuk tutup"
        } else {
            "Tahan Actions 0.7d • Lepas di opsi/slider • Lepas di luar untuk tutup"
        }
        canvas.drawText(hintText, width / 2f, hintY, hintPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val nextIndex = hitTestWedge(event.x, event.y)
                downOutsideWheel = nextIndex < 0 && !isPointInCenter(event.x, event.y)
                updateHoverTarget(event.x, event.y)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                updateHoverTarget(event.x, event.y)
                return true
            }

            MotionEvent.ACTION_UP -> {
                val hit = hitTestWedge(event.x, event.y)
                cancelHoldTimer()
                downOutsideWheel = false
                selectedIndex = -1
                isInCenter = false
                if (hit >= 0) {
                    onWedgeSelected?.invoke(wedges[hit])
                } else {
                    onDismissRequested?.invoke()
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelHoldTimer()
                downOutsideWheel = false
                selectedIndex = -1
                isInCenter = false
                invalidate()
                onDismissRequested?.invoke()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDetachedFromWindow() {
        cancelHoldTimer()
        super.onDetachedFromWindow()
    }

    private fun isPointInCenter(x: Float, y: Float): Boolean {
        return hypot(x - cx, y - cy) < innerRadius * 0.92f
    }

    private fun hitTestWedge(x: Float, y: Float): Int {
        val dist = hypot(x - cx, y - cy)
        if (dist < innerRadius * 0.9f || dist > outerRadius * 1.22f) return -1
        var deg = (atan2((y - cy).toDouble(), (x - cx).toDouble()) * 180.0 / PI).toFloat()
        val sweep = 360f / wedges.size
        val startOffset = -90f - sweep / 2f
        deg -= startOffset
        while (deg < 0f) deg += 360f
        while (deg >= 360f) deg -= 360f
        return (deg / sweep).toInt().coerceIn(0, wedges.lastIndex)
    }

    private fun dp(v: Float): Float = v * resources.displayMetrics.density
    private fun sp(v: Float): Float = v * resources.displayMetrics.scaledDensity

    companion object {
        private const val HOLD_SWITCH_MS = 700L
        private const val CENTER_HOLD_BACK_MS = 1000L
    }
}
