package com.bitse.geotreasure.core.ui.theme

import androidx.compose.runtime.Composable

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp

/**
 * 字号沿用 design/tokens/tokens.json 的 typography.scale（Material 3 语义命名），
 * 中文字重用系统 sans-serif（多数国产机即思源黑体/苹方，视觉与 Noto Sans SC 一致）。
 */

private val lineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.None
)

@Composable
fun appTypography(): Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.Normal,
        fontSize = 36.sp, lineHeight = 44.sp, letterSpacing = 0.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp, lineHeight = 40.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp, lineHeight = 36.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp, lineHeight = 32.sp
    ),
    titleLarge = TextStyle(
        fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp, lineHeight = 28.sp
    ),
    titleMedium = TextStyle(
        fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.Medium,
        fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.15.sp
    ),
    titleSmall = TextStyle(
        fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.Medium,
        fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.Normal,
        fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 0.5.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.Normal,
        fontSize = 14.sp, lineHeight = 22.sp, letterSpacing = 0.25.sp,
        lineHeightStyle = lineHeightStyle
    ),
    bodySmall = TextStyle(
        fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.Normal,
        fontSize = 13.sp, lineHeight = 21.sp,
        lineHeightStyle = lineHeightStyle
    ),
    labelLarge = TextStyle(
        fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp, lineHeight = 20.sp
    ),
    labelMedium = TextStyle(
        fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.Bold,
        fontSize = 12.sp, lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.Medium,
        fontSize = 11.sp, lineHeight = 15.sp
    )
)

/** 原型里反复出现的小字（11.5 / 12.5 / 13.5），单独给出避免到处写 sp */
object AppText {
    val tiny @Composable get() = TextStyle(fontFamily = LocalAppFontFamily.current, fontSize = 11.5.sp, lineHeight = 17.sp)
    val small @Composable get() = TextStyle(fontFamily = LocalAppFontFamily.current, fontSize = 12.5.sp, lineHeight = 19.sp)
    val body @Composable get() = TextStyle(fontFamily = LocalAppFontFamily.current, fontSize = 13.5.sp, lineHeight = 21.sp)
    val caption @Composable get() = TextStyle(fontFamily = LocalAppFontFamily.current, fontSize = 10.5.sp, lineHeight = 14.sp)
    val tab @Composable get() = TextStyle(fontFamily = LocalAppFontFamily.current, fontSize = 11.sp, lineHeight = 14.sp)
    val badge @Composable get() = TextStyle(fontFamily = LocalAppFontFamily.current, fontWeight = FontWeight.Bold, fontSize = 10.sp, lineHeight = 13.sp)
}
