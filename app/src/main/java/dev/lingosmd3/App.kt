package dev.lingosmd3

import android.app.Application
import android.content.Context
import androidx.core.content.edit
import dev.lingosmd3.data.CredentialsProvider
import dev.lingosmd3.data.LingosApi
import dev.lingosmd3.data.PersistentCookieJar
import dev.lingosmd3.data.SecureStore

class LingosApp : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}

/** Ręczne DI – wystarczy przy tej wielkości aplikacji. */
class AppContainer(context: Context) {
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
        }
        return ok
    }

    fun logout() {
        cookieJar.clear()
        secure.put(KEY_USER, null)
        secure.put(KEY_PASS, null)
    }

    var autoPlayAudio: Boolean
        get() = prefs.getBoolean(PREF_AUTOPLAY, true)
        set(value) { prefs.edit { putBoolean(PREF_AUTOPLAY, value) } }

    private companion object {
        const val KEY_USER = "user"
        const val KEY_PASS = "pass"
        const val PREF_AUTOPLAY = "autoplay_audio"
    }
}
