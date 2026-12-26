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
    val isStarred: Boolean = false,
    val reaction: String = "",
    val isEdited: Boolean = false,
    val isPinned: Boolean = false,
    val isRead: Boolean = false,
    val channelName: String = "",
)

@Entity(tableName = "pending_mesh_queue")
data class PendingMeshPacketEntity(
    @PrimaryKey val msgId: String,
    val targetFingerprint: String,
    val rawPacketJson: String,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "peer_preferences")
data class PeerPreferenceEntity(
    @PrimaryKey val fingerprint: String,
    val alias: String = "",
    val isMuted: Boolean = false,
    val chimeName: String = "", // empty = global default ReceiveChime
)

@Entity(tableName = "mesh_channels")
data class MeshChannelEntity(
    @PrimaryKey val name: String,
    val isMuted: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis(),
    val creatorFingerprint: String = "",
    val isPinned: Boolean = false,
    val moderators: String = "", // comma-separated fingerprints
)

@Entity(tableName = "clipboard_history")
data class ClipboardSnippetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val senderAlias: String,
    val timestampMs: Long = System.currentTimeMillis(),
)

@Dao
interface TransferHistoryDao {
    @Query("SELECT * FROM transfer_history ORDER BY timestampMs DESC")
    fun observeAll(): Flow<List<TransferRecordEntity>>

    @Query("SELECT * FROM transfer_history ORDER BY timestampMs DESC")
    suspend fun getAllSnapshot(): List<TransferRecordEntity>

    @Query("SELECT * FROM transfer_history WHERE sha256 = :sha256 AND direction = 'RECEIVE' AND status = 'COMPLETED' ORDER BY timestampMs DESC LIMIT 1")
    suspend fun findReceivedBySha256(sha256: String): TransferRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: TransferRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(records: List<TransferRecordEntity>)

    @Query("DELETE FROM transfer_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transfer_history WHERE timestampMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long): Int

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

    @Query("SELECT * FROM mesh_messages WHERE msgId = :msgId LIMIT 1")
    suspend fun getById(msgId: String): MeshMessageEntity?

    @Query("DELETE FROM mesh_messages WHERE msgId = :msgId")
    suspend fun deleteById(msgId: String)

    @Query("UPDATE mesh_messages SET isStarred = :starred WHERE msgId = :msgId")
    suspend fun setStarred(msgId: String, starred: Boolean)

    @Query("UPDATE mesh_messages SET reaction = :reaction WHERE msgId = :msgId")
    suspend fun setReaction(msgId: String, reaction: String)

    @Query("UPDATE mesh_messages SET text = :newText, isEdited = 1 WHERE msgId = :msgId")
    suspend fun editText(msgId: String, newText: String)

    @Query("UPDATE mesh_messages SET isPinned = :pinned WHERE msgId = :msgId")
    suspend fun setPinned(msgId: String, pinned: Boolean)

    @Query("UPDATE mesh_messages SET isRead = 1, isPending = 0 WHERE msgId = :msgId")
    suspend fun markRead(msgId: String)

    @Query("DELETE FROM mesh_messages WHERE msgId IN (:msgIds)")
    suspend fun deleteByIds(msgIds: List<String>)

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

@Dao
interface PeerPreferenceDao {
    @Query("SELECT * FROM peer_preferences")
    fun observeAll(): Flow<List<PeerPreferenceEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(pref: PeerPreferenceEntity)

    @Query("DELETE FROM peer_preferences WHERE fingerprint = :fingerprint")
    suspend fun delete(fingerprint: String)
}

@Dao
interface MeshChannelDao {
    @Query("SELECT * FROM mesh_channels ORDER BY isPinned DESC, createdAtMs ASC")
    fun observeAll(): Flow<List<MeshChannelEntity>>

    @Query("SELECT * FROM mesh_channels WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): MeshChannelEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(channel: MeshChannelEntity)

    @Query("UPDATE mesh_channels SET isMuted = :muted WHERE name = :name")
    suspend fun setMuted(name: String, muted: Boolean)

    @Query("UPDATE mesh_channels SET isPinned = :pinned WHERE name = :name")
    suspend fun setPinned(name: String, pinned: Boolean)

    @Query("UPDATE mesh_channels SET creatorFingerprint = :newOwner WHERE name = :name")
    suspend fun setCreator(name: String, newOwner: String)

    @Query("UPDATE mesh_channels SET moderators = :mods WHERE name = :name")
    suspend fun setModerators(name: String, mods: String)

    @Query("DELETE FROM mesh_channels WHERE name = :name")
    suspend fun delete(name: String)
}

@Dao
interface ClipboardHistoryDao {
    @Query("SELECT * FROM clipboard_history ORDER BY timestampMs DESC LIMIT 100")
    fun observeAll(): Flow<List<ClipboardSnippetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(snippet: ClipboardSnippetEntity)

    @Query("DELETE FROM clipboard_history WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM clipboard_history")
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

private val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE mesh_messages ADD COLUMN isStarred INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE mesh_messages ADD COLUMN reaction TEXT NOT NULL DEFAULT ''")
    }
}

private val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE mesh_messages ADD COLUMN isEdited INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE mesh_messages ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE mesh_messages ADD COLUMN isRead INTEGER NOT NULL DEFAULT 0")
    }
}

