package dev.lingosmd3

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import dev.lingosmd3.data.CredentialsProvider
import dev.lingosmd3.data.LingosApi
import dev.lingosmd3.data.PersistentCookieJar
import dev.lingosmd3.data.SecureStore
import dev.lingosmd3.reminder.ReminderNotifier
import dev.lingosmd3.reminder.ReminderScheduler

class LingosApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    override fun onCreate() {
        super.onCreate()
        ReminderNotifier.ensureChannel(this)
        // Odtwarzamy harmonogram tylko, gdy użytkownik włączył przypomnienia (nie budzimy WorkManagera bez potrzeby).
        if (getSharedPreferences("prefs", MODE_PRIVATE).getBoolean("reminder_enabled", false)) container.applyReminder()
    }
}

/** Ręczne DI – wystarczy przy tej wielkości aplikacji. */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val secure = SecureStore(context)
    private val cookieJar = PersistentCookieJar(secure)
    private val prefs = context.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    val api = LingosApi(
        client = LingosApi.newClient(cookieJar),
        credentials = CredentialsProvider {
            val u = secure.get(KEY_USER)
            val p = secure.get(KEY_PASS)
            if (u != null && p != null) u to p else null
        },
    )

    /** Czy mamy zapisane dane logowania (czyli użytkownik był zalogowany). */
    val hasSavedLogin: Boolean get() = secure.get(KEY_USER) != null && secure.get(KEY_PASS) != null
    val savedUser: String? get() = secure.get(KEY_USER)

    suspend fun login(user: String, password: String): Boolean {
        cookieJar.clear()
        val ok = api.login(user.trim(), password)
        if (ok) {
            secure.put(KEY_USER, user.trim())
            secure.put(KEY_PASS, password)
            applyReminder()
        }
        return ok
    }

    fun logout() {
        ReminderScheduler.cancel(appContext)
        cookieJar.clear()
        secure.put(KEY_USER, null)
        secure.put(KEY_PASS, null)
    }

    var autoPlayAudio: Boolean
        get() = prefs.getBoolean(PREF_AUTOPLAY, true)
        set(value) { prefs.edit { putBoolean(PREF_AUTOPLAY, value) } }

    var reminderEnabled: Boolean
        get() = prefs.getBoolean(PREF_REMINDER, false)
        set(value) { prefs.edit { putBoolean(PREF_REMINDER, value) } }
    var reminderHour: Int
        get() = prefs.getInt(PREF_REMINDER_HOUR, 18)
        set(value) { prefs.edit { putInt(PREF_REMINDER_HOUR, value) } }
    var reminderMinute: Int
        get() = prefs.getInt(PREF_REMINDER_MINUTE, 0)
        set(value) { prefs.edit { putInt(PREF_REMINDER_MINUTE, value) } }

    /** Ustawia (lub kasuje) codzienne przypomnienie zgodnie z preferencjami i stanem logowania. */
    fun applyReminder() {
        if (reminderEnabled && hasSavedLogin) ReminderScheduler.schedule(appContext, reminderHour, reminderMinute)
        else ReminderScheduler.cancel(appContext)
    }

    private companion object {
        const val PREF_REMINDER = "reminder_enabled"
        const val PREF_REMINDER_HOUR = "reminder_hour"
        const val PREF_REMINDER_MINUTE = "reminder_minute"
        const val KEY_USER = "user"
        const val KEY_PASS = "pass"
        const val PREF_AUTOPLAY = "autoplay_audio"
    }
}
