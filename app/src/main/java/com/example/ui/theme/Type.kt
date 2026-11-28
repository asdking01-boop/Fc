package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val DisplayFontFamily = FontFamily(
    Font(R.font.chakra_petch, FontWeight.Normal),
    Font(R.font.chakra_petch, FontWeight.SemiBold),
    Font(R.font.chakra_petch, FontWeight.Bold)
)

val BodyFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold)
)

val ArabicFontFamily = FontFamily(
    Font(R.font.cairo, FontWeight.Normal),
    Font(R.font.cairo, FontWeight.SemiBold),
    Font(R.font.cairo, FontWeight.Bold)
)

fun krasTypography(isArabic: Boolean): Typography {
    val display = if (isArabic) ArabicFontFamily else DisplayFontFamily
    val body = if (isArabic) ArabicFontFamily else BodyFontFamily
    // Cursive Arabic script (Cairo) must NEVER receive non-zero letterSpacing or connected glyphs split apart.
    val lsWide = if (isArabic) 0.sp else 1.sp
    val lsMed = if (isArabic) 0.sp else 0.6.sp
    val lsSmall = if (isArabic) 0.sp else 0.4.sp
    val arBump = if (isArabic) 1f else 0f

    return Typography(
        displayLarge = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = (40f + arBump).sp,
            lineHeight = (46f + arBump * 4f).sp,
            letterSpacing = lsWide
        ),
        displayMedium = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = (30f + arBump).sp,
            lineHeight = (36f + arBump * 4f).sp,
            letterSpacing = if (isArabic) 0.sp else 0.8.sp
        ),
        headlineLarge = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = (24f + arBump).sp,
            lineHeight = (30f + arBump * 4f).sp,
            letterSpacing = lsMed
        ),
        headlineMedium = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = (20f + arBump).sp,
            lineHeight = (26f + arBump * 4f).sp,
            letterSpacing = lsSmall
        ),
        titleLarge = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = (18f + arBump).sp,
            lineHeight = (24f + arBump * 3f).sp,
            letterSpacing = 0.sp
        ),
        titleMedium = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.SemiBold,
            fontSize = (15f + arBump).sp,
            lineHeight = (21f + arBump * 3f).sp,
            letterSpacing = 0.sp
        ),
        titleSmall = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.SemiBold,
            fontSize = (13f + arBump).sp,
            lineHeight = (19f + arBump * 2f).sp,
            letterSpacing = 0.sp
        ),
        bodyLarge = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = (14f + arBump).sp,
            lineHeight = (21f + arBump * 3f).sp,
            letterSpacing = 0.sp
        ),
        bodyMedium = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = (12.5f + arBump * 0.5f).sp,
            lineHeight = (18f + arBump * 3f).sp,
            letterSpacing = 0.sp
        ),
        bodySmall = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Normal,
            fontSize = (11.5f + arBump * 0.5f).sp,
            lineHeight = (16f + arBump * 2f).sp,
            letterSpacing = 0.sp
        ),
        labelLarge = TextStyle(
            fontFamily = display,
            fontWeight = FontWeight.Bold,
            fontSize = (13f + arBump * 0.5f).sp,
            lineHeight = (17f + arBump * 2f).sp,
            letterSpacing = lsMed
        ),
        labelMedium = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.SemiBold,
            fontSize = (11.5f + arBump * 0.5f).sp,
            lineHeight = (15f + arBump * 2f).sp,
            letterSpacing = lsSmall
        ),
        labelSmall = TextStyle(
            fontFamily = body,
            fontWeight = FontWeight.Medium,
            fontSize = (10.5f + arBump * 0.5f).sp,
            lineHeight = (13f + arBump * 2f).sp,
            letterSpacing = 0.sp
        )
    )
}
