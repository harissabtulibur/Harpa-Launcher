package com.harissabtulibur.harpalauncher.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.util.LruCache

object AccentColorHelper {

    private val monogramCache = object : LruCache<String, Bitmap>(1 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun clearCache() {
        monogramCache.evictAll()
    }

    data class AccentOption(
        val id: String,
        val label: String,
        val hex: String
    )

    val OPTIONS: List<AccentOption> = listOf(
        AccentOption("red", "Merah", "#EF4444"),
        AccentOption("orange", "Oranye", "#F59E0B"),
        AccentOption("yellow", "Kuning", "#EAB308"),
        AccentOption("green", "Hijau", "#10B981"),
        AccentOption("teal", "Tosca", "#06B6D4"),
        AccentOption("blue", "Biru", "#3B82F6"),
        AccentOption("purple", "Ungu", "#A855F7"),
        AccentOption("pink", "Pink", "#EC4899"),
        AccentOption("white", "Putih", "#F8FAFC"),
        AccentOption("black", "Hitam", "#111827")
    )

    fun sanitize(id: String?): String {
        val clean = when (id?.trim()?.lowercase().orEmpty()) {
            "emerald", "hijau" -> "green"
            "amber", "oranye" -> "orange"
            "rose", "merah", "merah rose" -> "red"
            "cyan", "tosca" -> "teal"
            "biru" -> "blue"
            "ungu" -> "purple"
            "kuning" -> "yellow"
            "pink" -> "pink"
            "putih" -> "white"
            "hitam" -> "black"
            else -> id?.trim()?.lowercase().orEmpty()
        }
        return if (OPTIONS.any { it.id == clean }) clean else "blue"
    }

    fun getOption(id: String?): AccentOption {
        val key = sanitize(id)
        return OPTIONS.firstOrNull { it.id == key } ?: OPTIONS.first { it.id == "blue" }
    }

    fun getColorInt(id: String?): Int {
        return runCatching { Color.parseColor(getOption(id).hex) }
            .getOrDefault(Color.parseColor("#3B82F6"))
    }

    fun getAlphaColor(id: String?, alpha: Int): Int {
        val base = getColorInt(id)
        return Color.argb(alpha.coerceIn(0, 255), Color.red(base), Color.green(base), Color.blue(base))
    }

    fun getInitial(label: String?): String {
        val clean = label?.trim().orEmpty()
        val ch = clean.firstOrNull { it.isLetterOrDigit() } ?: clean.firstOrNull()
        return ch?.uppercaseChar()?.toString() ?: "?"
    }

    fun makeRoundedSquareDrawable(
        accentId: String?,
        strokeDp: Float = 1.5f,
        fillAlpha: Int = 58,
        strokeAlpha: Int = 210,
        cornerDp: Float = 13f,
        density: Float = 2.5f
    ): GradientDrawable {
        val accent = getColorInt(accentId)
        val fill = Color.argb(fillAlpha.coerceIn(0, 255), Color.red(accent), Color.green(accent), Color.blue(accent))
        val stroke = Color.argb(strokeAlpha.coerceIn(0, 255), Color.red(accent), Color.green(accent), Color.blue(accent))
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = cornerDp * density
            setColor(fill)
            setStroke((strokeDp * density).toInt().coerceAtLeast(1), stroke)
        }
    }

    fun makeMonogramDrawable(
        context: Context,
        label: String?,
        accentId: String?,
        sizePx: Int,
        isFolder: Boolean = false
    ): Drawable {
        val safeSize = sizePx.coerceIn(48, 128)
        val initial = getInitial(label)
        val cleanAccent = sanitize(accentId)
        val cacheKey = "$cleanAccent|$initial|$safeSize|${if (isFolder) 1 else 0}"
        monogramCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) {
                return BitmapDrawable(context.resources, cached)
            }
        }
        val bitmap = Bitmap.createBitmap(safeSize, safeSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val accent = getColorInt(cleanAccent)
        val isWhiteAccent = cleanAccent == "white"
        val isBlackAccent = cleanAccent == "black"
        val radius = safeSize * 0.27f
        val inset = safeSize * 0.045f
        val rect = RectF(inset, inset, safeSize - inset, safeSize - inset)

        // Base rounded square with crisp contrast for all 10 colors including White and Black
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = when {
                isWhiteAccent -> Color.argb(230, 30, 41, 59)
                isBlackAccent -> Color.argb(245, 9, 13, 20)
                isFolder -> Color.argb(225, 17, 24, 39)
                else -> Color.argb(210, 15, 23, 42)
            }
        }
        canvas.drawRoundRect(rect, radius, radius, basePaint)

        // Accent tint overlay
        val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = if (isBlackAccent) {
                Color.argb(90, 0, 0, 0)
            } else {
                Color.argb(if (isFolder) 76 else 56, Color.red(accent), Color.green(accent), Color.blue(accent))
            }
        }
        canvas.drawRoundRect(rect, radius, radius, tintPaint)

        // Accent border
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = (safeSize * if (isFolder) 0.06f else 0.04f).coerceAtLeast(2f)
            color = if (isBlackAccent) {
                Color.argb(200, 71, 85, 105)
            } else {
                Color.argb(if (isFolder) 245 else 215, Color.red(accent), Color.green(accent), Color.blue(accent))
            }
        }
        canvas.drawRoundRect(rect, radius, radius, strokePaint)

        // Subtle inner corner bar for folders so folders stand out immediately
        if (isFolder) {
            val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = if (isBlackAccent) {
                    Color.argb(220, 148, 163, 184)
                } else {
                    Color.argb(235, Color.red(accent), Color.green(accent), Color.blue(accent))
                }
            }
            val barW = safeSize * 0.28f
            val barH = safeSize * 0.08f
            val barRect = RectF(safeSize * 0.18f, safeSize * 0.16f, safeSize * 0.18f + barW, safeSize * 0.16f + barH)
            canvas.drawRoundRect(barRect, barH / 2f, barH / 2f, dotPaint)
        }

        // Single uppercase initial letter centered
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = safeSize * if (isFolder) 0.44f else 0.48f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val fm = textPaint.fontMetrics
        val baseline = rect.centerY() - (fm.ascent + fm.descent) / 2f + if (isFolder) safeSize * 0.04f else 0f
        canvas.drawText(initial, rect.centerX(), baseline, textPaint)

        monogramCache.put(cacheKey, bitmap)
        return BitmapDrawable(context.resources, bitmap)
    }
}
