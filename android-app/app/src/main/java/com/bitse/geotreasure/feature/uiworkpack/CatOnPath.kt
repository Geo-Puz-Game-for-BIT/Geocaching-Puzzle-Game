package com.bitse.geotreasure.feature.uiworkpack

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitse.geotreasure.core.ui.theme.OnPrimaryContainer
import kotlin.math.sin

/**
 * 登录/注册页的可交互小白猫（p5.js 预览设计 `design/preview/login-cat.html` 的 Compose 等价实现）。
 *
 * 一条横向小路 + 路左尽头带枝条的绿树 + 地面花草；小猫四肢交替摆动、尾巴摇晃地来回踱步，
 * 眼睛平时睁开、每隔几秒眨一次。点击弹出一次性气泡（三句随机）并播放慵懒「喵~」。
 * 仅占标题上方的独立区域，不与头方框重叠。
 */
@Composable
fun CatOnPath(
    modifier: Modifier = Modifier,
    catClickMessage: () -> String = { CAT_WORDS.random() },
) {
    val context = LocalContext.current
    val textMeasurer = rememberTextMeasurer()
    // 踱步：0→1 往复，速度适中（单程约 4.2 秒）
    val infinite = rememberInfiniteTransition(label = "catStroll")
    val progress by infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(4200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "catProgress",
    )
    var bubble by remember { mutableStateOf<String?>(null) }
    var bubbleUntil by remember { mutableStateOf(0L) }

    LaunchedEffect(bubble) {
        if (bubble != null) {
            kotlinx.coroutines.delay(1600)
            bubble = null
        }
    }

    val sound = remember { LazyMeow(context) }
    Box(modifier = modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.TopCenter) {
        Canvas(
            modifier = Modifier.fillMaxWidth().height(150.dp).clickable {
                // 点击区域：小猫当前位置附近（与绘制同一 progress 坐标系）
                val now = System.currentTimeMillis()
                if (now - bubbleUntil > 300) {
                    bubble = catClickMessage()
                    bubbleUntil = now
                    sound.play()
                }
            },
        ) {
            val w = size.width
            val h = size.height
            val roadY = h * 0.68f
            // 草地底色（上半）
            drawRect(Color(0xFFE2EEDC), topLeft = Offset(0f, 0f), size = Size(w, roadY))
            // 小路
            drawRect(Color(0xFFDEE5D9), topLeft = Offset(0f, roadY), size = Size(w, h - roadY))
            // 中线虚线
            var dx = 0f
            while (dx < w) {
                drawLine(
                    Color.White.copy(alpha = 0.75f),
                    Offset(dx, roadY + 16.dp.toPx()),
                    Offset((dx + 14.dp.toPx()).coerceAtMost(w), roadY + 16.dp.toPx()),
                    strokeWidth = 2.dp.toPx(),
                )
                dx += 26.dp.toPx()
            }
            // 地面花草（固定坐标，不随帧闪烁）
            drawGroundPlants(this, w, roadY)
            // 左侧绿树（树干 + 分叉枝条 + 叶团）
            drawTree(this, w * 0.11f, roadY)

            // 小猫位置（往复）
            val catX = w * 0.22f + (w * 0.68f) * progress
            val catY = roadY - 22.dp.toPx() + sin(progress * 12f) * 1.5.dp.toPx()
            drawCat(this, catX, catY, progress)

            // 气泡
            bubble?.let { msg ->
                val style = TextStyle(fontSize = 13.sp, color = OnPrimaryContainer, fontWeight = FontWeight.Medium)
                val measured = textMeasurer.measure(msg, style)
                val bx = catX - measured.size.width / 2f
                val by = catY - 46.dp.toPx()
                drawRoundRect(
                    Color.White,
                    topLeft = Offset(bx - 8.dp.toPx(), by - 6.dp.toPx()),
                    size = Size(measured.size.width + 16.dp.toPx(), measured.size.height + 12.dp.toPx()),
                    cornerRadius = CornerRadius(12.dp.toPx()),
                )
                drawText(textMeasurer, msg, topLeft = Offset(bx, by), style = style)
            }
        }
    }
}

