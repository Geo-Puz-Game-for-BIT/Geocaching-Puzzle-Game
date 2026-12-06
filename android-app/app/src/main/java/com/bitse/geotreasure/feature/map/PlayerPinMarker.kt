package com.bitse.geotreasure.feature.map

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 新玩家定位图标：严格按 design/preview/player-pin-new.svg 绘制。
 * 米色圆角描边导航箭头，左半灰绿 #5F7970、右半深绿 #2D4840。
 * 画在迷雾与边界遮罩之上；锚点即定位点（与实时揭雾圆同一屏幕坐标）。
 */
@Composable
internal fun PlayerPinMarker(
    position: Offset,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 34.dp,
) {
    Canvas(modifier) {
        drawPlayerArrow(this, position, sizeDp.toPx())
    }
}

private fun drawPlayerArrow(scope: DrawScope, center: Offset, size: Float) {
    val half = size / 2f
    fun px(x: Float) = center.x - half + x / 100f * size
    fun py(y: Float) = center.y - half + y / 100f * size

    // 左半边路径（含中轴）：顶点 -> 中轴到底部凹点 -> 左翼 -> 回顶点
    val leftHalf = Path().apply {
        moveTo(px(50f), py(6f))
        lineTo(px(50f), py(74f))
        cubicTo(px(49f), py(73f), px(48f), py(74f), px(48f), py(74f))
        lineTo(px(21f), py(94f))
        cubicTo(px(18f), py(96f), px(15f), py(97f), px(12f), py(97f))
        cubicTo(px(6f), py(97f), px(4f), py(92f), px(7f), py(86f))
        lineTo(px(47f), py(9f))
        cubicTo(px(48f), py(7f), px(49f), py(6f), px(50f), py(6f))
        close()
    }
    // 右半边路径（含中轴）：顶点 -> 右翼 -> 底部凹点 -> 中轴回顶点
    val rightHalf = Path().apply {
        moveTo(px(50f), py(6f))
        cubicTo(px(51f), py(6f), px(52f), py(7f), px(53f), py(9f))
        lineTo(px(93f), py(86f))
        cubicTo(px(96f), py(92f), px(94f), py(97f), px(88f), py(97f))
        cubicTo(px(85f), py(97f), px(82f), py(96f), px(79f), py(94f))
        lineTo(px(52f), py(74f))
        cubicTo(px(51f), py(73f), px(50f), py(73f), px(50f), py(74f))
        lineTo(px(50f), py(6f))
        close()
    }
    // 整体外轮廓（用于米色描边）
    val outline = Path().apply {
        moveTo(px(50f), py(6f))
        cubicTo(px(51f), py(6f), px(52f), py(7f), px(53f), py(9f))
        lineTo(px(93f), py(86f))
        cubicTo(px(96f), py(92f), px(94f), py(97f), px(88f), py(97f))
        cubicTo(px(85f), py(97f), px(82f), py(96f), px(79f), py(94f))
        lineTo(px(52f), py(74f))
        cubicTo(px(51f), py(73f), px(49f), py(73f), px(48f), py(74f))
        lineTo(px(21f), py(94f))
        cubicTo(px(18f), py(96f), px(15f), py(97f), px(12f), py(97f))
        cubicTo(px(6f), py(97f), px(4f), py(92f), px(7f), py(86f))
        lineTo(px(47f), py(9f))
        cubicTo(px(48f), py(7f), px(49f), py(6f), px(50f), py(6f))
        close()
    }

    // 先填左右两半（无 clip，直接画路径），再描边盖住中缝
    scope.drawPath(leftHalf, Color(0xFF5F7970))
    scope.drawPath(rightHalf, Color(0xFF2D4840))
    scope.drawPath(outline, Color(0xFFD0C8B8), style = Stroke(width = size * 0.07f))
}
