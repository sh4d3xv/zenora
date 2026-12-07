package com.zenora.music.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.zenora.music.data.prefs.AccentChoice
import com.zenora.music.data.prefs.InterfaceFont
import com.zenora.music.data.prefs.ThemeMode
import com.zenora.music.ui.components.LocalCropArtwork
import com.zenora.music.ui.components.LocalReduceTransparency

/**
 * Tight radii. A music library is an index, not a toy: 4–22dp reads as a
 * physical object (sleeve, card, ticket) while 28–34dp reads as a chat bubble.
 * Pills are reserved for filter chips.
 */
private val ZenoraShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

fun accentFor(choice: AccentChoice): Color = when (choice) {
    AccentChoice.CYAN -> Cyan
    AccentChoice.VIOLET -> Violet
    AccentChoice.BLUE -> Blue
    AccentChoice.SILVER -> Silver
    AccentChoice.ROSE -> Rose
    AccentChoice.EMERALD -> Emerald
    AccentChoice.BRASS -> Brass
}

private fun darkScheme(accent: Color, pureBlack: Boolean) = darkColorScheme(
    primary = accent,
    // Accents are mid-bright, so the label on top is ink rather than white.
    onPrimary = Color(0xFF0D0E10),
    primaryContainer = accent.copy(alpha = 0.18f),
    onPrimaryContainer = DarkText,
    secondary = accent,
    onSecondary = Color(0xFF0D0E10),
    secondaryContainer = DarkSurfaceVariant,
    onSecondaryContainer = DarkText,
    tertiary = accent,
    // Not fully black by default: the graphite ground lets artwork and hairline
    // edges sit in front of the app instead of floating in a void.
    background = if (pureBlack) InkPure else DarkBackground,
    onBackground = DarkText,
    surface = if (pureBlack) InkPure else DarkSurface,
    onSurface = DarkText,
    surfaceVariant = if (pureBlack) Color(0xFF141518) else DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    outlineVariant = DarkOutline.copy(alpha = 0.55f),
    error = ErrorRed,
    onError = Color(0xFF1B0705),
    surfaceContainer = if (pureBlack) Color(0xFF101114) else DarkSurface,
    surfaceContainerHigh = if (pureBlack) Color(0xFF16171A) else DarkSurfaceVariant,
    surfaceContainerHighest = if (pureBlack) Color(0xFF1C1D21) else Color(0xFF22242A),
    surfaceTint = accent
)

private fun lightScheme(accent: Color) = lightColorScheme(
    // A brass dot on paper needs to darken before it can carry text or a
    // thumb, otherwise it disappears into the background at 1.7:1.
    primary = lerp(accent, Color(0xFF15161A), 0.34f),
    onPrimary = Color.White,
    primaryContainer = accent.copy(alpha = 0.20f),
    onPrimaryContainer = LightText,
    secondary = lerp(accent, Color(0xFF15161A), 0.34f),
    onSecondary = Color.White,
    secondaryContainer = LightSurfaceVariant,
    onSecondaryContainer = LightText,
    tertiary = lerp(accent, Color(0xFF15161A), 0.20f),
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    outlineVariant = LightOutline.copy(alpha = 0.70f),
    error = ErrorRed,
    onError = Color.White,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = Color(0xFFF1EEE6),
    surfaceContainerHighest = LightSurfaceVariant,
    surfaceTint = accent
)

@Composable
fun ZenoraTheme(
    accentChoice: AccentChoice = AccentChoice.BRASS,
    pureBlack: Boolean = false,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    interfaceFont: InterfaceFont = InterfaceFont.MODERN,
    reduceTransparency: Boolean = false,
    cropArtwork: Boolean = true,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val accent = accentFor(accentChoice)
    val scheme = if (dark) darkScheme(accent, pureBlack) else lightScheme(accent)

    // The app draws edge-to-edge. Without this the status/navigation icons stay
    // white in the light theme and disappear against the paper background.
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    CompositionLocalProvider(
        LocalReduceTransparency provides reduceTransparency,
        LocalCropArtwork provides cropArtwork
    ) {
        MaterialTheme(
            colorScheme = scheme,
            typography = zenoraTypography(interfaceFont),
            shapes = ZenoraShapes,
            content = content
        )
    }
}
