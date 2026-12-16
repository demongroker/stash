package com.demongroker.stash.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import androidx.core.content.FileProvider
import com.demongroker.stash.data.StashState
import com.demongroker.stash.data.SubtitleState
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** M2 report card: 1080×1350 PNG with storage ring, top offenders, subtitle health. */
object ReportCard {
  const val WIDTH = 1080
  const val HEIGHT = 1350

  fun generate(context: Context): File {
    val state = StashState
    val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val bg = Paint().apply { color = Color.parseColor("#0E1116") }
    c.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bg)

    val titlePaint = Paint().apply {
      color = Color.parseColor("#F2F4F7")
      textSize = 64f
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      isAntiAlias = true
    }
    val subPaint = Paint().apply {
      color = Color.parseColor("#98A2B3")
      textSize = 30f
      isAntiAlias = true
    }
    val rowPaint = Paint().apply {
      color = Color.parseColor("#E4E7EC")
      textSize = 32f
      isAntiAlias = true
    }
    val mutedPaint = Paint().apply {
      color = Color.parseColor("#98A2B3")
      textSize = 28f
      isAntiAlias = true
    }
    val mint = Paint().apply {
      color = Color.parseColor("#3DDC97")
      style = Paint.Style.STROKE
      strokeWidth = 28f
      strokeCap = Paint.Cap.ROUND
      isAntiAlias = true
    }
    val hair = Paint().apply {
      color = Color.parseColor("#25303D")
      style = Paint.Style.STROKE
      strokeWidth = 28f
      isAntiAlias = true
    }

    c.drawText("STASH", 64f, 96f, titlePaint)
    val date = SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.US).format(Date())
    c.drawText(date, 66f, 142f, subPaint)

    // Storage ring
    val used = Format.usedFraction(state.totalBytes, state.freeBytes)
    val ring = RectF(64f, 190f, 364f, 490f)
    c.drawArc(ring, -90f, 360f, false, hair)
    if (used > 0f && state.statsLoaded) c.drawArc(ring, -90f, 360f * used, false, mint)
    val centerPaint = Paint().apply {
      color = Color.parseColor("#F2F4F7")
      textSize = 54f
      textAlign = Paint.Align.CENTER
      typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
      isAntiAlias = true
    }
    val centerSub = Paint().apply {
      color = Color.parseColor("#98A2B3")
      textSize = 24f
      textAlign = Paint.Align.CENTER
      isAntiAlias = true
    }
    c.drawText(if (state.statsLoaded) "${(used * 100).toInt()}%" else "…", 214f, 340f, centerPaint)
    c.drawText(if (state.statsLoaded) "used" else "", 214f, 376f, centerSub)
    c.drawText(if (state.statsLoaded) "${Format.bytes(state.freeBytes)} free" else "", 214f, 410f, centerSub)
    c.drawText(if (state.statsLoaded) "of ${Format.bytes(state.totalBytes)}" else "", 214f, 442f, centerSub)

    // Subtitle health (right of ring)
    val needs = state.needsSubtitles
    val ok = state.titles.count { !it.isClip && it.subtitleState == SubtitleState.OK }
    val drift = state.titles.count { !it.isClip && it.subtitleState == SubtitleState.MISMATCH || !it.isClip && it.subtitleState == SubtitleState.DRIFT }
    val missing = state.titles.count { !it.isClip && it.subtitleState == SubtitleState.MISSING }
    c.drawText("SUBTITLE HEALTH", 420f, 236f, subPaint)
    c.drawText("Needs subtitles: $needs${if (state.notScanned > 0) " · ${state.notScanned} not scanned" else ""}", 420f, 292f, rowPaint)
    c.drawText("OK / embedded: $ok", 420f, 340f, rowPaint)
    c.drawText("Drift / mismatch: $drift", 420f, 388f, rowPaint)
    c.drawText("Missing: $missing", 420f, 436f, rowPaint)
    c.drawText("Heavy files: ${state.heavyFiles}", 420f, 484f, mutedPaint)

    // Divider
    c.drawLine(64f, 560f, 1016f, 560f, Paint().apply { color = Color.parseColor("#25303D"); strokeWidth = 2f })

    // Top offenders
    c.drawText("TOP OFFENDERS (SIZE)", 64f, 630f, subPaint)
    val top = state.titles.filter { !it.isClip }.sortedByDescending { it.sizeBytes }.take(5)
    var y = 700f
    if (top.isEmpty()) {
      c.drawText("No scanned films yet", 64f, y, mutedPaint)
      y += 64f
    } else {
      top.forEachIndexed { i, t ->
        c.drawText("${i + 1}. ${t.name}${t.year?.let { " ($it)" } ?: ""}", 64f, y, rowPaint)
        val size = Format.bytes(t.sizeBytes)
        val w = rowPaint.measureText(size)
        c.drawText(size, 1016f - w, y, mutedPaint)
        y += 62f
      }
    }

    // Footer health line
    val device = deviceName()
    val footer = "Stash · $device · ${state.titles.size} titles · ${state.subtitleFiles} external subs"
    c.drawText(footer, 64f, HEIGHT - 64f, mutedPaint)

    val dir = File(context.cacheDir, "share").apply { mkdirs() }
    val file = File(dir, "stash-report-card.png")
    FileOutputStream(file).use { out ->
      bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
    }
    bmp.recycle()
    return file
  }

  /** Marketing device name when available (ro.product.marketname), else Build.MODEL. */
  private fun deviceName(): String {
    val market = runCatching {
      val clazz = Class.forName("android.os.SystemProperties")
      val get = clazz.getMethod("get", String::class.java)
      (get.invoke(null, "ro.product.marketname") as? String)?.takeIf { it.isNotBlank() }
    }.getOrNull()
    return market ?: Build.MODEL?.takeIf { it.isNotBlank() } ?: "device"
  }

  /** Starts the system share sheet; returns false if no activity could handle it. */
  fun share(context: Context, file: File): Boolean = try {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
      type = "image/png"
      putExtra(Intent.EXTRA_STREAM, uri)
      clipData = ClipData.newRawUri("report-card", uri)
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, "Share Stash report card").apply {
      // Callers pass the application context from a coroutine; a chooser started
      // from a non-Activity context needs NEW_TASK or it throws.
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
    true
  } catch (e: ActivityNotFoundException) {
    false
  } catch (e: SecurityException) {
    false
  }
}
