package com.demongroker.stash.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalTest {
  @Test
  fun acceptsRealTemperatureZones() {
    assertTrue(Thermal.isTemperatureZone("cpu0-0-0"))
    assertTrue(Thermal.isTemperatureZone("gpuss-0"))
    assertTrue(Thermal.isTemperatureZone("battery"))
    assertTrue(Thermal.isTemperatureZone("soc_thermal"))
    assertTrue(Thermal.isTemperatureZone("pmih010x_therm"))
  }

  @Test
  fun rejectsNonTemperatureZones() {
    assertFalse(Thermal.isTemperatureZone("pmih010x-ibat-lvl0"))
    assertFalse(Thermal.isTemperatureZone("pmih010x-ibat-lvl1"))
    assertFalse(Thermal.isTemperatureZone("bcl-lvl0"))
    assertFalse(Thermal.isTemperatureZone("socd"))
    assertFalse(Thermal.isTemperatureZone("sdr0_pa"))
    assertFalse(Thermal.isTemperatureZone("wireless"))
    assertFalse(Thermal.isTemperatureZone(""))
  }

  @Test
  fun parsesAndNormalisesTemperatureValues() {
    assertEquals(56, Thermal.parseTemp("gpuss-0", "56300"))
    assertEquals(43, Thermal.parseTemp("battery", "42700"))
    assertEquals(42, Thermal.parseTemp("battery", "42"))
    assertNull(Thermal.parseTemp("pmih010x-ibat-lvl0", "120"))
    assertNull(Thermal.parseTemp("gpuss-0", ""))
    assertNull(Thermal.parseTemp("gpuss-0", "200000"))
  }
}
