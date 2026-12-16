package com.demongroker.stash.data

import android.content.Context
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import androidx.compose.runtime.mutableStateListOf
import androidx.documentfile.provider.DocumentFile
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * M4 Compress: hardware HEVC transcode queue (one job at a time).
 * Decode-to-Surface -> MediaCodec HEVC -> MP4 (+AAC passthrough when the
 * source audio is already AAC). Verified before being written next to the
 * source; the original is kept until the user removes it.
 */
object CompressManager {
  val jobs = mutableStateListOf<CompressJobEntity>()

  private var appContext: Context? = null
  private var initialized = false
  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var worker: Job? = null
  private val cancelRequested = ConcurrentHashMap.newKeySet<String>()
  private var lastHeat = -1

  const val HEAT_PAUSE = 70
  const val HEAT_ABORT = 75

  fun init(context: Context) {
    if (initialized) return
    initialized = true
    appContext = context.applicationContext
    scope.launch {
      runCatching {
        val loaded = CompressDb.get(context).dao().all()
        // A job that was RUNNING/VERIFYING when the app died is restarted from
        // scratch (temp output only); it is never silently dropped.
        val recovered = loaded.map {
          if (it.status == "RUNNING" || it.status == "VERIFYING" || it.status == "PAUSED") {
            it.copy(status = "QUEUED", message = "Resuming after app restart", progress = 0f, framesDone = 0)
          } else it
        }
        jobs.clear()
        jobs.addAll(recovered)
        recovered.forEach { persist(it) }
      }
      pump()
    }
  }

  fun activeJob(): CompressJobEntity? =
    jobs.firstOrNull { it.status in setOf("QUEUED", "RUNNING", "PAUSED", "VERIFYING") }

  fun enqueue(context: Context, title: StashTitle, bitrateKbps: Int): String? {
    init(context)
    if (activeJob() != null) return null
    val job = CompressJobEntity(
      id = UUID.randomUUID().toString(),
      titleId = title.id,
      titleName = title.name,
      titlePath = title.path,
      sourceUri = "",
      sourceSize = title.sizeBytes,
      durationMs = title.durationMs,
      bitrateKbps = bitrateKbps,
      status = "QUEUED",
    )
    jobs.add(0, job)
    scope.launch {
      persist(job)
      pump()
    }
    return job.id
  }

  fun cancel(context: Context, id: String) {
    cancelRequested.add(id)
    val idx = jobs.indexOfFirst { it.id == id }
    if (idx >= 0) {
      val j = jobs[idx]
      if (j.status == "QUEUED" || j.status == "PAUSED") {
        val updated = j.copy(status = "CANCELLED", message = "Cancelled", updatedAt = System.currentTimeMillis())
        jobs[idx] = updated
        scope.launch { persist(updated) }
      }
    }
  }

  fun dismiss(context: Context, id: String) {
    jobs.removeAll { it.id == id }
    scope.launch { runCatching { CompressDb.get(context).dao().delete(id) } }
  }

  /** Rename the original out of the way so Undo can bring it back. */
  private suspend fun originalDoc(context: Context, job: CompressJobEntity, removed: Boolean): DocumentFile? {
    val title = titleFor(job)
    val fileName = job.titlePath.substringAfterLast('/')
    val wanted = if (removed) "$fileName.stash-removed" else fileName
    SubtitleWriter.findSibling(context, title, wanted)?.let { return it }
    if (!removed) {
      runCatching { DocumentFile.fromSingleUri(context, Uri.parse(job.sourceUri)) }.getOrNull()?.let { return it }
    }
    // Last resort: scan siblings for either form (case/extension variations).
    val dirDoc = SubtitleWriter.findSibling(context, title, wanted)
    return dirDoc
  }

  suspend fun hideOriginal(context: Context, job: CompressJobEntity): Boolean {
    val doc = originalDoc(context, job, removed = false) ?: return false
    val name = doc.name ?: return false
    if (name.endsWith(".stash-removed")) return true
    return runCatching { doc.renameTo("$name.stash-removed") }.getOrDefault(false)
  }

  suspend fun restoreOriginal(context: Context, job: CompressJobEntity): Boolean {
    val doc = originalDoc(context, job, removed = true) ?: return false
    val name = doc.name ?: return false
    val original = name.removeSuffix(".stash-removed")
    return runCatching { doc.renameTo(original) }.getOrDefault(false)
  }

