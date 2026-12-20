package com.harissabtulibur.harislauncher.ui.hud

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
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

    private val wedges = listOf(
        HudWedge("settings", "Pengaturan", "Setelan Launcher", Color.parseColor("#38BDF8")),
        HudWedge("widgets", "Widget", "Daftar Widget", Color.parseColor("#A78BFA")),
        HudWedge("search", "Search", "Cari Cepat", Color.parseColor("#34D399")),
        HudWedge("my_apps", "My Apps", "Grid Popup", Color.parseColor("#FBBF24")),
        HudWedge("wallpaper", "Wallpaper", "Ganti Latar", Color.parseColor("#F472B6")),
        HudWedge("quick_actions", "Actions", "Aksi Cepat", Color.parseColor("#FB923C"))
    )

    private var selectedIndex: Int = -1
    private var anchorX: Float = -1f
    private var anchorY: Float = -1f
    var onWedgeSelected: ((HudWedge) -> Unit)? = null
    var onDismissRequested: (() -> Unit)? = null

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
    private val centerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F0111827")
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = sp(11.5f)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val subLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        textSize = sp(10f)
        textAlign = Paint.Align.CENTER
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
    }

    private val outerRect = RectF()
    private var cx = 0f
    private var cy = 0f
    private var outerRadius = 0f
    private var innerRadius = 0f

    fun setAnchorPoint(x: Float, y: Float) {
        anchorX = x
        anchorY = y
        selectedIndex = -1
        invalidate()
    }

    /**
     * Handles ongoing touch events forwarded from MainActivity.dispatchTouchEvent
     * so long-press -> immediately slide -> lift finger selects a wedge without re-tapping!
     */
    fun handleForwardedTouch(rawX: Float, rawY: Float, actionMasked: Int): Boolean {
        val loc = IntArray(2)
        getLocationOnScreen(loc)
        val localX = rawX - loc[0]
        val localY = rawY - loc[1]

        when (actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val nextIndex = hitTestWedge(localX, localY)
                if (nextIndex != selectedIndex) {
                    selectedIndex = nextIndex
                    if (nextIndex >= 0) {
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                val hit = hitTestWedge(localX, localY)
                if (hit >= 0) {
                    onWedgeSelected?.invoke(wedges[hit])
                } else {
                    onDismissRequested?.invoke()
                }
                selectedIndex = -1
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                selectedIndex = -1
                onDismissRequested?.invoke()
                invalidate()
                return true
            }
        }
        return false
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgDimPaint)

        outerRadius = min(width, height) * 0.34f
        innerRadius = outerRadius * 0.42f

        val pad = dp(18f)
        val minCx = (paddingLeft + outerRadius + pad).coerceAtMost(width / 2f)
        val maxCx = (width - paddingRight - outerRadius - pad).coerceAtLeast(width / 2f)
        val minCy = (paddingTop + outerRadius + pad).coerceAtMost(height / 2f)
        val maxCy = (height - paddingBottom - outerRadius - dp(38f)).coerceAtLeast(height / 2f)

        cx = if (anchorX >= 0f) anchorX.coerceIn(minCx, maxCx) else width / 2f
        cy = if (anchorY >= 0f) anchorY.coerceIn(minCy, maxCy) else height / 2f

        outerRect.set(cx - outerRadius, cy - outerRadius, cx + outerRadius, cy + outerRadius)

        val sweep = 360f / wedges.size
        val startOffset = -90f - sweep / 2f

        wedges.forEachIndexed { index, wedge ->
            val startAngle = startOffset + index * sweep
            val isSelected = index == selectedIndex
            wedgePaint.color = if (isSelected) {
                Color.argb(
                    238,
                    Color.red(wedge.accentColor),
                    Color.green(wedge.accentColor),
                    Color.blue(wedge.accentColor)
                )
            } else {
                Color.parseColor("#CC1E293B")
            }

            canvas.drawArc(outerRect, startAngle, sweep - 2f, true, wedgePaint)
            canvas.drawArc(outerRect, startAngle, sweep - 2f, true, strokePaint)

            if (isSelected) {
                activeRingPaint.color = wedge.accentColor
                canvas.drawArc(outerRect, startAngle, sweep - 2f, false, activeRingPaint)
            }

            val midRad = Math.toRadians((startAngle + sweep / 2f).toDouble())
            val textR = (outerRadius + innerRadius) * 0.52f
            val tx = cx + (cos(midRad) * textR).toFloat()
            val ty = cy + (sin(midRad) * textR).toFloat() + sp(4f)
            labelPaint.color = if (isSelected) Color.parseColor("#0B0F17") else Color.WHITE
            canvas.drawText(wedge.label, tx, ty, labelPaint)
        }

        // Inner hub
        canvas.drawCircle(cx, cy, innerRadius, centerFillPaint)
        canvas.drawCircle(cx, cy, innerRadius, strokePaint)

        val current = wedges.getOrNull(selectedIndex)
        labelPaint.color = Color.WHITE
        if (current != null) {
            canvas.drawText(current.label, cx, cy - dp(3f), labelPaint)
            canvas.drawText(current.subtitle, cx, cy + dp(13f), subLabelPaint)
        } else {
            canvas.drawText("HUD MENU", cx, cy - dp(3f), labelPaint)
            canvas.drawText("Pilih Opsi", cx, cy + dp(13f), subLabelPaint)
        }

        val hintY = (cy + outerRadius + dp(26f)).coerceAtMost(height - paddingBottom - dp(12f))
        canvas.drawText(
            "Geser langsung & lepas untuk memilih • Ketuk luar tutup",
            width / 2f,
            hintY,
            hintPaint
        )
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val nextIndex = hitTestWedge(event.x, event.y)
                if (nextIndex != selectedIndex) {
                    selectedIndex = nextIndex
                    if (nextIndex >= 0) {
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    }
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                val hit = hitTestWedge(event.x, event.y)
                if (hit >= 0) {
                    onWedgeSelected?.invoke(wedges[hit])
                } else {
                    onDismissRequested?.invoke()
                }
                selectedIndex = -1
                invalidate()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                selectedIndex = -1
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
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
}