/** 地面草丛与小花：固定比例坐标，避免逐帧随机造成闪烁。 */
private fun drawGroundPlants(scope: DrawScope, w: Float, roadY: Float) {
    scope.apply {
        val grassX = listOf(0.27f, 0.33f, 0.40f, 0.47f, 0.54f, 0.61f, 0.68f, 0.75f, 0.82f, 0.89f)
        grassX.forEachIndexed { i, rx ->
            val gx = w * rx
            val gy = roadY + (if (i % 2 == 0) 14.dp.toPx() else 10.dp.toPx())
            val leaf = Color(0xFF709A68)
            drawPath(
                Path().apply {
                    moveTo(gx - 4.dp.toPx(), gy); lineTo(gx - 1.dp.toPx(), gy - 9.dp.toPx()); lineTo(gx + 1.dp.toPx(), gy)
                    moveTo(gx, gy); lineTo(gx + 4.dp.toPx(), gy - 11.dp.toPx()); lineTo(gx + 6.dp.toPx(), gy)
                    moveTo(gx - 7.dp.toPx(), gy); lineTo(gx - 5.dp.toPx(), gy - 6.dp.toPx()); lineTo(gx - 3.dp.toPx(), gy)
                },
                leaf,
            )
        }
        val flowers = listOf(
            Triple(0.30f, 0xFFF4A6B8, -7f), Triple(0.44f, 0xFFF6D365, -3f),
            Triple(0.58f, 0xFFB9A7E8, -8f), Triple(0.72f, 0xFFF4A6B8, -4f),
            Triple(0.84f, 0xFFF6D365, -9f),
        )
        flowers.forEach { (rx, color, dy) ->
            val fx = w * rx
            val fy = roadY + dy.dp.toPx()
            drawLine(Color(0xFF5A8C5F), Offset(fx, fy + 10.dp.toPx()), Offset(fx, fy + 2.dp.toPx()), strokeWidth = 1.dp.toPx())
            val petal = Color(color)
            for (a in 0 until 5) {
                val ang = a * 2f * Math.PI.toFloat() / 5f
                drawCircle(
                    petal,
                    radius = 2.5.dp.toPx(),
                    center = Offset(fx + kotlin.math.cos(ang) * 4.dp.toPx(), fy + sin(ang) * 4.dp.toPx()),
                )
            }
            drawCircle(Color(0xFFFFEC9F), radius = 1.75.dp.toPx(), center = Offset(fx, fy))
        }
    }
}

/** 左侧绿树：树干 + 四条分叉枝条 + 五团层叠叶 + 叶面高光。 */
private fun drawTree(scope: DrawScope, x: Float, groundY: Float) {
    scope.apply {
        drawLine(Color(0xFF6C5038), Offset(x, groundY), Offset(x - 1.dp.toPx(), groundY - 30.dp.toPx()), strokeWidth = 9.dp.toPx())
        val branch = Color(0xFF6C5038)
        listOf(
            Offset(x - 18.dp.toPx(), groundY - 32.dp.toPx()),
            Offset(x + 17.dp.toPx(), groundY - 36.dp.toPx()),
            Offset(x - 22.dp.toPx(), groundY - 42.dp.toPx()),
            Offset(x + 21.dp.toPx(), groundY - 45.dp.toPx()),
        ).forEach { end ->
            drawLine(branch, Offset(x - 1.dp.toPx(), groundY - 22.dp.toPx()), end, strokeWidth = 4.5.dp.toPx())
        }
        drawCircle(Color(0xFF1A744C), radius = 21.dp.toPx(), center = Offset(x - 1.dp.toPx(), groundY - 38.dp.toPx()))
        drawCircle(Color(0xFF228E5C), radius = 16.dp.toPx(), center = Offset(x - 16.dp.toPx(), groundY - 47.dp.toPx()))
        drawCircle(Color(0xFF228E5C), radius = 17.dp.toPx(), center = Offset(x + 16.dp.toPx(), groundY - 49.dp.toPx()))
        drawCircle(Color(0xFF34A46C), radius = 15.dp.toPx(), center = Offset(x - 2.dp.toPx(), groundY - 60.dp.toPx()))
        drawCircle(Color(0xFF46B67A), radius = 8.dp.toPx(), center = Offset(x - 10.dp.toPx(), groundY - 54.dp.toPx()))
        drawCircle(Color(0xFF78CD96).copy(alpha = 0.6f), radius = 4.5.dp.toPx(), center = Offset(x + 8.dp.toPx(), groundY - 62.dp.toPx()))
    }
}

