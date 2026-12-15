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
  suspend fun writeCopy(context: Context, title: StashTitle, fileName: String, content: String): Uri? =
    withContext(Dispatchers.IO) {
      runCatching {
        val trees = SafStore.trees(context)
        val segments = title.path.split('/').filter { it.isNotBlank() }
        if (segments.size < 2) return@runCatching null
        val dirSegments = segments.dropLast(1)
        for (treeUri in trees) {
          val root = DocumentFile.fromTreeUri(context, treeUri) ?: continue
          var dir = root
          var matched = true
          for (segment in dirSegments) {
            val child = dir.listFiles().firstOrNull { it.isDirectory && it.name.equals(segment, ignoreCase = true) }
            if (child == null) {
              matched = false
              break
            }
            dir = child
          }
          if (!matched) continue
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

  suspend fun delete(context: Context, uri: Uri): Boolean = withContext(Dispatchers.IO) {
    runCatching { DocumentFile.fromSingleUri(context, uri)?.delete() == true }.getOrDefault(false)
  }
}
