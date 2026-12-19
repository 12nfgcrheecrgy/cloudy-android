package moe.cloudy.android.data.store

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update

/** One song the listener played, kept locally for the weekly report and 听歌排行. */
@Entity(tableName = "listen_events")
data class ListenEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long = 0,
    val trackId: Long = 0,
    val name: String = "",
    val artist: String = "",
    val source: String = "",
    /** Unix milliseconds when it started. */
    val atMs: Long = 0,
    /** How much of it was heard. */
    val playedMs: Long = 0,
    /** Whether it was sent to NetEase's listening record. */
    val reported: Boolean = false,
)

/** What analysis found in a song, keyed by its id and quality. */
@Entity(tableName = "track_analysis")
data class AnalysisEntity(
    @PrimaryKey val key: String,
    val trackId: Long = 0,
    val bpm: Double = 0.0,
    val keyName: String = "",
    val lufs: Double = 0.0,
    val peak: Double = 0.0,
    val chorusStartMs: Long = -1,
    val chorusEndMs: Long = -1,
    val introEndMs: Long = -1,
    val analyzedAt: Long = 0,
)

/** A song 听歌识曲 recognized, saved on this phone only. */
@Entity(tableName = "recognition_history")
data class RecognitionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val trackId: Long = 0,
    val name: String = "",
    val artist: String = "",
    val cover: String = "",
    val atMs: Long = 0,
    /** The raw track JSON, so the row can play it again. */
    val trackJson: String = "",
)

/** A queued download or upload, persisted across launches. */
@Entity(tableName = "jobs")
data class JobEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String = "",
    val payload: String = "",
    /** waiting, running, failed or done. */
    val state: String = "waiting",
    val attempts: Int = 0,
    val error: String = "",
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
)

/** A cached private message, so reopening a conversation shows it before the network. */
@Entity(tableName = "private_messages")
data class PrivateMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: Long = 0,
    val fromUserId: Long = 0,
    val nickname: String = "",
    val content: String = "",
    val atMs: Long = 0,
    val sent: Boolean = true,
    val read: Boolean = false,
    val accountId: Long = 0,
)

@Dao
interface ListenDao {
    @Insert
    suspend fun insert(event: ListenEventEntity): Long

    @Update
    suspend fun update(event: ListenEventEntity)

    @Query("SELECT * FROM listen_events WHERE reported = 0 ORDER BY id LIMIT :limit")
    suspend fun unreported(limit: Int = 50): List<ListenEventEntity>

    @Query("SELECT * FROM listen_events WHERE accountId = :uid AND atMs >= :fromMs ORDER BY atMs")
    suspend fun since(uid: Long, fromMs: Long): List<ListenEventEntity>

    @Query("SELECT * FROM listen_events WHERE accountId = :uid ORDER BY atMs DESC LIMIT :limit")
    suspend fun latest(uid: Long, limit: Int = 100): List<ListenEventEntity>

    @Query("DELETE FROM listen_events WHERE accountId = :uid")
    suspend fun clearAccount(uid: Long)

    @Query("DELETE FROM listen_events WHERE atMs < :beforeMs")
    suspend fun trim(beforeMs: Long)
}

@Dao
interface AnalysisDao {
    @Query("SELECT * FROM track_analysis WHERE key = :key")
    suspend fun get(key: String): AnalysisEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: AnalysisEntity)

    @Query("DELETE FROM track_analysis WHERE analyzedAt < :before")
    suspend fun trim(before: Long)
}

@Dao
interface RecognitionDao {
    @Insert
    suspend fun insert(entity: RecognitionEntity): Long

    @Query("SELECT * FROM recognition_history ORDER BY atMs DESC LIMIT :limit")
    suspend fun latest(limit: Int = 50): List<RecognitionEntity>

    @Query("DELETE FROM recognition_history WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM recognition_history")
    suspend fun clear()
}

@Dao
interface JobDao {
    @Insert
    suspend fun insert(entity: JobEntity): Long

    @Update
    suspend fun update(entity: JobEntity)

    @Query("SELECT * FROM jobs WHERE state IN ('waiting','failed') ORDER BY id")
    suspend fun pending(): List<JobEntity>

    @Query("SELECT * FROM jobs ORDER BY id DESC")
    suspend fun all(): List<JobEntity>

    @Query("DELETE FROM jobs WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface PrivateMessageDao {
    @Insert
    suspend fun insert(entity: PrivateMessageEntity): Long

    @Query("SELECT * FROM private_messages WHERE sessionId = :session AND accountId = :uid ORDER BY atMs")
    suspend fun with(session: Long, uid: Long): List<PrivateMessageEntity>

    @Query("DELETE FROM private_messages WHERE accountId = :uid")
    suspend fun clearAccount(uid: Long)
}

@Database(
    entities = [
        ListenEventEntity::class,
        AnalysisEntity::class,
        RecognitionEntity::class,
        JobEntity::class,
        PrivateMessageEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun listen(): ListenDao
    abstract fun analysis(): AnalysisDao
    abstract fun recognition(): RecognitionDao
    abstract fun jobs(): JobDao
    abstract fun messages(): PrivateMessageDao
}
