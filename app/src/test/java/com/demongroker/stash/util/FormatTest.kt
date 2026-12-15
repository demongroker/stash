package com.demongroker.stash.util

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatTest {
  @Test
  fun bytesScalesAndRounds() {
    assertEquals("0 B", Format.bytes(0))
    assertEquals("512 B", Format.bytes(512))
    assertEquals("1.5 GB", Format.bytes(1610612736L))
    assertEquals("4.2 GB", Format.bytes(4_500_000_000L))
    assertEquals("4.5 GB", Format.bytes(4_831_838_208L))
    assertEquals("1.0 TB", Format.bytes(1024L * 1024 * 1024 * 1024))
  }

  @Test
  fun durationUsesHoursOnlyWhenThereIsAFullHour() {
    assertEquals("14m", Format.duration(14 * 60_000L))
    assertEquals("2h14m", Format.duration(134 * 60_000L))
    assertEquals("2h00m", Format.duration(120 * 60_000L))
  }

  @Test
  fun bitrateIsPrintedInMbps() {
    assertEquals("5.5 Mbps", Format.bitrate(5520))
    assertEquals("1.3 Mbps", Format.bitrate(1320))
  }

  @Test
  fun heatThresholdsMatchSpec() {
    assertEquals(HeatState.OK, Format.heatState(69))
    assertEquals(HeatState.AMBER, Format.heatState(70))
    assertEquals(HeatState.AMBER, Format.heatState(74))
    assertEquals(HeatState.RED, Format.heatState(75))
  }

  @Test
  fun usedFractionIsClamped() {
    assertEquals(0f, Format.usedFraction(0, 0))
    assertEquals(0.5f, Format.usedFraction(100, 50), 0.0001f)
    assertEquals(1f, Format.usedFraction(100, 0))
    assertEquals(0f, Format.usedFraction(100, 200))
  }
}
