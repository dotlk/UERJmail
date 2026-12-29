
package com.uerjmail.data.parser

import com.uerjmail.domain.model.EmailAddress
import com.uerjmail.domain.model.EmailMessage
import com.uerjmail.domain.model.EmailPriority
import com.uerjmail.domain.model.Inbox
import kotlinx.serialization.json.*

object SOGoInboxParser {

    fun parse(json: String): Inbox {
        val root = Json.parseToJsonElement(json).jsonObject
        val headers = root["headers"] as? JsonArray
            ?: throw IllegalArgumentException(
                "Resposta do SOGo sem lista de cabeçalhos."
            )

        if (headers.isEmpty()) {
            return parseEmptyFolder(root)
        }

        // A non-empty headers payload must contain the complete column row even
        // when it has no message rows. Reject truncated responses instead of
        // treating them as a real empty folder and pruning its offline cache.
        val columns = headers.firstOrNull() as? JsonArray
            ?: throw IllegalArgumentException("Resposta do SOGo com cabeÃ§alhos invÃ¡lidos.")
        require(columns.size >= 13) {
            "Resposta do SOGo com cabeÃ§alhos incompletos."
        }

        val quotas = root["quotas"] as? JsonObject
        val parsedMessages = parseHeaderRows(headers)
        val uids = (root["uids"] as? JsonArray)?.let(::uidsFromRows).orEmpty()
        val messagesByUid = parsedMessages.associateBy(EmailMessage::uid)
        val messages = if (
            uids.size == parsedMessages.size &&
            uids.toSet() == messagesByUid.keys
        ) {
            uids.map { uid -> messagesByUid.getValue(uid) }
        } else {
            parsedMessages
        }

        return Inbox(
            maxQuota = quotas?.longValueOrDefault("maxQuota", 0L) ?: 0L,
            usedSpace = quotas?.longValueOrDefault("usedSpace", 0L) ?: 0L,
            messages = messages,
            threaded = (root["threaded"] as? JsonPrimitive)?.intOrNull == 1,
            syncToken = (root["syncToken"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            unseenCount = (root["unseenCount"] as? JsonPrimitive)?.intOrNull ?: 0,
            uids = uids
        )
    }

    fun parseHeaders(json: String): List<EmailMessage> =
        parseHeaderRows(Json.parseToJsonElement(json).jsonArray)

    fun parseUids(json: String): List<Long> {
        val root = Json.parseToJsonElement(json).jsonObject
        val rows = root["uids"] as? JsonArray
            ?: throw IllegalArgumentException("O SOGo não retornou a lista de UIDs.")
        return uidsFromRows(rows)
    }

    private fun uidsFromRows(rows: JsonArray): List<Long> = rows.mapNotNull { entry ->
        // A threaded inbox sends rows in the form [uid, level, first].
        val uid = if (entry is JsonArray) entry.firstOrNull() else entry
        (uid as? JsonPrimitive)?.longOrNull
    }

    private fun parseHeaderRows(headers: JsonArray): List<EmailMessage> {
        // A posição 0 contém os nomes das colunas.
        // Cada posição seguinte contém uma mensagem.
        val columns = headers.firstOrNull()?.jsonArray.orEmpty().map {
            it.jsonPrimitive.contentOrNull.orEmpty().trim().lowercase()
        }
        val dateColumn = columns.indexOfFirst {
            it in setOf("date", "arrival", "received", "receivedat", "received_at")
        }

        return headers.drop(1).map { element ->
            val row = element.jsonArray

            require(row.size >= 13) {
                "Formato inesperado: esperadas 13 colunas, recebidas ${row.size}."
            }

            EmailMessage(
                uid = row[10].jsonPrimitive.long,
                recipients = parseAddresses(row[0]),
                hasAttachment = row[1].jsonPrimitive.int == 1,
                isFlagged = row[2].jsonPrimitive.int == 1,
                subject = row[3].jsonPrimitive.content,
                senders = parseAddresses(row[4]),
                isRead = row[5].jsonPrimitive.int == 1,
                priority = parsePriority(row[6]),
                relativeDate = row[7].jsonPrimitive.content,
                size = row[8].jsonPrimitive.content,
                flags = (row[9] as? JsonArray).orEmpty().mapNotNull {
                    (it as? JsonPrimitive)?.contentOrNull
                },
                isAnswered = row[11].jsonPrimitive.int == 1,
                isForwarded = row[12].jsonPrimitive.int == 1,
                receivedAt = (row.getOrNull(dateColumn) as? JsonPrimitive)?.contentOrNull
            )
        }
    }

    private fun parseEmptyFolder(root: JsonObject): Inbox {
        val quotas = root["quotas"] as? JsonObject

        return emptyInbox().copy(
            maxQuota = quotas?.longValueOrDefault("maxQuota", 0L) ?: 0L,
            usedSpace = quotas?.longValueOrDefault("usedSpace", 0L) ?: 0L,
            threaded = (root["threaded"] as? JsonPrimitive)?.intOrNull == 1,
            syncToken = (root["syncToken"] as? JsonPrimitive)
                ?.contentOrNull
                .orEmpty(),
            unseenCount = (root["unseenCount"] as? JsonPrimitive)?.intOrNull ?: 0
        )
    }

    private fun emptyInbox(): Inbox {
        return Inbox(
            maxQuota = 0L,
            usedSpace = 0L,
            messages = emptyList(),
            threaded = false,
            syncToken = "",
            unseenCount = 0,
            uids = emptyList()
        )
    }

    private fun JsonObject.longValueOrDefault(
        key: String,
        default: Long
    ): Long {
        return (this[key] as? JsonPrimitive)
            ?.content
            ?.toLongOrNull()
            ?: default
    }

    private fun parseAddresses(element: JsonElement): List<EmailAddress> {
        val addresses = element as? JsonArray ?: return parseSingleAddress(element)
        return addresses.mapNotNull { addressElement ->
            when (addressElement) {
                is JsonObject -> {
                    val email = addressElement["email"]?.jsonPrimitive?.contentOrNull
                        ?.takeIf(String::isNotBlank)
                        ?: return@mapNotNull null
                    EmailAddress(
                        name = addressElement["name"]?.jsonPrimitive?.contentOrNull
                            ?.takeIf(String::isNotBlank),
                        email = email
                    )
                }
                else -> parseSingleAddress(addressElement).firstOrNull()
            }
        }
    }

    private fun parseSingleAddress(element: JsonElement): List<EmailAddress> {
        val value = (element as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
        if (value.isBlank()) return emptyList()

        val email = value.substringAfterLast('<', value).substringBefore('>').trim()
        if ('@' !in email) return emptyList()

        val name = value.substringBefore('<').trim().trim('"')
            .takeIf { '<' in value && it.isNotBlank() }
        return listOf(EmailAddress(name = name, email = email))
    }

    private fun parsePriority(element: JsonElement): EmailPriority? {
        if (element !is JsonObject) return null

        return EmailPriority(
            name = element.getValue("name").jsonPrimitive.content,
            level = element.getValue("level").jsonPrimitive.int
        )
    }
}
