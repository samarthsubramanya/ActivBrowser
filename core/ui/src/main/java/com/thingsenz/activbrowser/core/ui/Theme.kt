package com.thingsenz.activbrowser.core.ui

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.thingsenz.activbrowser.core.data.Settings
import com.thingsenz.activbrowser.core.data.ThemeMode

private const val INCOGNITO_HUE = 275f

@Composable
fun Settings.isDark(): Boolean = when(themeMode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun ActivBrowserTheme(
    settings: Settings = Settings(),
    incognito: Boolean = false,
    content: @Composable () -> Unit
) {

    val context = LocalContext.current
    val dark = settings.isDark()
    var colors = when {
        incognito -> accentScheme(INCOGNITO_HUE, dark = true)
        settings.dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        else -> accentScheme(settings.accentHue,dark)
    }
    if (settings.amoled && (dark || incognito)) colors = colors.toBlack()

    val r = settings.cornerRadius
    MaterialTheme(
        colorScheme = colors,
        shapes = Shapes(
            extraSmall = RoundedCornerShape((r/4).dp),
            small = RoundedCornerShape((r/2).dp),
            medium = RoundedCornerShape(r.dp),
            large = RoundedCornerShape((r*1.5f).dp),
            extraLarge = RoundedCornerShape((r*2).dp)
        ),
        typography = Typography,
        content = content
    )


}

/* Builds a Material 3 palette from one hue.
* ponytail: HSL lightness is not perceptually even like Material's own HCT tones.
* Switch to the material-color-utilities library if some accents look uneven.
*/
fun accentScheme(hue: Float, dark: Boolean): ColorScheme {

    fun tone(saturation: Float, lightness: Float, shift: Float = 0f) = Color.hsl((hue+shift)%360f, saturation,lightness)

    return if (dark) darkColorScheme(
        primary = tone(.75f, .80f), onPrimary = tone(.60f, .18f),
        primaryContainer = tone(.40f, .30f), onPrimaryContainer = tone(.80f, .92f),
        secondary = tone(.25f, .78f), onSecondary = tone(.25f, .18f),
        secondaryContainer = tone(.20f, .28f), onSecondaryContainer = tone(.30f, .90f),
        tertiary = tone(.55f, .80f, 60f), onTertiary = tone(.50f, .18f, 60f),
        tertiaryContainer = tone(.35f, .30f, 60f), onTertiaryContainer = tone(.70f, .92f, 60f),
        background = tone(.12f, .07f), onBackground = tone(.10f, .90f),
        surface = tone(.12f, .07f), onSurface = tone(.10f, .90f),
        surfaceVariant = tone(.12f, .27f), onSurfaceVariant = tone(.12f, .78f),
        surfaceContainerLowest = tone(.12f, .04f), surfaceContainerLow = tone(.12f, .10f),
        surfaceContainer = tone(.12f, .12f), surfaceContainerHigh = tone(.12f, .16f),
        surfaceContainerHighest = tone(.12f, .20f),
        outline = tone(.10f, .58f), outlineVariant = tone(.12f, .28f),
    ) else lightColorScheme(
        primary = tone(.50f, .38f), onPrimary = Color.White,
        primaryContainer = tone(.80f, .90f), onPrimaryContainer = tone(.70f, .16f),
        secondary = tone(.18f, .38f), onSecondary = Color.White,
        secondaryContainer = tone(.40f, .90f), onSecondaryContainer = tone(.30f, .16f),
        tertiary = tone(.45f, .36f, 60f), onTertiary = Color.White,
        tertiaryContainer = tone(.75f, .90f, 60f), onTertiaryContainer = tone(.60f, .16f, 60f),
        background = tone(.40f, .98f), onBackground = tone(.10f, .11f),
        surface = tone(.40f, .98f), onSurface = tone(.10f, .11f),
        surfaceVariant = tone(.20f, .89f), onSurfaceVariant = tone(.10f, .29f),
        surfaceContainerLowest = Color.White, surfaceContainerLow = tone(.35f, .96f),
        surfaceContainer = tone(.30f, .94f), surfaceContainerHigh = tone(.28f, .92f),
        surfaceContainerHighest = tone(.25f, .90f),
        outline = tone(.08f, .47f), outlineVariant = tone(.15f, .80f),
    )

}

private fun ColorScheme.toBlack() = copy(
    background = Color.Black,
    surface = Color.Black,
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF0A0A0A),
    surfaceContainer = Color(0xFF101010)
)