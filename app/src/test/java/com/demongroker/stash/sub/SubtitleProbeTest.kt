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
  fun pgsImageTracksCountAsSubtitlesAndAreFlagged() {
    // Succubus (2024): 3 x hdmv_pgs_subtitle; Media3 reports application/pgs.
    val info = SubtitleProbe.classify(listOf("video/hevc", "audio/ac3", "application/pgs", "application/pgs", "application/pgs"))
    assertEquals(3, info.subtitleTracks)
    assertEquals(3, info.imageSubtitleTracks)
  }

  @Test
  fun pgsAndTextMixBothCounted() {
    // Salon Kitty-style mix: PGS + SSA text tracks.
    val info = SubtitleProbe.classify(listOf("video/avc", "application/pgs", "application/pgs", "text/x-ssa"))
    assertEquals(3, info.subtitleTracks)
    assertEquals(2, info.imageSubtitleTracks)
  }

  @Test
  fun audioOnlyFileHasNoCodecOrSubs() {
    val info = SubtitleProbe.classify(listOf("audio/mpeg", "audio/flac"))
    assertEquals(0, info.subtitleTracks)
    assertEquals("", info.videoCodec)
  }
}
