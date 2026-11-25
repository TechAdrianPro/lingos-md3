package dev.lingosmd3

import android.content.Context
import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.test.platform.app.InstrumentationRegistry
import dev.lingosmd3.data.ProgressDay
import dev.lingosmd3.ui.LessonViewModel
import dev.lingosmd3.ui.LoadViewModel
import dev.lingosmd3.ui.screens.HomeData
import dev.lingosmd3.ui.screens.HomeScreen
import dev.lingosmd3.ui.screens.LessonScreen
import dev.lingosmd3.ui.screens.LoginScreen
import dev.lingosmd3.ui.screens.ProgressScreen
import dev.lingosmd3.ui.screens.ReminderUi
import dev.lingosmd3.ui.screens.SettingsScreen
import dev.lingosmd3.ui.screens.WordsetsScreen
import dev.lingosmd3.ui.theme.LingosTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.rules.RuleChain
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

/**
 * Testy interfejsu na prawdziwym emulatorze: renderowanie ekranów, pełna lekcja klikana jak przez użytkownika
 * oraz automatyczne kontrole dostępności (rozmiar celu dotyku, opisy, kontrast – Accessibility Test Framework).
 * Zrzuty ekranu trafiają do filesDir/screens (CI pobiera je przez run-as) i są dołączane do wydania przez CI.
 */
class UiSmokeTest {
    private val compose = createComposeRule()
    private val rule get() = compose

    /** Przy porażce zapisuje zrzut ekranu i drzewo semantyki – widać, co faktycznie było na ekranie. */
    private val onFail = object : TestWatcher() {
        override fun failed(e: Throwable, d: Description) {
            runCatching { shot("FAIL_${d.methodName}") }
            runCatching {
                val dir = File(ctx.filesDir, "screens").apply { mkdirs() }
                val tree = rule.onRoot(useUnmergedTree = true).printToString(maxDepth = 40)
                File(dir, "FAIL_${d.methodName}.txt").writeText("${e}\n\n$tree")
            }
        }
    }

    @get:Rule val chain: RuleChain = RuleChain.outerRule(compose).around(onFail)

    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private fun s(@StringRes id: Int) = ctx.getString(id)

