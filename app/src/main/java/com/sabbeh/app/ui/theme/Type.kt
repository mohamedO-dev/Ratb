package com.sabbeh.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.sabbeh.app.R

/**
 * IBM Plex Sans Arabic keeps the UI compact and legible at small sizes, so
 * labels and headings stay close in weight to the zekr text around them.
 * Amiri is reserved for zekr text: its traditional naskh letterforms suit
 * religious passages, and it draws visually smaller than the UI face at the
 * same point size, which keeps cards balanced. Line heights stay generous for
 * tashkeel.
 */
val UiFamily =
    FontFamily(
        Font(R.font.ibm_plex_sans_arabic_regular, FontWeight.Normal),
        Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
        Font(R.font.ibm_plex_sans_arabic_semibold, FontWeight.SemiBold),
        Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.Bold)
    )

val ZekrFamily =
    FontFamily(
        Font(R.font.amiri_regular, FontWeight.Normal),
        Font(R.font.amiri_bold, FontWeight.Bold)
    )

val SabbehTypography =
    Typography(
        displayLarge =
        TextStyle(
            fontFamily = UiFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 44.sp,
            lineHeight = 64.sp
        ),
        displayMedium =
        TextStyle(
            fontFamily = UiFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 36.sp,
            lineHeight = 52.sp
        ),
        displaySmall =
        TextStyle(
            fontFamily = UiFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 32.sp,
            lineHeight = 46.sp
        ),
        headlineLarge =
        TextStyle(
            fontFamily = UiFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            lineHeight = 44.sp
        ),
        headlineMedium =
        TextStyle(
            fontFamily = UiFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 26.sp,
            lineHeight = 38.sp
        ),
        headlineSmall =
        TextStyle(
            fontFamily = UiFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 24.sp,
            lineHeight = 36.sp
        ),
        titleLarge =
        TextStyle(
            fontFamily = UiFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            lineHeight = 32.sp
        ),
        titleMedium =
        TextStyle(
            fontFamily = UiFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 18.sp,
            lineHeight = 28.sp
        ),
        titleSmall =
        TextStyle(
            fontFamily = UiFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 16.sp,
            lineHeight = 24.sp
        ),
        bodyLarge =
        TextStyle(
            fontFamily = UiFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 18.sp,
            lineHeight = 30.sp
        ),
        bodyMedium =
        TextStyle(
            fontFamily = UiFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 26.sp
        ),
        bodySmall =
        TextStyle(
            fontFamily = UiFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 14.sp,
            lineHeight = 22.sp
        ),
        labelLarge =
        TextStyle(
            fontFamily = UiFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            lineHeight = 22.sp
        ),
        labelMedium =
        TextStyle(
            fontFamily = UiFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            lineHeight = 20.sp
        ),
        labelSmall =
        TextStyle(
            fontFamily = UiFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
    )

/** Every style of the app typography, scaled uniformly by [scale]. */
fun scaledTypography(scale: Float): Typography {
    val base = SabbehTypography
    return Typography(
        displayLarge = base.displayLarge.scaledBy(scale),
        displayMedium = base.displayMedium.scaledBy(scale),
        displaySmall = base.displaySmall.scaledBy(scale),
        headlineLarge = base.headlineLarge.scaledBy(scale),
        headlineMedium = base.headlineMedium.scaledBy(scale),
        headlineSmall = base.headlineSmall.scaledBy(scale),
        titleLarge = base.titleLarge.scaledBy(scale),
        titleMedium = base.titleMedium.scaledBy(scale),
        titleSmall = base.titleSmall.scaledBy(scale),
        bodyLarge = base.bodyLarge.scaledBy(scale),
        bodyMedium = base.bodyMedium.scaledBy(scale),
        bodySmall = base.bodySmall.scaledBy(scale),
        labelLarge = base.labelLarge.scaledBy(scale),
        labelMedium = base.labelMedium.scaledBy(scale),
        labelSmall = base.labelSmall.scaledBy(scale)
    )
}

private fun TextStyle.scaledBy(scale: Float): TextStyle = copy(
    fontSize = fontSize * scale,
    lineHeight = if (lineHeight.isSpecified) lineHeight * scale else lineHeight
)
