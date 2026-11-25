package dev.lingosmd3

import dev.lingosmd3.data.ExerciseStep
import dev.lingosmd3.data.InMemoryStore
import dev.lingosmd3.data.LessonReady
import dev.lingosmd3.data.LingosApi
import dev.lingosmd3.data.PersistentCookieJar
import dev.lingosmd3.data.StaleLessonException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Test „na żywo” prawdziwym serwerem (tylko odczyt + start/wznowienie lekcji, ZERO odpowiedzi).
 * Uruchamiany wyłącznie przy `LINGOS_LIVE=1` oraz `LINGOS_USER`/`LINGOS_PASS` w środowisku.
 */
class LiveApiCheck {
    private val user = System.getenv("LINGOS_USER")
    private val pass = System.getenv("LINGOS_PASS")

    @Test fun `klient Kotlin dziala z prawdziwym serwerem Lingos`() = runBlocking {
        assumeTrue(System.getenv("LINGOS_LIVE") == "1" && user != null && pass != null)
        val api = LingosApi(LingosApi.newClient(PersistentCookieJar(InMemoryStore())), { user!! to pass!! })

        assertFalse("złe hasło musi zostać odrzucone", api.login(user!!, "zle-haslo-xyz"))
        assertTrue("poprawne logowanie", api.login(user, pass!!))

        val dash = api.dashboard()
        println("LIVE dashboard: grupa=${dash.dashboard.currentGroup} counts=${dash.dashboard.counts} wyzwań=${dash.dashboard.challenges.size}")
        assertTrue(dash.dashboard.counts.total > 0)

        val ws = api.wordsets().wordsets
        println("LIVE zestawy: ${ws.wordsets.map { it.name to it.counts.total }} limit=${ws.lessonLimitReached}")
        val detail = api.wordset(ws.wordsets.first().id).wordset
        println("LIVE fiszki: ${detail.flashcards.size}, np. ${detail.flashcards.first()}")
        assertEquals(ws.wordsets.first().counts.total, detail.flashcards.size)

        val days = api.progress().progress.days
        println("LIVE postępy: ${days.size} dni, ostatni=${days.last()}")
        println("LIVE ustawienia: login=${api.settings().settings.login.take(3)}…")

        val start = api.startLesson(dash.dashboard.currentGroup!!.id)
        println("LIVE start lekcji: ${start::class.simpleName}")
        require(start is LessonReady)
        val ex = (start.step as ExerciseStep).exercise
        println("LIVE pierwsze ćwiczenie: ${ex::class.simpleName} id=${ex.identifier} postęp=${start.step.progress}")

        // Zły identifier → serwer odsyła 302 /h/not-found → StaleLessonException (bez zmiany danych).
        try { api.answer(start.lessonId, identifier = 1L, answer = "x", skip = false); fail("oczekiwano Stale") }
        catch (_: StaleLessonException) { println("LIVE zły identifier → StaleLessonException ✔") }
    }
}
