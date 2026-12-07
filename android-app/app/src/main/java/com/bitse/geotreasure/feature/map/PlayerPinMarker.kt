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
import kotlin.math.cos
import kotlin.math.sin

/**
 * 新玩家定位图标：严格按 design/preview/player-pin-new.svg 绘制。
 * 米色圆角描边导航箭头，左半灰绿 #5F7970、右半深绿 #2D4840。
 * 画在迷雾与边界遮罩之上；锚点即定位点（与实时揭雾圆同一屏幕坐标）。
 * bearingDegrees 为设备航向（真北顺时针），减去地图旋转角后得到屏幕旋转角；无方向时固定朝上。
 */
@Composable
internal fun PlayerPinMarker(
    position: Offset,
    bearingDegrees: Float? = null,
    mapBearingDegrees: Float = 0f,
    modifier: Modifier = Modifier,
    sizeDp: Dp = 34.dp,
) {
    Canvas(modifier) {
        val rotation = if (bearingDegrees != null) bearingDegrees - mapBearingDegrees else 0f
        drawPlayerArrow(this, position, sizeDp.toPx(), rotation)
    }
}

private fun drawPlayerArrow(scope: DrawScope, center: Offset, size: Float, rotationDegrees: Float = 0f) {
    // SVG viewBox 100x100 -> 相对中心 [-50,50]，按航向旋转（绕中心），再平移到屏幕点。
    val rad = Math.toRadians(rotationDegrees.toDouble())
    val cosR = cos(rad).toFloat()
    val sinR = sin(rad).toFloat()
    fun p(x: Float, y: Float): Offset {
        val lx = (x - 50f) / 100f * size
        val ly = (y - 50f) / 100f * size
        return Offset(center.x + lx * cosR - ly * sinR, center.y + lx * sinR + ly * cosR)
    }

    // 左半边路径（含中轴）
    val leftHalf = Path().apply {
        var q = p(50f, 6f); moveTo(q.x, q.y)
        q = p(50f, 74f); lineTo(q.x, q.y)
        var a = p(49f, 73f); var b = p(48f, 74f); var c = p(48f, 74f)
        cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        q = p(21f, 94f); lineTo(q.x, q.y)
        a = p(18f, 96f); b = p(15f, 97f); c = p(12f, 97f)
        cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        a = p(6f, 97f); b = p(4f, 92f); c = p(7f, 86f)
        cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        q = p(47f, 9f); lineTo(q.x, q.y)
        a = p(48f, 7f); b = p(49f, 6f); c = p(50f, 6f)
        cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        close()
    }
    // 右半边路径（含中轴）
    val rightHalf = Path().apply {
        var q = p(50f, 6f); moveTo(q.x, q.y)
        var a = p(51f, 6f); var b = p(52f, 7f); var c = p(53f, 9f)
        cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        q = p(93f, 86f); lineTo(q.x, q.y)
        a = p(96f, 92f); b = p(94f, 97f); c = p(88f, 97f)
        cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        a = p(85f, 97f); b = p(82f, 96f); c = p(79f, 94f)
        cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        q = p(52f, 74f); lineTo(q.x, q.y)
        a = p(51f, 73f); b = p(50f, 73f); c = p(50f, 74f)
        cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        q = p(50f, 6f); lineTo(q.x, q.y)
        close()
    }
    // 整体外轮廓（米色描边）
    val outline = Path().apply {
        var q = p(50f, 6f); moveTo(q.x, q.y)
        var a = p(51f, 6f); var b = p(52f, 7f); var c = p(53f, 9f)
        cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        q = p(93f, 86f); lineTo(q.x, q.y)
        a = p(96f, 92f); b = p(94f, 97f); c = p(88f, 97f)
        cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        a = p(85f, 97f); b = p(82f, 96f); c = p(79f, 94f)
        cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        q = p(52f, 74f); lineTo(q.x, q.y)
        a = p(51f, 73f); b = p(49f, 73f); c = p(48f, 74f)
        cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        q = p(21f, 94f); lineTo(q.x, q.y)
        a = p(18f, 96f); b = p(15f, 97f); c = p(12f, 97f)
        cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        a = p(6f, 97f); b = p(4f, 92f); c = p(7f, 86f)
        cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        q = p(47f, 9f); lineTo(q.x, q.y)
        a = p(48f, 7f); b = p(49f, 6f); c = p(50f, 6f)
        cubicTo(a.x, a.y, b.x, b.y, c.x, c.y)
        close()
    }

    scope.drawPath(leftHalf, Color(0xFF5F7970))
    scope.drawPath(rightHalf, Color(0xFF2D4840))
    scope.drawPath(outline, Color(0xFFD0C8B8), style = Stroke(width = size * 0.07f))
}
