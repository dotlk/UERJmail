package com.uerjmail.data.offline

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.uerjmail.domain.model.EmailDetails
import com.uerjmail.domain.model.EmailMessage
import com.uerjmail.domain.model.EmailPart
import com.uerjmail.domain.model.MailFolder
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Entity(tableName = "cached_emails", primaryKeys = ["account", "folder", "uid"])
internal data class CachedEmailEntity(
    val account: String,
    val folder: String,
    val uid: Long,
    val receivedAtMillis: Long?,
    val messageJson: String,
    val detailsJson: String?
)

@Dao
internal interface CachedEmailDao {
    @Query("SELECT * FROM cached_emails WHERE account = :account AND folder = :folder ORDER BY receivedAtMillis DESC, uid DESC")
    suspend fun messages(account: String, folder: String): List<CachedEmailEntity>

    @Query("SELECT * FROM cached_emails WHERE account = :account AND folder = :folder AND uid = :uid LIMIT 1")
    suspend fun find(account: String, folder: String, uid: Long): CachedEmailEntity?

    @Query("SELECT uid FROM cached_emails WHERE account = :account AND folder = :folder AND detailsJson IS NOT NULL")
    suspend fun cachedDetailUids(account: String, folder: String): List<Long>

    @Query("SELECT uid FROM cached_emails WHERE account = :account AND folder = :folder")
    suspend fun folderUids(account: String, folder: String): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(entity: CachedEmailEntity)

    @Query("DELETE FROM cached_emails WHERE account = :account AND folder = :folder")
    suspend fun deleteFolder(account: String, folder: String)

    @Query("DELETE FROM cached_emails WHERE account = :account AND folder = :folder AND uid IN (:uids)")
    suspend fun deleteUids(account: String, folder: String, uids: List<Long>)

    @Query("DELETE FROM cached_emails WHERE receivedAtMillis IS NOT NULL AND receivedAtMillis < :cutoffMillis")
    suspend fun pruneBefore(cutoffMillis: Long)

    @Query("DELETE FROM cached_emails WHERE account = :account")
    suspend fun clearAccount(account: String)
}

@Database(entities = [CachedEmailEntity::class], version = 1, exportSchema = false)
internal abstract class OfflineMailDatabase : RoomDatabase() {
    abstract fun cachedEmailDao(): CachedEmailDao
}

class RoomOfflineMailCache(context: Context) : OfflineMailCache {
    private val dao = Room.databaseBuilder(
        context.applicationContext,
        OfflineMailDatabase::class.java,
        "offline_mail.db"
    ).build().cachedEmailDao()
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun messages(account: String, folder: MailFolder): List<EmailMessage> =
        dao.messages(accountKey(account), folder.name).mapNotNull { row ->
            runCatching { json.decodeFromString<EmailMessage>(row.messageJson) }.getOrNull()
        }

    override suspend fun details(account: String, folder: MailFolder, uid: Long): EmailDetails? =
        dao.find(accountKey(account), folder.name, uid)?.detailsJson?.let { encoded ->
            runCatching { json.decodeFromString<EmailDetails>(encoded) }.getOrNull()
        }

    override suspend fun cachedDetailUids(account: String, folder: MailFolder): Set<Long> =
        dao.cachedDetailUids(accountKey(account), folder.name).toSet()

    override suspend fun removeMissingMessages(account: String, folder: MailFolder, currentUids: Set<Long>) {
        val key = accountKey(account)
        if (currentUids.isEmpty()) {
            dao.deleteFolder(key, folder.name)
        } else {
            val staleUids = dao.folderUids(key, folder.name).filterNot(currentUids::contains)
            staleUids.chunked(500).forEach { batch -> dao.deleteUids(key, folder.name, batch) }
        }
    }

    override fun parseReceivedAtMillis(value: String?): Long? = ReceivedEmailDate.parse(value)

    override fun oldestAllowedReceivedAtMillis(): Long =
        ReceivedEmailDate.oldestAllowedReceivedAtMillis()

    override fun isWithinLast30Days(receivedAtMillis: Long): Boolean =
        receivedAtMillis >= oldestAllowedReceivedAtMillis()

    override suspend fun saveMessage(
        account: String,
        folder: MailFolder,
        message: EmailMessage,
        receivedAtMillis: Long?
    ) {
        val key = accountKey(account)
        val existing = dao.find(key, folder.name, message.uid)
        dao.put(
            CachedEmailEntity(
                account = key,
                folder = folder.name,
                uid = message.uid,
                receivedAtMillis = receivedAtMillis ?: existing?.receivedAtMillis,
                messageJson = json.encodeToString(message),
                detailsJson = existing?.detailsJson
            )
        )
    }

    override suspend fun saveDetails(
        account: String,
        folder: MailFolder,
        message: EmailMessage,
        details: EmailDetails,
        receivedAtMillis: Long?
    ) {
        val key = accountKey(account)
        val existing = dao.find(key, folder.name, message.uid)
        // Persist message body and metadata only. Attachment metadata can remain in the
        // structure for display; file bytes are never fetched or stored here.
        dao.put(
            CachedEmailEntity(
                account = key,
                folder = folder.name,
                uid = message.uid,
                receivedAtMillis = receivedAtMillis ?: existing?.receivedAtMillis,
                messageJson = json.encodeToString(message),
                detailsJson = json.encodeToString(details.copy(parts = details.parts?.withoutAttachmentBytes()))
            )
        )
    }

    override suspend fun saveOpenedDetails(
        account: String,
        folder: MailFolder,
        message: EmailMessage,
        details: EmailDetails,
        receivedAtMillis: Long?
    ) {
        saveDetails(account, folder, message, details, receivedAtMillis)
    }

    override suspend fun pruneExpired() {
        dao.pruneBefore(oldestAllowedReceivedAtMillis())
    }

    override suspend fun clearAccount(account: String) = dao.clearAccount(accountKey(account))

    private fun accountKey(account: String) = account.trim().lowercase()

    private fun EmailPart.withoutAttachmentBytes(): EmailPart {
        val isAttachment = !filename.isNullOrBlank() && !downloadUrl.isNullOrBlank()
        val isBinaryPart = contentType.orEmpty().substringBefore(';')
            .trim().lowercase().let { type ->
                type.startsWith("image/") || type.startsWith("audio/") ||
                    type.startsWith("video/") || type.startsWith("application/")
            }
        return copy(
            content = if (isAttachment || isBinaryPart) null else content,
            children = children.map { it.withoutAttachmentBytes() }
        )
    }
}