private val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS peer_preferences (
                fingerprint TEXT NOT NULL PRIMARY KEY,
                alias TEXT NOT NULL DEFAULT '',
                isMuted INTEGER NOT NULL DEFAULT 0,
                chimeName TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
    }
}

private val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE mesh_messages ADD COLUMN channelName TEXT NOT NULL DEFAULT ''")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS mesh_channels (
                name TEXT NOT NULL PRIMARY KEY,
                isMuted INTEGER NOT NULL DEFAULT 0,
                createdAtMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS clipboard_history (
                id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                text TEXT NOT NULL,
                senderAlias TEXT NOT NULL,
                timestampMs INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }
}

private val MIGRATION_8_9 = object : Migration(8, 9) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE mesh_channels ADD COLUMN creatorFingerprint TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE mesh_channels ADD COLUMN isPinned INTEGER NOT NULL DEFAULT 0")
    }
}

private val MIGRATION_9_10 = object : Migration(9, 10) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE mesh_channels ADD COLUMN moderators TEXT NOT NULL DEFAULT ''")
    }
}

@Database(
    entities = [
        TransferRecordEntity::class,
        TrustedPeerEntity::class,
        MeshMessageEntity::class,
        PendingMeshPacketEntity::class,
        PeerPreferenceEntity::class,
        MeshChannelEntity::class,
        ClipboardSnippetEntity::class,
    ],
    version = 10,
    exportSchema = false,
)
abstract class FluxDatabase : RoomDatabase() {
    abstract fun transferHistoryDao(): TransferHistoryDao
    abstract fun trustedPeerDao(): TrustedPeerDao
    abstract fun meshMessageDao(): MeshMessageDao
    abstract fun pendingMeshQueueDao(): PendingMeshQueueDao
    abstract fun peerPreferenceDao(): PeerPreferenceDao
    abstract fun meshChannelDao(): MeshChannelDao
    abstract fun clipboardHistoryDao(): ClipboardHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: FluxDatabase? = null

