package com.demongroker.stash.data

/** Subtitle health verdict shown as the poster badge. */
enum class SubtitleState { OK, DRIFT, MISSING, NOT_SCANNED, MISMATCH }

data class SubtitleTrack(
  val language: String,
  val verdict: String,
  val state: SubtitleState,
)

data class StashTitle(
  val id: String,
  val name: String,
  val year: Int?,
  val isClip: Boolean,
  val sizeBytes: Long,
  val durationMs: Long,
  val bitrateKbps: Int,
  val width: Int,
  val height: Int,
  val vcodec: String,
  val addedDaysAgo: Int,
  val subtitleState: SubtitleState,
  val driftSeconds: Int = 0,
  val tracks: List<SubtitleTrack> = emptyList(),
  val posterHue: Int,
  /** Absolute path or MediaStore relative path (real index only). */
  val path: String = "",
  /** Embedded subtitle track count from MediaExtractor (real index only). */
  val embeddedTracks: Int = 0,
  /** Matched external subtitle file name, if any (SAF scan). */
  val externalSub: String? = null,
  /** One-line subtitle verdict detail for the Detail screen. */
  val detail: String = "",
  /** Local poster image URI found by the SAF artwork walk, if any. */
  val posterUri: String? = null,
  /** SAF video URI used to generate an automatic frame thumbnail when no poster exists. */
  val videoUri: String? = null,
)

/**
 * M0 shows the shell with numbers shaped like the real POCO scan: 9 films with no subtitles,
 * one heavy outlier (4.5 GB / 5.5 Mbps / 1080p) and a handful of same-day clips.
 * Replaced by the MediaStore index in M1.
 */
object FakeData {
  const val STORAGE_TOTAL_BYTES = 512L * 1024 * 1024 * 1024
  const val STORAGE_FREE_BYTES = 89L * 1024 * 1024 * 1024
  const val HEAT_CELSIUS = 68
  const val BATTERY_PERCENT = 78

  private const val GB = 1024L * 1024 * 1024
  private const val MIN = 60_000L
  private const val HOUR = 3_600_000L

