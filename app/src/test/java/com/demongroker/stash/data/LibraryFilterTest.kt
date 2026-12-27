package com.demongroker.stash.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryFilterTest {
  private val titles = FakeData.titles

  @Test
  fun fakeLibraryMatchesThePocosRealNumbers() {
    assertEquals(9, FakeData.needsSubtitlesCount)
    assertEquals(1, FakeData.heavyFilesCount)
    assertEquals(4, FakeData.newSinceYesterdayCount)
  }

  @Test
  fun noSubsFilterReturnsOnlyBareFilms() {
    val result = LibraryFilter.apply(titles, LibraryFilter.NO_SUBS, "")
    assertEquals(9, result.size)
    assertTrue(result.all { !it.isClip && it.subtitleState == SubtitleState.MISSING })
  }

  @Test
  fun heavyFilterFindsTheOneOutlier() {
    val result = LibraryFilter.apply(titles, LibraryFilter.HEAVY, "")
    assertEquals(listOf("Viewer Discretion Advised"), result.map { it.name })
  }

  @Test
  fun clipsFilterReturnsOnlyClips() {
    val result = LibraryFilter.apply(titles, LibraryFilter.CLIPS, "")
    assertEquals(5, result.size)
    assertTrue(result.all { it.isClip })
  }

  @Test
  fun searchIsCaseInsensitiveAndTrimmed() {
    val result = LibraryFilter.apply(titles, LibraryFilter.ALL, "  idiots ")
    assertEquals(listOf("3 Idiots"), result.map { it.name })
  }

  @Test
  fun unknownSearchReturnsEmptyList() {
    assertTrue(LibraryFilter.apply(titles, LibraryFilter.ALL, "no-such-title").isEmpty())
  }

  @Test
  fun noArtworkFilterSkipsTitlesThatHavePosters() {
    val withPoster = titles.first().copy(posterUri = "content://stash/poster")
    val mixed = listOf(withPoster) + titles.drop(1)
    val result = LibraryFilter.apply(mixed, LibraryFilter.NO_ARTWORK, "")
    assertEquals(titles.size - 1, result.size)
    assertTrue(result.none { it.id == withPoster.id })
  }
}
