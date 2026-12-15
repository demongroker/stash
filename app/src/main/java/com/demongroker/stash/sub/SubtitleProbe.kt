package com.demongroker.stash.sub

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.DataReader
import androidx.media3.common.Format
import androidx.media3.common.util.ParsableByteArray
import androidx.media3.datasource.ContentDataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.TrackOutput.CryptoData
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp4.Mp4Extractor

/** One embedded subtitle track plus the video codec string, read via Media3 extractors. */
data class EmbeddedInfo(
  val subtitleTracks: Int,
  val videoCodec: String,
  /** Subset of subtitleTracks that are image-based (PGS/VobSub): countable, not readable as cue text. */
  val imageSubtitleTracks: Int = 0,
)

/**
 * Reads embedded tracks straight from a MediaStore content URI. No extra
 * permission is needed beyond READ_MEDIA_VIDEO because the URI is ours to read.
 *
 * The platform MediaExtractor on this device only reports video/audio tracks for
 * MKV, so subtitle streams (text/…, subrip, ssa, ttml, vtt) were invisible.
 * Media3's MatroskaExtractor / Mp4Extractor enumerate them properly; the platform
 * extractor stays as a fallback if Media3 cannot open the file.
 */
object SubtitleProbe {
  private val SUBTITLE_MIMES = listOf(
    "application/x-subrip",
    "application/ttml+xml",
    "application/x-ass",
    "application/x-ssa",
    "text/vtt",
    "text/x-ssa",
  )

  private val IMAGE_SUBTITLE_MIMES = listOf(
    "application/pgs",
    "application/vobsub",
    "application/x-vobsub",
    "application/dvd_subtitle",
    "application/x-pgs",
  )

  fun probe(context: Context, uri: Uri): EmbeddedInfo {
    val media3 = runCatching { probeWithMedia3(context, uri) }.getOrNull()
    if (media3 != null && (media3.subtitleTracks > 0 || media3.videoCodec.isNotEmpty())) return media3
    val fallback = runCatching { probeWithPlatform(context, uri) }.getOrNull()
    return fallback ?: EmbeddedInfo(0, "")
  }

  /** Pure classifier so the MIME rules are unit-testable on the JVM. */
  fun classify(mimes: List<String>): EmbeddedInfo {
    var subs = 0
    var imageSubs = 0
    var codec = ""
    for (mime in mimes) {
      val m = mime.lowercase()
      if (isImageSubtitleMime(m)) {
        // PGS / VobSub are real subtitle tracks (mpv/Vela render them), just not
        // cue-readable for drift checks. Count them for "has subtitles".
        subs++
        imageSubs++
      } else if (isSubtitleMime(m)) {
        subs++
      } else if (m.startsWith("video/") && codec.isEmpty()) {
        codec = videoCodecName(m)
      }
    }
    return EmbeddedInfo(subtitleTracks = subs, videoCodec = codec, imageSubtitleTracks = imageSubs)
  }

  private fun isImageSubtitleMime(m: String): Boolean =
    IMAGE_SUBTITLE_MIMES.any { m.contains(it) } ||
      m.contains("pgs") || m.contains("vobsub") || m.contains("dvd_subtitle")

  private fun isSubtitleMime(m: String): Boolean =
    m.startsWith("text/") ||
      m.contains("subrip") || m.contains("ssa") || m.contains("ttml") ||
      m.contains("vtt") || m.contains("subtitle") ||
      SUBTITLE_MIMES.any { m.contains(it) }

  private fun videoCodecName(m: String): String = when (m) {
    "video/avc" -> "H.264"
    "video/hevc" -> "HEVC"
    "video/x-vnd.on2.vp9" -> "VP9"
    "video/av01" -> "AV1"
    "video/mp4v-es" -> "MPEG-4"
    else -> m.removePrefix("video/").uppercase()
  }

