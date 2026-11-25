package dev.lingosmd3.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl

/** Ciasteczka sesji zapisywane w [KeyValueStore] (szyfrowanym), więc `REMEMBERME` przeżywa restart apki. */
class PersistentCookieJar(private val store: KeyValueStore) : CookieJar {

    @Serializable
    private data class Stored(
        val name: String, val value: String, val expiresAt: Long,
        val domain: String, val path: String, val secure: Boolean, val httpOnly: Boolean, val hostOnly: Boolean,
    )

    private val cookies = LinkedHashMap<String, Cookie>()

    init {
        store.get(KEY)?.let { raw ->
            runCatching { Json.decodeFromString<List<Stored>>(raw) }.getOrNull()?.forEach { s ->
                val b = Cookie.Builder().name(s.name).value(s.value).expiresAt(s.expiresAt).path(s.path)
                if (s.hostOnly) b.hostOnlyDomain(s.domain) else b.domain(s.domain)
                if (s.secure) b.secure()
                if (s.httpOnly) b.httpOnly()
                cookies[id(s.name, s.domain, s.path)] = b.build()
            }
        }
    }

    private fun id(name: String, domain: String, path: String) = "$name|$domain|$path"

    @Synchronized
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        for (c in cookies) {
            val key = id(c.name, c.domain, c.path)
            if (c.expiresAt <= System.currentTimeMillis()) this.cookies.remove(key) else this.cookies[key] = c
        }
        persist()
    }

    @Synchronized
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        return cookies.values.filter { it.expiresAt > now && it.matches(url) }
    }

    @Synchronized
    fun clear() {
        cookies.clear()
        store.put(KEY, null)
    }

    @Synchronized
    private fun persist() {
        val list = cookies.values.map {
            Stored(it.name, it.value, it.expiresAt, it.domain, it.path, it.secure, it.httpOnly, it.hostOnly)
        }
        store.put(KEY, Json.encodeToString(list))
    }

    private companion object { const val KEY = "cookies_v1" }
}
