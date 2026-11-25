package dev.lingosmd3

import dev.lingosmd3.data.ExerciseStep
import dev.lingosmd3.data.FlashcardExercise
import dev.lingosmd3.data.InMemoryStore
import dev.lingosmd3.data.LingosApi
import dev.lingosmd3.data.NewWordExercise
import dev.lingosmd3.data.PersistentCookieJar
import dev.lingosmd3.ui.LessonState
import dev.lingosmd3.ui.LessonViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.concurrent.ConcurrentLinkedQueue

class LessonViewModelTest {
    private lateinit var server: MockWebServer
    private lateinit var api: LingosApi
    private val answers = ConcurrentLinkedQueue<MockResponse>()
    private var startResponse: () -> MockResponse = { Fixtures.pageResponse("lesson_start.json") }
    private val received = ConcurrentLinkedQueue<String>()

    @Before fun setUp() {
        Dispatchers.setMain(Dispatchers.Unconfined)
        server = MockWebServer().apply {
            dispatcher = object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse {
                    received += "${request.method} ${request.path}"
                    val p = request.requestUrl!!.encodedPath
                    return when {
                        p == "/student/dashboard" -> Fixtures.pageResponse("dashboard.json")
                        p.startsWith("/learning/start") -> startResponse()
                        p.startsWith("/learning/answer") -> answers.poll() ?: MockResponse().setResponseCode(500)
                        else -> MockResponse().setResponseCode(404)
                    }
                }
            }
            start()
        }
        api = LingosApi(LingosApi.newClient(PersistentCookieJar(InMemoryStore())), { null }, server.url("/"))
    }

    @After fun tearDown() { server.shutdown(); Dispatchers.resetMain() }

    private fun vm() = LessonViewModel(api, { api.dashboard().dashboard.currentGroup!!.id }, unitId = null, autoPlay = { false })

    private fun LessonViewModel.await(pred: (LessonState) -> Boolean): LessonState =
        runBlocking { withTimeout(5_000) { state.first(pred) } }

    private fun LessonViewModel.awaitActive(pred: (LessonState.Active) -> Boolean = { true }) =
        await { it is LessonState.Active && pred(it) } as LessonState.Active

    @Test fun `start - pobiera grupe z dashboardu i pokazuje pierwsza fiszke`() {
        val vm = vm()
        val a = vm.awaitActive()
        assertEquals("naleśnik", ((a.step as ExerciseStep).exercise as FlashcardExercise).main)
        assertEquals(17837639L, a.lessonId)
        assertTrue(received.any { it.startsWith("GET /learning/start/0") && "groupId=36720" in it })
    }

    @Test fun `pelny przebieg - blad, dalej, slajd nowego slowa, koniec`() {
        answers += Fixtures.jsonResponse("answer_wrong.json")
        answers += Fixtures.jsonResponse("answer_to_slide.json")
        answers += Fixtures.jsonResponse("answer_after_slide.json")
        answers += Fixtures.jsonResponse("answer_finished.json")
        val vm = vm(); vm.awaitActive()

        vm.submit("zle")
        val wrong = vm.awaitActive { it.feedback != null }
        assertEquals(0, wrong.feedback!!.result); assertEquals(1, wrong.stats.wrong)
        // w trakcie wyniku kolejne wysłanie jest ignorowane
        vm.submit("jeszcze raz")
        assertEquals(1, received.count { it.startsWith("POST /learning/answer") })

        vm.continueAfterFeedback()
        vm.submit("dobrze")
        val toSlide = vm.awaitActive { it.feedback != null && it.nextStep != null && it.stats.attempts == 2 }
        assertTrue(toSlide.feedback!!.isCorrect)
        vm.continueAfterFeedback()
        val slide = vm.awaitActive { (it.step as? ExerciseStep)?.exercise is NewWordExercise }
        assertNull(slide.feedback)

        vm.acknowledgeNewWord()           // „Dalej” na slajdzie → fiszka tego samego słowa, bez feedbacku
        val card = vm.awaitActive { (it.step as? ExerciseStep)?.exercise is FlashcardExercise && it.stats.attempts == 2 && it.feedback == null && it !== slide }
        assertEquals("pizza", ((card.step as ExerciseStep).exercise as FlashcardExercise).main)
        assertEquals("POST /learning/answer/17837639", received.filter { it.startsWith("POST") }.last())

        vm.submit("die Pizza")
        vm.awaitActive { it.feedback != null && it.stats.attempts == 3 }
        vm.continueAfterFeedback()
        val done = vm.await { it is LessonState.Finished } as LessonState.Finished
        assertEquals(3, done.stats.attempts); assertEquals(1, done.stats.wrong)
        assertEquals(done.stats.correct * 100 / 3, done.stats.accuracy)
    }

    @Test fun `pomijanie wysyla skip i liczy sie jak blad`() {
        answers += Fixtures.jsonResponse("answer_wrong.json")
        val vm = vm(); vm.awaitActive()
        vm.skip()
        assertEquals(1, vm.awaitActive { it.feedback != null }.stats.wrong)
    }

    @Test fun `wygasla lekcja - 302 not-found - stan Stale, a start otwiera nowa`() {
        answers += Fixtures.redirect("/h/not-found")
        val vm = vm(); vm.awaitActive()
        vm.submit("x")
        vm.await { it is LessonState.Stale }
        vm.start()
        vm.awaitActive()
    }

    @Test fun `odmowa startu z limitem`() {
        startResponse = { Fixtures.pageResponse("lesson_start.json").setBody(Fixtures.page("""{"status":"error","reason":"limit-exceeded","ctaUrl":"/student/premium"}""")) }
        val s = vm().await { it is LessonState.Denied } as LessonState.Denied
        assertEquals("limit-exceeded", s.reason)
    }

    @Test fun `tryb premium jest oznaczony jako niewspierany`() {
        startResponse = { Fixtures.pageResponse("lesson_start.json").setBody(Fixtures.page(
            """{"status":"ok","lessonId":1,"leaveUrl":"/l","premium":{"answerUrl":"/a","nextUrl":"/n"},"step":{"state":"finished","progress":{"current":1,"total":1},"url":"/u"}}""")) }
        vm().await { it is LessonState.Unsupported }
    }

    @Test fun `blad sieci przy odpowiedzi zachowuje cwiczenie i pokazuje komunikat`() {
        answers += MockResponse().setResponseCode(503)
        val vm = vm(); vm.awaitActive()
        vm.submit("x")
        val a = vm.awaitActive { it.notice != null }
        assertEquals(false, a.submitting); assertNull(a.feedback)
        vm.dismissNotice(); assertNull(vm.awaitActive().notice)
    }
}
