package com.demongroker.stash

import android.app.Activity
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.widget.TextView
import com.demongroker.stash.data.Thermal
import java.io.File
import java.util.concurrent.Executors

/**
 * M4 SPIKE (not user-facing): hardware HEVC transcode of up to 10 s of a real
 * video via decode-to-Surface -> MediaCodec HEVC encoder -> MediaMuxer (video
 * track only). Invoke with:
 *   adb shell am start -n com.demongroker.stash/.SpikeActivity \
 *     --eu uri content://media/external/video/media/124096
 * Results are logged under tag StashSpike and shown on screen.
 */
class SpikeActivity : Activity() {
  private lateinit var label: TextView

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    label = TextView(this).apply {
      setTextColor(Color.WHITE)
      setBackgroundColor(Color.BLACK)
      textSize = 14f
      setPadding(32, 64, 32, 32)
      text = "Stash HEVC spike — starting…"
    }
    setContentView(label)
    @Suppress("DEPRECATION")
    val parsed: Uri? = intent.getStringExtra("uri")?.let { Uri.parse(it) }
      ?: (intent.getParcelableExtra("uri") as? Uri)
    if (parsed == null) {
      label.text = "Missing --es uri content://..."
      return
    }
    Executors.newSingleThreadExecutor().execute {
      val result = runCatching { spike(parsed) }.getOrElse { "FAILED: ${it.javaClass.simpleName}: ${it.message}" }
      Log.i("StashSpike", result)
      runOnUiThread { label.text = result }
    }
  }

  private fun spike(uri: Uri): String {
    val out = File(getExternalCacheDir() ?: cacheDir, "spike-hevc.mp4").apply { delete() }
    val extractor = MediaExtractor()
    extractor.setDataSource(this, uri, null)
    var vTrack = -1
    var srcMime = ""
    var srcW = 0
    var srcH = 0
    var srcDurMs = 0L
    for (i in 0 until extractor.trackCount) {
      val f = extractor.getTrackFormat(i)
      val m = f.getString(MediaFormat.KEY_MIME) ?: continue
      if (m.startsWith("video/")) {
        vTrack = i; srcMime = m
        srcW = f.getInteger(MediaFormat.KEY_WIDTH)
        srcH = f.getInteger(MediaFormat.KEY_HEIGHT)
        srcDurMs = if (f.containsKey(MediaFormat.KEY_DURATION)) f.getLong(MediaFormat.KEY_DURATION) / 1000 else 0L
        break
      }
    }
    if (vTrack < 0) return "FAILED: no video track in $uri"
    extractor.selectTrack(vTrack)
    val inFmt = extractor.getTrackFormat(vTrack)
    val tempBefore = heat()

    val bitrate = 2_000_000
    val fps = 30
    val limitUs = 10_000_000L

    val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_HEVC)
    val encName = encoder.name
    val encFmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_HEVC, srcW, srcH).apply {
      setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
      setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
      setInteger(MediaFormat.KEY_FRAME_RATE, fps)
      setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
    }
    encoder.configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    val encSurface = encoder.createInputSurface()
    encoder.start()

    val decoder = MediaCodec.createDecoderByType(srcMime)
    decoder.configure(inFmt, encSurface, null, 0)
    decoder.start()

    val muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    var muxStarted = false
    var muxTrack = -1
    val info = MediaCodec.BufferInfo()
    var inputDone = false
    var decDone = false
    var encDone = false
    var eosSignalled = false
    var outSamples = 0
    var outBytes = 0L
    val t0 = System.currentTimeMillis()

    fun drainEncoder() {
      while (true) {
        val oi = encoder.dequeueOutputBuffer(info, 0)
        if (oi == MediaCodec.INFO_TRY_AGAIN_LATER) return
        if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
          if (!muxStarted) {
            muxTrack = muxer.addTrack(encoder.outputFormat)
            muxer.start()
            muxStarted = true
          }
          continue
        }
        if (oi >= 0) {
          if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
          if (info.size > 0 && muxStarted) {
            val buf = encoder.getOutputBuffer(oi)!!
            buf.position(info.offset)
            buf.limit(info.offset + info.size)
            muxer.writeSampleData(muxTrack, buf, info)
            outSamples++
            outBytes += info.size
          }
          encoder.releaseOutputBuffer(oi, false)
          if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
            encDone = true
            return
          }
        }
      }
    }

    while (!encDone) {
      var progressed = false
      if (!inputDone) {
        val ib = decoder.dequeueInputBuffer(10_000)
        if (ib >= 0) {
          val buf = decoder.getInputBuffer(ib)!!
          val size = extractor.readSampleData(buf, 0)
          if (size < 0 || extractor.sampleTime > limitUs) {
            decoder.queueInputBuffer(ib, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            inputDone = true
          } else {
            decoder.queueInputBuffer(ib, 0, size, extractor.sampleTime, 0)
            extractor.advance()
          }
          progressed = true
        }
      }
      if (!decDone) {
        val di = decoder.dequeueOutputBuffer(info, 0)
        if (di >= 0) {
          decoder.releaseOutputBuffer(di, true)
          progressed = true
          if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) decDone = true
        }
      }
      if (decDone && !eosSignalled) {
        encoder.signalEndOfInputStream()
        eosSignalled = true
      }
      drainEncoder()
      if (!progressed) Thread.sleep(2)
      if (System.currentTimeMillis() - t0 > 120_000) break
    }
    val elapsedMs = System.currentTimeMillis() - t0
    runCatching { muxer.stop() }
    runCatching { muxer.release() }
    runCatching { decoder.stop() }
    runCatching { decoder.release() }
    runCatching { encoder.stop() }
    runCatching { encoder.release() }
    extractor.release()
    val tempAfter = heat()
    val sizeBytes = if (out.exists()) out.length() else 0L
    val fpsMeasured = if (elapsedMs > 0) outSamples * 1000.0 / elapsedMs else 0.0
    return buildString {
      appendLine("HEVC spike OK")
      appendLine("source: $srcMime ${srcW}x${srcH} durMs=$srcDurMs")
      appendLine("encoder: $encName")
      appendLine("encoded: $outSamples frames, ${sizeBytes / 1024} KB in ${elapsedMs} ms")
      appendLine("fps: ${"%.1f".format(fpsMeasured)}  bitrate target 2000 kbps")
      appendLine("temp: $tempBefore C -> $tempAfter C")
      append("output: ${out.absolutePath}")
    }
  }

  private fun heat(): Int {
    var maxC = -1
    runCatching {
      File("/sys/class/thermal").listFiles()?.forEach { zone ->
        val type = runCatching { File(zone, "type").readText().trim() }.getOrNull() ?: return@forEach
        val text = runCatching { File(zone, "temp").takeIf { it.canRead() }?.readText()?.trim() }.getOrNull() ?: return@forEach
        val c = Thermal.parseTemp(type, text) ?: return@forEach
        if (c > maxC) maxC = c
      }
    }
    return maxC
  }
}
