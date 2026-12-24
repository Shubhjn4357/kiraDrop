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
data class TransferRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val direction: String, // "SEND" or "RECEIVE"
    val status: String,    // "COMPLETED", "FAILED", "CANCELLED", "DECLINED"
    val peerAlias: String,
    val peerPlatform: String,
    val peerIp: String,
    val localUri: String? = null,
    val textPreview: String? = null,
    val sha256: String? = null,
    val timestampMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "trusted_peers")
data class TrustedPeerEntity(
    @PrimaryKey val fingerprint: String,
    val alias: String,
    val lastIp: String,
    val lastPort: Int,
    val deviceType: String,
    val trustedAtMs: Long = System.currentTimeMillis(),
)

@Dao
interface TransferHistoryDao {
    @Query("SELECT * FROM transfer_history ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<TransferRecordEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: TransferRecordEntity): Long

    @Query("DELETE FROM transfer_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transfer_history")
    suspend fun clearAll()
}

@Dao
interface TrustedPeerDao {
    @Query("SELECT * FROM trusted_peers ORDER BY trustedAtMs DESC")
    fun observeAll(): Flow<List<TrustedPeerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(peer: TrustedPeerEntity)

    @Query("DELETE FROM trusted_peers WHERE fingerprint = :fingerprint")
    suspend fun delete(fingerprint: String)
}

@Database(
    entities = [TransferRecordEntity::class, TrustedPeerEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class FluxDatabase : RoomDatabase() {
    abstract fun transferHistoryDao(): TransferHistoryDao
    abstract fun trustedPeerDao(): TrustedPeerDao

    companion object {
        @Volatile
        private var INSTANCE: FluxDatabase? = null

        fun getInstance(context: Context): FluxDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FluxDatabase::class.java,
                    "fluxdrop_local.db",
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}

class TransferHistoryRepository(private val database: FluxDatabase) {
    val history: Flow<List<TransferRecordEntity>> = database.transferHistoryDao().observeAll()
    val trustedPeers: Flow<List<TrustedPeerEntity>> = database.trustedPeerDao().observeAll()

    suspend fun recordTransfer(entity: TransferRecordEntity) {
        database.transferHistoryDao().insert(entity)
    }

    suspend fun deleteTransfer(id: Long) {
        database.transferHistoryDao().deleteById(id)
    }

    suspend fun clearHistory() {
        database.transferHistoryDao().clearAll()
    }

    suspend fun trustPeer(peer: TrustedPeerEntity) {
        database.trustedPeerDao().upsert(peer)
    }

    suspend fun untrustPeer(fingerprint: String) {
        database.trustedPeerDao().delete(fingerprint)
    }
}
