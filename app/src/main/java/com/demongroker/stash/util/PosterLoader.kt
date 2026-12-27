package com.demongroker.stash.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Decodes and caches local artwork: poster images first, video frames as an offline fallback. No network. */
object PosterLoader {
  private val cache = object : LruCache<String, Bitmap>(
    (Runtime.getRuntime().maxMemory() / 1024 / 8).toInt().coerceAtLeast(4 * 1024),
  ) {}

  suspend fun load(context: Context, uri: Uri, reqWidthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
    val key = "$uri|$reqWidthPx"
    cache.get(key)?.let { return@withContext it }
    val bitmap = runCatching { decode(context, uri, reqWidthPx) }.getOrNull() ?: return@withContext null
    cache.put(key, bitmap)
    bitmap
  }

  /** Grabs a frame from the video itself when the folder has no poster image. */
  suspend fun loadVideoFrame(context: Context, uri: Uri, reqWidthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
    val key = "video|$uri|$reqWidthPx"
    cache.get(key)?.let { return@withContext it }
    val bitmap = runCatching { decodeVideoFrame(context, uri, reqWidthPx) }.getOrNull() ?: return@withContext null
    cache.put(key, bitmap)
    bitmap
  }

  private fun decodeVideoFrame(context: Context, uri: Uri, reqWidthPx: Int): Bitmap? {
    val target = reqWidthPx.coerceAtLeast(64)
    val resolver = context.contentResolver
    val thumb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      runCatching { resolver.loadThumbnail(uri, Size(target, target), null) }.getOrNull()
    } else {
      null
    }
    val raw = thumb ?: run {
      val retriever = MediaMetadataRetriever()
      try {
        retriever.setDataSource(context, uri)
        retriever.getFrameAtTime(5_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
          ?: retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
      } finally {
        runCatching { retriever.release() }
      }
    } ?: return null
    if (raw.width <= target || raw.width == 0) return raw
    val scaled = Bitmap.createScaledBitmap(raw, target, (raw.height.toLong() * target / raw.width).toInt().coerceAtLeast(1), true)
    if (scaled !== raw) raw.recycle()
    return scaled
  }

  private fun decode(context: Context, uri: Uri, reqWidthPx: Int): Bitmap? {
    val resolver = context.contentResolver
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    val target = reqWidthPx.coerceAtLeast(64)
    while (bounds.outWidth / (sample * 2) >= target) sample *= 2

    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    return resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
  }
}
