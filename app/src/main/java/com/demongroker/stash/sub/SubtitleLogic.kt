package com.demongroker.stash.sub

import com.demongroker.stash.data.SubtitleState
import kotlin.math.abs

/** Parsed shape of a subtitle file: how many cues and where the last one ends. */
data class CueTable(val cueCount: Int, val lastEndMs: Long)

data class SubtitleVerdict(
  val state: SubtitleState,
  val driftSeconds: Int = 0,
  val detail: String,
)

/**
 * Pure subtitle health logic: file matching, cue-table parsing and the drift
 * verdict. No Android imports so it is unit-testable on the JVM.
 *
 * Rules (Baron's M1 design):
 * - A MISSING verdict is only valid once the external scan has actually run
 *   (`safScanned == true`) AND found at least one subtitle file somewhere in the
 *   granted tree. A grant whose tree yields zero subtitle files is NOT_SCANNED
 *   (the folder is probably wrong), never MISSING.
 * - Drift tolerance is 2 s between the last cue end and the container duration.
 * - A candidate whose cue table covers under half the runtime, or is empty, is
 *   MISMATCH — a mismatched pair must never read OK.
 */
object SubtitleLogic {
  const val DRIFT_TOLERANCE_MS = 2_000L

  private val SUBTITLE_EXTENSIONS = setOf("srt", "ass", "ssa", "vtt", "sub")

  private val LANGUAGE_TOKENS = setOf(
    "en", "eng", "english", "id", "ind", "indo", "indonesian", "ms", "may", "malay",
    "ar", "ara", "arabic", "fr", "fre", "fra", "french", "es", "spa", "spanish",
    "de", "ger", "deu", "german", "nl", "dut", "nld", "dutch", "jp", "ja", "jpn",
    "japanese", "ko", "kor", "korean", "zh", "chi", "zho", "chinese", "hi", "hin",
    "hindi", "force", "forced", "sdh", "cc", "hi", "hardsub", "softsub", "default",
  )

  private val RELEASE_TOKENS = setOf(
    "1080p", "720p", "2160p", "480p", "4k", "x264", "x265", "h264", "h265", "hevc",
    "avc", "bluray", "brrip", "bdrip", "web", "webrip", "webdl", "web-dl", "hdrip",
    "dvdrip", "remux", "aac", "ac3", "dts", "10bit", "proper", "repack", "hdr",
  )

  private val SEPARATORS = Regex("""[._\-]+""")
  private val BRACKETS = Regex("""[\[(]""")
  private val BRACKETS_END = Regex("""[\])]""")
  private val TIMESTAMP = Regex("""(\d{1,2}):(\d{2})(?::(\d{2}))?[.,](\d{1,3})""")
  private val ASS_TIME = Regex("""^(\d+):(\d{2}):(\d{2})[.](\d{2})""")

  fun isSubtitleFile(name: String): Boolean =
    name.substringAfterLast('.', "").lowercase() in SUBTITLE_EXTENSIONS

  fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()

  /**
   * Normalises a file name to a comparable stem: lowercase, brackets → spaces
   * (keeps the year), dots/underscores/dashes → spaces, then trailing language
   * and release tokens stripped ("Movie.2009.1080p.BluRay.en.srt" → "movie 2009").
   */
  fun normalizeStem(name: String): String {
    var s = name.substringBeforeLast('.', name).lowercase()
    s = BRACKETS.replace(s, " ")
    s = BRACKETS_END.replace(s, " ")
    s = SEPARATORS.replace(s, " ")
    val tokens = s.split(Regex("""\s+""")).filter { it.isNotBlank() }.toMutableList()
    while (tokens.isNotEmpty() && (tokens.last() in LANGUAGE_TOKENS || tokens.last() in RELEASE_TOKENS)) {
      tokens.removeAt(tokens.lastIndex)
    }
    return tokens.joinToString(" ")
  }

  /** Returns the subtitle file whose normalised stem equals the video's, if any. */
  fun pickCandidate(videoName: String, subtitleNames: List<String>): String? {
    val target = normalizeStem(videoName)
    if (target.isEmpty()) return null
    return subtitleNames
      .filter { isSubtitleFile(it) && normalizeStem(it) == target }
      .sortedWith(compareBy({ !it.lowercase().contains(".en") }, { it.lowercase() }))
      .firstOrNull()
  }

