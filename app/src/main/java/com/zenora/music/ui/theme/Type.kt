package com.zenora.music.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.zenora.music.data.prefs.InterfaceFont

private val BaseTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 40.sp,
        lineHeight = 44.sp,
        letterSpacing = (-1.2).sp
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 30.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.7).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.4).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.2).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 21.sp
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
        fontSize = 11.5.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.5.sp,
        lineHeight = 17.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 10.5.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.5.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 9.5.sp,
        lineHeight = 12.sp,
        letterSpacing = 0.8.sp
    )
)

/**
 * Compact editorial scale: large titles are deliberately restrained (34sp max)
 * so the layout reads as a music service rather than a landing page. The family
 * can be swapped from Settings without touching any call site.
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
