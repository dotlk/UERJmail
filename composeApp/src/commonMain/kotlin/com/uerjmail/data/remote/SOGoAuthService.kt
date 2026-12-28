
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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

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
                val responseBody = response.bodyAsText()
                return Result.failure(
                    Exception(loginFailureMessage(response.status.value, responseBody))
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

    private fun loginFailureMessage(status: Int, responseBody: String): String {
        if (status == 403) {
            val errorData = runCatching {
                Json.parseToJsonElement(responseBody).jsonObject
            }.getOrNull()
            val totpInvalid = errorData?.get("totpInvalidKey")?.let { value ->
                runCatching {
                    value.jsonPrimitive.booleanOrNull == true ||
                        value.jsonPrimitive.intOrNull?.let { it != 0 } == true
                }.getOrDefault(false)
            } == true
            if (totpInvalid) {
                return "O código de autenticação de dois fatores está incorreto."
            }

            val policyError = errorData?.get("LDAPPasswordPolicyError")?.let { value ->
                runCatching { value.jsonPrimitive.intOrNull }.getOrNull()
            }
            if (policyError != null && (policyError in 0..10 || policyError == SOGO_POLICY_NO_ERROR)) {
                return "Usuário ou senha incorretos."
            }
        }

        return "Falha na autenticação: HTTP $status"
    }

    private companion object {
        const val BASE_URL = "https://webmail.uerj.br"
        const val SOGO_POLICY_NO_ERROR = 65_535
    }
}
