package com.demongroker.stash.sub

import org.junit.Assert.assertEquals
import org.junit.Test

/** Pure MIME classification behind SubtitleProbe (no device / container needed). */
class SubtitleProbeTest {
  @Test
  fun countsMatroskaSubtitleTracksAndVideoCodec() {
    val info = SubtitleProbe.classify(
      listOf(
        "video/av01",
        "audio/opus",
        "application/x-subrip",
        "application/x-subrip",
        "text/x-ssa",
        "application/x-subrip",
        "application/x-subrip",
        "application/x-subrip",
        "application/x-subrip",
        "text/vtt",
      ),
    )
    assertEquals(7, info.subtitleTracks)
    assertEquals("AV1", info.videoCodec)
  }

  @Test
  fun mp4TtmlAndVttAreSubtitles() {
    val info = SubtitleProbe.classify(
      listOf("video/hevc", "audio/mp4a-latm", "application/ttml+xml", "text/vtt"),
    )
    assertEquals(2, info.subtitleTracks)
    assertEquals("HEVC", info.videoCodec)
  }

  @Test
  fun audioOnlyFileHasNoCodecOrSubs() {
    val info = SubtitleProbe.classify(listOf("audio/mpeg", "audio/flac"))
    assertEquals(0, info.subtitleTracks)
    assertEquals("", info.videoCodec)
  }
}
