
package com.uerjmail.data.remote

import com.uerjmail.data.parser.SOGoEmailParser
import com.uerjmail.data.parser.SOGoInboxParser
import com.uerjmail.domain.model.EmailDetails
import com.uerjmail.domain.model.EmailPart
import com.uerjmail.domain.model.FavoriteMessage
import com.uerjmail.domain.model.Inbox
import com.uerjmail.domain.model.MailFolder
import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.cookies
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.call.body
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

class SOGoSessionInvalidException(message: String) : Exception(message)

class SOGoMailService(
    private val client: HttpClient
) {
    private val composeService = SOGoComposeService(client)

    /** Returns true only when SOGo clearly rejects the restored session. */
    suspend fun hasInvalidSession(email: String): Boolean {
        val failure = getFolder(email, MailFolder.Inbox).exceptionOrNull() ?: return false
        return failure is SOGoSessionInvalidException
    }
    suspend fun createComposeDraft(email: String): Result<SOGoComposeDraft> =
        composeService.createComposeDraft(email)

    suspend fun openComposeDraft(
        email: String,
        folder: MailFolder,
        uid: Long
    ): Result<SOGoComposeDraft> = composeService.openComposeDraft(email, folder, uid)

    suspend fun createReplyDraft(
        email: String,
        folder: MailFolder,
        uid: Long,
        replyAll: Boolean = false
    ): Result<SOGoComposeDraft> = composeService.createReplyDraft(email, folder, uid, replyAll)

    suspend fun saveComposeDraft(
        draft: SOGoComposeDraft,
        message: SOGoOutgoingMessage
    ): Result<Unit> = composeService.saveComposeDraft(draft, message)

    suspend fun sendComposeDraft(
        draft: SOGoComposeDraft,
        message: SOGoOutgoingMessage
    ): Result<Unit> = composeService.sendComposeDraft(draft, message)

    suspend fun uploadComposeAttachment(
        draft: SOGoComposeDraft,
        filename: String,
        mimeType: String,
        bytes: ByteArray
    ): Result<SOGoDraftAttachment> = composeService.uploadComposeAttachment(draft, filename, mimeType, bytes)

    suspend fun removeComposeAttachment(
        draft: SOGoComposeDraft,
        filename: String
    ): Result<Unit> = composeService.removeComposeAttachment(draft, filename)

    suspend fun discardComposeDraft(draft: SOGoComposeDraft): Result<Unit> =
        composeService.discardComposeDraft(draft)


    suspend fun getUnreadCounts(email: String): Result<Map<MailFolder, Int>> {
        return try {
            val username = email.trim()
            val unseenCountUrl = "$SOGO_BASE_URL/SOGo/so/$username/Mail/unseenCount"
            val csrfToken = client.csrfTokenFor(unseenCountUrl)
                ?: return Result.failure(Exception("Cookie CSRF não encontrado."))

            val response = client.post(unseenCountUrl) {
                contentType(ContentType.Application.Json)
                header("X-XSRF-TOKEN", csrfToken)
                setBody(UnreadCountsRequest(MailFolder.entries.map { "0/${it.routeName}" }))
            }
            val responseBody = response.bodyAsText()
            if (response.status.value !in 200..299) {
                return Result.failure(
                    Exception("Falha ao carregar contagens de mensagens não lidas: HTTP ${response.status.value}")
                )
            }

            val counts = parseSogoJson(responseBody)
                ?: return Result.failure(Exception("Resposta inválida ao carregar contagens de mensagens não lidas."))

            Result.success(
                MailFolder.entries.mapNotNull { folder ->
                    counts["0/${folder.routeName}"]?.jsonPrimitive?.intOrNull
                        ?.coerceAtLeast(0)
                        ?.let { folder to it }
                }.toMap()
            )
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    suspend fun getFolder(
        email: String,
        folder: MailFolder,
        flaggedOnly: Int? = null
    ): Result<Inbox> = requestFolder(email, folder, flaggedOnly)

    private suspend fun requestFolder(
        email: String,
        folder: MailFolder,
        flaggedOnly: Int? = null
    ): Result<Inbox> {
        return try {
            val username = email.trim()
            val folderUrl =
                "$SOGO_BASE_URL/SOGo/so/$username/Mail/0/${folder.routeName}/view"

            val sessionCookies = client.cookies(folderUrl)

            val csrfCookie = sessionCookies.firstOrNull {
                it.name.equals("XSRF-TOKEN", ignoreCase = true)
            }

            if (csrfCookie == null) {
                val cookieNames = sessionCookies.joinToString { it.name }

                return Result.failure(
                    SOGoSessionInvalidException(
                        "Cookie CSRF não encontrado. Cookies disponíveis: " +
                            if (cookieNames.isBlank()) "nenhum" else cookieNames
                    )
                )
            }

            val response = client.post(folderUrl) {
                contentType(ContentType.Application.Json)
                header("X-XSRF-TOKEN", csrfCookie.value)

                setBody(
                    InboxRequest(
                        sortingAttributes = SortingAttributes(
                            sort = "arrival",
                            asc = 0,
                            dry = 1
                        ),
                        flaggedOnly = flaggedOnly
                    )
                )
            }

            if (response.status.value == 204) {
                return Result.success(emptyFolder())
            }

            val responseBody = response.bodyAsText()

            if (response.status.value !in 200..299) {
                val message =
                    "Falha ao carregar ${folder.title.lowercase()}: HTTP ${response.status.value}"
                return Result.failure(
                    if (response.status.value == 401 || response.status.value == 403) {
                        SOGoSessionInvalidException(message)
                    } else {
                        Exception(message)
                    }
                )
            }

            if (responseBody.isBlank()) {
                return Result.failure(
                    Exception(
                        "Resposta vazia ao carregar ${folder.title.lowercase()}: " +
                            "HTTP ${response.status.value}."
                    )
                )
            }

            val contentType = response.headers[HttpHeaders.ContentType].orEmpty()
            val trimmedBody = responseBody.trimStart()
            if (contentType.contains("text/html", ignoreCase = true) ||
                trimmedBody.startsWith("<!doctype html", ignoreCase = true) ||
                trimmedBody.startsWith("<html", ignoreCase = true)
            ) {
                return Result.failure(
                    SOGoSessionInvalidException("O SOGo redirecionou para a página de login.")
                )
            }

            Result.success(SOGoInboxParser.parse(responseBody))
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    suspend fun getFavorites(email: String): Result<List<FavoriteMessage>> {
        return try {
            val favorites = mutableListOf<FavoriteMessage>()
            for (folder in MailFolder.entries) {
                // Older SOGo versions may reject flaggedOnly; retry the normal folder request.
                val folderInbox = getFolder(email, folder, flaggedOnly = 1)
                    .getOrElse {
                        getFolder(email, folder).getOrElse { exception ->
                            return Result.failure(exception)
                        }
                    }

                folderInbox.messages
                    .asSequence()
                    .filter { it.isFlagged }
                    .forEach { message ->
                        favorites.add(FavoriteMessage(message, folder))
                    }
            }

            Result.success(favorites.toList())
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    suspend fun getEmailDetails(
        email: String,
        uid: Long,
        folder: MailFolder
    ): Result<EmailDetails> {
        return try {
            val username = email.trim()
            val emailUrl =
                "$SOGO_BASE_URL/SOGo/so/$username/Mail/0/${folder.routeName}/$uid/view"

            val sessionCookies = client.cookies(emailUrl)

            val csrfCookie = sessionCookies.firstOrNull {
                it.name.equals("XSRF-TOKEN", ignoreCase = true)
            }

            if (csrfCookie == null) {
                return Result.failure(
                    Exception("Cookie CSRF não encontrado.")
                )
            }

            val response = client.get(emailUrl) {
                header("X-XSRF-TOKEN", csrfCookie.value)
            }

            val responseBody = response.bodyAsText()

            if (response.status.value !in 200..299) {
                return Result.failure(
                    Exception(
                        "Falha ao carregar e-mail: HTTP ${response.status.value}"
                    )
                )
            }

            Result.success(
                SOGoEmailParser.parse(responseBody).copy(messageUrl = emailUrl)
            )
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    suspend fun setMessageFlagged(
        email: String,
        uid: Long,
        folder: MailFolder,
        isFlagged: Boolean
    ): Result<Unit> {
        return try {
            val action = if (isFlagged) {
                "markMessageFlagged"
            } else {
                "markMessageUnflagged"
            }
            val messageActionUrl =
                "$SOGO_BASE_URL/SOGo/so/${email.trim()}/Mail/0/${folder.routeName}/$uid/$action"

            val csrfCookie = client.cookies(messageActionUrl).firstOrNull {
                it.name.equals("XSRF-TOKEN", ignoreCase = true)
            } ?: return Result.failure(Exception("Cookie CSRF não encontrado."))

            val response = client.post(messageActionUrl) {
                header("X-XSRF-TOKEN", csrfCookie.value)
            }

            if (response.status.value !in 200..299) {
                Result.failure(
                    Exception(
                        "Falha ao atualizar favorito: HTTP ${response.status.value}"
                    )
                )
            } else {
                Result.success(Unit)
            }
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    suspend fun markMessageRead(
        email: String,
        uid: Long,
        folder: MailFolder
    ): Result<Unit> {
        return try {
            val messageActionUrl =
                "$SOGO_BASE_URL/SOGo/so/${email.trim()}/Mail/0/${folder.routeName}/$uid/markMessageRead"
            val csrfCookie = client.cookies(messageActionUrl).firstOrNull {
                it.name.equals("XSRF-TOKEN", ignoreCase = true)
            } ?: return Result.failure(Exception("Cookie CSRF nÃ£o encontrado."))

            val response = client.post(messageActionUrl) {
                header("X-XSRF-TOKEN", csrfCookie.value)
            }

            if (response.status.value !in 200..299) {
                Result.failure(
                    Exception("Falha ao marcar mensagem como lida: HTTP ${response.status.value}")
                )
            } else {
                Result.success(Unit)
            }
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    suspend fun deleteMessage(
        email: String,
        uid: Long,
        folder: MailFolder
    ): Result<Unit> = deleteMessages(email, listOf(uid), folder)

    suspend fun deleteMessages(
        email: String,
        uids: List<Long>,
        folder: MailFolder
    ): Result<Unit> {
        if (uids.isEmpty()) return Result.success(Unit)

        return try {
            val deleteUrl =
                "$SOGO_BASE_URL/SOGo/so/${email.trim()}/Mail/0/${folder.routeName}/batchDelete"
            val csrfCookie = client.cookies(deleteUrl).firstOrNull {
                it.name.equals("XSRF-TOKEN", ignoreCase = true)
            } ?: return Result.failure(Exception("Cookie CSRF não encontrado."))

            val response = client.post(deleteUrl) {
                contentType(ContentType.Application.Json)
                header("X-XSRF-TOKEN", csrfCookie.value)
                setBody(BatchDeleteRequest(uids = uids.distinct()))
            }

            if (response.status.value !in 200..299) {
                Result.failure(
                    Exception("Falha ao excluir mensagem: HTTP ${response.status.value}")
                )
            } else {
                Result.success(Unit)
            }
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    suspend fun moveMessagesToInbox(
        email: String,
        uids: List<Long>
    ): Result<Unit> {
        if (uids.isEmpty()) return Result.success(Unit)

        return try {
            val moveUrl =
                "$SOGO_BASE_URL/SOGo/so/${email.trim()}/Mail/0/${MailFolder.Trash.routeName}/moveMessages"
            val csrfCookie = client.cookies(moveUrl).firstOrNull {
                it.name.equals("XSRF-TOKEN", ignoreCase = true)
            } ?: return Result.failure(Exception("Cookie CSRF nÃ£o encontrado."))

            val response = client.post(moveUrl) {
                contentType(ContentType.Application.Json)
                header("X-XSRF-TOKEN", csrfCookie.value)
                setBody(
                    MoveMessagesRequest(
                        uids = uids.distinct(),
                        folder = "/0/${MailFolder.Inbox.routeName}"
                    )
                )
            }

            if (response.status.value !in 200..299) {
                val responseBody = response.bodyAsText()
                val safeDetails = sanitizeMoveErrorDetails(responseBody, email)
                val detailsSuffix = if (safeDetails.isBlank()) "" else " Detalhes: $safeDetails"
                Result.failure(
                    Exception(
                        "Falha ao recuperar mensagens: HTTP ${response.status.value}.$detailsSuffix"
                    )
                )
            } else {
                Result.success(Unit)
            }
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    suspend fun emptyTrash(email: String): Result<Unit> {
        return try {
            val emptyTrashUrl =
                "$SOGO_BASE_URL/SOGo/so/${email.trim()}/Mail/0/${MailFolder.Trash.routeName}/emptyTrash"
            val csrfCookie = client.cookies(emptyTrashUrl).firstOrNull {
                it.name.equals("XSRF-TOKEN", ignoreCase = true)
            } ?: return Result.failure(Exception("Cookie CSRF nÃ£o encontrado."))

            val response = client.post(emptyTrashUrl) {
                header("X-XSRF-TOKEN", csrfCookie.value)
            }

            if (response.status.value !in 200..299) {
                Result.failure(
                    Exception("Falha ao esvaziar a Lixeira: HTTP ${response.status.value}")
                )
            } else {
                Result.success(Unit)
            }
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    suspend fun downloadAttachment(
        attachment: EmailPart
    ): Result<ByteArray> {
        return try {
            val rawUrl = attachment.downloadUrl?.trim()

            if (rawUrl.isNullOrBlank()) {
                return Result.failure(
                    Exception("O anexo não possui uma URL de download.")
                )
            }

            val attachmentUrl = when {
                rawUrl.startsWith("$SOGO_BASE_URL/") -> rawUrl
                rawUrl.startsWith("/") -> "$SOGO_BASE_URL$rawUrl"
                rawUrl.startsWith("http://", ignoreCase = true) ||
                    rawUrl.startsWith("https://", ignoreCase = true) -> {
                    return Result.failure(
                        Exception("URL externa de anexo não permitida.")
                    )
                }
                else -> "$SOGO_BASE_URL/$rawUrl"
            }

            val csrfCookie = client.cookies(attachmentUrl).firstOrNull {
                it.name.equals("XSRF-TOKEN", ignoreCase = true)
            }

            val response = client.get(attachmentUrl) {
                if (csrfCookie != null) {
                    header("X-XSRF-TOKEN", csrfCookie.value)
                }
            }

            if (response.status.value !in 200..299) {
                return Result.failure(
                    Exception(
                        "Falha ao baixar anexo: HTTP ${response.status.value}"
                    )
                )
            }

            Result.success(response.body<ByteArray>())
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    @OptIn(ExperimentalEncodingApi::class)
    suspend fun embedInlineImages(
        html: String,
        parts: EmailPart?
    ): String {
        if (parts == null || html.isBlank()) return html

        val imageParts = flattenParts(parts).filter {
            it.contentType?.startsWith(
                "image/",
                ignoreCase = true
            ) == true && !it.viewUrl.isNullOrBlank()
        }

        if (imageParts.isEmpty()) return html

        val imagesByKey = mutableMapOf<String, String>()

        for (part in imageParts) {
            try {
                val rawUrl = part.viewUrl?.trim() ?: continue
                val imageUrl = resolveSogoUrl(rawUrl) ?: continue

                val csrfCookie = client.cookies(imageUrl).firstOrNull {
                    it.name.equals("XSRF-TOKEN", ignoreCase = true)
                }

                val response = client.get(imageUrl) {
                    if (csrfCookie != null) {
                        header("X-XSRF-TOKEN", csrfCookie.value)
                    }
                }

                if (response.status.value !in 200..299) {
                    println(
                        "INLINE_IMAGE_ERROR HTTP=${response.status.value}"
                    )
                    continue
                }

                val bytes = response.body<ByteArray>()
                val mimeType = part.contentType ?: continue
                val base64 = Base64.encode(bytes)

                val dataUri = "data:$mimeType;base64,$base64"
                val key = resourceKey(rawUrl)

                if (key.isNotBlank()) {
                    imagesByKey[key] = dataUri
                    println("INLINE_IMAGE_LOADED=$key")
                }
            } catch (exception: Exception) {
                println(
                    "INLINE_IMAGE_ERROR=${exception.message}"
                )
            }
        }

        if (imagesByKey.isEmpty()) return html

        val imageRegex = Regex(
            """(?i)(<img\b[^>]*\bsrc\s*=\s*)(['"])(.*?)\2"""
        )

        return imageRegex.replace(html) { match ->
            val originalUrl = match.groupValues[3]
            val key = resourceKey(originalUrl)
            val dataUri = imagesByKey[key]

            if (dataUri != null) {
                match.groupValues[1] +
                    match.groupValues[2] +
                    dataUri +
                    match.groupValues[2]
            } else {
                match.value
            }
        }
    }

    private fun flattenParts(part: EmailPart): List<EmailPart> {
        return listOf(part) + part.children.flatMap {
            flattenParts(it)
        }
    }

    private fun resourceKey(rawUrl: String): String {
        val filename = rawUrl
            .substringBefore('?')
            .substringBefore('#')
            .substringAfterLast('/')

        return filename
            .substringBeforeLast('.', missingDelimiterValue = filename)
            .lowercase()
    }

    private fun resolveSogoUrl(rawUrl: String): String? {
        return when {
            rawUrl.startsWith("$SOGO_BASE_URL/") -> rawUrl
            rawUrl.startsWith("/") -> "$SOGO_BASE_URL$rawUrl"
            else -> null
        }
    }

    private fun emptyFolder(): Inbox {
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

    @Serializable
    private data class InboxRequest(
        val sortingAttributes: SortingAttributes,
        val flaggedOnly: Int? = null
    )

    @Serializable
    private data class UnreadCountsRequest(
        val mailboxes: List<String>
    )

    @Serializable
    private data class BatchDeleteRequest(
        val uids: List<Long>
    )

    @Serializable
    private data class MoveMessagesRequest(
        val uids: List<Long>,
        val folder: String
    )

    @Serializable
    private data class SortingAttributes(
        val sort: String,
        val asc: Int,
        val dry: Int
    )

}

internal fun parseSogoJson(body: String): JsonObject? =
    runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()

internal fun JsonObject.stringValue(key: String): String =
    this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

internal fun sogoActionException(
    label: String,
    status: Int,
    body: String,
    email: String
): Exception {
    val responseMessage = parseSogoJson(body)?.stringValue("message").orEmpty()
    val safeDetails = sanitizeMoveErrorDetails(responseMessage.ifBlank { body }, email)
    val suffix = if (safeDetails.isBlank()) "" else " $safeDetails"
    return Exception("$label: HTTP $status.$suffix")
}

internal fun sanitizeMoveErrorDetails(body: String, email: String): String {
    val withoutMarkup = body
        .replace(Regex("(?is)<(script|style)\\b[^>]*>.*?</\\1>"), " ")
        .replace(Regex("(?s)<[^>]*>"), " ")
        .let { text ->
            if (email.isBlank()) text else text.replace(email.trim(), "[e-mail]", ignoreCase = true)
        }
        .replace(
            Regex("""(?i)\b(password|passwd|senha|authorization|cookie|token)\b["']?\s*[:=]\s*["']?[^"'\s,;&<>]+""")
        ) { match -> "${match.groupValues[1]}=[redigido]" }

    return withoutMarkup.replace(Regex("\\s+"), " ").trim().take(500)
}
