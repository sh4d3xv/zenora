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
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.zenora.music.data.prefs.AccentChoice
import com.zenora.music.data.prefs.InterfaceFont
import com.zenora.music.data.prefs.ThemeMode
import com.zenora.music.ui.components.LocalCropArtwork
import com.zenora.music.ui.components.LocalReduceTransparency

private val ZenoraShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

fun accentFor(choice: AccentChoice): Color = when (choice) {
    AccentChoice.CYAN -> Cyan
    AccentChoice.VIOLET -> Violet
    AccentChoice.BLUE -> Blue
    AccentChoice.SILVER -> Silver
    AccentChoice.ROSE -> Rose
    AccentChoice.EMERALD -> Emerald
}

private fun darkScheme(accent: Color, pureBlack: Boolean) = darkColorScheme(
    primary = accent,
    onPrimary = Color(0xFF06121A),
    primaryContainer = accent.copy(alpha = 0.22f),
    onPrimaryContainer = DarkText,
    secondary = Violet,
    onSecondary = Color.White,
    secondaryContainer = Violet.copy(alpha = 0.20f),
    onSecondaryContainer = DarkText,
    tertiary = CyanBright,
    background = if (pureBlack) InkPure else DarkBackground,
    onBackground = DarkText,
    surface = if (pureBlack) InkPure else DarkSurface,
    onSurface = DarkText,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkOutline,
    outlineVariant = DarkOutline.copy(alpha = 0.6f),
    error = ErrorRed,
    onError = Color(0xFF2A0208),
    surfaceContainer = if (pureBlack) Color(0xFF0B0B0D) else DarkSurface,
    surfaceContainerHigh = DarkSurfaceVariant
)

private fun lightScheme(accent: Color) = lightColorScheme(
    primary = accent,
    onPrimary = Color.White,
    primaryContainer = accent.copy(alpha = 0.12f),
    onPrimaryContainer = LightText,
    secondary = Violet,
    onSecondary = Color.White,
    secondaryContainer = Violet.copy(alpha = 0.12f),
    onSecondaryContainer = LightText,
    tertiary = Cyan,
    background = LightBackground,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    outlineVariant = LightOutline.copy(alpha = 0.7f),
    error = ErrorRed,
    onError = Color.White,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceVariant
)

@Composable
fun ZenoraTheme(
    accentChoice: AccentChoice = AccentChoice.CYAN,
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
    // white in the light theme and disappear against the cream background.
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
