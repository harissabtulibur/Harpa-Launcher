package com.harissabtulibur.harislauncher.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.core.graphics.drawable.toBitmap

object IconShapeHelper {

    fun applyShape(context: Context, source: Drawable, shape: String): Drawable {
        if (shape == "system") return source
        val sizePx = (64 * context.resources.displayMetrics.density).toInt().coerceAtLeast(96)
        val rawBitmap = source.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val path = Path()
        val rect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())

        val radius = when (shape) {
            "squircle" -> sizePx * 0.34f
            else -> sizePx * 0.24f // rounded square default (Nova style)
        }
        path.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(path)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(rawBitmap, null, rect, paint)
        return BitmapDrawable(context.resources, output)
    }
}
