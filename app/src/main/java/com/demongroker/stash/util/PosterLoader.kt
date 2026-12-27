package com.demongroker.stash.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Decodes and caches local poster images from SAF content URIs. No network. */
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