/** 小猫：四肢交替摆动、尾巴摇摆、眼睛平时睁开且周期性眨眼。 */
private fun drawCat(scope: DrawScope, x: Float, y: Float, progress: Float) {
    scope.apply {
        val white = Color(0xFFFFFDF8)
        val legSwing = sin(progress * 24f) * 3f            // 四肢摆动（度）
        val tailSwing = sin(progress * 20f + 1f) * 9f      // 尾巴摇摆（px）
        val blinking = System.currentTimeMillis() % 3400L < 170L // 每 3.4 秒眨一次眼

        // 尾巴：贝塞尔 + 末端摇摆 + 浅灰尖
        val tail = Path().apply {
            moveTo(x - 18.dp.toPx(), y + 2.dp.toPx())
            cubicTo(
                x - 36.dp.toPx(), y + 2.dp.toPx(),
                x - 40.dp.toPx(), y - 16.dp.toPx() + tailSwing.dp.toPx(),
                x - 30.dp.toPx(), y - 18.dp.toPx() + tailSwing.dp.toPx(),
            )
        }
        drawPath(tail, white, style = Stroke(6.dp.toPx()))
        drawLine(
            Color(0xFFE2E2DC),
            Offset(x - 33.dp.toPx(), y - 17.dp.toPx() + tailSwing.dp.toPx()),
            Offset(x - 30.dp.toPx(), y - 18.dp.toPx() + tailSwing.dp.toPx()),
            strokeWidth = 5.dp.toPx(),
        )

        // 四肢：前后交替摆动，画在身体之前
        drawLeg(this, x - 11.dp.toPx(), y + 9.dp.toPx(), legSwing, Color(0xFFEEEEE8))
        drawLeg(this, x - 4.dp.toPx(),  y + 9.dp.toPx(), -legSwing, Color(0xFFEEEEE8))
        drawLeg(this, x + 6.dp.toPx(),  y + 9.dp.toPx(), -legSwing, white)
        drawLeg(this, x + 13.dp.toPx(), y + 9.dp.toPx(), legSwing, white)
        // 爪垫
        listOf(-11f, -4f, 6f, 13f).forEach { dx ->
            drawCircle(Color(0xFFF4C4CD), radius = 1.5.dp.toPx(), center = Offset(x + dx.dp.toPx(), y + 22.dp.toPx()))
        }

        // 身体 + 头
        drawOval(white, topLeft = Offset(x - 18.dp.toPx(), y - 2.dp.toPx()), size = Size(36.dp.toPx(), 23.dp.toPx()))
        drawCircle(Color(0xFFFFFFFF), radius = 11.5.dp.toPx(), center = Offset(x + 16.dp.toPx(), y - 10.dp.toPx()))
        // 耳朵（外白内粉）
        drawPath(Path().apply { moveTo(x + 7.dp.toPx(), y - 18.dp.toPx()); lineTo(x + 12.dp.toPx(), y - 31.dp.toPx()); lineTo(x + 19.dp.toPx(), y - 19.dp.toPx()); close() }, white)
        drawPath(Path().apply { moveTo(x + 20.dp.toPx(), y - 19.dp.toPx()); lineTo(x + 27.dp.toPx(), y - 31.dp.toPx()); lineTo(x + 30.dp.toPx(), y - 16.dp.toPx()); close() }, white)
        val pink = Color(0xFFF6C8D2)
        drawPath(Path().apply { moveTo(x + 11.dp.toPx(), y - 20.dp.toPx()); lineTo(x + 12.dp.toPx(), y - 27.dp.toPx()); lineTo(x + 17.dp.toPx(), y - 20.dp.toPx()); close() }, pink)
        drawPath(Path().apply { moveTo(x + 22.dp.toPx(), y - 20.dp.toPx()); lineTo(x + 26.dp.toPx(), y - 27.dp.toPx()); lineTo(x + 27.dp.toPx(), y - 18.dp.toPx()); close() }, pink)

        // 眼睛：平时睁开有高光，周期性眨眼（闭成一条线）
        val eye = Color(0xFF46544C)
        if (blinking) {
            drawLine(eye, Offset(x + 12.dp.toPx(), y - 11.dp.toPx()), Offset(x + 18.dp.toPx(), y - 11.dp.toPx()), strokeWidth = 1.6.dp.toPx())
            drawLine(eye, Offset(x + 21.dp.toPx(), y - 11.dp.toPx()), Offset(x + 27.dp.toPx(), y - 11.dp.toPx()), strokeWidth = 1.6.dp.toPx())
        } else {
            drawCircle(eye, radius = 2.25.dp.toPx(), center = Offset(x + 15.dp.toPx(), y - 11.dp.toPx()))
            drawCircle(eye, radius = 2.25.dp.toPx(), center = Offset(x + 24.dp.toPx(), y - 11.dp.toPx()))
            drawCircle(Color.White, radius = 0.8.dp.toPx(), center = Offset(x + 16.dp.toPx(), y - 12.dp.toPx()))
            drawCircle(Color.White, radius = 0.8.dp.toPx(), center = Offset(x + 25.dp.toPx(), y - 12.dp.toPx()))
        }
        // 鼻子 + 嘴 + 胡须
        drawCircle(Color(0xFFE896A2), radius = 1.4.dp.toPx(), center = Offset(x + 19.dp.toPx(), y - 6.dp.toPx()))
        drawLine(Color(0xFF96706F), Offset(x + 19.dp.toPx(), y - 5.dp.toPx()), Offset(x + 19.dp.toPx(), y - 3.dp.toPx()), strokeWidth = 1.dp.toPx())
        val whisker = Color(0xFFBEBEBE)
        listOf(-6f, -2f).forEach { dy ->
            drawLine(whisker, Offset(x + 11.dp.toPx(), y + dy.dp.toPx()), Offset(x + 2.dp.toPx(), y + (dy - 2).dp.toPx()), strokeWidth = 0.8.dp.toPx())
            drawLine(whisker, Offset(x + 27.dp.toPx(), y + dy.dp.toPx()), Offset(x + 36.dp.toPx(), y + (dy - 2).dp.toPx()), strokeWidth = 0.8.dp.toPx())
        }
        // 胸口浅绒
        drawOval(Color(0xFFFFFFFF), topLeft = Offset(x + 7.dp.toPx(), y + 2.dp.toPx()), size = Size(12.dp.toPx(), 8.dp.toPx()))
    }
}

/** 单条腿：绕髋部旋转形成摆动。 */
private fun drawLeg(scope: DrawScope, pivotX: Float, pivotY: Float, degrees: Float, color: Color) {
    scope.rotate(degrees, pivot = Offset(pivotX, pivotY)) {
        drawRect(color, topLeft = Offset(pivotX - 3.dp.toPx(), pivotY), size = Size(6.dp.toPx(), 13.dp.toPx()))
    }
}

private val CAT_WORDS = listOf("喵~", "快登陆吧~", "一起寻宝吧~")

/** 懒加载合成猫叫：assets/lazy_meow.wav（慢滑音 + 轻颤音 + 弱谐波）。 */
private class LazyMeow(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
        .build()
    private val soundId = context.assets.openFd("lazy_meow.wav").use { fd ->
        pool.load(fd.fileDescriptor, fd.startOffset, fd.length, 1)
    }
    fun play() { if (soundId != 0) pool.play(soundId, 0.6f, 0.6f, 1, 0, 1f) }
    fun release() = pool.release()
}
