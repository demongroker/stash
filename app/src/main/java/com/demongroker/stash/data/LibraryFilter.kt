package com.demongroker.stash.data

/** Filter chips and search for the library grid. Pure logic so it can be unit tested. */
object LibraryFilter {
  const val ALL = "all"
  const val FILMS = "films"
  const val CLIPS = "clips"
  const val NO_SUBS = "nosubs"
  const val HEAVY = "heavy"
  const val NEW = "new"
  const val NO_ARTWORK = "noart"

  val chips: List<Pair<String, String>> = listOf(
    ALL to "All",
    FILMS to "Films",
    CLIPS to "Clips",
    NO_SUBS to "No subs",
    HEAVY to "Heavy",
    NO_ARTWORK to "No artwork",
  )

  fun apply(titles: List<StashTitle>, filter: String, query: String): List<StashTitle> {
    val byFilter = when (filter) {
      FILMS -> titles.filter { !it.isClip }
      CLIPS -> titles.filter { it.isClip }
      NO_SUBS -> titles.filter { !it.isClip && it.subtitleState == SubtitleState.MISSING }
      HEAVY -> titles.filter { it.bitrateKbps >= 3000 }
      NEW -> titles.filter { it.addedDaysAgo == 0 }
      // M0 has no artwork on any fake title, so "No artwork" matches everything.
      NO_ARTWORK, ALL -> titles
      else -> titles
    }
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return byFilter
    return byFilter.filter { it.name.lowercase().contains(needle) }
  }
}
