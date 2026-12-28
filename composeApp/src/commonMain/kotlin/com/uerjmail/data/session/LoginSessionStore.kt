package com.uerjmail.data.session

import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage

data class SavedLoginSession(
    val email: String,
    val displayName: String
)

interface LoginSessionStore {
    val cookiesStorage: CookiesStorage

    suspend fun loadSession(): SavedLoginSession?
    suspend fun prepareForLogin()
    suspend fun saveSession(email: String, displayName: String)
    suspend fun loadKnownInboxMessageUids(): List<Long>?
    suspend fun saveKnownInboxMessageUids(uids: List<Long>)
    suspend fun clear()
}

/** Used by platforms where persistent session storage has not been implemented. */
class InMemoryLoginSessionStore : LoginSessionStore {
    override val cookiesStorage: CookiesStorage = AcceptAllCookiesStorage()
    private var session: SavedLoginSession? = null

    override suspend fun loadSession(): SavedLoginSession? = session

    override suspend fun prepareForLogin() = Unit

    override suspend fun saveSession(email: String, displayName: String) {
        session = SavedLoginSession(email, displayName)
    }

    override suspend fun loadKnownInboxMessageUids(): List<Long>? = null

    override suspend fun saveKnownInboxMessageUids(uids: List<Long>) = Unit

    override suspend fun clear() {
        session = null
        cookiesStorage.close()
    }
}
