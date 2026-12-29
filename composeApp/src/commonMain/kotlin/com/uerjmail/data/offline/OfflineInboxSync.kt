package com.uerjmail.data.offline

import com.uerjmail.data.remote.SOGoMailService
import com.uerjmail.domain.model.EmailMessage
import com.uerjmail.domain.model.Inbox
import com.uerjmail.domain.model.MailFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

internal suspend fun syncOfflineInbox(
    email: String,
    inbox: Inbox,
    mailService: SOGoMailService,
    cache: OfflineMailCache,
    onProgress: (done: Int, total: Int) -> Unit
): String? = withContext(Dispatchers.Default) {
    val folder = MailFolder.Inbox
    cache.pruneExpired()

    // The Inbox object is the complete, unfiltered list already fetched for the UI.
    // Reconcile cached rows against it so deletions and moves disappear offline too.
    val inboxUids = inbox.uids.ifEmpty { inbox.messages.map(EmailMessage::uid) }.toSet()
    cache.removeMissingMessages(email, folder, inboxUids)

    val cachedMessages = cache.messages(email, folder).associateBy(EmailMessage::uid)
    val dateByUid = mutableMapOf<Long, Long>()
    var unknownDateCount = 0
    val recentMessages = inbox.messages.filter { message ->
        val receivedAt = cache.parseReceivedAtMillis(message.receivedAt)
            ?: cache.parseReceivedAtMillis(message.relativeDate)
        if (receivedAt == null) {
            if (message.uid !in cachedMessages) unknownDateCount++
            false
        } else if (cache.isWithinLast30Days(receivedAt)) {
            dateByUid[message.uid] = receivedAt
            true
        } else {
            false
        }
    }

    // Keep list metadata such as unread state fresh for messages whose bodies are
    // already cached, without requesting their content again.
    for (message in recentMessages) {
        val receivedAt = dateByUid[message.uid] ?: continue
        if (cachedMessages[message.uid] != message) {
            cache.saveMessage(email, folder, message, receivedAt)
        }
    }

    val cachedDetailUids = cache.cachedDetailUids(email, folder)
    val candidates = recentMessages.filterNot { it.uid in cachedDetailUids }
    if (candidates.isEmpty()) {
        return@withContext if (unknownDateCount > 0) {
            "Não foi possível identificar a data de $unknownDateCount mensagem(ns); cache preservado."
        } else {
            null
        }
    }

    var processed = 0
    var failures = 0
    for (batch in candidates.chunked(3)) {
        val responses = batch.map { message ->
            async { message to mailService.getEmailDetails(email, message.uid, folder) }
        }.awaitAll()
        for ((message, response) in responses) {
            ensureActive()
            response.onSuccess { details ->
                cache.saveDetails(
                    account = email,
                    folder = folder,
                    message = message,
                    details = details,
                    receivedAtMillis = dateByUid[message.uid]
                )
            }.onFailure {
                failures++
            }
            processed++
        }
        withContext(Dispatchers.Main) { onProgress(processed, candidates.size) }
    }

    when {
        failures > 0 -> "Sincronização parcial. Não foi possível carregar $failures mensagem(ns)."
        unknownDateCount > 0 -> "Não foi possível identificar a data de $unknownDateCount mensagem(ns); as demais foram sincronizadas."
        else -> null
    }
}