  val titles: List<StashTitle> = listOf(
    film("dune-2", "Dune: Part Two", 2024, 4.1 * GB, 2 * HOUR + 46 * MIN, 1850, 1920, 1080, "H.264", 4, SubtitleState.MISSING, 28),
    film("interstellar", "Interstellar", 2014, 3.6 * GB, 2 * HOUR + 49 * MIN, 1700, 1920, 1080, "H.264", 3, SubtitleState.MISSING, 208),
    film("spirited-away", "Spirited Away", 2001, 2.2 * GB, 2 * HOUR + 5 * MIN, 1420, 1920, 1080, "H.264", 2, SubtitleState.MISSING, 165),
    film("the-batman", "The Batman", 2022, 4.4 * GB, 2 * HOUR + 56 * MIN, 2050, 1920, 1080, "H.264", 6, SubtitleState.MISSING, 344),
    film("parasite", "Parasite", 2019, 2.6 * GB, 2 * HOUR + 12 * MIN, 1580, 1920, 1080, "H.264", 5, SubtitleState.MISSING, 12),
    film("arrival", "Arrival", 2016, 2.4 * GB, 1 * HOUR + 56 * MIN, 1650, 1920, 1080, "H.264", 9, SubtitleState.MISSING, 210),
    film("whiplash", "Whiplash", 2014, 1.9 * GB, 1 * HOUR + 47 * MIN, 1450, 1920, 1080, "H.264", 7, SubtitleState.MISSING, 276),
    film("oppenheimer", "Oppenheimer", 2023, 4.8 * GB, 3 * HOUR + 1 * MIN, 2150, 1920, 1080, "H.264", 8, SubtitleState.MISSING, 36),
    film("inception", "Inception", 2010, 2.9 * GB, 2 * HOUR + 28 * MIN, 1560, 1920, 1080, "H.264", 10, SubtitleState.MISSING, 218),
    film(
      id = "3-idiots",
      name = "3 Idiots",
      year = 2009,
      sizeBytes = 3.3 * GB,
      durationMs = 2 * HOUR + 50 * MIN,
      bitrateKbps = 1610,
      width = 1920,
      height = 1080,
      vcodec = "H.264",
      addedDaysAgo = 1,
      subtitleState = SubtitleState.DRIFT,
      driftSeconds = 12,
      posterHue = 40,
      tracks = listOf(
        SubtitleTrack("en", "12 s early at the last cue", SubtitleState.DRIFT),
        SubtitleTrack("en", "Second English variant, 5 s late", SubtitleState.DRIFT),
        SubtitleTrack("id", "Matches duration", SubtitleState.OK),
      ),
    ),
    film(
      id = "mad-max-fury-road",
      name = "Mad Max: Fury Road",
      year = 2015,
      sizeBytes = 2.7 * GB,
      durationMs = 2 * HOUR,
      bitrateKbps = 1810,
      width = 1920,
      height = 1080,
      vcodec = "H.264",
      addedDaysAgo = 12,
      subtitleState = SubtitleState.OK,
      posterHue = 18,
      tracks = listOf(SubtitleTrack("en", "Matches duration", SubtitleState.OK)),
    ),
    film(
      id = "blade-runner-2049",
      name = "Blade Runner 2049",
      year = 2017,
      sizeBytes = 4.2 * GB,
      durationMs = 2 * HOUR + 44 * MIN,
      bitrateKbps = 1930,
      width = 1920,
      height = 1080,
      vcodec = "H.264",
      addedDaysAgo = 14,
      subtitleState = SubtitleState.OK,
      posterHue = 30,
      tracks = listOf(SubtitleTrack("en", "Matches duration", SubtitleState.OK)),
    ),
    StashTitle(
      id = "viewer-discretion-advised",
      name = "Viewer Discretion Advised",
      year = null,
      isClip = true,
      sizeBytes = 4_831_838_208L, // 4.5 GiB
      durationMs = 1 * HOUR + 49 * MIN,
      bitrateKbps = 5520,
      width = 1920,
      height = 1080,
      vcodec = "H.264",
      addedDaysAgo = 2,
      subtitleState = SubtitleState.MISSING,
      posterHue = 350,
    ),
    clip("clip-rooftop", "Clip — Rooftop", 0, 290_000_000L, 24), 
    clip("clip-market", "Clip — Market", 0, 180_000_000L, 128),
    clip("clip-night-ride", "Clip — Night Ride", 0, 240_000_000L, 258),
    clip("clip-harbor", "Clip — Harbor", 0, 150_000_000L, 200),
  )

  val needsSubtitlesCount: Int = titles.count { !it.isClip && it.subtitleState == SubtitleState.MISSING }
  val heavyFilesCount: Int = titles.count { it.bitrateKbps >= 3000 }
  val newSinceYesterdayCount: Int = titles.count { it.addedDaysAgo == 0 }

  fun findTitle(id: String): StashTitle? = titles.firstOrNull { it.id == id }

  private fun film(
    id: String,
    name: String,
    year: Int,
    sizeBytes: Double,
    durationMs: Long,
    bitrateKbps: Int,
    width: Int,
    height: Int,
    vcodec: String,
    addedDaysAgo: Int,
    subtitleState: SubtitleState,
    posterHue: Int,
    driftSeconds: Int = 0,
    tracks: List<SubtitleTrack> = emptyList(),
  ) = StashTitle(
    id = id,
    name = name,
    year = year,
    isClip = false,
    sizeBytes = sizeBytes.toLong(),
    durationMs = durationMs,
    bitrateKbps = bitrateKbps,
    width = width,
    height = height,
    vcodec = vcodec,
    addedDaysAgo = addedDaysAgo,
    subtitleState = subtitleState,
    driftSeconds = driftSeconds,
    tracks = tracks,
    posterHue = posterHue,
  )

  private fun clip(
    id: String,
    name: String,
    addedDaysAgo: Int,
    sizeBytes: Long,
    posterHue: Int,
  ) = StashTitle(
    id = id,
    name = name,
    year = null,
    isClip = true,
    sizeBytes = sizeBytes,
    durationMs = 12 * MIN,
    bitrateKbps = 1320,
    width = 1280,
    height = 720,
    vcodec = "H.264",
    addedDaysAgo = addedDaysAgo,
    subtitleState = SubtitleState.MISSING,
    posterHue = posterHue,
  )
}
