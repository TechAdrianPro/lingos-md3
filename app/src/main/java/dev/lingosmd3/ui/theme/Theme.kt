package dev.lingosmd3.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

// Paleta bazowa (seed #006C4C) – używana, gdy kolory dynamiczne (Android 12+) są niedostępne.
private val LightColors = lightColorScheme(
    primary = Color(0xFF006C4C), onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFF89F8C7), onPrimaryContainer = Color(0xFF002114),
    secondary = Color(0xFF4D6357), onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFCFE9D9), onSecondaryContainer = Color(0xFF092017),
    tertiary = Color(0xFF3D6373), onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFC1E8FB), onTertiaryContainer = Color(0xFF001F29),
    error = Color(0xFFBA1A1A), onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6), onErrorContainer = Color(0xFF410002),
    background = Color(0xFFF5FBF5), onBackground = Color(0xFF171D1A),
    surface = Color(0xFFF5FBF5), onSurface = Color(0xFF171D1A),
    surfaceVariant = Color(0xFFDBE5DD), onSurfaceVariant = Color(0xFF404943),
    outline = Color(0xFF707973), outlineVariant = Color(0xFFBFC9C2),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6CDBAC), onPrimary = Color(0xFF003826),
    primaryContainer = Color(0xFF005138), onPrimaryContainer = Color(0xFF89F8C7),
    secondary = Color(0xFFB3CCBE), onSecondary = Color(0xFF1F352A),
    secondaryContainer = Color(0xFF354B40), onSecondaryContainer = Color(0xFFCFE9D9),
    tertiary = Color(0xFFA5CCDF), onTertiary = Color(0xFF073543),
    tertiaryContainer = Color(0xFF244C5B), onTertiaryContainer = Color(0xFFC1E8FB),
    error = Color(0xFFFFB4AB), onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A), onErrorContainer = Color(0xFFFFDAD6),
    background = Color(0xFF0F1511), onBackground = Color(0xFFDEE4DE),
    surface = Color(0xFF0F1511), onSurface = Color(0xFFDEE4DE),
    surfaceVariant = Color(0xFF404943), onSurfaceVariant = Color(0xFFBFC9C2),
    outline = Color(0xFF8A938C), outlineVariant = Color(0xFF404943),
)

@Composable
fun LingosTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors: ColorScheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, content = content)
}