  suspend fun purgeOriginal(context: Context, job: CompressJobEntity): Boolean {
    val doc = originalDoc(context, job, removed = true) ?: return true
    return runCatching { doc.delete() }.getOrDefault(true)
  }

  private suspend fun persist(job: CompressJobEntity) {
    val ctx = appContext ?: return
    runCatching { CompressDb.get(ctx).dao().upsert(job) }
  }

  private fun update(job: CompressJobEntity, persistNow: Boolean = false) {
    val idx = jobs.indexOfFirst { it.id == job.id }
    if (idx >= 0) jobs[idx] = job
    if (persistNow) scope.launch { persist(job) }
  }

  private suspend fun pump() {
    val ctx = appContext ?: return
    if (worker?.isActive == true) return
    worker = scope.launch {
      while (true) {
        val next = jobs.firstOrNull { it.status == "QUEUED" } ?: break
        if (cancelRequested.contains(next.id)) {
          update(next.copy(status = "CANCELLED", message = "Cancelled"), persistNow = true)
          continue
        }
        process(ctx, next)
      }
    }
  }

  private suspend fun process(ctx: Context, initial: CompressJobEntity) {
    var job = initial.copy(
      status = "RUNNING",
      message = if (initial.message?.startsWith("Resuming") == true) initial.message else null,
      progress = 0f,
      framesDone = 0,
      updatedAt = System.currentTimeMillis(),
    )
    update(job, persistNow = true)
    val tmp = File(ctx.cacheDir, "compress-${job.id}.mp4").apply { delete() }
    try {
      val sourceDoc = SubtitleWriter.videoUri(ctx, titleFor(job))
      if (sourceDoc == null) {
        job = job.copy(status = "FAILED", message = "Couldn't locate the source file in the folder grant")
        update(job, persistNow = true)
        return
      }
      val uri = sourceDoc
      job = job.copy(sourceUri = uri.toString())
      update(job, persistNow = true)
      val result = encode(ctx, job, uri, tmp) { progressUpdate, framesDone, framesTotal, fps ->
        job = job.copy(framesDone = framesDone, framesTotal = framesTotal, progress = progressUpdate, fps = fps)
        update(job)
      }
      if (result.cancelled) {
        tmp.delete()
        val reason = result.abortReason
        job = if (reason != null) {
          job.copy(status = "FAILED", message = reason, progress = 0f, framesDone = 0)
        } else {
          job.copy(status = "CANCELLED", message = "Cancelled", progress = 0f, framesDone = 0)
        }
        update(job, persistNow = true)
        return
      }
      job = job.copy(framesDone = result.frames, framesTotal = result.framesTotal, progress = 1f, status = "VERIFYING", message = "Verifying output…")
      update(job, persistNow = true)

      val outDurMs = probeDurationMs(tmp)
      val outTracks = probeTrackCount(tmp)
      val srcTracks = probeTrackCountUri(ctx, uri)
      val outSize = tmp.length()
      val problems = buildList {
        if (outDurMs <= 0 || kotlin.math.abs(outDurMs - job.durationMs) > 2000) add("Duration mismatch ($outDurMs ms vs ${job.durationMs} ms)")
        if (outSize <= 0 || outSize >= job.sourceSize) add("Output is not smaller (${outSize / 1024} KB vs ${job.sourceSize / 1024} KB)")
        if (outTracks < 1) add("No playable video track")
        if ((result.audioNote == "audio copied" || result.audioNote == "audio transcoded to AAC") && outTracks < srcTracks) add("Track count below source ($outTracks < $srcTracks)")
      }
      if (problems.isNotEmpty()) {
        tmp.delete()
        job = job.copy(status = "FAILED", message = problems.joinToString("; "))
        update(job, persistNow = true)
        return
      }
      val srcStem = job.titlePath.substringAfterLast('/').substringBeforeLast('.').ifBlank { job.titleName }
      val outName = "$srcStem.compressed.mp4"
      val destUri = SubtitleWriter.createSibling(ctx, titleFor(job), outName, "video/mp4")
      if (destUri == null) {
        tmp.delete()
        job = job.copy(status = "FAILED", message = "Couldn't create the output file next to the source")
        update(job, persistNow = true)
        return
      }
      ctx.contentResolver.openOutputStream(destUri, "wt")?.use { out ->
        tmp.inputStream().use { input -> input.copyTo(out, 1 shl 20) }
      } ?: error("Couldn't open output stream")
      tmp.delete()
      val pct = if (job.sourceSize > 0) ((outSize - job.sourceSize) * 100.0 / job.sourceSize).toInt() else 0
      val msg = "${fmtSize(job.sourceSize)} → ${fmtSize(outSize)} ($pct%)" + if (result.audioNote.isNotBlank()) " · ${result.audioNote}" else ""
      job = job.copy(
        status = "DONE",
        outputUri = destUri.toString(),
        outputName = outName,
        outputSize = outSize,
        message = msg,
        progress = 1f,
      )
      update(job, persistNow = true)
    } catch (e: Exception) {
      tmp.delete()
      job = job.copy(status = "FAILED", message = e.message ?: e.javaClass.simpleName)
      update(job, persistNow = true)
    }
  }

