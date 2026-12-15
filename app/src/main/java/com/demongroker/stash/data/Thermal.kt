package com.demongroker.stash.data

/**
 * Thermal-zone filtering for the heat pill.
 *
 * /sys/class/thermal on recent Qualcomm/MediaTek phones exposes non-temperature
 * entries whose values sit in the same numeric range as degrees (battery current
 * limit levels, BCL levels, SOCD, SDR PA, …). Accepting the max over every zone
 * therefore reports e.g. 114 °C or 120 °C from `pmih010x-ibat-lvl0`.
 *
 * Rule: a zone is a temperature only when its `type` names a temperature sensor
 * (therm, cpu, gpu, battery, ddr, aoss, camera, conn, display, flash) and is not
 * one of the known non-temperature families (lvl, ibat, socd, bcl, sdr).
 */
object Thermal {
  private val ACCEPT = listOf(
    "therm", "cpu", "gpu", "battery", "ddr", "aoss", "camera", "conn", "display", "flash",
  )
  private val REJECT = listOf("lvl", "ibat", "socd", "bcl", "sdr")

  fun isTemperatureZone(type: String): Boolean {
    val t = type.trim().lowercase()
    if (t.isEmpty()) return false
    if (REJECT.any { t.contains(it) }) return false
    return ACCEPT.any { t.contains(it) }
  }

  /** Returns degrees C for a temperature zone, or null when rejected/out of range. */
  fun parseTemp(type: String, raw: String): Int? {
    if (!isTemperatureZone(type)) return null
    val value = raw.trim().toIntOrNull() ?: return null
    val c = if (value > 1000) value / 1000 else value
    return if (c in 1..120) c else null
  }
}
