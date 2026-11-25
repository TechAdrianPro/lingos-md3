package dev.lingosmd3

import dev.lingosmd3.data.NetworkException
import dev.lingosmd3.data.ProgressDay
import dev.lingosmd3.ui.LessonStats
import dev.lingosmd3.ui.Load
import dev.lingosmd3.ui.LoadViewModel
import dev.lingosmd3.ui.screens.streakEnding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.LocalDate

class StatsTest {
    @Before fun setUp() { Dispatchers.setMain(Dispatchers.Unconfined) }
    @After fun tearDown() { Dispatchers.resetMain() }

    private fun days(vararg lessons: Pair<String, Int>): Map<LocalDate?, ProgressDay> =
        lessons.associate { LocalDate.parse(it.first) to ProgressDay(it.first, it.second, 0) }

    @Test fun `seria liczy kolejne dni z lekcja`() {
        val m = days("2026-11-23" to 3, "2026-11-24" to 4, "2026-11-25" to 2, "2026-11-21" to 1)
        assertEquals(3, streakEnding(LocalDate.parse("2026-11-25"), m))
    }

    @Test fun `seria nie zeruje sie gdy dzis jeszcze nic`() {
        val m = days("2026-11-23" to 3, "2026-11-24" to 4, "2026-11-25" to 0)
        assertEquals(2, streakEnding(LocalDate.parse("2026-11-25"), m))
    }

    @Test fun `seria zero gdy wczoraj i dzis puste`() {
        assertEquals(0, streakEnding(LocalDate.parse("2026-11-25"), days("2026-11-20" to 5)))
    }

    @Test fun `skutecznosc`() {
        assertEquals(100, LessonStats().accuracy)
        assertEquals(75, LessonStats(correct = 3, wrong = 1).accuracy)
    }

    @Test fun `LoadViewModel - po bledzie odswiezania zostawia stare dane`() {
        var fail = false
        val vm = LoadViewModel { if (fail) throw NetworkException(java.io.IOException()) else "dane" }
        assertEquals("dane", (runBlocking { withTimeout(2000) { vm.state.first { it is Load.Ok } } } as Load.Ok).data)
        fail = true
        vm.load()
        val s = vm.state.value
        assertTrue(s is Load.Ok && s.data == "dane" && !s.refreshing)
    }

    @Test fun `LoadViewModel - pierwszy blad to Failed`() {
        val vm = LoadViewModel<String> { throw NetworkException(java.io.IOException()) }
        assertTrue(vm.state.value is Load.Failed)
    }
}
