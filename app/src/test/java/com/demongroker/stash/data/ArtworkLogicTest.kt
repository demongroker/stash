package com.demongroker.stash.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtworkLogicTest {
  private val video = "Stash/Films/3 Idiots (2009)/3 Idiots (2009).mkv"

  @Test
  fun picksVideoStemArtworkBeforePoster() {
    val files = listOf(
      ArtworkFile("3 Idiots (2009)", "poster.jpg", "content://poster"),
      ArtworkFile("3 Idiots (2009)", "3 Idiots (2009).webp", "content://stem"),
    )
    assertEquals("content://stem", ArtworkLogic.pick(files, video)?.uri)
  }

  @Test
  fun fallsBackThroughPosterFolderCover() {
    val files = listOf(
      ArtworkFile("3 Idiots (2009)", "cover.png", "content://cover"),
      ArtworkFile("3 Idiots (2009)", "folder.jpg", "content://folder"),
      ArtworkFile("3 Idiots (2009)", "poster.webp", "content://poster"),
    )
    assertEquals("content://poster", ArtworkLogic.pick(files, video)?.uri)
  }

  @Test
  fun ignoresNonArtworkImages() {
    val files = listOf(
      ArtworkFile("3 Idiots (2009)", "fanart.jpg", "content://fanart"),
      ArtworkFile("3 Idiots (2009)", "backdrop.jpg", "content://backdrop"),
      ArtworkFile("3 Idiots (2009)", "screenshot.png", "content://shot"),
    )
    assertNull(ArtworkLogic.pick(files, video))
  }

  @Test
  fun matchesFolderCaseInsensitivelyAndRejectsOtherFolders() {
    val files = listOf(
      ArtworkFile("3 idiots (2009)", "poster.jpg", "content://right"),
      ArtworkFile("Other Film (2009)", "poster.jpg", "content://wrong"),
    )
    assertEquals("content://right", ArtworkLogic.pick(files, video)?.uri)
  }

  @Test
  fun acceptsPosterWebpAndRejectsNonImage() {
    assertTrue(ArtworkLogic.isImageFile("poster.webp"))
    assertFalse(ArtworkLogic.isImageFile("poster.txt"))
    assertTrue(ArtworkLogic.isArtworkName("3 Idiots (2009)-poster.jpg", "3 idiots (2009)"))
  }

  @Test
  fun folderAndStemParsing() {
    assertEquals("3 idiots (2009)", ArtworkLogic.videoFolder(video))
    assertEquals("3 idiots (2009)", ArtworkLogic.videoStem(video))
  }
}
