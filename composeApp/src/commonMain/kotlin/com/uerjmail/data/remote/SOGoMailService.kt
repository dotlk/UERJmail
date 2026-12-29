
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
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.http.contentType
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

data class SOGoComposeDraft(
    val email: String,
    val id: String,
    val path: String,
    val from: String,
    val to: List<String>,
    val cc: List<String>,
    val bcc: List<String>,
    val subject: String,
    val text: String,
    val isHtml: Boolean,
    val attachments: List<SOGoDraftAttachment> = emptyList()
)

data class SOGoDraftAttachment(
    val filename: String,
    val mimeType: String,
    val sizeBytes: Long,
    val downloadUrl: String? = null
)

data class SOGoOutgoingMessage(
    val from: String,
    val to: List<String>,
    val cc: List<String> = emptyList(),
    val bcc: List<String> = emptyList(),
    val subject: String = "",
    val text: String = "",
    val isHtml: Boolean = false
)

class SOGoSessionInvalidException(message: String) : Exception(message)

class SOGoMailService(
    private val client: HttpClient
) {

    /** Returns true only when SOGo clearly rejects the restored session. */
    suspend fun hasInvalidSession(email: String): Boolean {
        val failure = getFolder(email, MailFolder.Inbox).exceptionOrNull() ?: return false
        return failure is SOGoSessionInvalidException
    }
    suspend fun createComposeDraft(email: String): Result<SOGoComposeDraft> {
        return try {
            val username = email.trim()
            val composeUrl = "$BASE_URL/SOGo/so/$username/Mail/0/compose"
            val csrfToken = csrfTokenFor(composeUrl)
                ?: return Result.failure(Exception("Cookie CSRF não encontrado."))

            val composeResponse = client.get(composeUrl) {
                header("X-XSRF-TOKEN", csrfToken)
            }
            val composeBody = composeResponse.bodyAsText()
            if (composeResponse.status.value !in 200..299) {
                return Result.failure(
                    sogoActionException("Não foi possível iniciar a composição", composeResponse.status.value, composeBody, username)
                )
            }

            val composeData = parseSogoJson(composeBody)
                ?: return Result.failure(Exception("Resposta inválida ao iniciar a composição."))
            val accountId = composeData.stringValue("accountId").ifBlank { "0" }
            val mailboxPath = composeData.stringValue("mailboxPath")
                .toSogoMailboxRoutePath()
                .takeIf(String::isNotBlank)
                ?: return Result.failure(Exception("O servidor não informou a pasta do rascunho."))
            val draftId = composeData.stringValue("draftId")
                .ifBlank { composeData.stringValue("uid") }
                .ifBlank { composeData.stringValue("id") }
                .takeIf(String::isNotBlank)
                ?: return Result.failure(Exception("O servidor não informou o identificador do rascunho."))
            val draftPath = "$accountId/$mailboxPath/$draftId"
            val editUrl = "$BASE_URL/SOGo/so/$username/Mail/$draftPath/edit"
            val editToken = csrfTokenFor(editUrl)
                ?: return Result.failure(Exception("Cookie CSRF não encontrado."))

            val editResponse = client.get(editUrl) {
                header("X-XSRF-TOKEN", editToken)
            }
            val editBody = editResponse.bodyAsText()
            if (editResponse.status.value !in 200..299) {
                return Result.failure(
                    sogoActionException("Não foi possível carregar o rascunho", editResponse.status.value, editBody, username)
                )
            }

            val editData = parseSogoJson(editBody)
                ?: return Result.failure(Exception("Resposta inválida ao carregar o rascunho."))

            Result.success(
                SOGoComposeDraft(
                    email = username,
                    id = draftId,
                    path = draftPath,
                    from = editData.stringValue("from").ifBlank {
                        composeData.stringValue("from")
                    },
                    to = editData.stringList("to"),
                    cc = editData.stringList("cc"),
                    bcc = editData.stringList("bcc"),
                    subject = editData.stringValue("subject"),
                    text = editData.stringValue("text"),
                    isHtml = editData["isHTML"]?.jsonPrimitive?.let {
                        it.booleanOrNull ?: (it.intOrNull == 1)
                    } ?: false,
                    attachments = editData.attachmentList("attachmentAttrs")
                )
            )
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    suspend fun openComposeDraft(
        email: String,
        folder: MailFolder,
        uid: Long
    ): Result<SOGoComposeDraft> {
        return try {
            val username = email.trim()
            val messagePath = "0/${folder.routeName}/$uid"
            val messageEditUrl = "$BASE_URL/SOGo/so/$username/Mail/$messagePath/edit"
            val messageEditToken = csrfTokenFor(messageEditUrl)
                ?: return Result.failure(Exception("Cookie CSRF não encontrado."))
            val messageEditResponse = client.get(messageEditUrl) {
                header("X-XSRF-TOKEN", messageEditToken)
            }
            val messageEditBody = messageEditResponse.bodyAsText()
            if (messageEditResponse.status.value !in 200..299) {
                return Result.failure(
                    sogoActionException(
                        "Não foi possível abrir o rascunho",
                        messageEditResponse.status.value,
                        messageEditBody,
                        username
                    )
                )
            }

            val messageEditData = parseSogoJson(messageEditBody)
                ?: return Result.failure(Exception("Resposta inválida ao abrir o rascunho."))
            val accountId = messageEditData.stringValue("accountId").ifBlank { "0" }
            val draftId = messageEditData.stringValue("draftId")
                .ifBlank { messageEditData.stringValue("uid") }
                .ifBlank { uid.toString() }
            val draftPath = "$accountId/${folder.routeName}/$draftId"
            val draftEditUrl = "$BASE_URL/SOGo/so/$username/Mail/$draftPath/edit"
            val draftEditToken = csrfTokenFor(draftEditUrl)
                ?: return Result.failure(Exception("Cookie CSRF não encontrado."))
            val draftEditResponse = client.get(draftEditUrl) {
                header("X-XSRF-TOKEN", draftEditToken)
            }
            val draftEditBody = draftEditResponse.bodyAsText()
            if (draftEditResponse.status.value !in 200..299) {
                return Result.failure(
                    sogoActionException(
                        "Não foi possível carregar o rascunho",
                        draftEditResponse.status.value,
                        draftEditBody,
                        username
                    )
                )
            }

            val draftData = parseSogoJson(draftEditBody)
                ?: return Result.failure(Exception("Resposta inválida ao carregar o rascunho."))
            Result.success(
                SOGoComposeDraft(
                    email = username,
                    id = draftId,
                    path = draftPath,
                    from = draftData.stringValue("from").ifBlank {
                        messageEditData.stringValue("from")
                    },
                    to = draftData.stringList("to"),
                    cc = draftData.stringList("cc"),
                    bcc = draftData.stringList("bcc"),
                    subject = draftData.stringValue("subject"),
                    text = draftData.stringValue("text"),
                    isHtml = draftData["isHTML"]?.jsonPrimitive?.let {
                        it.booleanOrNull ?: (it.intOrNull == 1)
                    } ?: false,
                    attachments = draftData.attachmentList("attachmentAttrs")
                )
            )
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    suspend fun createReplyDraft(
        email: String,
        folder: MailFolder,
        uid: Long,
        replyAll: Boolean = false
    ): Result<SOGoComposeDraft> {
        return try {
            val username = email.trim()
            val action = if (replyAll) "replyall" else "reply"
            val originalMessagePath = "0/${folder.routeName}/$uid"
            val replyUrl = "$BASE_URL/SOGo/so/$username/Mail/$originalMessagePath/$action"
            val replyToken = csrfTokenFor(replyUrl)
                ?: return Result.failure(Exception("Cookie CSRF nÃ£o encontrado."))
            val replyResponse = client.get(replyUrl) {
                header("X-XSRF-TOKEN", replyToken)
            }
            val replyBody = replyResponse.bodyAsText()
            if (replyResponse.status.value !in 200..299) {
                return Result.failure(
                    sogoActionException(
                        if (replyAll) "NÃ£o foi possÃ­vel responder a todos" else "NÃ£o foi possÃ­vel responder",
                        replyResponse.status.value,
                        replyBody,
                        username
                    )
                )
            }

            val replyData = parseSogoJson(replyBody)
                ?: return Result.failure(Exception("Resposta invÃ¡lida ao criar a resposta."))
            val accountId = replyData.stringValue("accountId").ifBlank { "0" }
            val mailboxPath = replyData.stringValue("mailboxPath")
                .toSogoMailboxRoutePath()
                .takeIf(String::isNotBlank)
                ?: return Result.failure(Exception("O servidor nÃ£o informou a pasta do rascunho."))
            val draftId = replyData.stringValue("draftId")
                .ifBlank { replyData.stringValue("uid") }
                .ifBlank { replyData.stringValue("id") }
                .takeIf(String::isNotBlank)
                ?: return Result.failure(Exception("O servidor nÃ£o informou o identificador do rascunho."))
            val draftPath = "$accountId/$mailboxPath/$draftId"
            val editUrl = "$BASE_URL/SOGo/so/$username/Mail/$draftPath/edit"
            val editToken = csrfTokenFor(editUrl)
                ?: return Result.failure(Exception("Cookie CSRF nÃ£o encontrado."))
            val editResponse = client.get(editUrl) {
                header("X-XSRF-TOKEN", editToken)
            }
            val editBody = editResponse.bodyAsText()
            if (editResponse.status.value !in 200..299) {
                return Result.failure(
                    sogoActionException(
                        "NÃ£o foi possÃ­vel carregar o rascunho de resposta",
                        editResponse.status.value,
                        editBody,
                        username
                    )
                )
            }

            val editData = parseSogoJson(editBody)
                ?: return Result.failure(Exception("Resposta invÃ¡lida ao carregar o rascunho de resposta."))
            Result.success(
                SOGoComposeDraft(
                    email = username,
                    id = draftId,
                    path = draftPath,
                    from = editData.stringValue("from").ifBlank {
                        replyData.stringValue("from")
                    },
                    to = editData.stringList("to"),
                    cc = editData.stringList("cc"),
                    bcc = editData.stringList("bcc"),
                    subject = editData.stringValue("subject"),
                    text = editData.stringValue("text"),
                    isHtml = editData["isHTML"]?.jsonPrimitive?.let {
                        it.booleanOrNull ?: (it.intOrNull == 1)
                    } ?: false,
                    attachments = editData.attachmentList("attachmentAttrs")
                )
            )
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    suspend fun saveComposeDraft(
        draft: SOGoComposeDraft,
        message: SOGoOutgoingMessage
    ): Result<Unit> = performComposeAction(
        draft = draft,
        action = "save",
        message = message,
        actionLabel = "Não foi possível salvar o rascunho"
    )

    suspend fun sendComposeDraft(
        draft: SOGoComposeDraft,
        message: SOGoOutgoingMessage
    ): Result<Unit> = performComposeAction(
        draft = draft,
        action = "send",
        message = message,
        actionLabel = "Não foi possível enviar a mensagem"
    )

    suspend fun uploadComposeAttachment(
        draft: SOGoComposeDraft,
        filename: String,
        mimeType: String,
        bytes: ByteArray
    ): Result<SOGoDraftAttachment> {
        return try {
            val uploadUrl = "$BASE_URL/SOGo/so/${draft.email}/Mail/${draft.path}/save"
            val csrfToken = csrfTokenFor(uploadUrl)
                ?: return Result.failure(Exception("Cookie CSRF nÃ£o encontrado."))
            val safeFilename = filename.substringAfterLast('/').substringAfterLast('\\')
                .replace('"', '_')
                .replace('\r', '_')
                .replace('\n', '_')
                .ifBlank { "anexo" }
            val fileContentType = runCatching { ContentType.parse(mimeType) }
                .getOrDefault(ContentType.Application.OctetStream)
            val response = client.post(uploadUrl) {
                header("X-XSRF-TOKEN", csrfToken)
                setBody(
                    MultiPartFormDataContent(
                        formData {
                            append(
                                key = "attachments",
                                value = bytes,
                                headers = Headers.build {
                                    append(HttpHeaders.ContentType, fileContentType.toString())
                                    append(
                                        HttpHeaders.ContentDisposition,
                                        "form-data; name=\"attachments\"; filename=\"$safeFilename\""
                                    )
                                }
                            )
                        }
                    )
                )
            }
            val responseBody = response.bodyAsText()
            if (response.status.value !in 200..299) {
                return Result.failure(
                    sogoActionException("Não foi possível anexar o arquivo", response.status.value, responseBody, draft.email)
                )
            }
            val responseData = parseSogoJson(responseBody)
            if (responseData?.stringValue("status").equals("failure", ignoreCase = true)) {
                val serverMessage = sanitizeMoveErrorDetails(
                    responseData?.stringValue("message").orEmpty(),
                    draft.email
                )
                return Result.failure(Exception(serverMessage.ifBlank { "Não foi possível anexar o arquivo." }))
            }
            val uploadedAttachment = responseData
                ?.attachmentList("lastAttachmentAttrs")
                ?.lastOrNull()
                ?: SOGoDraftAttachment(safeFilename, fileContentType.toString(), bytes.size.toLong())
            Result.success(uploadedAttachment)
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    suspend fun removeComposeAttachment(
        draft: SOGoComposeDraft,
        filename: String
    ): Result<Unit> {
        return try {
            val deleteUrl = "$BASE_URL/SOGo/so/${draft.email}/Mail/${draft.path}/deleteAttachment"
            val csrfToken = csrfTokenFor(deleteUrl)
                ?: return Result.failure(Exception("Cookie CSRF nÃ£o encontrado."))
            val response = client.get(deleteUrl) {
                parameter("filename", filename)
                header("X-XSRF-TOKEN", csrfToken)
            }
            val responseBody = response.bodyAsText()
            if (response.status.value !in 200..299) {
                Result.failure(
                    sogoActionException("Não foi possível remover o anexo", response.status.value, responseBody, draft.email)
                )
            } else {
                val responseData = parseSogoJson(responseBody)
                if (responseData?.stringValue("status").equals("failure", ignoreCase = true)) {
                    val serverMessage = sanitizeMoveErrorDetails(
                        responseData?.stringValue("message").orEmpty(),
                        draft.email
                    )
                    Result.failure(Exception(serverMessage.ifBlank { "Não foi possível remover o anexo." }))
                } else {
                    Result.success(Unit)
                }
            }
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    suspend fun discardComposeDraft(draft: SOGoComposeDraft): Result<Unit> {
        return try {
            if (draft.path.isBlank()) {
                return Result.failure(Exception("O caminho do rascunho não permite removê-lo."))
            }
            val deleteUrl = "$BASE_URL/SOGo/so/${draft.email}/Mail/${draft.path}/delete"
            val csrfToken = csrfTokenFor(deleteUrl)
                ?: return Result.failure(Exception("Cookie CSRF não encontrado."))
            val response = client.get(deleteUrl) {
                header("X-XSRF-TOKEN", csrfToken)
            }
            val responseBody = response.bodyAsText()
            if (response.status.value !in 200..299) {
                Result.failure(
                    sogoActionException(
                        "Não foi possível descartar o rascunho",
                        response.status.value,
                        responseBody,
                        draft.email
                    )
                )
            } else {
                val responseData = parseSogoJson(responseBody)
                if (responseData?.stringValue("status").equals("failure", ignoreCase = true)) {
                    val serverMessage = sanitizeMoveErrorDetails(
                        responseData?.stringValue("message").orEmpty(),
                        draft.email
                    )
                    Result.failure(Exception(serverMessage.ifBlank { "Não foi possível descartar o rascunho." }))
                } else {
                    Result.success(Unit)
                }
            }
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    private suspend fun performComposeAction(
        draft: SOGoComposeDraft,
        action: String,
        message: SOGoOutgoingMessage,
        actionLabel: String
    ): Result<Unit> {
        return try {
            val actionUrl = "$BASE_URL/SOGo/so/${draft.email}/Mail/${draft.path}/$action"
            val csrfToken = csrfTokenFor(actionUrl)
                ?: return Result.failure(Exception("Cookie CSRF não encontrado."))
            val response = client.post(actionUrl) {
                contentType(ContentType.Application.Json)
                header("X-XSRF-TOKEN", csrfToken)
                setBody(
                    ComposeMessageRequest(
                        from = message.from,
                        to = message.to,
                        cc = message.cc,
                        bcc = message.bcc,
                        subject = message.subject,
                        text = message.text,
                        isHTML = message.isHtml
                    )
                )
            }
            val responseBody = response.bodyAsText()
            if (response.status.value !in 200..299) {
                return Result.failure(
                    sogoActionException(actionLabel, response.status.value, responseBody, draft.email)
                )
            }

            val responseData = parseSogoJson(responseBody)
            val status = responseData?.stringValue("status")
            if (status.equals("failure", ignoreCase = true)) {
                val messageText = responseData?.stringValue("message").orEmpty()
                val safeMessage = sanitizeMoveErrorDetails(messageText, draft.email)
                Result.failure(
                    Exception(
                        safeMessage.ifBlank {
                            "$actionLabel: HTTP ${response.status.value}."
                        }
                    )
                )
            } else {
                Result.success(Unit)
            }
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    private suspend fun csrfTokenFor(url: String): String? =
        client.cookies(url).firstOrNull {
            it.name.equals("XSRF-TOKEN", ignoreCase = true)
        }?.value

    suspend fun getUnreadCounts(email: String): Result<Map<MailFolder, Int>> {
        return try {
            val username = email.trim()
            val unseenCountUrl = "$BASE_URL/SOGo/so/$username/Mail/unseenCount"
            val csrfToken = csrfTokenFor(unseenCountUrl)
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
                "$BASE_URL/SOGo/so/$username/Mail/0/${folder.routeName}/view"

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
                "$BASE_URL/SOGo/so/$username/Mail/0/${folder.routeName}/$uid/view"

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
                "$BASE_URL/SOGo/so/${email.trim()}/Mail/0/${folder.routeName}/$uid/$action"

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
                "$BASE_URL/SOGo/so/${email.trim()}/Mail/0/${folder.routeName}/$uid/markMessageRead"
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
                "$BASE_URL/SOGo/so/${email.trim()}/Mail/0/${folder.routeName}/batchDelete"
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
                "$BASE_URL/SOGo/so/${email.trim()}/Mail/0/${MailFolder.Trash.routeName}/moveMessages"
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
                "$BASE_URL/SOGo/so/${email.trim()}/Mail/0/${MailFolder.Trash.routeName}/emptyTrash"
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
                rawUrl.startsWith("$BASE_URL/") -> rawUrl
                rawUrl.startsWith("/") -> "$BASE_URL$rawUrl"
                rawUrl.startsWith("http://", ignoreCase = true) ||
                    rawUrl.startsWith("https://", ignoreCase = true) -> {
                    return Result.failure(
                        Exception("URL externa de anexo não permitida.")
                    )
                }
                else -> "$BASE_URL/$rawUrl"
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
            rawUrl.startsWith("$BASE_URL/") -> rawUrl
            rawUrl.startsWith("/") -> "$BASE_URL$rawUrl"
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
    private data class ComposeMessageRequest(
        val from: String,
        val to: List<String>,
        val cc: List<String>,
        val bcc: List<String>,
        val subject: String,
        val text: String,
        val isHTML: Boolean
    )

    @Serializable
    private data class SortingAttributes(
        val sort: String,
        val asc: Int,
        val dry: Int
    )

    companion object {
        private const val BASE_URL = "https://webmail.uerj.br"
    }
}

private fun parseSogoJson(body: String): JsonObject? =
    runCatching { Json.parseToJsonElement(body).jsonObject }.getOrNull()

/** SOGo returns an IMAP path; mirror its asCSSIdentifier + folder route conversion. */
private fun String.toSogoMailboxRoutePath(): String = trim('/')
    .split('/')
    .filter(String::isNotBlank)
    .joinToString("/") { component ->
        val cssEscapes = mapOf(
            '_' to "_U_", '.' to "_D_", '#' to "_H_", '@' to "_A_", '*' to "_S_",
            ':' to "_C_", ';' to "_SC_", ',' to "_CO_", ' ' to "_SP_", '\'' to "_SQ_",
            '"' to "_DQ_", '(' to "_LP_", ')' to "_RP_", '[' to "_LS_", ']' to "_RS_",
            '{' to "_LC_", '}' to "_RC_", '&' to "_AM_", '+' to "_P_", '$' to "_DS_"
        )
        buildString {
            append("folder")
            if (component.firstOrNull()?.isDigit() == true) append('_')
            component.forEach { character ->
                val escaped = cssEscapes[character]
                if (escaped == null) append(character) else append(escaped)
            }
        }
    }

private fun JsonObject.stringValue(key: String): String =
    this[key]?.jsonPrimitive?.contentOrNull.orEmpty()

private fun JsonObject.stringList(key: String): List<String> {
    val array = this[key] as? JsonArray ?: return emptyList()
    return array.mapNotNull { element: JsonElement ->
        when (element) {
            is JsonObject -> element.stringValue("email")
                .takeIf(String::isNotBlank)
                ?.let { address ->
                    val name = element.stringValue("name")
                    if (name.isBlank()) "<$address>" else "$name <$address>"
                }
            else -> element.jsonPrimitive.contentOrNull
        }
    }
}

private fun JsonObject.attachmentList(key: String): List<SOGoDraftAttachment> {
    val array = runCatching { this[key]?.jsonArray }.getOrNull() ?: return emptyList()
    return array.mapNotNull { element ->
        runCatching { element.jsonObject.toDraftAttachment() }.getOrNull()
    }
}

private fun JsonObject.toDraftAttachment(): SOGoDraftAttachment? {
    val filename = stringValue("filename").ifBlank { return null }
    return SOGoDraftAttachment(
        filename = filename,
        mimeType = stringValue("mimetype").ifBlank {
            stringValue("contentType").ifBlank { "application/octet-stream" }
        },
        sizeBytes = stringValue("size").toLongOrNull() ?: 0L,
        downloadUrl = stringValue("url").takeIf(String::isNotBlank)
    )
}

private fun sogoActionException(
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

private fun sanitizeMoveErrorDetails(body: String, email: String): String {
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
