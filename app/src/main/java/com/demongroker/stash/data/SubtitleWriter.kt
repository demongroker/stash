package com.demongroker.stash.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Writes a synced subtitle copy next to the video inside the granted SAF tree.
 * The original subtitle file and the video are never modified. Undo = delete the
 * created document URI.
 */
object SubtitleWriter {
  /**
   * Pure path-relative-to-tree-root helper. `title.path` is stored relative to
   * /storage/emulated/0 (e.g. "Stash/Films/3 Idiots (2009)/3 Idiots (2009).mkv"),
   * while the granted SAF tree root may already BE the "Stash" folder. Drop the
   * leading segment when it equals the tree root name (case-insensitive) and
   * return the directory segments to walk from the tree root.
   */
  fun relativeDirSegments(titlePath: String, rootName: String?): List<String> {
    val segments = titlePath.split('/').filter { it.isNotBlank() }
    if (segments.size < 2) return emptyList()
    val dirs = segments.dropLast(1)
    if (rootName != null) {
      val rootIndex = dirs.indexOfFirst { it.equals(rootName, ignoreCase = true) }
      if (rootIndex >= 0) return dirs.drop(rootIndex + 1)
    }
    return dirs
  }

  /** Resolve the video directory under [root], trying progressively shorter prefixes
   *  (covers a tree granted at /Stash, /Stash/Films, or with an unnamed root). */
  private fun resolveDir(root: DocumentFile, dirs: List<String>): DocumentFile? {
    val candidates = buildList {
      for (drop in 0 until dirs.size) add(dirs.drop(drop))
    }
    for (candidate in candidates) {
      var dir = root
      var ok = true
      for (segment in candidate) {
        val child = dir.listFiles().firstOrNull {
          it.isDirectory && it.name.equals(segment, ignoreCase = true)
        }
        if (child == null) {
          ok = false
          break
        }
        dir = child
      }
      if (ok) return dir
    }
    return null
  }

  suspend fun writeCopy(context: Context, title: StashTitle, fileName: String, content: String): Uri? =
    withContext(Dispatchers.IO) {
      runCatching {
        val trees = SafStore.trees(context)
        for (treeUri in trees) {
          val root = DocumentFile.fromTreeUri(context, treeUri) ?: continue
          val allDirs = title.path.split('/').filter { it.isNotBlank() }.dropLast(1)
          if (allDirs.isEmpty()) continue
          val dir = resolveDir(root, allDirs) ?: continue
          // Replace an older synced copy with the same name if one exists.
          dir.listFiles().firstOrNull { it.isFile && it.name == fileName }?.delete()
          val created = dir.createFile("application/x-subrip", fileName) ?: continue
          context.contentResolver.openOutputStream(created.uri, "wt")?.use { out ->
            out.write(content.toByteArray(Charsets.UTF_8))
          }
          return@runCatching created.uri
        }
        null
      }.getOrNull()
    }

  /** Resolves the video's SAF document URI inside the granted tree. */
  suspend fun videoUri(context: Context, title: StashTitle): Uri? = withContext(Dispatchers.IO) {
    runCatching {
      val segments = title.path.split('/').filter { it.isNotBlank() }
      if (segments.size < 2) return@runCatching null
      val videoName = segments.last()
      val allDirs = segments.dropLast(1)
      for (treeUri in SafStore.trees(context)) {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: continue
        val dir = resolveDir(root, allDirs) ?: continue
        val file = dir.listFiles().firstOrNull { it.isFile && it.name.equals(videoName, ignoreCase = true) }
        if (file != null) return@runCatching file.uri
      }
      null
    }.getOrNull()
  }

  /** Resolves the video's SAF document (not just its URI) inside the granted tree. */
  suspend fun videoDoc(context: Context, title: StashTitle): DocumentFile? =
    findSibling(context, title, title.path.substringAfterLast('/'))

  /** Resolves a specific file name in the title's SAF folder. */
  suspend fun findSibling(context: Context, title: StashTitle, fileName: String): DocumentFile? = withContext(Dispatchers.IO) {
    runCatching {
      val segments = title.path.split('/').filter { it.isNotBlank() }
      if (segments.size < 2) return@runCatching null
      val allDirs = segments.dropLast(1)
      for (treeUri in SafStore.trees(context)) {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: continue
        val dir = resolveDir(root, allDirs) ?: continue
        val file = dir.listFiles().firstOrNull { it.isFile && it.name.equals(fileName, ignoreCase = true) }
        if (file != null) return@runCatching file
      }
      null
    }.getOrNull()
  }

  /** Creates (or replaces) a file in the same SAF folder as the title's video. */
  suspend fun createSibling(context: Context, title: StashTitle, fileName: String, mime: String): Uri? =
    withContext(Dispatchers.IO) {
      runCatching {
        val allDirs = title.path.split('/').filter { it.isNotBlank() }.dropLast(1)
        if (allDirs.isEmpty()) return@runCatching null
        for (treeUri in SafStore.trees(context)) {
          val root = DocumentFile.fromTreeUri(context, treeUri) ?: continue
          val dir = resolveDir(root, allDirs) ?: continue
          dir.listFiles().firstOrNull { it.isFile && it.name == fileName }?.delete()
          val created = dir.createFile(mime, fileName) ?: continue
          return@runCatching created.uri
        }
        null
      }.getOrNull()
    }

  suspend fun delete(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
    runCatching { DocumentFile.fromSingleUri(context, uri)?.delete() == true }.getOrDefault(false)
  }
}
