package com.demongroker.stash.sub

import com.demongroker.stash.data.SubtitleState
import kotlin.math.abs

/** Parsed shape of a subtitle file: how many cues and where the last one ends. */
data class CueTable(val cueCount: Int, val lastEndMs: Long)

/** One subtitle cue used for the Fix-subs preview. */
data class Cue(val startMs: Long, val endMs: Long, val text: String)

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
    "hindi", "force", "forced", "sdh", "cc", "hi", "hardsub", "softsub", "default", "synced",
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
      .sortedWith(
        compareBy(
          { !it.lowercase().contains(".synced") },
          { !it.lowercase().contains(".en") },
          { it.lowercase() },
        ),
      )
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

  /**
   * Parses the first [limit] cues for the Fix-subs preview. Supports SRT,
   * WebVTT and ASS/SSA. Blank/malformed blocks are skipped.
   */
  fun parseCues(ext: String, text: String, limit: Int = 3): List<Cue> {
    val out = ArrayList<Cue>()
    val isAss = ext == "ass" || ext == "ssa"
    if (isAss) {
      for (raw in text.lineSequence()) {
        val line = raw.trim()
        if (!line.startsWith("Dialogue:")) continue
        val parts = line.substringAfter("Dialogue:").split(",")
        if (parts.size < 4) continue
        val start = parseAssTime(parts[1].trim()) ?: continue
        val end = parseAssTime(parts[2].trim()) ?: continue
        val body = parts.drop(3).joinToString(",").replace(Regex("\\{[^}]*\\}"), "").replace("\\N", " ").replace("\\n", " ")
        out.add(Cue(start, end, body.trim()))
        if (out.size >= limit) break
      }
      return out
    }
    val blocks = text.replace("\r\n", "\n").split(Regex("\\n\\s*\\n"))
    for (block in blocks) {
      val lines = block.trim().lines().filter { it.isNotBlank() }
      val timeIndex = lines.indexOfFirst { it.contains("-->") }
      if (timeIndex < 0) continue
      val matches = TIMESTAMP.findAll(lines[timeIndex]).toList()
      if (matches.size < 2) continue
      val start = parseTimestamp(matches[0]) ?: continue
      val end = parseTimestamp(matches[1]) ?: continue
      val body = lines.drop(timeIndex + 1).joinToString(" ")
      if (body.isNotBlank()) out.add(Cue(start, end, body.trim()))
      if (out.size >= limit) break
    }
    return out
  }

  /**
   * Shifts every SRT/VTT/ASS timestamp in [text] by [offsetMs] (negative = earlier),
   * clamping at zero. Returns the original text when no timestamp is found.
   */
  fun shiftSubtitleText(ext: String, text: String, offsetMs: Long): String {
    if (offsetMs == 0L) return text
    val isAss = ext == "ass" || ext == "ssa"
    if (isAss) {
      return text.lineSequence().joinToString("\n") { raw ->
        if (!raw.startsWith("Dialogue:")) return@joinToString raw
        val parts = raw.split(",")
        if (parts.size < 4) return@joinToString raw
        val start = shiftAssTime(parts[1], offsetMs) ?: return@joinToString raw
        val end = shiftAssTime(parts[2], offsetMs) ?: return@joinToString raw
        val rest = parts.drop(3).joinToString(",")
        "${parts[0]},$start,$end,$rest"
      }
    }
    return TIMESTAMP.replace(text) { m ->
      val ms = parseTimestamp(m) ?: return@replace m.value
      formatTimestamp(
        (ms + offsetMs).coerceAtLeast(0L),
        vtt = m.value.contains('.'),
        short = m.value.count { it == ':' } == 1,
      )
    }
  }

  private fun shiftAssTime(raw: String, offsetMs: Long): String? {
    val t = parseAssTime(raw.trim()) ?: return null
    val ms = (t + offsetMs).coerceAtLeast(0L)
    val h = ms / 3_600_000
    val m = (ms / 60_000) % 60
    val s = (ms / 1_000) % 60
    val cs = (ms % 1_000) / 10
    return String.format(java.util.Locale.US, "%d:%02d:%02d.%02d", h, m, s, cs)
  }

  private fun formatTimestamp(ms: Long, vtt: Boolean, short: Boolean = false): String {
    val h = ms / 3_600_000
    val m = (ms / 60_000) % 60
    val s = (ms / 1_000) % 60
    val frac = ms % 1_000
    val sep = if (vtt) '.' else ','
    return if (short) {
      String.format(java.util.Locale.US, "%02d:%02d%s%03d", m, s, sep, frac)
    } else {
      String.format(java.util.Locale.US, "%02d:%02d:%02d%s%03d", h, m, s, sep, frac)
    }
  }

  /** Output name for "Apply as copy": <video stem>.synced.srt, original untouched. */
  fun syncedName(videoFileName: String): String =
    videoFileName.substringBeforeLast('.', videoFileName).trim() + ".synced.srt"

  private fun parseTimestamp(m: MatchResult): Long? {
    val short = m.groupValues[3].isEmpty()
    val h = if (short) 0L else m.groupValues[1].toLong()
    val mm = if (short) m.groupValues[1].toLong() else m.groupValues[2].toLong()
    val ss = if (short) m.groupValues[2].toLong() else m.groupValues[3].toLong()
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
