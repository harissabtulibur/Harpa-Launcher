package com.harissabtulibur.harpalauncher.util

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

    // Bounded in-memory LRU caches sized proportionally to heap so icons stay hot without reloading from PackageManager
    private val maxCacheBytes = ((Runtime.getRuntime().maxMemory() / 12L).toInt())
        .coerceIn(4 * 1024 * 1024, 16 * 1024 * 1024)

    private val bitmapCache = object : LruCache<String, Bitmap>(maxCacheBytes) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    // Raw drawable cache (used for "system" theme and fast lookups across Home/Drawer/Dock/Search)
    private val rawDrawableCache = LruCache<String, Drawable>(240)

    fun getCachedOrLoad(
        context: Context,
        shape: String,
        cacheKey: String,
        loader: () -> Drawable
    ): Drawable {
        val fullKey = "$shape:$cacheKey"
        if (shape == "system") {
            rawDrawableCache.get(fullKey)?.let { return it }
            val loaded = loader()
            rawDrawableCache.put(fullKey, loaded)
            return loaded
        }
        bitmapCache.get(fullKey)?.let { cached ->
            if (!cached.isRecycled) {
                return BitmapDrawable(context.resources, cached)
            }
        }
        return applyShape(context, loader(), shape, cacheKey)
    }

    fun getCachedOnly(context: Context, shape: String, cacheKey: String): Drawable? {
        val fullKey = "$shape:$cacheKey"
        if (shape == "system") {
            return rawDrawableCache.get(fullKey)
        }
        val bmp = bitmapCache.get(fullKey) ?: return null
        return if (!bmp.isRecycled) BitmapDrawable(context.resources, bmp) else null
    }

    fun applyShape(
        context: Context,
        source: Drawable,
        shape: String,
        cacheKey: String? = null
    ): Drawable {
        if (shape == "system") {
            if (!cacheKey.isNullOrBlank()) {
                rawDrawableCache.put("$shape:$cacheKey", source)
            }
            return source
        }
        val fullKey = if (!cacheKey.isNullOrBlank()) "$shape:$cacheKey" else null
        if (fullKey != null) {
            bitmapCache.get(fullKey)?.let { cached ->
                if (!cached.isRecycled) {
                    return BitmapDrawable(context.resources, cached)
                }
            }
        }

        val sizePx = (48 * context.resources.displayMetrics.density).toInt().coerceIn(72, 112)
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
            bitmapCache.put(fullKey, output)
        }
        return BitmapDrawable(context.resources, output)
    }

    fun trimCache() {
        bitmapCache.trimToSize(maxCacheBytes / 2)
        rawDrawableCache.trimToSize(100)
    }

    fun clearCache() {
        bitmapCache.evictAll()
        rawDrawableCache.evictAll()
    }
}
