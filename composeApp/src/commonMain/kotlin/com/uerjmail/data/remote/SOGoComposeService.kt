package com.uerjmail.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.request.forms.MultiPartFormDataContent
import io.ktor.client.request.forms.formData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Handles SOGo draft and compose requests using the app's configured HTTP client. */
internal class SOGoComposeService(
    private val client: HttpClient
) {
    suspend fun createComposeDraft(email: String): Result<SOGoComposeDraft> {
        return try {
            val username = email.trim()
            val composeUrl = "$SOGO_BASE_URL/SOGo/so/$username/Mail/0/compose"
            val csrfToken = client.csrfTokenFor(composeUrl)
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
            val editUrl = "$SOGO_BASE_URL/SOGo/so/$username/Mail/$draftPath/edit"
            val editToken = client.csrfTokenFor(editUrl)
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
        folder: com.uerjmail.domain.model.MailFolder,
        uid: Long
    ): Result<SOGoComposeDraft> {
        return try {
            val username = email.trim()
            val messagePath = "0/${folder.routeName}/$uid"
            val messageEditUrl = "$SOGO_BASE_URL/SOGo/so/$username/Mail/$messagePath/edit"
            val messageEditToken = client.csrfTokenFor(messageEditUrl)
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
            val draftEditUrl = "$SOGO_BASE_URL/SOGo/so/$username/Mail/$draftPath/edit"
            val draftEditToken = client.csrfTokenFor(draftEditUrl)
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
        folder: com.uerjmail.domain.model.MailFolder,
        uid: Long,
        replyAll: Boolean = false
    ): Result<SOGoComposeDraft> {
        return try {
            val username = email.trim()
            val action = if (replyAll) "replyall" else "reply"
            val originalMessagePath = "0/${folder.routeName}/$uid"
            val replyUrl = "$SOGO_BASE_URL/SOGo/so/$username/Mail/$originalMessagePath/$action"
            val replyToken = client.csrfTokenFor(replyUrl)
                ?: return Result.failure(Exception("Cookie CSRF não encontrado."))
            val replyResponse = client.get(replyUrl) {
                header("X-XSRF-TOKEN", replyToken)
            }
            val replyBody = replyResponse.bodyAsText()
            if (replyResponse.status.value !in 200..299) {
                return Result.failure(
                    sogoActionException(
                        if (replyAll) "Não foi possível responder a todos" else "Não foi possível responder",
                        replyResponse.status.value,
                        replyBody,
                        username
                    )
                )
            }

            val replyData = parseSogoJson(replyBody)
                ?: return Result.failure(Exception("Resposta inválida ao criar a resposta."))
            val accountId = replyData.stringValue("accountId").ifBlank { "0" }
            val mailboxPath = replyData.stringValue("mailboxPath")
                .toSogoMailboxRoutePath()
                .takeIf(String::isNotBlank)
                ?: return Result.failure(Exception("O servidor não informou a pasta do rascunho."))
            val draftId = replyData.stringValue("draftId")
                .ifBlank { replyData.stringValue("uid") }
                .ifBlank { replyData.stringValue("id") }
                .takeIf(String::isNotBlank)
                ?: return Result.failure(Exception("O servidor não informou o identificador do rascunho."))
            val draftPath = "$accountId/$mailboxPath/$draftId"
            val editUrl = "$SOGO_BASE_URL/SOGo/so/$username/Mail/$draftPath/edit"
            val editToken = client.csrfTokenFor(editUrl)
                ?: return Result.failure(Exception("Cookie CSRF não encontrado."))
            val editResponse = client.get(editUrl) {
                header("X-XSRF-TOKEN", editToken)
            }
            val editBody = editResponse.bodyAsText()
            if (editResponse.status.value !in 200..299) {
                return Result.failure(
                    sogoActionException(
                        "Não foi possível carregar o rascunho de resposta",
                        editResponse.status.value,
                        editBody,
                        username
                    )
                )
            }

            val editData = parseSogoJson(editBody)
                ?: return Result.failure(Exception("Resposta inválida ao carregar o rascunho de resposta."))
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
            val uploadUrl = "$SOGO_BASE_URL/SOGo/so/${draft.email}/Mail/${draft.path}/save"
            val csrfToken = client.csrfTokenFor(uploadUrl)
                ?: return Result.failure(Exception("Cookie CSRF não encontrado."))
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
            val deleteUrl = "$SOGO_BASE_URL/SOGo/so/${draft.email}/Mail/${draft.path}/deleteAttachment"
            val csrfToken = client.csrfTokenFor(deleteUrl)
                ?: return Result.failure(Exception("Cookie CSRF não encontrado."))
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
            val deleteUrl = "$SOGO_BASE_URL/SOGo/so/${draft.email}/Mail/${draft.path}/delete"
            val csrfToken = client.csrfTokenFor(deleteUrl)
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
            val actionUrl = "$SOGO_BASE_URL/SOGo/so/${draft.email}/Mail/${draft.path}/$action"
            val csrfToken = client.csrfTokenFor(actionUrl)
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

}
