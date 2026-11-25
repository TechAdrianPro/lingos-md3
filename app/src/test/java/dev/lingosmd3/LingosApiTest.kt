package dev.lingosmd3

import dev.lingosmd3.data.FlashcardExercise
import dev.lingosmd3.data.InMemoryStore
import dev.lingosmd3.data.LessonReady
import dev.lingosmd3.data.LingosApi
import dev.lingosmd3.data.NetworkException
import dev.lingosmd3.data.NotAuthenticatedException
import dev.lingosmd3.data.ParseException
import dev.lingosmd3.data.PersistentCookieJar
import dev.lingosmd3.data.ServerException
import dev.lingosmd3.data.StaleLessonException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.long
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

class LingosApiTest {
    private lateinit var server: MockWebServer
    private lateinit var api: LingosApi
    private var creds: Pair<String, String>? = "uczen@example.com" to "haslo"

    @Before fun setUp() {
        server = MockWebServer().also { it.start() }
        api = LingosApi(LingosApi.newClient(PersistentCookieJar(InMemoryStore())), { creds }, server.url("/"))
    }

    @After fun tearDown() { server.shutdown() }

    @Test fun `logowanie - pobiera CSRF, wysyla formularz, uznaje 302 poza login za sukces`() = runBlocking {
        server.enqueue(Fixtures.loginPage("TOK-1")); server.enqueue(Fixtures.loginOk())
        assertTrue(api.login("uczen@example.com", "haslo"))

        val get = server.takeRequest(); assertEquals("/h/login", get.path); assertEquals("GET", get.method)
        val post = server.takeRequest()
        assertEquals("POST", post.method); assertEquals("/h/login", post.path)
        val body = post.body.readUtf8()
        assertTrue(body, "_csrf_token=TOK-1" in body)
        assertTrue(body, "_username=uczen%40example.com" in body)
        assertTrue(body, "_password=haslo" in body)
        assertNotNull(post.getHeader("Referer"))
        assertTrue("sesja wysłana w ciasteczku", post.getHeader("Cookie").orEmpty().contains("PHPSESSID=sess1"))
        assertEquals(LingosApi.USER_AGENT, post.getHeader("User-Agent"))
    }

    @Test fun `logowanie - zle haslo to 302 na login i false`() = runBlocking {
        server.enqueue(Fixtures.loginPage()); server.enqueue(Fixtures.loginBad())
        assertFalse(api.login("a", "b"))
    }

    @Test fun `logowanie - brak tokenu CSRF to ParseException`() = runBlocking {
        server.enqueue(MockResponse().setBody("<html>nic</html>"))
        try { api.login("a", "b"); fail() } catch (_: ParseException) {}
    }

    @Test fun `dashboard - parsuje prawdziwy kontrakt`() = runBlocking {
        server.enqueue(Fixtures.pageResponse("dashboard.json"))
        val d = api.dashboard()
        assertEquals("uczen@example.com", d.user.name)
        assertEquals("Klasa A", d.dashboard.currentGroup!!.name)
        assertEquals(36720, d.dashboard.currentGroup!!.id)
        assertEquals(306, d.dashboard.counts.total)
        assertEquals(5, d.dashboard.challenges.size)
        assertEquals("available", d.dashboard.challenges.first().status)
        assertTrue(d.dashboard.activity.week.weeks.isNotEmpty())
    }

    @Test fun `zestawy, szczegoly zestawu i postepy`() = runBlocking {
        server.enqueue(Fixtures.pageResponse("wordsets.json"))
        server.enqueue(Fixtures.pageResponse("wordset_detail.json"))
        server.enqueue(Fixtures.pageResponse("progress.json"))
        val ws = api.wordsets().wordsets
        assertEquals("Starter - Deutsch Kompakt Neu", ws.wordsets.single().name)
        assertFalse(ws.lessonLimitReached)
        val detail = api.wordset(115091).wordset
        assertEquals(4, detail.flashcards.size)
        assertTrue(detail.flashcards.all { it.word.isNotBlank() && it.translation.isNotBlank() })
        val p = api.progress().progress
        assertEquals(35, p.days.size)
        assertEquals("/student/wordsets/115091", server.takeRequest().let { server.takeRequest().path })
    }

    @Test fun `sesja wygasla - 302 na login = ciche logowanie i ponowienie`() = runBlocking {
        server.enqueue(Fixtures.redirect("/h/login"))                          // GET dashboard → brak sesji
        server.enqueue(Fixtures.loginPage()); server.enqueue(Fixtures.loginOk()) // relogin
        server.enqueue(Fixtures.pageResponse("dashboard.json"))                // ponowienie
        assertEquals(306, api.dashboard().dashboard.counts.total)
        assertEquals(listOf("/student/dashboard", "/h/login", "/h/login", "/student/dashboard"), (1..4).map { server.takeRequest().path })
    }

    @Test fun `sesja wygasla a brak zapisanych danych - NotAuthenticated`() = runBlocking {
        creds = null
        server.enqueue(Fixtures.redirect("/h/login"))
        try { api.dashboard(); fail() } catch (_: NotAuthenticatedException) {}
    }

    @Test fun `ponowne logowanie nie zapetla sie gdy haslo juz niewazne`() = runBlocking {
        server.enqueue(Fixtures.redirect("/h/login"))
        server.enqueue(Fixtures.loginPage()); server.enqueue(Fixtures.loginBad())
        try { api.dashboard(); fail() } catch (_: NotAuthenticatedException) {}
        assertEquals(3, server.requestCount)
    }

