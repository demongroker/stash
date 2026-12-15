package com.demongroker.stash.sub

import com.demongroker.stash.data.SubtitleState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleLogicTest {
  @Test
  fun normalizeStemStripsLanguageAndReleaseTokens() {
    assertEquals("dune part two 2024", SubtitleLogic.normalizeStem("Dune.Part.Two.2024.1080p.BluRay.x264.en.srt"))
    assertEquals("3 idiots 2009", SubtitleLogic.normalizeStem("3 Idiots (2009) English.srt"))
    assertEquals("parasite 2019", SubtitleLogic.normalizeStem("Parasite (2019).mkv"))
  }

  @Test
  fun pickCandidateMatchesByNormalisedStem() {
    val names = listOf("Interstellar.2014.en.srt", "Parasite (2019).ass", "notes.txt")
    assertEquals("Parasite (2019).ass", SubtitleLogic.pickCandidate("Parasite (2019).mkv", names))
    assertNull(SubtitleLogic.pickCandidate("Dune (2021).mkv", names))
  }

  @Test
  fun parseSrtCueTable() {
    val srt = """
      1
      00:00:01,000 --> 00:00:04,000
      Hello

      2
      01:20:00,500 --> 01:20:12,250
      Bye
    """.trimIndent()
    val table = SubtitleLogic.parseCueTable("srt", srt)!!
    assertEquals(2, table.cueCount)
    assertEquals(4_812_250L, table.lastEndMs)
  }

  @Test
  fun parseVttAndAss() {
    val vtt = "00:00:01.000 --> 00:00:02.500\nHi\n\n00:01:00.000 --> 00:01:02.000\nThere"
    assertEquals(62_000L, SubtitleLogic.parseCueTable("vtt", vtt)!!.lastEndMs)

    val ass = """
      [Events]
      Dialogue: 0,0:00:01.00,0:00:03.50,Default,,0,0,0,,Hi
      Dialogue: 0,0:10:00.00,0:10:05.25,Default,,0,0,0,,Bye
    """.trimIndent()
    val t = SubtitleLogic.parseCueTable("ass", ass)!!
    assertEquals(2, t.cueCount)
    assertEquals(605_250L, t.lastEndMs)
  }

  @Test
  fun missingRequiresTheSafScanToHaveRun() {
    val unscanned = SubtitleLogic.verdict(100_000L, 0, safScanned = false, externalName = null, cues = null)
    assertEquals(SubtitleState.NOT_SCANNED, unscanned.state)

    val scanned = SubtitleLogic.verdict(100_000L, 0, safScanned = true, externalName = null, cues = null)
    assertEquals(SubtitleState.MISSING, scanned.state)

    val embedded = SubtitleLogic.verdict(100_000L, 1, safScanned = true, externalName = null, cues = null)
    assertEquals(SubtitleState.OK, embedded.state)
  }

  @Test
  fun emptyGrantedFolderIsNotScannedNotMissing() {
    val emptyTree = SubtitleLogic.verdict(
      100_000L, 0, safScanned = true, externalName = null, cues = null, subtitleFiles = 0,
    )
    assertEquals(SubtitleState.NOT_SCANNED, emptyTree.state)

    val realTree = SubtitleLogic.verdict(
      100_000L, 0, safScanned = true, externalName = null, cues = null, subtitleFiles = 24,
    )
    assertEquals(SubtitleState.MISSING, realTree.state)
  }

  @Test
  fun driftToleranceIsTwoSecondsAndMismatchIsNeverOk() {
    val duration = 100_000L
    val ok = SubtitleLogic.verdict(duration, 0, true, "x.en.srt", CueTable(500, 99_500L))
    assertEquals(SubtitleState.OK, ok.state)

    val drift = SubtitleLogic.verdict(duration, 0, true, "x.en.srt", CueTable(500, 88_000L))
    assertEquals(SubtitleState.DRIFT, drift.state)
    assertEquals(12, drift.driftSeconds)

    val short = SubtitleLogic.verdict(duration, 0, true, "x.en.srt", CueTable(10, 30_000L))
    assertEquals(SubtitleState.MISMATCH, short.state)

    val empty = SubtitleLogic.verdict(duration, 0, true, "x.en.srt", null)
    assertEquals(SubtitleState.MISMATCH, empty.state)
    assertTrue(empty.detail.contains("no readable cues"))
  }
}
