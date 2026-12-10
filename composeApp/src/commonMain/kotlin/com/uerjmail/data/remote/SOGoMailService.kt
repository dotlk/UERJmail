
package com.uerjmail.data.remote

import com.uerjmail.data.parser.SOGoEmailParser
import com.uerjmail.data.parser.SOGoInboxParser
import com.uerjmail.domain.model.EmailDetails
import com.uerjmail.domain.model.EmailPart
import com.uerjmail.domain.model.Inbox
import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.cookies
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.Serializable

class SOGoMailService(
    private val client: HttpClient
) {
    suspend fun getInbox(email: String): Result<Inbox> {
        return try {
            val username = email.trim()
            val inboxUrl =
                "$BASE_URL/SOGo/so/$username/Mail/0/folderINBOX/view"

            val sessionCookies = client.cookies(inboxUrl)

            val csrfCookie = sessionCookies.firstOrNull {
                it.name.equals("XSRF-TOKEN", ignoreCase = true)
            }

            if (csrfCookie == null) {
                val cookieNames = sessionCookies.joinToString { it.name }

                return Result.failure(
                    Exception(
                        "Cookie CSRF não encontrado. Cookies disponíveis: " +
                            if (cookieNames.isBlank()) "nenhum" else cookieNames
                    )
                )
            }

            val response = client.post(inboxUrl) {
                contentType(ContentType.Application.Json)
                header("X-XSRF-TOKEN", csrfCookie.value)

                setBody(
                    InboxRequest(
                        sortingAttributes = SortingAttributes(
                            sort = "arrival",
                            asc = 0
                        )
                    )
                )
            }

            val responseBody = response.bodyAsText()

            if (response.status.value !in 200..299) {
                return Result.failure(
                    Exception(
                        "Falha ao carregar caixa de entrada: HTTP ${response.status.value}"
                    )
                )
            }

            val inbox = SOGoInboxParser.parse(responseBody)

            Result.success(inbox)
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    suspend fun getEmailDetails(
        email: String,
        uid: Long
    ): Result<EmailDetails> {
        return try {
            val username = email.trim()

            val emailUrl =
                "$BASE_URL/SOGo/so/$username/Mail/0/folderINBOX/$uid/view"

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

            val emailDetails = SOGoEmailParser.parse(responseBody)

            println("MIME_DEBUG_BEGIN")
            println(describeParts(emailDetails.parts))
            println("MIME_DEBUG_END")

            Result.success(emailDetails)
        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    private fun describeParts(part: EmailPart?, level: Int = 0): String {
        if (part == null) return "Árvore MIME vazia"

        val indent = "  ".repeat(level)

        val current = buildString {
            append(indent)
            append("Parte:")
            append(" type=${part.type}")
            append(" contentType=${part.contentType}")
            append(" filename=${part.filename}")
            append(" size=${part.size}")
            append(" extension=${part.extension}")
            append(" hasDownloadUrl=${!part.downloadUrl.isNullOrBlank()}")
            append(" hasViewUrl=${!part.viewUrl.isNullOrBlank()}")
            append(" preferredPart=${part.preferredPart}")
            append(" children=${part.children.size}")
        }

        return listOf(
            current,
            *part.children.map {
                describeParts(it, level + 1)
            }.toTypedArray()
        ).joinToString("\n")
    }

    @Serializable
    private data class InboxRequest(
        val sortingAttributes: SortingAttributes
    )

    @Serializable
    private data class SortingAttributes(
        val sort: String,
        val asc: Int
    )

    companion object {
        private const val BASE_URL = "https://webmail.uerj.br"
    }
}
