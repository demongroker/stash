package com.demongroker.stash.data

/** One image file found during the SAF artwork walk. */
data class ArtworkFile(
  /** Name of the folder containing the image (normally the film folder). */
  val folder: String,
  val name: String,
  val uri: String,
)

/**
 * Local poster discovery. Pure logic so it can be unit tested without SAF.
 *
 * Accepted artwork names: poster.*, folder.*, cover.*, thumb.*, thumbnail.*,
 * or an image named after the video file (e.g. "3 Idiots (2009).jpg").
 */
object ArtworkLogic {
  private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "avif")
  private val STANDARD_STEMS = mapOf(
    "poster" to 2,
    "folder" to 3,
    "cover" to 4,
    "thumb" to 5,
    "thumbnail" to 5,
  )

  fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()

  fun isImageFile(name: String): Boolean = extensionOf(name) in IMAGE_EXTS

  fun videoStem(pathOrName: String): String {
    val leaf = pathOrName.substringAfterLast('/')
    return leaf.substringBeforeLast('.', leaf).trim().lowercase()
  }

  fun videoFolder(path: String): String {
    val trimmed = path.trimEnd('/')
    val dir = trimmed.substringBeforeLast('/', "")
    return dir.substringAfterLast('/').trim().lowercase()
  }

  fun isArtworkName(name: String, videoStem: String): Boolean {
    if (!isImageFile(name)) return false
    val stem = name.substringBeforeLast('.', name).trim().lowercase()
    if (stem == videoStem) return true
    if (stem == "$videoStem-poster" || stem == "${videoStem}_poster" || stem == "$videoStem.poster") return true
    return stem in STANDARD_STEMS
  }

  private fun score(name: String, videoStem: String): Int {
    val stem = name.substringBeforeLast('.', name).trim().lowercase()
    return when {
      stem == videoStem -> 0
      stem == "$videoStem-poster" || stem == "${videoStem}_poster" || stem == "$videoStem.poster" -> 1
      else -> STANDARD_STEMS[stem] ?: 9
    }
  }

  /**
   * Pick the best local poster for [videoPath] from files collected across the
   * granted SAF trees. Returns null when no usable artwork exists.
   */
  fun pick(candidates: List<ArtworkFile>, videoPath: String): ArtworkFile? {
    val folder = videoFolder(videoPath)
    val stem = videoStem(videoPath)
    if (folder.isEmpty() || stem.isEmpty()) return null
    return candidates
      .filter { it.folder.trim().lowercase() == folder && isArtworkName(it.name, stem) }
      .sortedWith(
        compareBy<ArtworkFile>(
          { score(it.name, stem) },
          { extensionRank(it.name) },
          { it.name.lowercase() },
          { it.uri },
        ),
      )
      .firstOrNull()
  }

  private fun extensionRank(name: String): Int = when (extensionOf(name)) {
    "jpg", "jpeg" -> 0
    "webp" -> 1
    "png" -> 2
    else -> 3
  }
}
