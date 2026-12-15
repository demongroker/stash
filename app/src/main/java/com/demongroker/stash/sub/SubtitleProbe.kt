package com.demongroker.stash.sub

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.FileDescriptor

/** One embedded subtitle track plus the video codec string, read via platform MediaExtractor. */
data class EmbeddedInfo(
  val subtitleTracks: Int,
  val videoCodec: String,
)

/**
 * Reads embedded tracks straight from a MediaStore content URI. No extra
 * permission is needed beyond READ_MEDIA_VIDEO because the URI is ours to read.
 */
object SubtitleProbe {
  fun probe(context: Context, uri: Uri): EmbeddedInfo {
    val extractor = MediaExtractor()
    var subs = 0
    var codec = ""
    try {
      context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
        extractor.setDataSource(pfd.fileDescriptor)
        for (i in 0 until extractor.trackCount) {
          val mime = try {
            extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: ""
          } catch (_: Throwable) {
            ""
          }
          val m = mime.lowercase()
          if (m.startsWith("text/") || m.contains("subrip") || m.contains("ssa") ||
            m.contains("ttml") || m.contains("vtt") || m.contains("subtitle")
          ) {
            subs++
          } else if (m.startsWith("video/") && codec.isEmpty()) {
            codec = when (m) {
              "video/avc" -> "H.264"
              "video/hevc" -> "HEVC"
              "video/x-vnd.on2.vp9" -> "VP9"
              "video/av1" -> "AV1"
              "video/mp4v-es" -> "MPEG-4"
              else -> m.removePrefix("video/").uppercase()
            }
          }
        }
      }
    } catch (_: Throwable) {
      // Unreadable file / unsupported container — caller keeps whatever it had.
    } finally {
      runCatching { extractor.release() }
    }
    return EmbeddedInfo(subtitleTracks = subs, videoCodec = codec)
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
