package com.example.data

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
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "transfer_history")
data class TransferHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val roomId: String,
    val direction: String, // SEND or RECEIVE
    val fileSummary: String,
    val fileCount: Int,
    val totalBytes: Long,
    val peerDeviceName: String,
    val connectionType: String,
    val status: String,
    val sha256Preview: String,
    val timestampMs: Long
)

@Dao
interface TransferHistoryDao {
    @Query("SELECT * FROM transfer_history ORDER BY timestampMs DESC")
    fun getAllHistory(): Flow<List<TransferHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: TransferHistoryEntity)

    @Query("DELETE FROM transfer_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transfer_history")
    suspend fun clearAll()
}

@Database(
    entities = [TransferHistoryEntity::class],
    version = 1,
    exportSchema = false
)
abstract class SharePizzaDatabase : RoomDatabase() {
    abstract fun transferHistoryDao(): TransferHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: SharePizzaDatabase? = null

        fun getInstance(context: Context): SharePizzaDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SharePizzaDatabase::class.java,
                    "sharepizza_local.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class TransferHistoryRepository(private val dao: TransferHistoryDao) {
    val history: Flow<List<TransferHistoryEntity>> = dao.getAllHistory()

    suspend fun insert(record: TransferHistoryEntity) = dao.insertRecord(record)

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun clearAll() = dao.clearAll()
}