    private fun shot(name: String) {
        rule.waitForIdle()
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        val dir = File(ctx.filesDir, "screens").apply { mkdirs() }
        FileOutputStream(File(dir, "$name.png")).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun waitFor(text: String, timeoutMs: Long = 8_000) =
        rule.waitUntil(timeoutMs) { rule.onAllNodes(hasText(text, substring = true), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }

    private fun content(dark: Boolean = false, body: @Composable () -> Unit) = rule.setContent {
        LingosTheme(darkTheme = dark) {
            // Jak w LingosRoot: tło z motywu (bez tego w trybie ciemnym zrzut miałby jasne tło okna).
            androidx.compose.material3.Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.background) { body() }
        }
    }

    @Test fun login_ekran_jest_dostepny_a_przycisk_wlacza_sie_po_wypelnieniu() {
        rule.enableAccessibilityChecks()
        val container = AppContainer(ctx)
        content { LoginScreen(container) {} }
        rule.onNodeWithText(s(R.string.login_button)).assertIsNotEnabled()
        rule.onNode(hasSetTextAction() and hasText(s(R.string.login_hint_user))).performTextInput("uczen@example.com")
        rule.onNode(hasSetTextAction() and hasText(s(R.string.login_hint_pass))).performTextInput("haslo")
        rule.onNodeWithText(s(R.string.login_button)).assertIsEnabled()
        rule.onNodeWithContentDescription(s(R.string.show_password)).performClick()
        shot("01_login")
    }

    @Test fun lekcja_pelny_przebieg_blad_slajd_nowego_slowa_koniec() {
        rule.enableAccessibilityChecks()
        val server = FakeServer()
        listOf("answer_wrong.json", "answer_to_slide.json", "answer_after_slide.json", "answer_finished.json").forEach { server.answers += it }
        val vm = LessonViewModel(server.api(), { 36720 }, null, { false })
        content { LessonScreen(vm, onExit = {}, onLogin = {}, onOpenUrl = {}) }

        waitFor("naleśnik")
        rule.onNodeWithText(s(R.string.lesson_check)).assertIsNotEnabled()
        shot("02_lekcja_fiszka")

        // znak specjalny wstawia się do pola
        rule.onNodeWithContentDescription(ctx.getString(R.string.lesson_insert_char, "ä")).performClick()
        rule.onNode(hasSetTextAction()).assertTextContainsAny("ä")
        rule.onNode(hasSetTextAction()).performTextInput("zle")
        rule.onNodeWithText(s(R.string.lesson_check)).performClick()

        // błędna odpowiedź: ikona + tekst + poprawna odpowiedź + przycisk dalej
        waitFor(s(R.string.lesson_wrong))
        rule.onNode(hasText(ctx.getString(R.string.lesson_correct_is, ""), substring = true)).assertIsDisplayed()
        shot("03_lekcja_blad")
        rule.onNode(hasText(s(R.string.lesson_next)) or hasText(s(R.string.lesson_retry))).performClick()

        // kolejna fiszka → poprawna odpowiedź
        rule.waitUntil(8_000) { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        rule.onNode(hasSetTextAction()).performTextInput("dobrze")
        rule.onNodeWithText(s(R.string.lesson_check)).performClick()
        waitFor(s(R.string.lesson_correct))
        shot("04_lekcja_poprawnie")
        rule.onNodeWithText(s(R.string.lesson_next)).performClick()

        // slajd „Nowe słowo” (z odpowiedzi serwera)
        waitFor(s(R.string.lesson_new_word).uppercase())
        waitFor("die Pizza")
        shot("05_lekcja_nowe_slowo")
        rule.onNodeWithText(s(R.string.lesson_next)).performClick()

        // po „Dalej” – fiszka tego samego słowa
        waitFor("pizza")
        rule.onNode(hasSetTextAction()).performTextInput("die Pizza")
        rule.onNodeWithText(s(R.string.lesson_check)).performClick()
        rule.waitUntil(8_000) { rule.onAllNodes(hasText(s(R.string.lesson_next))).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(s(R.string.lesson_next)).performClick()

        waitFor(s(R.string.lesson_finished_title))
        // Na ekranie końcowym nie ma paska postępu (wcześniej błędnie pokazywał „0/0”).
        rule.onAllNodes(hasText("0/0")).assertCountEquals(0)
        shot("06_lekcja_koniec")
        assertTrue(server.requests.count { it.startsWith("POST /learning/answer") } == 4)
    }

    @Test fun ekran_startowy_jasny() {
        val api = FakeServer().api()
        val vm = LoadViewModel { HomeData(api.dashboard(), api.wordsets().wordsets) }
        content { HomeScreen(vm, onStartLesson = {}, onLogin = {}) }
        waitFor(s(R.string.home_start_lesson))
        waitFor("Klasa A")
        waitFor(s(R.string.challenge_start)) // przycisk „Rozpocznij” przy dostępnym wyzwaniu
        shot("07_start_jasny")
    }

    @Test fun ekran_startowy_ciemny() {
        val api = FakeServer().api()
        val vm = LoadViewModel { HomeData(api.dashboard(), api.wordsets().wordsets) }
        content(dark = true) { HomeScreen(vm, onStartLesson = {}, onLogin = {}) }
        waitFor(s(R.string.home_start_lesson))
        waitFor("Klasa A")
        shot("08_start_ciemny")
    }

    @Test fun zestawy_postepy_ustawienia() {
        val api = FakeServer().api()
        val ws = LoadViewModel { api.wordsets().wordsets }
        content { WordsetsScreen(ws, onBrowse = {}, onLearn = {}, onLogin = {}) }
        waitFor("Starter - Deutsch Kompakt Neu")
        shot("09_zestawy")
    }

    @Test fun postepy() {
        val api = FakeServer().api()
        val vm = LoadViewModel<List<ProgressDay>> { api.progress().progress.days }
        content { ProgressScreen(vm, today = LocalDate.parse("2026-11-25"), onLogin = {}) }
        waitFor(ctx.getString(R.string.progress_title))
        shot("10_postepy")
    }

    @Test fun ustawienia_z_przypomnieniem() {
        var enabled = false
        content {
            ReminderSettings(enabled = enabled) { enabled = it }
        }
        waitFor(s(R.string.settings_reminder))
        waitFor(s(R.string.settings_logout))
        shot("11_ustawienia")
        rule.onNodeWithText(s(R.string.settings_reminder)).performClick()
        waitFor(s(R.string.settings_reminder_time))
        waitFor("18:00")
        shot("12_ustawienia_przypomnienie_wlaczone")
    }

    @Composable
    private fun ReminderSettings(enabled: Boolean, onEnabled: (Boolean) -> Unit) {
        var on by remember { mutableStateOf(enabled) }
        SettingsScreen(
            "uczen@example.com", "Klasa A", true, {},
            ReminderUi(on, 18, 0, blocked = false), { on = it; onEnabled(it) }, { _, _ -> }, {}, {},
        )
    }
}

private fun androidx.compose.ui.test.SemanticsNodeInteraction.assertTextContainsAny(vararg parts: String) {
    val texts = fetchSemanticsNode().config.getOrNull(SemanticsProperties.EditableText)?.text.orEmpty()
    assertTrue("pole zawiera '$texts', oczekiwano ${parts.toList()}", parts.any { it in texts })
}

