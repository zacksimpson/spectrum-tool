package com.zacksimpson.spectrum.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.zacksimpson.spectrum.R

val PublicSans = FontFamily(
    Font(R.font.publicsans_regular, FontWeight.Normal)
)

/** used only for the decibel meter's big number readout */
val PublicSansThin = FontFamily(
    Font(R.font.publicsans_thin, FontWeight.Thin)
)

private fun ps(fontSize: TextUnit, lineHeight: TextUnit) = TextStyle(
    fontFamily = PublicSans,
    fontWeight = FontWeight.Normal,
    fontSize = fontSize,
    lineHeight = lineHeight,
    letterSpacing = 0.sp,
)

val RtaTypography = Typography(
    displayLarge  = ps(30.sp, 42.sp), // title
    displayMedium = ps(26.sp, 36.sp),
    displaySmall  = ps(22.sp, 32.sp),
    headlineLarge = ps(22.sp, 30.sp),
    headlineMedium= ps(20.sp, 28.sp),
    headlineSmall = ps(18.sp, 26.sp),
    titleLarge    = ps(20.sp, 28.sp), // top bar title
    titleMedium   = ps(18.sp, 26.sp),
    titleSmall    = ps(16.sp, 24.sp),
    bodyLarge     = ps(20.sp, 28.sp),
    bodyMedium    = ps(18.sp, 26.sp),
    bodySmall     = ps(16.sp, 24.sp),
    labelLarge    = ps(16.sp, 24.sp), // action labels: ALLOW, HOLD
    labelMedium   = ps(16.sp, 24.sp), // frequency axis / reading line
    labelSmall    = ps(12.sp, 18.sp),
)
