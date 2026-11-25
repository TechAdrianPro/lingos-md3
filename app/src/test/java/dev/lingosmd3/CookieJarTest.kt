package dev.lingosmd3

import dev.lingosmd3.data.InMemoryStore
import dev.lingosmd3.data.PersistentCookieJar
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CookieJarTest {
    private val url = "https://lingos.pl/h/login".toHttpUrl()

    @Test fun `ciasteczka przezywaja ponowne utworzenie jar - REMEMBERME`() {
        val store = InMemoryStore()
        val c = Cookie.Builder().name("REMEMBERME").value("abc").domain("lingos.pl").path("/").secure().httpOnly()
            .expiresAt(System.currentTimeMillis() + 3_600_000).build()
        PersistentCookieJar(store).saveFromResponse(url, listOf(c))

        val loaded = PersistentCookieJar(store).loadForRequest("https://lingos.pl/student/dashboard".toHttpUrl())
        assertEquals(listOf("REMEMBERME"), loaded.map { it.name })
        assertEquals("abc", loaded.single().value)
        assertTrue(loaded.single().secure)
    }

    @Test fun `wygasle ciasteczko nie jest wysylane i zostaje usuniete`() {
        val jar = PersistentCookieJar(InMemoryStore())
        val live = Cookie.Builder().name("a").value("1").domain("lingos.pl").path("/").expiresAt(System.currentTimeMillis() + 60_000).build()
        jar.saveFromResponse(url, listOf(live))
        val dead = Cookie.Builder().name("a").value("x").domain("lingos.pl").path("/").expiresAt(1L).build()
        jar.saveFromResponse(url, listOf(dead))
        assertTrue(jar.loadForRequest(url).isEmpty())
    }

    @Test fun `clear czysci takze magazyn`() {
        val store = InMemoryStore()
        val jar = PersistentCookieJar(store)
        jar.saveFromResponse(url, listOf(Cookie.Builder().name("a").value("1").domain("lingos.pl").path("/").expiresAt(System.currentTimeMillis() + 60_000).build()))
        jar.clear()
        assertTrue(PersistentCookieJar(store).loadForRequest(url).isEmpty())
    }
}