    @Test fun `start lekcji - parametry zapytania i wynik`() = runBlocking {
        server.enqueue(Fixtures.pageResponse("lesson_start.json"))
        val s = api.startLesson(groupId = 36720, unitId = 115091) as LessonReady
        val req = server.takeRequest()
        assertEquals("/learning/start/0", req.requestUrl!!.encodedPath)
        assertEquals("115091", req.requestUrl!!.queryParameter("unitId"))
        assertEquals("36720", req.requestUrl!!.queryParameter("groupId"))
        assertEquals("naleśnik", ((s.step as dev.lingosmd3.data.ExerciseStep).exercise as FlashcardExercise).main)
    }

    @Test fun `odpowiedz - wysyla JSON zgodny z kontraktem`() = runBlocking {
        server.enqueue(Fixtures.jsonResponse("answer_correct.json"))
        val r = api.answer(lessonId = 17837639, identifier = 340104505, answer = "der Pfannkuchen", skip = false)
        assertTrue(r.feedback!!.isCorrect)
        val req = server.takeRequest()
        assertEquals("POST", req.method); assertEquals("/learning/answer/17837639", req.path)
        assertTrue(req.getHeader("Content-Type")!!.startsWith("application/json"))
        val body = Json.parseToJsonElement(req.body.readUtf8()).jsonObject
        assertEquals(340104505L, body["identifier"]!!.jsonPrimitive.long)
        assertEquals("der Pfannkuchen", body["answer"]!!.jsonPrimitive.content)
        assertFalse(body["skip"]!!.jsonPrimitive.boolean)
    }

    @Test fun `pominiecie wysyla skip true i pusta odpowiedz`() = runBlocking {
        server.enqueue(Fixtures.jsonResponse("answer_wrong.json"))
        api.answer(1, 2, "", skip = true)
        val body = Json.parseToJsonElement(server.takeRequest().body.readUtf8()).jsonObject
        assertTrue(body["skip"]!!.jsonPrimitive.boolean); assertEquals("", body["answer"]!!.jsonPrimitive.content)
    }

    @Test fun `302 na not-found (zly identifier, wygasla lekcja) to StaleLesson - redirect NIE jest sledzony`() = runBlocking {
        server.enqueue(Fixtures.redirect("/h/not-found"))
        try { api.answer(1, 2, "x", false); fail() } catch (_: StaleLessonException) {}
        assertEquals(1, server.requestCount)
    }

    @Test fun `409 i 404 przy odpowiedzi to StaleLesson (jak na stronie WWW)`() = runBlocking {
        for (code in listOf(409, 404)) {
            server.enqueue(MockResponse().setResponseCode(code))
            try { api.answer(1, 2, "x", false); fail() } catch (_: StaleLessonException) {}
        }
    }

    @Test fun `aktywacja wyzwania - POST bez body, odpowiedz to dashboard ze zmienionym statusem`() = runBlocking {
        // Odpowiedź złożona z prawdziwego dashboardu, ze statusem wyzwania 215 jak zmierzono na żywo (available → in_progress, postęp 0).
        val dash = Json.parseToJsonElement(Fixtures.text("dashboard.json")).jsonObject["dashboard"]!!.jsonObject
        val patched = JsonObject(dash + ("challenges" to JsonArray(dash["challenges"]!!.jsonArray.map { c ->
            val o = c.jsonObject
            if (o["id"]!!.jsonPrimitive.int == 215) JsonObject(o + mapOf("status" to JsonPrimitive("in_progress"), "progress" to JsonPrimitive(0))) else o
        })))
        server.enqueue(MockResponse().setBody(patched.toString()).addHeader("Content-Type", "application/json"))

        val d = api.activateChallenge(215)
        val c = d.challenges.first { it.id == 215 }
        assertEquals("in_progress", c.status); assertEquals(0, c.progressValue)
        assertEquals(null, d.challenges.first { it.id == 211 }.progressValue)
        val req = server.takeRequest()
        assertEquals("POST", req.method); assertEquals("/student/challenges/215", req.path)
        assertEquals(0L, req.bodySize)
    }

    @Test fun `aktywacja wyzwania - zla sesja to NotAuthenticated`() = runBlocking {
        creds = null
        server.enqueue(Fixtures.redirect("/h/login"))
        try { api.activateChallenge(215); fail() } catch (_: NotAuthenticatedException) {}
    }

    @Test fun `HTML zamiast JSON w odpowiedzi to StaleLesson`() = runBlocking {
        server.enqueue(MockResponse().setBody("<html>strona</html>"))
        try { api.answer(1, 2, "x", false); fail() } catch (_: StaleLessonException) {}
    }

    @Test fun `blad serwera 500`() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(500))
        try { api.dashboard(); fail() } catch (e: ServerException) { assertEquals(500, e.code) }
    }

    @Test fun `strona bez data-props to ParseException`() = runBlocking {
        server.enqueue(MockResponse().setBody("<html><body>zmiana layoutu</body></html>"))
        try { api.dashboard(); fail() } catch (_: ParseException) {}
    }

    @Test fun `brak sieci to NetworkException`() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        try { api.dashboard(); fail() } catch (_: NetworkException) {}
    }

    @Test fun `parseProps dekoduje encje HTML`() {
        val html = """<div id="app" data-props="{&quot;a&quot;:&quot;x &amp; y&quot;,&quot;b&quot;:[1]}"></div>"""
        assertEquals("x & y", LingosApi.parseProps(html)["a"]!!.jsonPrimitive.content)
    }
}
