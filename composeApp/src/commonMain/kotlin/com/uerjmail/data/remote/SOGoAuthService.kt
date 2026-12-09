
package com.uerjmail.data.remote

import com.uerjmail.data.remote.model.SOGoLoginResponse
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.Serializable

class SOGoAuthService(
    private val client: HttpClient
) {

    suspend fun login(
        email: String,
        password: String
    ): Result<SOGoLoginResponse> {
        return try {
            val response = client.post("$BASE_URL/SOGo/connect") {
                contentType(ContentType.Application.Json)

                setBody(
                    LoginRequest(
                        userName = email,
                        password = password
                    )
                )
            }

            if (response.status.value !in 200..299) {
                return Result.failure(
                    Exception("Falha na autenticação: HTTP ${response.status.value}")
                )
            }

            val loginResponse = response.body<SOGoLoginResponse>()

            if (loginResponse.cn.isNullOrBlank()) {
                return Result.failure(
                    Exception("O servidor não confirmou a autenticação.")
                )
            }

            Result.success(loginResponse)

        } catch (exception: Exception) {
            Result.failure(exception)
        }
    }

    @Serializable
    private data class LoginRequest(
        val userName: String,
        val password: String,
        val domain: String? = null,
        val rememberLogin: Int = 0
    )

    companion object {
        private const val BASE_URL = "https://webmail.uerj.br"
    }
}
