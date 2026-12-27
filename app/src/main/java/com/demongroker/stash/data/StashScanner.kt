package com.demongroker.stash.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.demongroker.stash.sub.CueTable
import com.demongroker.stash.sub.SubtitleLogic
import com.demongroker.stash.sub.SubtitleProbe
import com.demongroker.stash.sub.SubtitleVerdict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

data class ScanResult(
  val titles: List<StashTitle>,
  val safScanned: Boolean,
  val subtitleFiles: Int,
  /** (name, uri) of every external subtitle file found across the granted trees. */
  val subFiles: List<Pair<String, String>> = emptyList(),
)

/**
 * M1 index: MediaStore.Video (READ_MEDIA_VIDEO) filtered to the Stash roots
 * (stash/films/, stash/clips/; Adult/ is never scanned),
 * plus optional external subtitles walked through the user-granted SAF tree.
 * External subtitle verdicts are only MISSING after a scan has actually run.
 */
object StashScanner {
  private val VIDEO_ROOTS = listOf(
    "stash/films/",
    "stash/clips/",
  )
  private const val MAX_SUBTITLE_DEPTH = 6
  private val YEAR = Regex("""\((19|20)\d{2}\)""")

  suspend fun scan(context: Context): ScanResult = withContext(Dispatchers.IO) {
    val trees = SafStore.trees(context)
    val perTree = trees.map { collectTreeFiles(context, it) }
    val subtitles: List<Pair<String, Uri>> = perTree.flatMap { it.subtitles }.distinctBy { it.second }
    val artworks: List<ArtworkFile> = perTree.flatMap { it.artworks }.distinctBy { it.uri }
    val subNames = subtitles.map { it.first }
    val subUris = subtitles.toMap()
    val safScanned = trees.isNotEmpty()

    val nowSec = System.currentTimeMillis() / 1000
    val out = ArrayList<StashTitle>()
    val uriById = HashMap<String, String>()

    val projection = arrayOf(
      MediaStore.Video.Media._ID,
      MediaStore.Video.Media.DISPLAY_NAME,
      MediaStore.Video.Media.SIZE,
      MediaStore.Video.Media.DURATION,
      MediaStore.Video.Media.WIDTH,
      MediaStore.Video.Media.HEIGHT,
      MediaStore.Video.Media.DATE_ADDED,
      MediaStore.MediaColumns.RELATIVE_PATH,
    )
    context.contentResolver.query(
      MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
      projection,
      null,
      null,
      null,
    )?.use { cursor ->
      val iId = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
      val iName = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
      val iSize = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
      val iDur = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
      val iW = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.WIDTH)
      val iH = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.HEIGHT)
      val iDate = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)
      val iPath = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
      while (cursor.moveToNext()) {
        val rawRelPath = cursor.getString(iPath) ?: ""
        val relPath = rawRelPath.lowercase()
        if (VIDEO_ROOTS.none { relPath.startsWith(it) || relPath.startsWith("$it/") }) continue
        val displayName = cursor.getString(iName) ?: continue
        val id = cursor.getLong(iId)
        val size = cursor.getLong(iSize)
        if (size <= 0L) continue
        val duration = cursor.getLong(iDur).coerceAtLeast(0L)
        val dateAdded = cursor.getLong(iDate)
        val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
        val safeName = safeFileName(displayName)
        val embedded = SubtitleProbe.probe(context, uri)
        val candidate = if (safScanned) SubtitleLogic.pickCandidate(displayName, subNames) else null
        val cues: CueTable? = candidate?.let { name ->
          subUris[name]?.let { u ->
            SubtitleProbe.readText(context, u)?.let { text ->
              SubtitleLogic.parseCueTable(SubtitleLogic.extensionOf(name), text)
            }
          }
        }
        val verdict = SubtitleLogic.verdict(
          durationMs = duration,
          embeddedTracks = embedded.subtitleTracks,
          safScanned = safScanned,
          externalName = candidate,
          cues = cues,
          subtitleFiles = subtitles.size,
        )
        val bitrateKbps = if (duration > 0) ((size * 8) / duration).toInt() else 0
        val storedPath = rawRelPath + displayName
        val poster = ArtworkLogic.pick(artworks, storedPath)
        val title = StashTitle(
          id = "m$id-$safeName",
          name = prettyName(displayName),
          year = YEAR.find(displayName)?.value?.filter { it.isDigit() }?.toIntOrNull(),
          isClip = !relPath.startsWith("stash/films/"),
          sizeBytes = size,
          durationMs = duration,
          bitrateKbps = bitrateKbps,
          width = cursor.getInt(iW),
          height = cursor.getInt(iH),
          vcodec = embedded.videoCodec.ifEmpty { "unknown" },
          addedDaysAgo = ((nowSec - dateAdded) / 86400).toInt().coerceAtLeast(0),
          subtitleState = verdict.state,
          driftSeconds = verdict.driftSeconds,
          tracks = buildTracks(verdict, embedded.subtitleTracks),
          posterHue = abs(safeName.hashCode()) % 360,
          // Keep the on-disk case for display/copy; matching above uses lowercase.
          path = storedPath,
          embeddedTracks = embedded.subtitleTracks,
          externalSub = candidate,
          detail = verdict.detail,
          posterUri = poster?.uri,
        )
        out.add(title)
        uriById[title.id] = uri.toString()
      }
    }
    out.sortWith(compareBy<StashTitle> { it.isClip }.thenBy { it.name.lowercase() })

    val db = StashDb.get(context)
    val entities = out.mapIndexed { index, t -> t.toEntity(uriById[t.id], t.detail) }
    db.dao().clear()
    db.dao().insertAll(entities)
    ScanResult(
      titles = out,
      safScanned = safScanned,
      subtitleFiles = subtitles.size,
      subFiles = subtitles.map { it.first to it.second.toString() },
    )
  }

  private fun buildTracks(verdict: SubtitleVerdict, embedded: Int): List<SubtitleTrack> = buildList {
    if (verdict.state == SubtitleState.DRIFT || verdict.state == SubtitleState.MISMATCH) {
      add(SubtitleTrack("ext", verdict.detail, verdict.state))
    }
    if (embedded > 0) {
      add(SubtitleTrack("embedded", "$embedded embedded track${if (embedded > 1) "s" else ""}", SubtitleState.OK))
    }
  }

  private data class TreeFiles(
    val subtitles: List<Pair<String, Uri>>,
    val artworks: List<ArtworkFile>,
  )

  private suspend fun collectTreeFiles(context: Context, treeUri: Uri): TreeFiles {
    val root = DocumentFile.fromTreeUri(context, treeUri) ?: return TreeFiles(emptyList(), emptyList())
    val subtitles = ArrayList<Pair<String, Uri>>()
    val artworks = ArrayList<ArtworkFile>()
    fun walk(dir: DocumentFile, depth: Int, folderName: String) {
      if (depth > MAX_SUBTITLE_DEPTH) return
      val children = try {
        dir.listFiles()
      } catch (_: Throwable) {
        return
      }
      for (child in children) {
        val name = child.name ?: continue
        when {
          child.isDirectory -> {
            if (name.startsWith(".")) continue
            walk(child, depth + 1, name)
          }
          child.isFile && SubtitleLogic.isSubtitleFile(name) -> {
            subtitles.add(name to child.uri)
          }
          child.isFile && ArtworkLogic.isImageFile(name) -> {
            artworks.add(ArtworkFile(folderName, name, child.uri.toString()))
          }
        }
      }
    }
    walk(root, 0, root.name.orEmpty())
    return TreeFiles(subtitles, artworks)
  }

  private fun safeFileName(name: String): String = name.replace(Regex("""[^A-Za-z0-9._-]"""), "_").take(60)

  fun prettyName(fileName: String): String {
    var s = fileName.substringBeforeLast('.', fileName)
    s = s.replace(Regex("""[._]+"""), " ").replace(Regex("""\s+"""), " ").trim()
    // The year has its own field; keep it out of the title.
    s = s.replace(Regex("""\s*[\(\[]\d{4}[\)\]]\s*$"""), "").trim()
    // Some download filenames lose the leading "T" ("he Knight House"); restore it.
    if (s.startsWith("he ") && s.getOrNull(3)?.isUpperCase() == true) s = "T$s"
    return s.ifEmpty { fileName }
  }
}