  /** Parses SRT / WebVTT / ASS cue times; returns null when no cue was found. */
  fun parseCueTable(ext: String, text: String): CueTable? {
    var count = 0
    var lastEnd = 0L
    val isAss = ext == "ass" || ext == "ssa"
    for (raw in text.lineSequence()) {
      val line = raw.trim()
      if (line.isEmpty()) continue
      if (isAss) {
        if (!line.startsWith("Dialogue:")) continue
        val parts = line.substringAfter("Dialogue:").split(",")
        if (parts.size < 3) continue
        val end = parseAssTime(parts[2].trim()) ?: continue
        count++
        if (end > lastEnd) lastEnd = end
      } else {
        if (!line.contains("-->")) continue
        val matches = TIMESTAMP.findAll(line).toList()
        if (matches.isEmpty()) continue
        val end = parseTimestamp(matches.last()) ?: continue
        count++
        if (end > lastEnd) lastEnd = end
      }
    }
    if (count == 0) return null
    return CueTable(cueCount = count, lastEndMs = lastEnd)
  }

  private fun parseTimestamp(m: MatchResult): Long? {
    val h = m.groupValues[1].toLong()
    val mm = m.groupValues[2].toLong()
    val ss = m.groupValues[3].let { if (it.isEmpty()) 0L else it.toLong() }
    val frac = m.groupValues[4].padEnd(3, '0').take(3).toLong()
    return (h * 3_600_000L) + (mm * 60_000L) + (ss * 1_000L) + frac
  }

  private fun parseAssTime(value: String): Long? {
    val m = ASS_TIME.find(value) ?: return null
    val h = m.groupValues[1].toLong()
    val mm = m.groupValues[2].toLong()
    val ss = m.groupValues[3].toLong()
    val cs = m.groupValues[4].toLong() * 10
    return h * 3_600_000L + mm * 60_000L + ss * 1_000L + cs
  }

  /**
   * Combines the external candidate (if the SAF scan ran and matched a file),
   * embedded tracks from MediaExtractor, and whether the SAF grant exists.
   */
  fun verdict(
    durationMs: Long,
    embeddedTracks: Int,
    safScanned: Boolean,
    externalName: String?,
    cues: CueTable?,
    subtitleFiles: Int = Int.MAX_VALUE,
  ): SubtitleVerdict {
    if (externalName != null) {
      if (cues == null || cues.cueCount == 0) {
        return SubtitleVerdict(SubtitleState.MISMATCH, 0, "$externalName — no readable cues")
      }
      if (durationMs > 0 && cues.lastEndMs * 2 < durationMs) {
        return SubtitleVerdict(
          SubtitleState.MISMATCH,
          (abs(cues.lastEndMs - durationMs) / 1000).toInt(),
          "$externalName — cue table covers under half the film",
        )
      }
      val delta = cues.lastEndMs - durationMs
      if (durationMs > 0 && abs(delta) > DRIFT_TOLERANCE_MS) {
        return SubtitleVerdict(
          SubtitleState.DRIFT,
          (abs(delta) / 1000).toInt(),
          "$externalName — off by ${abs(delta) / 1000} s",
        )
      }
      return SubtitleVerdict(SubtitleState.OK, 0, "$externalName — matches duration")
    }
    if (embeddedTracks > 0) {
      return SubtitleVerdict(
        SubtitleState.OK,
        0,
        "$embeddedTracks embedded track${if (embeddedTracks > 1) "s" else ""}",
      )
    }
    if (!safScanned) {
      return SubtitleVerdict(SubtitleState.NOT_SCANNED, 0, "Folder access not granted — external subs not scanned")
    }
    if (subtitleFiles == 0) {
      return SubtitleVerdict(
        SubtitleState.NOT_SCANNED,
        0,
        "Granted folder contains no subtitle files — folder may be wrong",
      )
    }
    return SubtitleVerdict(SubtitleState.MISSING, 0, "No subtitle track and no matching file")
  }
}
