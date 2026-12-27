package com.demongroker.stash.data

import android.content.Context
import com.demongroker.stash.ScanService
import com.demongroker.stash.WidgetSnapshot
import com.demongroker.stash.sub.Cue
import com.demongroker.stash.sub.SubtitleLogic
import com.demongroker.stash.sub.SubtitleProbe
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/** App-wide library state observed by the Compose screens. */
object StashState {
  var titles by mutableStateOf<List<StashTitle>>(emptyList())
  var scanned by mutableStateOf(false)
  var scanning by mutableStateOf(false)
  var safScanned by mutableStateOf(false)
  var subtitleFiles by mutableStateOf(0)
  var totalBytes by mutableStateOf(0L)
  var freeBytes by mutableStateOf(0L)
  var heatC by mutableStateOf(0)
  var batteryPct by mutableStateOf(0)
  var statsLoaded by mutableStateOf(false)
  var message by mutableStateOf<String?>(null)
  /** External subtitle files found by the last SAF scan: (name, uri). */
  var subFiles by mutableStateOf<List<Pair<String, String>>>(emptyList())

  private val mutex = Mutex()

  val needsSubtitles: Int
    get() = titles.count { !it.isClip && it.subtitleState == SubtitleState.MISSING }

  val notScanned: Int
    get() = titles.count { !it.isClip && it.subtitleState == SubtitleState.NOT_SCANNED }

  val heavyFiles: Int
    get() = titles.count { it.bitrateKbps >= 3000 }

  val newSinceYesterday: Int
    get() = titles.count { it.addedDaysAgo == 0 }

  val films: Int
    get() = titles.count { !it.isClip }

  val clips: Int
    get() = titles.count { it.isClip }

  fun find(id: String): StashTitle? = titles.firstOrNull { it.id == id }

  /** Video file name from the stored path (last segment). */
  fun videoFileName(title: StashTitle): String = title.path.substringAfterLast('/')

  /**
   * Every external subtitle whose normalised stem matches this video's file name
   * (3 Idiots has six variants on the phone). Empty until the SAF scan ran.
   */
  fun candidatesFor(title: StashTitle): List<Pair<String, String>> {
    val target = SubtitleLogic.normalizeStem(videoFileName(title))
    if (target.isEmpty()) return emptyList()
    return subFiles
      .filter { (name, _) ->
        val ext = SubtitleLogic.extensionOf(name)
        (ext == "srt" || ext == "vtt") && SubtitleLogic.normalizeStem(name) == target
      }
      .sortedWith(
        compareBy(
          { !it.first.lowercase().contains(".synced") },
          { !it.first.lowercase().contains(".en") },
          { it.first.lowercase() },
        ),
      )
  }

  /** Parses the first cues of a subtitle URI via SubtitleProbe.readText. */
  suspend fun previewCues(context: Context, name: String, uri: String): List<Cue> = withContext(Dispatchers.IO) {
    val text = SubtitleProbe.readText(context, Uri.parse(uri)) ?: return@withContext emptyList()
    SubtitleLogic.parseCues(SubtitleLogic.extensionOf(name), text, 3)
  }

  /** Loads the last Room scan so the UI is populated before the fresh scan ends. */
  suspend fun loadCached(context: Context) = withContext(Dispatchers.IO) {
    runCatching {
      val rows = StashDb.get(context).dao().all()
      if (rows.isNotEmpty()) {
        titles = rows.map { it.toStashTitle() }
        scanned = true
        safScanned = SafStore.tree(context) != null
        // Previous completed walk's count: never publish a partial mid-scan number.
        subtitleFiles = SafStore.subtitleCount(context)
        WidgetSnapshot.publish(context)
      }
    }
  }

  /** Full rescan: MediaStore videos + embedded probe + SAF subtitle walk + Room persist. */
  suspend fun refresh(context: Context) {
    if (!mutex.tryLock()) return
    // Compose state must only be written on the main thread: ScanService calls this
    // from Dispatchers.Default, and off-main writes left the UI on a stale frame.
    withContext(Dispatchers.Main) { scanning = true; message = null }
    try {
      withContext(Dispatchers.IO) {
        val result = StashScanner.scan(context)
        readDeviceStats(context)
        withContext(Dispatchers.Main) {
          titles = result.titles
          safScanned = result.safScanned
          subtitleFiles = result.subtitleFiles
          subFiles = result.subFiles
          SafStore.setSubtitleCount(context, result.subtitleFiles)
          scanned = true
          message = null
        }
      }
    } catch (e: Throwable) {
      withContext(Dispatchers.Main) { message = "Scan failed: ${e.message}" }
    } finally {
      withContext(Dispatchers.Main) {
        scanning = false
        WidgetSnapshot.publish(context)
      }
      mutex.unlock()
    }
  }

  /** Stores the SAF grant (rooted at /storage/emulated/0) and rescans via the service. */
  suspend fun setSafTree(context: Context, uri: Uri) {
    val resolver = context.contentResolver
    runCatching {
      resolver.takePersistableUriPermission(
        uri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
      )
    }
    SafStore.addTree(context, uri)
    runCatching { ScanService.start(context) }
  }

  suspend fun readDeviceStats(context: Context) {
    val (total, free, pct, heat) = withContext(Dispatchers.IO) {
      val stat = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          // StorageStatsManager matches Android Settings exactly; reflect for old SDK stubs.
          val storageStats = context.getSystemService(Context.STORAGE_STATS_SERVICE)
          if (storageStats != null) {
            val getTotal = storageStats.javaClass.getMethod("getTotalBytes", java.util.UUID::class.java)
            val getFree = storageStats.javaClass.getMethod("getFreeBytes", java.util.UUID::class.java)
            val uuid = StorageManager.UUID_DEFAULT
            (getTotal.invoke(storageStats, uuid) as Long) to
              (getFree.invoke(storageStats, uuid) as Long)
          } else {
            null
          }
        } else {
          null
        }
      }.getOrNull() ?: runCatching {
        val s = StatFs(Environment.getExternalStorageDirectory().absolutePath)
        s.totalBytes to s.availableBytes
      }.getOrNull()
      val battery = runCatching {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 0
      }.getOrDefault(0)
      Stats(stat?.first ?: 0L, stat?.second ?: 0L, battery, readHeat(context))
    }
    withContext(Dispatchers.Main) {
      totalBytes = total
      freeBytes = free
      batteryPct = pct
      heatC = heat
      statsLoaded = true
      WidgetSnapshot.publish(context)
    }
  }

  private data class Stats(val total: Long, val free: Long, val pct: Int, val heat: Int)

  private fun readHeat(context: Context): Int {
    var maxC = -1
    runCatching {
      File("/sys/class/thermal").listFiles()?.forEach { zone ->
        // Only zones whose `type` names a temperature sensor; lvl/ibat/socd/bcl/sdr
        // zones expose current limits or levels, not degrees (Thermal.kt).
        val type = runCatching { File(zone, "type").readText().trim() }.getOrNull()
          ?: return@forEach
        val text = runCatching { File(zone, "temp").takeIf { it.canRead() }?.readText()?.trim() }.getOrNull()
          ?: return@forEach
        val c = Thermal.parseTemp(type, text) ?: return@forEach
        maxC = maxOf(maxC, c)
      }
    }
    if (maxC > 0) return maxC
    // Fallback: battery temperature (tenths of a degree C).
    val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    val tenths = intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
    return if (tenths > 0) tenths / 10 else 0
  }
}
