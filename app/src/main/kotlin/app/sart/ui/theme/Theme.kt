package app.sart.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import app.sart.R
import app.sart.render.AsciiFont

/** The bundled monospace font, for anything that shows characters from the art. */
val MonoFamily = FontFamily(Font(R.font.jetbrains_mono))

/** Monospace text without ligatures, so the charset field shows exactly the typed characters. */
val MonoTextStyle = TextStyle(fontFamily = MonoFamily, fontFeatureSettings = AsciiFont.FONT_FEATURES)

// Neutral graphite palette for devices without dynamic colour (Android 11 and older).
private val LightColors = lightColorScheme(
    primary = Color(0xFF2E3138),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFDDE1E8),
    onPrimaryContainer = Color(0xFF16181D),
    secondaryContainer = Color(0xFFE4E5E9),
    onSecondaryContainer = Color(0xFF1A1C20),
    background = Color(0xFFFBFBF8),
    surface = Color(0xFFFBFBF8),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFDDE1E8),
    onPrimary = Color(0xFF16181D),
    primaryContainer = Color(0xFF3A3E46),
    onPrimaryContainer = Color(0xFFDDE1E8),
    secondaryContainer = Color(0xFF34363B),
    onSecondaryContainer = Color(0xFFE4E5E9),
    background = Color(0xFF121314),
    surface = Color(0xFF121314),
)

@Composable
fun SArtTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(colorScheme = colors, content = content)
}
