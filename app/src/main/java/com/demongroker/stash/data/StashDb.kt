package com.demongroker.stash.data

import android.content.Context
import android.net.Uri
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.first

/** One scanned video file, as persisted by Room. */
@Entity(tableName = "titles")
data class TitleEntity(
  @PrimaryKey val id: String,
  val uri: String,
  val path: String,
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
  val subtitleState: String,
  val driftSeconds: Int,
  val embeddedTracks: Int,
  val externalSub: String?,
  val detail: String,
  val posterHue: Int,
  val posterUri: String? = null,
)

@Dao
interface TitleDao {
  @Query("SELECT * FROM titles ORDER BY isClip ASC, name ASC")
  suspend fun all(): List<TitleEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(items: List<TitleEntity>)

  @Query("DELETE FROM titles")
  suspend fun clear()
}

@Database(entities = [TitleEntity::class], version = 2, exportSchema = false)
abstract class StashDb : RoomDatabase() {
  abstract fun dao(): TitleDao

  companion object {
    @Volatile
    private var instance: StashDb? = null

    private val MIGRATION_1_2 = object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE titles ADD COLUMN posterUri TEXT")
      }
    }

    fun get(context: Context): StashDb =
      instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          StashDb::class.java,
          "stash.db",
        ).addMigrations(MIGRATION_1_2).build().also { instance = it }
      }
  }
}

private val Context.stashPreferences by preferencesDataStore(name = "stash_prefs")

/** Persists the user-granted SAF tree URIs (Add folder keeps several trees). */
object SafStore {
  private val TREE_KEY = stringPreferencesKey("subtitle_tree_uri")
  private val TREES_KEY = stringSetPreferencesKey("subtitle_tree_uris")
  private val SUB_COUNT_KEY = androidx.datastore.preferences.core.intPreferencesKey("subtitle_file_count")

  suspend fun trees(context: Context): List<Uri> {
    val prefs = context.stashPreferences.data.first()
    val set = prefs[TREES_KEY].orEmpty().ifEmpty {
      prefs[TREE_KEY]?.let { setOf(it) }.orEmpty()
    }
    return set.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
  }

  suspend fun tree(context: Context): Uri? = trees(context).firstOrNull()

  suspend fun setTree(context: Context, uri: Uri) {
    context.stashPreferences.edit {
      it[TREES_KEY] = setOf(uri.toString())
      it[TREE_KEY] = uri.toString()
    }
  }

  /** Last completed SAF walk's subtitle file count (shown while a new scan runs). */
  suspend fun subtitleCount(context: Context): Int =
    context.stashPreferences.data.first()[SUB_COUNT_KEY] ?: 0

  suspend fun setSubtitleCount(context: Context, count: Int) {
    context.stashPreferences.edit { it[SUB_COUNT_KEY] = count }
  }

  /** Add folder: keeps existing grants and adds this tree (deduped). Returns all trees. */
  suspend fun addTree(context: Context, uri: Uri): List<Uri> {
    val existing = trees(context).map { it.toString() }.toMutableSet()
    existing.add(uri.toString())
    context.stashPreferences.edit {
      it[TREES_KEY] = existing
      it[TREE_KEY] = existing.first()
    }
    return existing.mapNotNull { runCatching { Uri.parse(it) }.getOrNull() }
  }
}

fun TitleEntity.toStashTitle(): StashTitle {
  val state = runCatching { SubtitleState.valueOf(subtitleState) }.getOrDefault(SubtitleState.NOT_SCANNED)
  val tracks = buildList {
    if (state == SubtitleState.DRIFT || state == SubtitleState.MISMATCH || (state == SubtitleState.OK && externalSub != null)) {
      add(SubtitleTrack("ext", detail, state))
    }
    if (embeddedTracks > 0) {
      add(SubtitleTrack("embedded", "$embeddedTracks embedded track${if (embeddedTracks > 1) "s" else ""}", SubtitleState.OK))
    }
  }
  return StashTitle(
    id = id,
    name = name,
    year = year,
    isClip = isClip,
    sizeBytes = sizeBytes,
    durationMs = durationMs,
    bitrateKbps = bitrateKbps,
    width = width,
    height = height,
    vcodec = vcodec,
    addedDaysAgo = addedDaysAgo,
    subtitleState = state,
    driftSeconds = driftSeconds,
    tracks = tracks,
    posterHue = posterHue,
    path = path,
    embeddedTracks = embeddedTracks,
    externalSub = externalSub,
    detail = detail,
    posterUri = posterUri,
    videoUri = uri.ifBlank { null },
  )
}

fun StashTitle.toEntity(uri: String?, detail: String = ""): TitleEntity = TitleEntity(
  id = id,
  uri = uri ?: "",
  path = path,
  name = name,
  year = year,
  isClip = isClip,
  sizeBytes = sizeBytes,
  durationMs = durationMs,
  bitrateKbps = bitrateKbps,
  width = width,
  height = height,
  vcodec = vcodec,
  addedDaysAgo = addedDaysAgo,
  subtitleState = subtitleState.name,
  driftSeconds = driftSeconds,
  embeddedTracks = embeddedTracks,
  externalSub = externalSub,
  detail = detail,
  posterHue = posterHue,
  posterUri = posterUri,
)
