package com.example.system

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import kotlin.math.roundToInt

object DrxImageUtils {

  private const val STANDARD_CACHE_KB = 16 * 1024
  private const val LOW_END_CACHE_KB = 4 * 1024

  @Volatile private var cacheBudgetKb: Int = STANDARD_CACHE_KB

  private val imageCache: LruCache<String, ImageBitmap> =
    object : LruCache<String, ImageBitmap>(STANDARD_CACHE_KB) {
      override fun sizeOf(key: String, value: ImageBitmap): Int {
        // Approximate ARGB_8888 footprint in kilobytes (min 1 KB)
        return ((value.width.toLong() * value.height.toLong() * 4L) / 1024L).toInt().coerceAtLeast(1)
      }
    }

  fun configureMemoryBudget(lowEndMode: Boolean) {
    val targetKb = if (lowEndMode) LOW_END_CACHE_KB else STANDARD_CACHE_KB
    if (cacheBudgetKb != targetKb) {
      cacheBudgetKb = targetKb
      imageCache.resize(targetKb)
    }
  }

  fun currentCacheBudgetKb(): Int = imageCache.maxSize()

  fun trimBitmapCache() {
    imageCache.evictAll()
  }

  /**
   * Decodes a local image file safely off the UI thread with downsampling and bounded LruCache so
   * large camera/gallery photos never trigger OutOfMemoryError or repeated disk decodes.
   */
  fun decodeSampledImageBitmap(
    path: String,
    maxWidthPx: Int = 1080,
    maxHeightPx: Int = 1920,
  ): ImageBitmap? {
    if (path.isBlank()) return null
    val targetW = maxWidthPx.coerceAtLeast(64)
    val targetH = maxHeightPx.coerceAtLeast(64)
    val cacheKey = "$path|$targetW|$targetH"
    imageCache.get(cacheKey)?.let { cached ->
      if (File(path).exists()) return cached else imageCache.remove(cacheKey)
    }
    return try {
      val file = File(path)
      if (!file.exists() || !file.canRead() || file.length() < 12L) return null

      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(path, bounds)
      if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

      var sampleSize = 1
      while ((bounds.outWidth / sampleSize) > targetW * 2 || (bounds.outHeight / sampleSize) > targetH * 2) {
        sampleSize *= 2
      }

      val decodeOpts =
        BitmapFactory.Options().apply {
          inSampleSize = sampleSize
          inPreferredConfig = Bitmap.Config.ARGB_8888
        }
      val bmp = BitmapFactory.decodeFile(path, decodeOpts) ?: return null
      if (bmp.width <= 0 || bmp.height <= 0) {
        bmp.recycle()
        return null
      }
      val img = bmp.asImageBitmap()
      imageCache.put(cacheKey, img)
      img
    } catch (_: Throwable) {
      null
    }
  }
}

fun Float.sanitizeFinite(fallback: Float = 0f): Float =
  if (isFinite()) this else fallback

fun Float.safeRoundToInt(fallback: Int = 0): Int =
  if (isFinite()) roundToInt() else fallback
