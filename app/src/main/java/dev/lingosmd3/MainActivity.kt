package dev.lingosmd3

import android.content.Context
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.lingosmd3.ui.LingosRoot
import java.util.Locale

class MainActivity : ComponentActivity() {
    /** Interfejs jest wyłącznie po polsku – wymuszamy też polskie reguły odmiany liczebników (plurals), nie tylko teksty. */
    override fun attachBaseContext(newBase: Context) {
        val cfg = Configuration(newBase.resources.configuration).apply { setLocale(Locale.forLanguageTag("pl-PL")) }
        super.attachBaseContext(newBase.createConfigurationContext(cfg))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as LingosApp).container
        setContent { LingosRoot(container) }
    }
}
