package com.harissabtulibur.harislauncher.ui.hud

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.AttributeSet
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
        HudWedge("most_used", "Most Used", "Sering Dipakai", Color.parseColor("#34D399")),
        HudWedge("add_apps", "Tambah App", "Pilih Aplikasi", Color.parseColor("#FBBF24")),
        HudWedge("wallpaper", "Wallpaper", "Ganti Latar", Color.parseColor("#F472B6")),
        HudWedge("nova_actions", "Actions", "Aksi Cepat", Color.parseColor("#FB923C"))
    )

    private var selectedIndex: Int = -1
    var onWedgeSelected: ((HudWedge) -> Unit)? = null
    var onDismissRequested: (() -> Unit)? = null

    private val bgDimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CC070B14")
        style = Paint.Style.FILL
    }
    private val wedgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.parseColor("#40FFFFFF")
    }
    private val activeRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 8f
    }
    private val centerFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EE111827")
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = sp(13f)
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val subLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#94A3B8")
        textSize = sp(11f)
        textAlign = Paint.Align.CENTER
    }

    private val outerRect = RectF()
    private var cx = 0f
    private var cy = 0f
    private var outerRadius = 0f
    private var innerRadius = 0f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgDimPaint)

        cx = width / 2f
        cy = height / 2f
        outerRadius = min(width, height) * 0.39f
        innerRadius = outerRadius * 0.42f
        outerRect.set(cx - outerRadius, cy - outerRadius, cx + outerRadius, cy + outerRadius)

        val sweep = 360f / wedges.size
        val startOffset = -90f - sweep / 2f

        wedges.forEachIndexed { index, wedge ->
            val startAngle = startOffset + index * sweep
            val isSelected = index == selectedIndex
            wedgePaint.color = if (isSelected) {
                Color.argb(
                    235,
                    Color.red(wedge.accentColor),
                    Color.green(wedge.accentColor),
                    Color.blue(wedge.accentColor)
                )
            } else {
                Color.parseColor("#C81E293B")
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
            canvas.drawText(current.label, cx, cy - dp(4f), labelPaint)
            canvas.drawText(current.subtitle, cx, cy + dp(14f), subLabelPaint)
        } else {
            canvas.drawText("HUD MENU", cx, cy - dp(4f), labelPaint)
            canvas.drawText("Geser / Pilih", cx, cy + dp(14f), subLabelPaint)
        }

        canvas.drawText(
            "Lepas atau ketuk opsi • Ketuk luar untuk tutup",
            cx,
            cy + outerRadius + dp(34f),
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
                        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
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
        if (dist < innerRadius * 0.9f || dist > outerRadius * 1.18f) return -1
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
