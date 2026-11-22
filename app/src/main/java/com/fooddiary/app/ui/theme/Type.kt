package com.fooddiary.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.fooddiary.app.R

/**
 * Типографика мира «Погодный альманах».
 *
 * Unbounded (переменный) — голос чисел: время, дата, уровни термоскопа.
 * Носит только крупные роли, мелким служебным текстом не становится.
 * Golos Text (переменный, 400–900) — голос интерфейса: поля, кнопки, списки.
 */

val Unbounded = FontFamily(
    Font(R.font.unbounded, FontWeight.ExtraLight),
    Font(R.font.unbounded, FontWeight.Light),
    Font(R.font.unbounded, FontWeight.Normal),
    Font(R.font.unbounded, FontWeight.Medium),
    Font(R.font.unbounded, FontWeight.SemiBold),
    Font(R.font.unbounded, FontWeight.Bold),
)

val GolosText = FontFamily(
    Font(R.font.golostext, FontWeight.Normal),
    Font(R.font.golostext, FontWeight.Medium),
    Font(R.font.golostext, FontWeight.SemiBold),
    Font(R.font.golostext, FontWeight.Bold),
    Font(R.font.golostext, FontWeight.ExtraBold),
    Font(R.font.golostext, FontWeight.Black),
)

/** Число/время из Unbounded — лёгкое начертание, плотная посадка. */
fun numStyle(size: TextUnit, weight: FontWeight = FontWeight.Light) = TextStyle(
    fontFamily = Unbounded,
    fontSize = size,
    fontWeight = weight,
    lineHeight = size * 1.1f,
    letterSpacing = (-0.01f).sp,
)

val AppTypography = Typography(
    // Крупные дисплейные роли — Unbounded (число даты, время записи).
    displaySmall = TextStyle(fontFamily = Unbounded, fontSize = 40.sp, fontWeight = FontWeight.Light, lineHeight = 44.sp, letterSpacing = (-0.01f).sp),
    headlineMedium = TextStyle(fontFamily = Unbounded, fontSize = 34.sp, fontWeight = FontWeight.Light, lineHeight = 38.sp, letterSpacing = (-0.01f).sp),
    headlineSmall = TextStyle(fontFamily = Unbounded, fontSize = 28.sp, fontWeight = FontWeight.Light, lineHeight = 32.sp, letterSpacing = (-0.01f).sp),

    titleLarge = TextStyle(fontFamily = GolosText, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = GolosText, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = GolosText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),

    bodyLarge = TextStyle(fontFamily = GolosText, fontSize = 16.sp, fontWeight = FontWeight.Normal, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = GolosText, fontSize = 14.sp, fontWeight = FontWeight.Normal, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = GolosText, fontSize = 12.sp, fontWeight = FontWeight.Normal, lineHeight = 16.sp),

    labelLarge = TextStyle(fontFamily = GolosText, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = GolosText, fontSize = 12.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = GolosText, fontSize = 11.sp, fontWeight = FontWeight.Medium, lineHeight = 14.sp),
)
