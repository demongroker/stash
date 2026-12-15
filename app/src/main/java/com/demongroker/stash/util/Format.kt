package com.demongroker.stash.util

import java.util.Locale
import kotlin.math.roundToLong

/** Heat thresholds from the spec: amber at 70 °C, red at 75 °C. */
enum class HeatState { OK, AMBER, RED }

/** Pure formatting helpers so the UI never hand-rolls units. All output is en-US. */
object Format {

  fun bytes(value: Long): String {
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var scaled = value.toDouble()
    var index = 0
    while (scaled >= 1024 && index < units.lastIndex) {
      scaled /= 1024
      index++
    }
    if (index == 0) return "$value B"
    val pattern = if (scaled >= 100) "%.0f %s" else "%.1f %s"
    return String.format(Locale.US, pattern, scaled, units[index])
  }

  /** 2h14m / 14m — hours only when there is at least one full hour. */
  fun duration(ms: Long): String {
    val totalMinutes = (ms / 60_000.0).roundToLong()
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) "${hours}h${minutes.toString().padStart(2, '0')}m" else "${minutes}m"
  }

  fun bitrate(kbps: Int): String = String.format(Locale.US, "%.1f Mbps", kbps / 1000.0)

  fun heatState(celsius: Int): HeatState = when {
    celsius >= 75 -> HeatState.RED
    celsius >= 70 -> HeatState.AMBER
    else -> HeatState.OK
  }

  /** Share of the storage ring that is used, clamped to 0..1. */
  fun usedFraction(totalBytes: Long, freeBytes: Long): Float {
    if (totalBytes <= 0) return 0f
    return ((totalBytes - freeBytes).toFloat() / totalBytes).coerceIn(0f, 1f)
  }
}
