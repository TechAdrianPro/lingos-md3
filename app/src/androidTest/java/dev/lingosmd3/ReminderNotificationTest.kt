package dev.lingosmd3

import android.Manifest
import android.app.NotificationManager
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import dev.lingosmd3.reminder.ReminderNotifier
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Sprawdza na prawdziwym systemie: kanał powiadomień, treść po polsku (z odmianą) i klik prowadzący do aplikacji. */
class ReminderNotificationTest {
    @get:Rule val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS)

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val manager get() = ctx.getSystemService(NotificationManager::class.java)

    @After fun cleanup() { manager.cancel(ReminderNotifier.NOTIFICATION_ID) }

    /** Powiadomienia są publikowane asynchronicznie, więc czekamy (do 5 s) aż system pokaże oczekiwaną treść. */
    private fun awaitNotification(toReview: Int, expectedText: String): android.app.Notification {
        assertTrue("powiadomienie nie zostało wysłane", ReminderNotifier.show(ctx, toReview))
        val deadline = System.currentTimeMillis() + 5_000
        var lastText: String? = null
        while (System.currentTimeMillis() < deadline) {
            val n = manager.activeNotifications.firstOrNull { it.id == ReminderNotifier.NOTIFICATION_ID }?.notification
            lastText = n?.extras?.getCharSequence("android.text")?.toString()
            if (n != null && lastText == expectedText) return n
            Thread.sleep(100)
        }
        throw AssertionError("oczekiwano '$expectedText', system pokazuje '$lastText'")
    }

    @Test fun kanal_istnieje_a_tresc_jest_poprawnie_odmieniona() {
        val n = awaitNotification(45, "Masz 45 słówek do powtórki")
        assertEquals(ReminderNotifier.CHANNEL_ID, n.channelId)
        assertNotNull(manager.getNotificationChannel(ReminderNotifier.CHANNEL_ID))
        assertEquals("Czas na lekcję", n.extras.getCharSequence("android.title").toString())
        assertNotNull("kliknięcie ma otwierać aplikację", n.contentIntent)
    }

    @Test fun liczebniki_polskie_niezaleznie_od_jezyka_urzadzenia() {
        awaitNotification(1, "Masz 1 słówko do powtórki")
        awaitNotification(3, "Masz 3 słówka do powtórki")
        awaitNotification(12, "Masz 12 słówek do powtórki")
        awaitNotification(22, "Masz 22 słówka do powtórki")
        awaitNotification(25, "Masz 25 słówek do powtórki")
    }

    @Test fun bez_slowek_do_powtorki_tekst_ogolny() {
        awaitNotification(0, "Zrób dzisiejszą lekcję i utrzymaj serię")
    }
}
