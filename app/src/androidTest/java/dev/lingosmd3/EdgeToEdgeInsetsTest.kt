package dev.lingosmd3

import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.platform.app.InstrumentationRegistry
import dev.lingosmd3.ui.LessonViewModel
import dev.lingosmd3.ui.screens.LessonScreen
import dev.lingosmd3.ui.theme.LingosTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Regresja z prawdziwego telefonu: w trybie edge-to-edge własny pasek lekcji (postęp + X) rysował się POD paskiem stanu
 * (nachodził na zegar i ikony). Test włącza edge-to-edge na emulatorze z prawdziwym paskiem stanu i sprawdza położenie X.
 */
class EdgeToEdgeInsetsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun pasek_lekcji_nie_nachodzi_na_pasek_stanu() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val vm = LessonViewModel(FakeServer().api(), { 36720 }, null, { false })
        rule.runOnUiThread { rule.activity.enableEdgeToEdge() } // jak MainActivity w aplikacji
        rule.setContent {
            LingosTheme { Surface(color = MaterialTheme.colorScheme.background) { LessonScreen(vm, onExit = {}, onLogin = {}, onOpenUrl = {}) } }
        }
        rule.waitUntil(8_000) { rule.onAllNodes(hasText("naleśnik")).fetchSemanticsNodes().isNotEmpty() }
        rule.waitForIdle()

        var statusBarPx = 0
        rule.runOnUiThread {
            val insets = ViewCompat.getRootWindowInsets(rule.activity.window.decorView)
            statusBarPx = insets?.getInsets(WindowInsetsCompat.Type.statusBars())?.top ?: 0
        }
        assertTrue("emulator powinien mieć widoczny pasek stanu (ma $statusBarPx px)", statusBarPx > 0)

        val density = ctx.resources.displayMetrics.density
        val closeTopPx = rule.onNodeWithContentDescription(ctx.getString(R.string.lesson_close)).getBoundsInRoot().top.value * density
        assertTrue("przycisk X zaczyna się na ${closeTopPx}px, a pasek stanu sięga ${statusBarPx}px – nachodzą na siebie", closeTopPx >= statusBarPx)
    }
}
