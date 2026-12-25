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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    val autoAccept: Boolean = false,
    val safetyVerified: Boolean = false,
    val meshPublicKey: String = "",
    val trustedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "mesh_messages")
data class MeshMessageEntity(
    @PrimaryKey val msgId: String,
    val senderAlias: String,
    val senderFingerprint: String,
    val senderIp: String,
    val text: String,
    val timestampMs: Long,
    val hopCount: Int = 0,
    val isOutgoing: Boolean = false,
    val targetFingerprint: String = "",
    val isEncrypted: Boolean = false,
    val isPending: Boolean = false,
    val attachmentType: String = "", // "", "VOICE", "IMAGE"
    val attachmentPath: String = "",
    val attachmentDurationSec: Int = 0,
    val expiresAtMs: Long = 0L,
    val burnAfterRead: Boolean = false,
)

@Entity(tableName = "pending_mesh_queue")
data class PendingMeshPacketEntity(
    @PrimaryKey val msgId: String,
    val targetFingerprint: String,
    val rawPacketJson: String,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Dao
interface TransferHistoryDao {
    @Query("SELECT * FROM transfer_history ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<TransferRecordEntity>>

    @Query("SELECT * FROM transfer_history ORDER BY timestampMs DESC")
    suspend fun getAllSnapshot(): List<TransferRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: TransferRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<TransferRecordEntity>)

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

    @Query("UPDATE trusted_peers SET autoAccept = :autoAccept WHERE fingerprint = :fingerprint")
    suspend fun setAutoAccept(fingerprint: String, autoAccept: Boolean)

    @Query("UPDATE trusted_peers SET safetyVerified = :verified, meshPublicKey = :meshPubKey WHERE fingerprint = :fingerprint")
    suspend fun setSafetyVerified(fingerprint: String, verified: Boolean, meshPubKey: String)

    @Query("DELETE FROM trusted_peers WHERE fingerprint = :fingerprint")
    suspend fun delete(fingerprint: String)
}

@Dao
interface MeshMessageDao {
    @Query("SELECT * FROM mesh_messages ORDER BY timestampMs ASC")
    fun observeAll(): Flow<List<MeshMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(message: MeshMessageEntity): Long

    @Query("UPDATE mesh_messages SET isPending = 0 WHERE msgId = :msgId")
    suspend fun markDelivered(msgId: String)

    @Query("DELETE FROM mesh_messages WHERE msgId = :msgId")
    suspend fun deleteById(msgId: String)

    @Query("SELECT * FROM mesh_messages WHERE expiresAtMs > 0 AND expiresAtMs <= :nowMs")
    suspend fun getExpired(nowMs: Long): List<MeshMessageEntity>

    @Query("DELETE FROM mesh_messages WHERE expiresAtMs > 0 AND expiresAtMs <= :nowMs")
    suspend fun deleteExpired(nowMs: Long): Int

    @Query("DELETE FROM mesh_messages")
    suspend fun clearAll()
}

@Dao
interface PendingMeshQueueDao {
    @Query("SELECT * FROM pending_mesh_queue ORDER BY createdAtMs ASC")
    fun observeAll(): Flow<List<PendingMeshPacketEntity>>

    @Query("SELECT * FROM pending_mesh_queue WHERE targetFingerprint = :fp ORDER BY createdAtMs ASC")
    suspend fun getForTarget(fp: String): List<PendingMeshPacketEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(packet: PendingMeshPacketEntity)

    @Query("DELETE FROM pending_mesh_queue WHERE msgId = :msgId")
    suspend fun delete(msgId: String)

    @Query("DELETE FROM pending_mesh_queue")
    suspend fun clearAll()
}

private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE trusted_peers ADD COLUMN autoAccept INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS mesh_messages (
                msgId TEXT NOT NULL PRIMARY KEY,
                senderAlias TEXT NOT NULL,
                senderFingerprint TEXT NOT NULL,
                senderIp TEXT NOT NULL,
                text TEXT NOT NULL,
                timestampMs INTEGER NOT NULL,
                hopCount INTEGER NOT NULL DEFAULT 0,
                isOutgoing INTEGER NOT NULL DEFAULT 0,
                targetFingerprint TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
    }
}

