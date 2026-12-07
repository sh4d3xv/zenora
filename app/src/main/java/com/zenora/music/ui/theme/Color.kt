package com.zenora.music.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color

// ---------------------------------------------------------------------------
// Accents
//
// The accent is a signal, not decoration: it marks the one thing that is
// active (playing, selected, current tab) and nothing else. The values are
// deliberately desaturated so they sit next to record artwork instead of
// competing with it. Brass is the house colour; the rest are user choices.
// ---------------------------------------------------------------------------
val Cyan = Color(0xFF4A8F9E)
val CyanBright = Color(0xFF7FC3CF)
val Blue = Color(0xFF526FAE)
val Violet = Color(0xFF7B6B9E)
val Silver = Color(0xFF8E9299)
val Rose = Color(0xFFB06A7D)
val Emerald = Color(0xFF548C72)
val Brass = Color(0xFFC89A5C)
val ErrorRed = Color(0xFFC0574F)

// ---------------------------------------------------------------------------
// Neutrals
//
// Dark is graphite rather than blue-black; light is uncoated paper rather than
// pure white. Both keep the same relationship: a quiet ground, bone type and a
// hairline that only appears where structure needs to be explained.
// ---------------------------------------------------------------------------
internal val LightBackground = Color(0xFFF4F2EC)
internal val LightSurface = Color(0xFFFCFBF8)
internal val LightSurfaceVariant = Color(0xFFE9E5DC)
internal val LightText = Color(0xFF15161A)
internal val LightTextSecondary = Color(0xFF5E5F65)
internal val LightOutline = Color(0xFFD6D1C6)

internal val DarkBackground = Color(0xFF0A0B0D)
internal val DarkSurface = Color(0xFF131417)
internal val DarkSurfaceVariant = Color(0xFF1B1D21)
internal val DarkText = Color(0xFFF3F1EB)
internal val DarkTextSecondary = Color(0xFFA4A29B)
internal val DarkOutline = Color(0xFF2B2E33)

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
 * Deliberately not `outline`: outline is tuned for hairlines and is far too
 * faint for text. Deriving it from onSurfaceVariant keeps captions, durations
 * and card subtitles above ~4.5:1 in both themes.
 */
val TextTertiary: Color
    @Composable @ReadOnlyComposable get() =
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.92f)

val Ink: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.background

val InkElevated: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surface

/**
 * Panels are near-opaque now. Translucency is used to let the room colour
 * through by a few percent, which reads as material; anything lower turns
 * lists into mush on an album-tinted background.
 */
val GlassSurface: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surface.copy(alpha = 0.90f)

val GlassSurfaceStrong: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)

val GlassBorder: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)

val AccentGradientStart: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary

val AccentGradientEnd: Color
    @Composable @ReadOnlyComposable get() = MaterialTheme.colorScheme.primary
