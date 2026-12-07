package com.bitse.geotreasure.core.ui.theme

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.GenericFontFamily

/**
 * 全应用字体族（CompositionLocal）：默认 Serif（标准衬线，视觉接近正楷，
 * 不随用户系统个性化字体改动）。用户可在「我的 → 设置 → 更换字体」中切换。
 */
data class AppFontOption(val key: String, val label: String, val family: GenericFontFamily)

val AppFontOptions = listOf(
    AppFontOption("serif", "标准正楷（衬线）", FontFamily.Serif),
    AppFontOption("sans", "黑体（无衬线）", FontFamily.SansSerif),
    AppFontOption("mono", "等宽", FontFamily.Monospace),
)

fun fontOptionByKey(key: String?): AppFontOption =
    AppFontOptions.firstOrNull { it.key == key } ?: AppFontOptions.first()

val LocalAppFontFamily = compositionLocalOf<GenericFontFamily> { FontFamily.Serif }
