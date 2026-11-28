package com.sabbeh.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp
import com.sabbeh.app.R

val AmiriFamily =
    FontFamily(
        Font(R.font.amiri_regular, FontWeight.Normal),
        Font(R.font.amiri_bold, FontWeight.Bold)
    )

val NaskhFamily =
    FontFamily(
        Font(R.font.noto_naskh_arabic, FontWeight.Normal),
        Font(R.font.noto_naskh_arabic, FontWeight.Medium),
        Font(R.font.noto_naskh_arabic, FontWeight.Bold)
    )

/**
 * Amiri is reserved for zekr text and display headings; Noto Naskh Arabic is
 * used for UI copy. Line heights are deliberately generous for tashkeel.
 */
val SabbehTypography =
    Typography(
        displayLarge =
        TextStyle(
            fontFamily = AmiriFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 44.sp,
            lineHeight = 64.sp
        ),
        displayMedium =
        TextStyle(
            fontFamily = AmiriFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 36.sp,
            lineHeight = 52.sp
        ),
        headlineLarge =
        TextStyle(
            fontFamily = AmiriFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 30.sp,
            lineHeight = 44.sp
        ),
        headlineMedium =
        TextStyle(
            fontFamily = AmiriFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 26.sp,
            lineHeight = 38.sp
        ),
        titleLarge =
        TextStyle(
            fontFamily = NaskhFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 22.sp,
            lineHeight = 32.sp
        ),
        titleMedium =
        TextStyle(
            fontFamily = NaskhFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 18.sp,
            lineHeight = 28.sp
        ),
        bodyLarge =
        TextStyle(
            fontFamily = NaskhFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 18.sp,
            lineHeight = 30.sp
        ),
        bodyMedium =
        TextStyle(
            fontFamily = NaskhFamily,
            fontWeight = FontWeight.Normal,
            fontSize = 16.sp,
            lineHeight = 26.sp
        ),
        labelLarge =
        TextStyle(
            fontFamily = NaskhFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            lineHeight = 22.sp
        ),
        labelMedium =
        TextStyle(
            fontFamily = NaskhFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.sp,
            lineHeight = 20.sp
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
