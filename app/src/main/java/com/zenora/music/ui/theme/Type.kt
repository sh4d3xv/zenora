package com.zenora.music.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import com.zenora.music.data.prefs.InterfaceFont

/**
 * Five sizes do the work: 26 (screen), 18 (section), 15.5 (row title),
 * 13 (body), 10.5 (metadata). Display sizes exist for the now-playing title
 * only, so the player can own the screen without the rest of the app shouting.
 *
 * Tracking tightens as type grows and opens up as it shrinks, which is how
 * editorial music apps keep long artist names readable.
 */
private val BaseTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 34.sp,
        lineHeight = 39.sp,
        letterSpacing = (-1.0).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 33.sp,
        letterSpacing = (-0.7).sp
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 26.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 23.sp,
        letterSpacing = (-0.2).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 20.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.5.sp,
        lineHeight = 20.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 19.sp
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        lineHeight = 17.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.5.sp,
        lineHeight = 21.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 19.sp
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.8.sp,
        lineHeight = 16.5.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.5.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.3.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 13.sp,
        letterSpacing = 0.35.sp
    )
).let { base ->
    // Fixed line heights keep two-line rows from jumping when an artist name
    // wraps, but the last line should still be trimmed to the cap height.
    base.copy(
        displayLarge = base.displayLarge.withTrim(),
        displayMedium = base.displayMedium.withTrim(),
        displaySmall = base.displaySmall.withTrim(),
        headlineLarge = base.headlineLarge.withTrim(),
        headlineMedium = base.headlineMedium.withTrim(),
        headlineSmall = base.headlineSmall.withTrim(),
        titleLarge = base.titleLarge.withTrim(),
        titleMedium = base.titleMedium.withTrim(),
        titleSmall = base.titleSmall.withTrim(),
        bodyLarge = base.bodyLarge.withTrim(),
        bodyMedium = base.bodyMedium.withTrim(),
        bodySmall = base.bodySmall.withTrim()
    )
}

private fun TextStyle.withTrim() = copy(
    lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None
    )
)

/**
 * The family can be swapped from Settings without touching any call site.
 * Modern is the house voice; the alternatives are there for accessibility and
 * taste, not as a default.
 */
fun zenoraTypography(font: InterfaceFont = InterfaceFont.MODERN): Typography {
    val family = when (font) {
        InterfaceFont.MODERN -> FontFamily.SansSerif
        InterfaceFont.SERIF -> FontFamily.Serif
        InterfaceFont.MONO -> FontFamily.Monospace
        InterfaceFont.EXPRESSIVE -> FontFamily.Cursive
    }
    fun TextStyle.withFamily() = copy(fontFamily = family)
    return BaseTypography.copy(
        displayLarge = BaseTypography.displayLarge.withFamily(),
        displayMedium = BaseTypography.displayMedium.withFamily(),
        displaySmall = BaseTypography.displaySmall.withFamily(),
        headlineLarge = BaseTypography.headlineLarge.withFamily(),
        headlineMedium = BaseTypography.headlineMedium.withFamily(),
        headlineSmall = BaseTypography.headlineSmall.withFamily(),
        titleLarge = BaseTypography.titleLarge.withFamily(),
        titleMedium = BaseTypography.titleMedium.withFamily(),
        titleSmall = BaseTypography.titleSmall.withFamily(),
        bodyLarge = BaseTypography.bodyLarge.withFamily(),
        bodyMedium = BaseTypography.bodyMedium.withFamily(),
        bodySmall = BaseTypography.bodySmall.withFamily(),
        labelLarge = BaseTypography.labelLarge.withFamily(),
        labelMedium = BaseTypography.labelMedium.withFamily(),
        labelSmall = BaseTypography.labelSmall.withFamily()
    )
}
