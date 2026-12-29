package com.uerjmail.data.remote

import io.ktor.client.HttpClient
import io.ktor.client.plugins.cookies.cookies

internal const val SOGO_BASE_URL = "https://webmail.uerj.br"

internal suspend fun HttpClient.csrfTokenFor(url: String): String? =
    cookies(url).firstOrNull {
        it.name.equals("XSRF-TOKEN", ignoreCase = true)
    }?.value
