package dev.lingosmd3

import dev.lingosmd3.data.DashboardPage
import dev.lingosmd3.reminder.ReminderLogic
import dev.lingosmd3.reminder.ReminderLogic.Decision
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

class ReminderLogicTest {
    // Prawdziwy (zanonimizowany) dashboard: 24.11.2026 miał 3 lekcje, 25.11 jest „przyszłością” z 0, do powtórki 45.
    private val page = Json { ignoreUnknownKeys = true }.decodeFromString<DashboardPage>(Fixtures.text("dashboard.json"))

    @Test fun `dzis byla lekcja - nie przypominamy`() {
        assertEquals(Decision.Skip, ReminderLogic.decide(page, LocalDate.parse("2026-11-24")))
    }

    @Test fun `dzis bez lekcji - przypominamy liczba slowek do powtorki`() {
        assertEquals(Decision.Notify(45), ReminderLogic.decide(page, LocalDate.parse("2026-11-25")))
    }

    @Test fun `dzien spoza tygodnia z danych - traktujemy jak brak lekcji`() {
        assertEquals(Decision.Notify(45), ReminderLogic.decide(page, LocalDate.parse("2026-12-31")))
    }

    @Test fun `opoznienie do najblizszej godziny`() {
        val now = LocalDateTime.parse("2026-11-25T10:00:00")
        assertEquals(Duration.ofHours(8), ReminderLogic.initialDelay(now, 18, 0))
        assertEquals(Duration.ofHours(8).plusMinutes(30), ReminderLogic.initialDelay(now, 18, 30))
    }

    @Test fun `godzina juz minela - jutro`() {
        assertEquals(Duration.ofHours(23), ReminderLogic.initialDelay(LocalDateTime.parse("2026-11-25T19:00:00"), 18, 0))
    }

    @Test fun `dokladnie o tej godzinie - za dobe a nie natychmiast`() {
        assertEquals(Duration.ofHours(24), ReminderLogic.initialDelay(LocalDateTime.parse("2026-11-25T18:00:00"), 18, 0))
    }

    @Test fun `przez zmiane dnia`() {
        assertEquals(Duration.ofHours(7), ReminderLogic.initialDelay(LocalDateTime.parse("2026-11-25T23:00:00"), 6, 0))
    }
}
