package dev.t3memo.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

object MemoStatus {
    const val RECORDED = "recorded"
    const val TRANSCRIBING = "transcribing"
    const val DRAFT = "draft"
    const val QUEUED = "queued"
    const val SENT = "sent"
    const val FAILED = "failed"
}

/** [id] doubles as the `clientRequestId` retry key of `t3_thread_launch`. */
@Entity(tableName = "memos")
data class Memo(
    @PrimaryKey val id: String,
    val createdAt: Long,
    val audioPath: String,
    val durationMs: Long,
    val text: String = "",
    val status: String = MemoStatus.RECORDED,
    val projectId: String? = null,
    val projectName: String? = null,
    val threadId: String? = null,
    val threadLink: String? = null,
    val error: String? = null,
)

@Dao
interface MemoDao {
    @Query("SELECT * FROM memos ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<Memo>>

    @Query("SELECT * FROM memos WHERE id = :id")
    fun observe(id: String): Flow<Memo?>

    @Query("SELECT * FROM memos WHERE id = :id")
    suspend fun get(id: String): Memo?

    @Query("SELECT * FROM memos WHERE status = :status ORDER BY createdAt ASC")
    suspend fun byStatus(status: String): List<Memo>

    @Upsert
    suspend fun upsert(memo: Memo)

    @Query("UPDATE memos SET status = '${MemoStatus.DRAFT}', error = NULL WHERE status = '${MemoStatus.QUEUED}'")
    suspend fun unqueue()

    @Query("DELETE FROM memos WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(entities = [Memo::class], version = 1, exportSchema = false)
abstract class Db : RoomDatabase() {
    abstract fun memos(): MemoDao

    companion object {
        fun create(context: Context): Db =
            Room.databaseBuilder(context, Db::class.java, "t3memo.db").build()
    }
}