  private fun titleFor(job: CompressJobEntity): StashTitle = StashTitle(
    id = job.titleId,
    name = job.titleName,
    year = null,
    isClip = false,
    sizeBytes = job.sourceSize,
    durationMs = job.durationMs,
    bitrateKbps = 0,
    width = 0,
    height = 0,
    vcodec = "",
    addedDaysAgo = 0,
    subtitleState = SubtitleState.NOT_SCANNED,
    driftSeconds = 0,
    tracks = emptyList(),
    posterHue = 0,
    path = job.titlePath,
  )

  private data class EncodeResult(
    val frames: Int,
    val framesTotal: Int,
    val cancelled: Boolean,
    val audioNote: String,
    val abortReason: String? = null,
  )

  private suspend fun encode(
    ctx: Context,
    job: CompressJobEntity,
    uri: Uri,
    outFile: File,
    onProgress: (Float, Int, Int, Float) -> Unit,
  ): EncodeResult {
    val extractor = MediaExtractor()
    extractor.setDataSource(ctx, uri, null)
    var vTrack = -1
    var vFormat: MediaFormat? = null
    for (i in 0 until extractor.trackCount) {
      val f = extractor.getTrackFormat(i)
      val m = f.getString(MediaFormat.KEY_MIME) ?: continue
      if (m.startsWith("video/")) {
        vTrack = i; vFormat = f; break
      }
    }
    if (vTrack < 0 || vFormat == null) error("No video track in source")
    extractor.selectTrack(vTrack)
    val srcMime = vFormat.getString(MediaFormat.KEY_MIME)!!
    val srcW = vFormat.getInteger(MediaFormat.KEY_WIDTH)
    val srcH = vFormat.getInteger(MediaFormat.KEY_HEIGHT)
    val srcFps = if (vFormat.containsKey(MediaFormat.KEY_FRAME_RATE)) vFormat.getInteger(MediaFormat.KEY_FRAME_RATE).coerceIn(15, 60) else 30
    val durUs = if (vFormat.containsKey(MediaFormat.KEY_DURATION)) vFormat.getLong(MediaFormat.KEY_DURATION) else job.durationMs * 1000
    val framesTotal = ((durUs / 1_000_000.0) * srcFps).toInt().coerceAtLeast(1)

    // Audio: AAC passes through; other codecs (AC3/EAC3/…) are transcoded to
    // AAC in a temp audio-only MP4 first, then muxed in via the same pump.
    var audioExtractor: MediaExtractor? = null
    var audioFormat: MediaFormat? = null
    var audioNote = "no audio track"
    var audioTemp: File? = null
    var audioSourceUriOrFile: Any? = null
    runCatching {
      val probe = MediaExtractor()
      probe.setDataSource(ctx, uri, null)
      var aIdx = -1
      var aFmt: MediaFormat? = null
      for (i in 0 until probe.trackCount) {
        val f = probe.getTrackFormat(i)
        val m = f.getString(MediaFormat.KEY_MIME) ?: continue
        if (m.startsWith("audio/")) { aIdx = i; aFmt = f; break }
      }
      probe.release()
      if (aIdx >= 0 && aFmt != null) {
        val mime = aFmt.getString(MediaFormat.KEY_MIME) ?: ""
        if (mime == "audio/mp4a-latm") {
          val ax = MediaExtractor()
          ax.setDataSource(ctx, uri, null)
          ax.selectTrack(aIdx)
          audioExtractor = ax
          audioFormat = aFmt
          audioNote = "audio copied"
        } else {
          val aac = File(ctx.cacheDir, "compress-audio-${job.id}.mp4").apply { delete() }
          if (transcodeAudioToAac(ctx, uri, aIdx, aFmt, aac)) {
            val ax = MediaExtractor()
            ax.setDataSource(aac.absolutePath)
            val af = ax.getTrackFormat(0)
            ax.selectTrack(0)
            audioExtractor = ax
            audioFormat = af
            audioTemp = aac
            audioNote = "audio transcoded to AAC"
          } else {
            aac.delete()
            audioNote = "audio transcode failed — output has video only"
          }
        }
      }
    }.onFailure { audioNote = "audio setup failed — output has video only" }

    val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_HEVC)
    val encFmt = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_HEVC, srcW, srcH).apply {
      setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
      setInteger(MediaFormat.KEY_BIT_RATE, job.bitrateKbps * 1000)
      setInteger(MediaFormat.KEY_FRAME_RATE, srcFps)
      setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
      // Prefer CBR so the encoder doesn't overshoot the requested target.
      val mode = runCatching {
        val caps = encoder.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_HEVC)
        if (caps.encoderCapabilities.isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR)) {
          MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR
        } else {
          MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR
        }
      }.getOrDefault(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
      setInteger(MediaFormat.KEY_BITRATE_MODE, mode)
    }
    encoder.configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    val encSurface = encoder.createInputSurface()
    encoder.start()

    val decoder = MediaCodec.createDecoderByType(srcMime)
    decoder.configure(vFormat, encSurface, null, 0)
    decoder.start()

    val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    var muxStarted = false
    var vMuxTrack = -1
    var aMuxTrack = -1
    val info = MediaCodec.BufferInfo()
    val ax = audioExtractor
    val aFmt = audioFormat
    val audioBuf = java.nio.ByteBuffer.allocateDirect(1 shl 20)
    val aInfo = MediaCodec.BufferInfo()
    var audioDone = ax == null
    var audioSamples = 0

    fun writeAudioUpTo(limitUs: Long, forceAll: Boolean) {
      if (ax == null || !muxStarted || aMuxTrack < 0) return
      while (!audioDone) {
        val pts = ax.sampleTime
        if (pts < 0) { audioDone = true; break }
        if (!forceAll && pts > limitUs) break
        audioBuf.clear()
        val size = ax.readSampleData(audioBuf, 0)
        if (size < 0) { audioDone = true; break }
        audioBuf.position(0)
        audioBuf.limit(size)
        aInfo.offset = 0
        aInfo.size = size
        aInfo.presentationTimeUs = pts
        aInfo.flags = if (ax.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
        runCatching { muxer.writeSampleData(aMuxTrack, audioBuf, aInfo) }
        audioSamples++
        ax.advance()
      }
    }

    var inputDone = false
    var decDone = false
    var encDone = false
    var eosSignalled = false
    var frames = 0
    var cancelled = false
    var lastProgressAt = 0L
    val t0 = System.currentTimeMillis()
    var pausedForHeat = false

    fun drainEncoder() {
      while (true) {
        val oi = encoder.dequeueOutputBuffer(info, 0)
        if (oi == MediaCodec.INFO_TRY_AGAIN_LATER) return
        if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
          if (!muxStarted) {
            vMuxTrack = muxer.addTrack(encoder.outputFormat)
            if (ax != null && aFmt != null) {
              runCatching { aMuxTrack = muxer.addTrack(aFmt) }.onFailure { audioNote = "audio track could not be copied" }
            }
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
            muxer.writeSampleData(vMuxTrack, buf, info)
            frames++
            writeAudioUpTo(info.presentationTimeUs, false)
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
      if (cancelRequested.remove(job.id)) {
        cancelled = true
        break
      }
      // Heat guard: pause at >=70 C, abort at >=75 C.
      if (frames % 20 == 0) {
        val heat = readHeat(ctx)
        lastHeat = heat
        if (heat >= HEAT_ABORT && frames > 0) {
          runCatching { muxer.stop() }
          runCatching { muxer.release() }
          runCatching { decoder.stop() }; runCatching { decoder.release() }
          runCatching { encoder.stop() }; runCatching { encoder.release() }
          runCatching { ax?.release() }; extractor.release()
          val j = job.copy(status = "FAILED", message = "Aborted: phone too hot ($heat °C)", updatedAt = System.currentTimeMillis())
          update(j, persistNow = true)
          return EncodeResult(frames, framesTotal, true, audioNote, "Aborted: phone too hot ($heat °C)")
        }
        if (heat >= HEAT_PAUSE) {
          if (!pausedForHeat) {
            pausedForHeat = true
            val j = job.copy(status = "PAUSED", message = "Paused: phone too hot ($heat °C)", updatedAt = System.currentTimeMillis())
            update(j, persistNow = true)
          }
          delay(3000)
          continue
        } else if (pausedForHeat) {
          pausedForHeat = false
          val j = job.copy(status = "RUNNING", message = null, updatedAt = System.currentTimeMillis())
          update(j, persistNow = true)
        }
      }

      var progressed = false
      if (!inputDone) {
        val ib = decoder.dequeueInputBuffer(10_000)
        if (ib >= 0) {
          val buf = decoder.getInputBuffer(ib)!!
          val size = extractor.readSampleData(buf, 0)
          if (size < 0) {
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
      val now = System.currentTimeMillis()
      if (now - lastProgressAt > 400) {
        lastProgressAt = now
        val elapsedS = ((now - t0).coerceAtLeast(1)) / 1000.0
        onProgress((frames.toFloat() / framesTotal).coerceIn(0f, 1f), frames, framesTotal, (frames / elapsedS).toFloat())
      }
    }

    var stopOk = true
    if (!cancelled) {
      writeAudioUpTo(Long.MAX_VALUE, true)
      runCatching { muxer.stop() }.onFailure { stopOk = false }
    }
    runCatching { muxer.release() }
    runCatching { decoder.stop() }; runCatching { decoder.release() }
    runCatching { encoder.stop() }; runCatching { encoder.release() }
    runCatching { ax?.release() }
    extractor.release()
    runCatching { audioTemp?.delete() }
    if (!cancelled && !stopOk) error("Muxer failed to finish the output")
    if (cancelled) return EncodeResult(frames, framesTotal, true, audioNote)
    if (audioSamples == 0 && aFmt != null) audioNote = "audio track could not be copied"
    val elapsed = (System.currentTimeMillis() - t0).coerceAtLeast(1)
    return EncodeResult(frames, framesTotal, false, "$audioNote · ${"%.0f".format(frames * 1000.0 / elapsed)} fps · ${lastHeat} °C")
  }

  /** Decode the source audio track and encode it to AAC-LC, writing an audio-only MP4. */
  private fun transcodeAudioToAac(
    ctx: Context,
    uri: Uri,
    trackIndex: Int,
    srcFormat: MediaFormat,
    outFile: File,
  ): Boolean = runCatching {
    val sampleRate = srcFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
    val channels = srcFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
    val extractor = MediaExtractor()
    extractor.setDataSource(ctx, uri, null)
    extractor.selectTrack(trackIndex)
    val decoder = MediaCodec.createDecoderByType(srcFormat.getString(MediaFormat.KEY_MIME)!!)
    decoder.configure(srcFormat, null, null, 0)
    decoder.start()
    val encFmt = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
      setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
      setInteger(MediaFormat.KEY_BIT_RATE, 128000)
      setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
    }
    val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
    encoder.configure(encFmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
    encoder.start()
    val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    var muxStarted = false
    var aTrack = -1
    val info = MediaCodec.BufferInfo()
    var inputDone = false
    var decDone = false
    var encDone = false
    var eosSignalled = false
    var framesWritten = 0
    val deadline = System.currentTimeMillis() + 15 * 60 * 1000L

    var guardTick = 0
    while (!encDone && System.currentTimeMillis() < deadline) {
      if (guardTick++ % 200 == 0) {
        val heat = readHeat(ctx)
        if (heat >= HEAT_ABORT) error("Aborted: phone too hot ($heat °C) during audio transcode")
        if (heat >= HEAT_PAUSE) { Thread.sleep(3000); continue }
      }
      if (!inputDone) {
        val ib = decoder.dequeueInputBuffer(5_000)
        if (ib >= 0) {
          val buf = decoder.getInputBuffer(ib)!!
          val size = extractor.readSampleData(buf, 0)
          if (size < 0) {
            decoder.queueInputBuffer(ib, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            inputDone = true
          } else {
            decoder.queueInputBuffer(ib, 0, size, extractor.sampleTime, 0)
            extractor.advance()
          }
        }
      }
      if (!decDone) {
        val di = decoder.dequeueOutputBuffer(info, 0)
        if (di >= 0) {
          if (info.size > 0) {
            val pcm = decoder.getOutputBuffer(di)!!
            pcm.position(info.offset); pcm.limit(info.offset + info.size)
            var off = info.offset
            var remaining = info.size
            while (remaining > 0) {
              val ei = encoder.dequeueInputBuffer(5_000)
              if (ei < 0) break
              val eb = encoder.getInputBuffer(ei)!!
              val chunk = minOf(remaining, eb.capacity())
              pcm.position(off); pcm.limit(off + chunk)
              eb.clear(); eb.put(pcm); eb.flip()
              encoder.queueInputBuffer(ei, 0, chunk, info.presentationTimeUs, 0)
              off += chunk; remaining -= chunk
            }
          }
          decoder.releaseOutputBuffer(di, false)
          if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) decDone = true
        }
      }
      if (decDone && !eosSignalled) {
        val ei = encoder.dequeueInputBuffer(5_000)
        if (ei >= 0) {
          encoder.queueInputBuffer(ei, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
          eosSignalled = true
        }
      }
      while (true) {
        val oi = encoder.dequeueOutputBuffer(info, 0)
        if (oi == MediaCodec.INFO_TRY_AGAIN_LATER) break
        if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
          if (!muxStarted) {
            aTrack = muxer.addTrack(encoder.outputFormat)
            muxer.start()
            muxStarted = true
          }
          continue
        }
        if (oi >= 0) {
          if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) info.size = 0
          if (info.size > 0 && muxStarted) {
            val eb = encoder.getOutputBuffer(oi)!!
            eb.position(info.offset); eb.limit(info.offset + info.size)
            muxer.writeSampleData(aTrack, eb, info)
            framesWritten++
          }
          encoder.releaseOutputBuffer(oi, false)
          if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) { encDone = true; break }
        }
      }
      Thread.sleep(1)
    }
    if (muxStarted) runCatching { muxer.stop() }
    runCatching { muxer.release() }
    runCatching { decoder.stop() }; runCatching { decoder.release() }
    runCatching { encoder.stop() }; runCatching { encoder.release() }
    runCatching { extractor.release() }
    encDone && framesWritten > 0 && outFile.length() > 0
  }.getOrDefault(false)

  private fun probeDurationMs(file: File): Long {
    val fromExtractor = runCatching {
      val ex = MediaExtractor()
      ex.setDataSource(file.absolutePath)
      var dur = 0L
      for (i in 0 until ex.trackCount) {
        val f = ex.getTrackFormat(i)
        val m = f.getString(MediaFormat.KEY_MIME) ?: continue
        if (m.startsWith("video/") || m.startsWith("audio/")) {
          if (f.containsKey(MediaFormat.KEY_DURATION)) dur = maxOf(dur, f.getLong(MediaFormat.KEY_DURATION) / 1000)
        }
      }
      ex.release()
      dur
    }.getOrDefault(0L)
    if (fromExtractor > 0) return fromExtractor
    return runCatching {
      val r = android.media.MediaMetadataRetriever()
      r.setDataSource(file.absolutePath)
      val d = r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
      r.release()
      d
    }.getOrDefault(0L)
  }

  private fun probeTrackCount(file: File): Int = runCatching {
    val ex = MediaExtractor()
    ex.setDataSource(file.absolutePath)
    var n = 0
    for (i in 0 until ex.trackCount) {
      val m = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
      if (m.startsWith("video/") || m.startsWith("audio/")) n++
    }
    ex.release()
    n
  }.getOrDefault(0)

  private fun probeTrackCountUri(ctx: Context, uri: Uri): Int = runCatching {
    val ex = MediaExtractor()
    ex.setDataSource(ctx, uri, null)
    var n = 0
    for (i in 0 until ex.trackCount) {
      val m = ex.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
      if (m.startsWith("video/") || m.startsWith("audio/")) n++
    }
    ex.release()
    n
  }.getOrDefault(0)

  fun readHeat(ctx: Context): Int {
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

  fun fmtSize(bytes: Long): String {
    val gb = bytes / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1.0) "%.2f GB".format(gb) else "%.0f MB".format(bytes / (1024.0 * 1024.0))
  }
}
