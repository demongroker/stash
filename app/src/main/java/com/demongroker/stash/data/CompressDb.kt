package com.demongroker.stash.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase

/** One compress job, persisted so a kill/freeze never loses it. */
@Entity(tableName = "compress_jobs")
data class CompressJobEntity(
  @PrimaryKey val id: String,
  val titleId: String,
  val titleName: String,
  val titlePath: String,
  val sourceUri: String,
  val sourceSize: Long,
  val durationMs: Long,
  val bitrateKbps: Int,
  val status: String, // QUEUED / RUNNING / PAUSED / VERIFYING / DONE / FAILED / CANCELLED / REMOVING
  val progress: Float = 0f,
  val framesDone: Int = 0,
  val framesTotal: Int = 0,
  val outputUri: String? = null,
  val outputName: String? = null,
  val outputSize: Long = 0L,
  val message: String? = null,
  val fps: Float = 0f,
  val createdAt: Long = System.currentTimeMillis(),
  val updatedAt: Long = System.currentTimeMillis(),
)

@Dao
interface CompressDao {
  @Query("SELECT * FROM compress_jobs ORDER BY createdAt DESC")
  suspend fun all(): List<CompressJobEntity>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun upsert(job: CompressJobEntity)

  @Query("DELETE FROM compress_jobs WHERE id = :id")
  suspend fun delete(id: String)
}

@Database(entities = [CompressJobEntity::class], version = 1, exportSchema = false)
abstract class CompressDb : RoomDatabase() {
  abstract fun dao(): CompressDao

  companion object {
    @Volatile
    private var instance: CompressDb? = null

    fun get(context: Context): CompressDb =
      instance ?: synchronized(this) {
        instance ?: Room.databaseBuilder(
          context.applicationContext,
          CompressDb::class.java,
          "compress.db",
        ).build().also { instance = it }
      }
  }
}
