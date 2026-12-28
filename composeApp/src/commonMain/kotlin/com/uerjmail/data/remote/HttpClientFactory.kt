
package com.uerjmail.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

object HttpClientFactory {

    fun create(cookiesStorage: CookiesStorage? = null): HttpClient {
        return HttpClient {
            expectSuccess = false

            // Gerenciamento automático de cookies da sessão
            install(HttpCookies) {
                storage = cookiesStorage ?: AcceptAllCookiesStorage()
            }

            // Conversão de JSON
            install(ContentNegotiation) {
                json(
                    Json {
                        ignoreUnknownKeys = true
                        isLenient = true
                        explicitNulls = false
                    }
                )
            }

            // Limites de tempo das requisições
            install(HttpTimeout) {
                requestTimeoutMillis = 30_000
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 30_000
            }
        }
    }
}