private val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE mesh_messages ADD COLUMN isEncrypted INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE mesh_messages ADD COLUMN isPending INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS pending_mesh_queue (
                msgId TEXT NOT NULL PRIMARY KEY,
                targetFingerprint TEXT NOT NULL,
                rawPacketJson TEXT NOT NULL,
                createdAtMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }
}

private val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE trusted_peers ADD COLUMN safetyVerified INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE trusted_peers ADD COLUMN meshPublicKey TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE mesh_messages ADD COLUMN attachmentType TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE mesh_messages ADD COLUMN attachmentPath TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE mesh_messages ADD COLUMN attachmentDurationSec INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE mesh_messages ADD COLUMN expiresAtMs INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE mesh_messages ADD COLUMN burnAfterRead INTEGER NOT NULL DEFAULT 0")
    }
}

@Database(
    entities = [
        TransferRecordEntity::class,
        TrustedPeerEntity::class,
        MeshMessageEntity::class,
        PendingMeshPacketEntity::class,
    ],
    version = 4,
    exportSchema = false,
)
abstract class FluxDatabase : RoomDatabase() {
    abstract fun transferHistoryDao(): TransferHistoryDao
    abstract fun trustedPeerDao(): TrustedPeerDao
    abstract fun meshMessageDao(): MeshMessageDao
    abstract fun pendingMeshQueueDao(): PendingMeshQueueDao

    companion object {
        @Volatile
        private var INSTANCE: FluxDatabase? = null

        fun getInstance(context: Context): FluxDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FluxDatabase::class.java,
                    "fluxdrop_local.db",
                ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}

class TransferHistoryRepository(private val database: FluxDatabase) {
    val history: Flow<List<TransferRecordEntity>> = database.transferHistoryDao().observeAll()
    val trustedPeers: Flow<List<TrustedPeerEntity>> = database.trustedPeerDao().observeAll()
    val meshMessages: Flow<List<MeshMessageEntity>> = database.meshMessageDao().observeAll()
    val pendingMeshQueue: Flow<List<PendingMeshPacketEntity>> = database.pendingMeshQueueDao().observeAll()

    suspend fun getHistorySnapshot(): List<TransferRecordEntity> =
        database.transferHistoryDao().getAllSnapshot()

    suspend fun recordTransfer(entity: TransferRecordEntity) {
        database.transferHistoryDao().insert(entity)
    }

    suspend fun importTransfers(entities: List<TransferRecordEntity>) {
        database.transferHistoryDao().insertAll(entities)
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

    suspend fun setPeerAutoAccept(fingerprint: String, autoAccept: Boolean) {
        database.trustedPeerDao().setAutoAccept(fingerprint, autoAccept)
    }

    suspend fun setPeerSafetyVerified(fingerprint: String, verified: Boolean, meshPubKey: String) {
        database.trustedPeerDao().setSafetyVerified(fingerprint, verified, meshPubKey)
    }

    suspend fun untrustPeer(fingerprint: String) {
        database.trustedPeerDao().delete(fingerprint)
    }

    suspend fun insertMeshMessage(entity: MeshMessageEntity): Boolean =
        database.meshMessageDao().insertIgnore(entity) != -1L

    suspend fun markMeshDelivered(msgId: String) {
        database.meshMessageDao().markDelivered(msgId)
    }

    suspend fun deleteMeshMessage(msgId: String) {
        database.meshMessageDao().deleteById(msgId)
    }

    suspend fun purgeExpiredMeshMessages(nowMs: Long): List<MeshMessageEntity> {
        val expired = database.meshMessageDao().getExpired(nowMs)
        if (expired.isNotEmpty()) database.meshMessageDao().deleteExpired(nowMs)
        return expired
    }

    suspend fun enqueuePendingPacket(packet: PendingMeshPacketEntity) {
        database.pendingMeshQueueDao().enqueue(packet)
    }

    suspend fun getPendingForTarget(fp: String): List<PendingMeshPacketEntity> =
        database.pendingMeshQueueDao().getForTarget(fp)

    suspend fun removePendingPacket(msgId: String) {
        database.pendingMeshQueueDao().delete(msgId)
    }

    suspend fun clearMeshMessages() {
        database.meshMessageDao().clearAll()
        database.pendingMeshQueueDao().clearAll()
    }
}
