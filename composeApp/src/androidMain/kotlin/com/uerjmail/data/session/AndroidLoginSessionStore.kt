package com.uerjmail.data.session

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.uerjmail.notifications.EmailNotificationScheduler
import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.http.Cookie
import io.ktor.http.Url
import io.ktor.http.parseServerSetCookieHeader
import io.ktor.http.renderSetCookieHeader
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.Closeable
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import android.util.Base64

/** Stores the SOGo cookie jar and account label encrypted with an Android Keystore key. */
class AndroidLoginSessionStore(context: Context) : LoginSessionStore {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )
    private val lock = Any()
    private var state = readState()

    override val cookiesStorage: CookiesStorage = PersistentCookieStorage(
        readCookies = { synchronized(lock) { state.cookies.toList() } },
        writeCookies = { cookies ->
            synchronized(lock) {
                state = state.copy(cookies = cookies)
                persistState(state)
            }
        }
    )

    override suspend fun loadSession(): SavedLoginSession? = synchronized(lock) {
        val email = state.email?.takeIf(String::isNotBlank) ?: return@synchronized null
        SavedLoginSession(email, state.displayName.orEmpty())
    }

    override suspend fun saveSession(email: String, displayName: String) {
        synchronized(lock) {
            state = state.copy(
                email = email,
                displayName = displayName,
                knownInboxMessageUids = null
            )
            persistState(state)
        }
    }

    override suspend fun loadKnownInboxMessageUids(): List<Long>? = synchronized(lock) {
        state.knownInboxMessageUids?.toList()
    }

    override suspend fun saveKnownInboxMessageUids(uids: List<Long>) {
        synchronized(lock) {
            if (state.email == null) return
            val recentUids = (uids + state.knownInboxMessageUids.orEmpty())
                .distinct()
                .take(MAX_KNOWN_INBOX_UIDS)
            state = state.copy(knownInboxMessageUids = recentUids)
            persistState(state)
        }
    }

    override suspend fun clear() {
        EmailNotificationScheduler.cancel(appContext)
        (cookiesStorage as? PersistentCookieStorage)?.disableAndClear()
        synchronized(lock) {
            state = PersistedState()
            preferences.edit().clear().apply()
        }
    }

    override suspend fun prepareForLogin() {
        (cookiesStorage as? PersistentCookieStorage)?.prepareForLogin()
        synchronized(lock) {
            state = PersistedState()
            preferences.edit().clear().apply()
        }
    }

    private fun readState(): PersistedState = synchronized(lock) {
        runCatching {
            val iv = preferences.getString(KEY_IV, null) ?: return@synchronized PersistedState()
            val payload = preferences.getString(KEY_DATA, null) ?: return@synchronized PersistedState()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(
                Cipher.DECRYPT_MODE,
                getOrCreateKey(),
                GCMParameterSpec(GCM_TAG_LENGTH_BITS, Base64.decode(iv, Base64.NO_WRAP))
            )
            val clearText = cipher.doFinal(Base64.decode(payload, Base64.NO_WRAP))
                .toString(StandardCharsets.UTF_8)
            Json.decodeFromString<PersistedState>(clearText)
        }.getOrElse {
            preferences.edit().clear().apply()
            PersistedState()
        }
    }

    private fun persistState(value: PersistedState) {
        runCatching {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(Json.encodeToString(value).toByteArray(StandardCharsets.UTF_8))
            preferences.edit()
                .putString(KEY_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .putString(KEY_DATA, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .apply()
        }
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }

        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE)
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private class PersistentCookieStorage(
        private val readCookies: () -> List<PersistedCookie>,
        private val writeCookies: (List<PersistedCookie>) -> Unit
    ) : CookiesStorage {
        private val cookieLock = Any()
        private var cookies = readCookies().filterNot(::isExpired).toMutableList()
        private var acceptsCookies = true

        override suspend fun get(requestUrl: Url): List<Cookie> = synchronized(cookieLock) {
            val now = System.currentTimeMillis()
            val validCookies = cookies.filterNot(::isExpired)
            if (validCookies.size != cookies.size) {
                cookies = validCookies.toMutableList()
                writeCookies(cookies)
            }
            validCookies.mapNotNull { entry ->
                val cookie = runCatching { parseServerSetCookieHeader(entry.setCookie) }.getOrNull()
                    ?: return@mapNotNull null
                if (!entry.matches(requestUrl, cookie)) return@mapNotNull null

                val remainingMaxAge = cookie.maxAge?.takeIf { it > 0 }?.let { maxAge ->
                    (maxAge - ((now - entry.savedAtMillis).coerceAtLeast(0) / 1_000L).toInt())
                        .takeIf { it > 0 }
                }
                if (cookie.maxAge != null && cookie.maxAge!! > 0 && remainingMaxAge == null) {
                    null
                } else if (remainingMaxAge != null) {
                    cookie.copy(maxAge = remainingMaxAge)
                } else {
                    cookie
                }
            }
        }

        override suspend fun addCookie(requestUrl: Url, cookie: Cookie) {
            synchronized(cookieLock) {
                if (!acceptsCookies) return
                val entry = PersistedCookie(
                    host = requestUrl.host.lowercase(),
                    setCookie = renderSetCookieHeader(cookie),
                    savedAtMillis = System.currentTimeMillis()
                )
                val key = entry.identityKey()
                cookies.removeAll { existing ->
                    runCatching { existing.identityKey() == key }.getOrDefault(false)
                }
                if (cookie.maxAge != 0 && !isExpired(entry)) cookies += entry
                writeCookies(cookies)
            }
        }

        override fun close() = Unit

        fun disableAndClear() {
            synchronized(cookieLock) {
                acceptsCookies = false
                cookies = mutableListOf()
                writeCookies(cookies)
            }
        }

        fun prepareForLogin() {
            synchronized(cookieLock) {
                cookies = mutableListOf()
                writeCookies(cookies)
                acceptsCookies = true
            }
        }

        private fun isExpired(entry: PersistedCookie): Boolean {
            val cookie = runCatching { parseServerSetCookieHeader(entry.setCookie) }.getOrNull()
                ?: return true
            if (cookie.maxAge == 0) return true
            if (cookie.maxAge != null && cookie.maxAge!! > 0) {
                val ageSeconds = ((System.currentTimeMillis() - entry.savedAtMillis).coerceAtLeast(0) / 1_000L)
                if (ageSeconds >= cookie.maxAge!!) return true
            }
            return cookie.expires?.timestamp?.let { it <= System.currentTimeMillis() } == true
        }

        private fun PersistedCookie.identityKey(): String {
            val cookie = parseServerSetCookieHeader(setCookie)
            return "${cookie.name}|${cookie.domain?.lowercase().orEmpty()}|${cookie.path.orEmpty()}|${host.lowercase()}"
        }

        private fun PersistedCookie.matches(requestUrl: Url, cookie: Cookie): Boolean {
            val hostMatches = cookie.domain?.trimStart('.')?.lowercase()?.let { domain ->
                requestUrl.host.equals(domain, ignoreCase = true) ||
                    requestUrl.host.endsWith(".$domain", ignoreCase = true)
            } ?: requestUrl.host.equals(host, ignoreCase = true)
            val cookiePath = cookie.path?.takeIf(String::isNotEmpty) ?: "/"
            val requestPath = requestUrl.encodedPath.ifEmpty { "/" }
            val pathMatches = requestPath == cookiePath ||
                (requestPath.startsWith(cookiePath) && (cookiePath.endsWith("/") ||
                    requestPath.getOrNull(cookiePath.length) == '/'))
            return hostMatches && pathMatches && (!cookie.secure || requestUrl.protocol.name == "https")
        }
    }

    @Serializable
    private data class PersistedState(
        val email: String? = null,
        val displayName: String? = null,
        val knownInboxMessageUids: List<Long>? = null,
        val cookies: List<PersistedCookie> = emptyList()
    )

    @Serializable
    private data class PersistedCookie(
        val host: String,
        val setCookie: String,
        val savedAtMillis: Long
    )

    private companion object {
        const val PREFERENCES_NAME = "uerjmail_secure_session"
        const val KEY_ALIAS = "uerjmail_session_aes_key"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_TAG_LENGTH_BITS = 128
        const val KEY_IV = "iv"
        const val KEY_DATA = "encrypted_session"
        const val MAX_KNOWN_INBOX_UIDS = 300
    }
}