  private fun probeWithMedia3(context: Context, uri: Uri): EmbeddedInfo {
    val name = (uri.lastPathSegment ?: "").lowercase()
    val factories: List<() -> Extractor> = when {
      name.endsWith(".mkv") || name.endsWith(".webm") -> listOf({ MatroskaExtractor() }, { Mp4Extractor() })
      else -> listOf({ Mp4Extractor() }, { MatroskaExtractor() })
    }
    for (factory in factories) {
      val collector = TrackCollector()
      val dataSource = ContentDataSource(context)
      try {
        val length = dataSource.open(DataSpec(uri))
        val extractor = factory()
        val input = DefaultExtractorInput(
          dataSource,
          0L,
          if (length > 0) length else C.LENGTH_UNSET.toLong(),
        )
        extractor.init(collector)
        val positionHolder = PositionHolder()
        var iterations = 0
        while (iterations < 50_000) {
          iterations++
          val result = extractor.read(input, positionHolder)
          if (result == Extractor.RESULT_END_OF_INPUT) break
          positionHolder.position = input.position
          // 32 MB is plenty to discover every track's format; stop reading payload.
          if (input.position > 32L * 1024L * 1024L) break
        }
      } catch (_: Throwable) {
        // wrong container or unreadable: try the next extractor
      } finally {
        runCatching { dataSource.close() }
      }
      if (collector.mimes.isNotEmpty()) return classify(collector.mimes)
    }
    return EmbeddedInfo(0, "")
  }

  private class TrackCollector : ExtractorOutput {
    val mimes = ArrayList<String>()
    private val outputs = HashMap<Int, TrackOutput>()

    override fun track(id: Int, type: Int): TrackOutput =
      outputs.getOrPut(id) {
        object : TrackOutput {
          override fun format(format: Format) {
            format.sampleMimeType?.let { mimes.add(it) }
          }

          override fun sampleData(
            input: DataReader,
            length: Int,
            allowFormatAdjustment: Boolean,
            sampleDataPart: Int,
          ): Int = skip(input, length)

          override fun sampleData(data: ParsableByteArray, length: Int, sampleDataPart: Int) {
            data.skipBytes(length)
          }

          override fun sampleMetadata(
            timeUs: Long,
            metadataType: Int,
            size: Int,
            offset: Int,
            cryptoData: CryptoData?,
          ) {}

          override fun durationUs(durationUs: Long) {}

          private fun skip(input: DataReader, length: Int): Int {
            val scratch = ByteArray(8192)
            var remaining = length
            while (remaining > 0) {
              val n = input.read(scratch, 0, minOf(remaining, scratch.size))
              if (n <= 0) return if (n == androidx.media3.common.C.RESULT_END_OF_INPUT) n else C.RESULT_END_OF_INPUT
              remaining -= n
            }
            return length
          }
        }
      }

    override fun endTracks() {}

    override fun seekMap(seekMap: SeekMap) {}
  }

  private fun probeWithPlatform(context: Context, uri: Uri): EmbeddedInfo {
    val extractor = MediaExtractor()
    val mimes = ArrayList<String>()
    try {
      context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
        extractor.setDataSource(pfd.fileDescriptor)
        for (i in 0 until extractor.trackCount) {
          val mime = try {
            extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
          } catch (_: Throwable) {
            ""
          }
          if (mime.isNotEmpty()) mimes.add(mime)
        }
      }
    } catch (_: Throwable) {
      // Unreadable file / unsupported container — caller keeps whatever it had.
    } finally {
      runCatching { extractor.release() }
    }
    return classify(mimes)
  }

  /** Reads a subtitle text file through its (SAF or content) URI, capped at 400 KB. */
  fun readText(context: Context, uri: Uri): String? = try {
    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
      val sb = StringBuilder()
      val buf = CharArray(8192)
      while (sb.length < 400_000) {
        val n = reader.read(buf)
        if (n <= 0) break
        sb.append(buf, 0, n)
      }
      sb.toString()
    }
  } catch (_: Throwable) {
    null
  }
}
