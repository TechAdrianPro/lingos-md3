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

    private fun shown(toReview: Int): android.app.Notification {
        assertTrue("powiadomienie nie zostało wysłane", ReminderNotifier.show(ctx, toReview))
        val n = manager.activeNotifications.firstOrNull { it.id == ReminderNotifier.NOTIFICATION_ID }
        assertNotNull("brak aktywnego powiadomienia", n)
        return n!!.notification
    }

    @Test fun kanal_istnieje_a_tresc_jest_poprawnie_odmieniona() {
        val n = shown(45)
        assertEquals(ReminderNotifier.CHANNEL_ID, n.channelId)
        assertNotNull(manager.getNotificationChannel(ReminderNotifier.CHANNEL_ID))
        assertEquals("Czas na lekcję", n.extras.getCharSequence("android.title").toString())
        assertEquals("Masz 45 słówek do powtórki", n.extras.getCharSequence("android.text").toString())
        assertNotNull("kliknięcie ma otwierać aplikację", n.contentIntent)
    }

    @Test fun liczebniki_polskie_niezaleznie_od_jezyka_urzadzenia() {
        assertEquals("Masz 1 słówko do powtórki", shown(1).extras.getCharSequence("android.text").toString())
        assertEquals("Masz 3 słówka do powtórki", shown(3).extras.getCharSequence("android.text").toString())
        assertEquals("Masz 12 słówek do powtórki", shown(12).extras.getCharSequence("android.text").toString())
    }

    @Test fun bez_slowek_do_powtorki_tekst_ogolny() {
        assertEquals("Zrób dzisiejszą lekcję i utrzymaj serię", shown(0).extras.getCharSequence("android.text").toString())
    }
}