        fun getInstance(context: Context): FluxDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FluxDatabase::class.java,
                    "fluxdrop_local.db",
                ).addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    MIGRATION_7_8,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                )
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
    val peerPreferences: Flow<List<PeerPreferenceEntity>> = database.peerPreferenceDao().observeAll()
    val meshChannels: Flow<List<MeshChannelEntity>> = database.meshChannelDao().observeAll()
    val clipboardHistory: Flow<List<ClipboardSnippetEntity>> = database.clipboardHistoryDao().observeAll()

    suspend fun getHistorySnapshot(): List<TransferRecordEntity> =
        database.transferHistoryDao().getAllSnapshot()

    suspend fun findDuplicateBySha256(sha256: String): TransferRecordEntity? =
        if (sha256.isBlank()) null else database.transferHistoryDao().findReceivedBySha256(sha256)

    suspend fun recordTransfer(entity: TransferRecordEntity) {
        database.transferHistoryDao().insert(entity)
    }

    suspend fun importTransfers(entities: List<TransferRecordEntity>) {
        database.transferHistoryDao().insertAll(entities)
    }

    suspend fun deleteTransfer(id: Long) {
        database.transferHistoryDao().deleteById(id)
    }

    suspend fun purgeHistoryOlderThanDays(days: Int): Int {
        if (days <= 0) return 0
        val cutoff = System.currentTimeMillis() - days.toLong() * 86_400_000L
        return database.transferHistoryDao().deleteOlderThan(cutoff)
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

    suspend fun getMeshMessageById(msgId: String): MeshMessageEntity? =
        database.meshMessageDao().getById(msgId)

    suspend fun deleteMeshMessage(msgId: String) {
        database.meshMessageDao().deleteById(msgId)
    }

    suspend fun setMeshMessageStarred(msgId: String, starred: Boolean) {
        database.meshMessageDao().setStarred(msgId, starred)
    }

    suspend fun setMeshMessageReaction(msgId: String, reaction: String) {
        database.meshMessageDao().setReaction(msgId, reaction)
    }

    suspend fun editMeshMessage(msgId: String, newText: String) {
        database.meshMessageDao().editText(msgId, newText)
    }

    suspend fun setMeshMessagePinned(msgId: String, pinned: Boolean) {
        database.meshMessageDao().setPinned(msgId, pinned)
    }

    suspend fun markMeshMessageRead(msgId: String) {
        database.meshMessageDao().markRead(msgId)
    }

    suspend fun deleteMeshMessages(msgIds: List<String>) {
        if (msgIds.isNotEmpty()) database.meshMessageDao().deleteByIds(msgIds)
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

    suspend fun upsertPeerPreference(pref: PeerPreferenceEntity) {
        database.peerPreferenceDao().upsert(pref)
    }

    suspend fun deletePeerPreference(fingerprint: String) {
        database.peerPreferenceDao().delete(fingerprint)
    }

    suspend fun getMeshChannelByName(name: String): MeshChannelEntity? =
        database.meshChannelDao().getByName(name)

    suspend fun createMeshChannel(name: String, creatorFingerprint: String = "") {
        val clean = name.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "").take(20)
        if (clean.isNotEmpty()) {
            database.meshChannelDao().insertIgnore(
                MeshChannelEntity(name = clean, creatorFingerprint = creatorFingerprint)
            )
        }
    }

    suspend fun setMeshChannelMuted(name: String, muted: Boolean) {
        database.meshChannelDao().setMuted(name, muted)
    }

    suspend fun setMeshChannelPinned(name: String, pinned: Boolean) {
        database.meshChannelDao().setPinned(name, pinned)
    }

    suspend fun setMeshChannelCreator(name: String, newOwnerFp: String) {
        database.meshChannelDao().setCreator(name, newOwnerFp)
    }

    suspend fun setMeshChannelModerators(name: String, moderatorsCsv: String) {
        database.meshChannelDao().setModerators(name, moderatorsCsv)
    }

    suspend fun deleteMeshChannel(name: String) {
        database.meshChannelDao().delete(name)
    }

    suspend fun addClipboardSnippet(text: String, senderAlias: String) {
        val clean = text.trim().take(2000)
        if (clean.isNotEmpty()) {
            database.clipboardHistoryDao().insert(
                ClipboardSnippetEntity(text = clean, senderAlias = senderAlias.ifBlank { "This device" })
            )
        }
    }

    suspend fun deleteClipboardSnippet(id: Long) {
        database.clipboardHistoryDao().deleteById(id)
    }

    suspend fun clearClipboardHistory() {
        database.clipboardHistoryDao().clearAll()
    }
}
