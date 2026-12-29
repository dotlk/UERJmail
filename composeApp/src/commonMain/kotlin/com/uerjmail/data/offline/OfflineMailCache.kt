package com.uerjmail.data.offline

import com.uerjmail.domain.model.EmailDetails
import com.uerjmail.domain.model.EmailMessage
import com.uerjmail.domain.model.MailFolder

/** Platform boundary for the Android-only offline email database. */
interface OfflineMailCache {
    suspend fun messages(account: String, folder: MailFolder): List<EmailMessage>
    suspend fun details(account: String, folder: MailFolder, uid: Long): EmailDetails?
    suspend fun cachedDetailUids(account: String, folder: MailFolder): Set<Long>
    suspend fun removeMissingMessages(account: String, folder: MailFolder, currentUids: Set<Long>)
    fun parseReceivedAtMillis(value: String?): Long?
    fun oldestAllowedReceivedAtMillis(): Long
    fun isWithinLast30Days(receivedAtMillis: Long): Boolean
    suspend fun pruneExpired()
    suspend fun saveMessage(
        account: String,
        folder: MailFolder,
        message: EmailMessage,
        receivedAtMillis: Long?
    )
    suspend fun saveDetails(
        account: String,
        folder: MailFolder,
        message: EmailMessage,
        details: EmailDetails,
        receivedAtMillis: Long?
    )
    suspend fun saveOpenedDetails(
        account: String,
        folder: MailFolder,
        message: EmailMessage,
        details: EmailDetails,
        receivedAtMillis: Long?
    )
    suspend fun clearAccount(account: String)
}
