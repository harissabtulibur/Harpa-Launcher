package com.harissabtulibur.harislauncher.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap

object IconShapeHelper {

    // Bounded low-RAM cache (~4 MB max, capped at 1/24 of heap) for 3GB-4GB RAM devices
    private val maxCacheBytes = ((Runtime.getRuntime().maxMemory() / 24L).toInt())
        .coerceIn(1 * 1024 * 1024, 4 * 1024 * 1024)

    private val iconCache = object : LruCache<String, Bitmap>(maxCacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun applyShape(
        context: Context,
        source: Drawable,
        shape: String,
        cacheKey: String? = null
    ): Drawable {
        if (shape == "system") return source
        val fullKey = if (!cacheKey.isNullOrBlank()) "$shape:$cacheKey" else null
        if (fullKey != null) {
            iconCache.get(fullKey)?.let { cached ->
                if (!cached.isRecycled) {
                    return BitmapDrawable(context.resources, cached)
                }
            }
        }

        // Keep icon bitmaps compact (max 104px) to minimize launcher RAM footprint
        val sizePx = (48 * context.resources.displayMetrics.density).toInt().coerceIn(72, 104)
        val rawBitmap = source.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val path = Path()
        val rect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())

        val radius = when (shape) {
            "squircle" -> sizePx * 0.34f
            else -> sizePx * 0.24f
        }
        path.addRoundRect(rect, radius, radius, Path.Direction.CW)
        canvas.clipPath(path)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(rawBitmap, null, rect, paint)

        if (rawBitmap !== output && !rawBitmap.isRecycled) {
            rawBitmap.recycle()
        }

        if (fullKey != null) {
            iconCache.put(fullKey, output)
        }
        return BitmapDrawable(context.resources, output)
    }

    fun trimCache() {
        iconCache.trimToSize(maxCacheBytes / 2)
    }

    fun clearCache() {
        iconCache.evictAll()
    }
}
