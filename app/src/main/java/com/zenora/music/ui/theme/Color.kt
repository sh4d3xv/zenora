package com.zenora.music.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

// Fixed brand accents. Everything else is resolved from the active scheme so
// both light and dark themes stay legible.
val Cyan = Color(0xFF0E9FB5)
val CyanBright = Color(0xFF22D3EE)
val Blue = Color(0xFF3B6FE0)
val Violet = Color(0xFF7C5CE0)
val Silver = Color(0xFF7C8494)
val Rose = Color(0xFFD9507E)
val Emerald = Color(0xFF2FA37C)
val ErrorRed = Color(0xFFD1435B)

// Editorial neutrals (used by the theme builders, not directly by screens).
internal val LightBackground = Color(0xFFFBFBF8)
internal val LightSurface = Color(0xFFFFFFFF)
internal val LightSurfaceVariant = Color(0xFFF1F0EB)
internal val LightText = Color(0xFF121316)
internal val LightTextSecondary = Color(0xFF6C6C74)
internal val LightOutline = Color(0xFFDDDBD4)

internal val DarkBackground = Color(0xFF0A0A0C)
internal val DarkSurface = Color(0xFF141418)
internal val DarkSurfaceVariant = Color(0xFF1E1E24)
internal val DarkText = Color(0xFFF6F6F8)
internal val DarkTextSecondary = Color(0xFF9E9EA7)
internal val DarkOutline = Color(0xFF2D2D35)

val InkPure = Color(0xFF000000)

/**
 * Theme-aware text tokens. Kept as composable getters so the existing screens
 * that reference `TextPrimary` / `TextSecondary` automatically follow the
 * active light or dark scheme without a mechanical rewrite.
 */
val TextPrimary: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onBackground

val TextSecondary: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.onSurfaceVariant

/**
 * Deliberately not `outline`: outline is tuned for hairline borders and is far
 * too faint for text. Deriving it from onSurfaceVariant keeps captions,
 * durations and card subtitles above ~4.5:1 in both themes.
 */
val TextTertiary: Color
    @Composable @ReadOnlyComposable get() =
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.95f)

val Ink: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background

val InkElevated: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surface

val GlassSurface: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)

val GlassSurfaceStrong: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.85f)

val GlassBorder: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)

val AccentGradientStart: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary

val AccentGradientEnd: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.secondary
