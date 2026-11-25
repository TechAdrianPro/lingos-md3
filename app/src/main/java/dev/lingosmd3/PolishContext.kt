package dev.lingosmd3

import android.content.Context
import android.content.res.Configuration
import java.util.Locale

/** Kontekst z wymuszonym językiem polskim – teksty i reguły odmiany liczebników (plurals) niezależnie od języka urządzenia. */
fun Context.polish(): Context {
    val cfg = Configuration(resources.configuration).apply { setLocale(Locale.forLanguageTag("pl-PL")) }
    return createConfigurationContext(cfg)
}
