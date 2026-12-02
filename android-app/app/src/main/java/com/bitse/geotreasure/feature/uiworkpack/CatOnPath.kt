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
import androidx.compose.ui.graphics.Brush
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
            val s = w / 1080f                       // 按 cat-scene.svg 的设计宽 1080 等比缩放
            val roadY = 348f * s                    // SVG 中小路上沿
            // 远侧草地（SVG grassFar 渐变）
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFFE4F0C4), Color(0xFFD2E5A8))),
                topLeft = Offset(0f, 300f * s), size = Size(w, 52f * s),
            )
            // 上半留白区补浅底（SVG 背景为白）
            // 小路（SVG roadGrad 渐变，延伸到近侧 462）
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFFDDD9D1), Color(0xFFCFCDC4))),
                topLeft = Offset(0f, roadY), size = Size(w, (462f - 348f) * s),
            )
            // 近侧草坡（SVG：两侧起伏草线，中间露出延续路面）
            val nearGrass = Brush.verticalGradient(listOf(Color(0xFFCBE096), Color(0xFFB9D47E)))
            drawPath(Path().apply {
                moveTo(0f, 470f * s); lineTo(0f, 440f * s)
                quadraticBezierTo(60f * s, 418f * s, 130f * s, 428f * s)
                quadraticBezierTo(210f * s, 410f * s, 300f * s, 426f * s)
                quadraticBezierTo(340f * s, 414f * s, 366f * s, 430f * s)
                lineTo(366f * s, 470f * s); close()
            }, nearGrass)
            drawPath(Path().apply {
                moveTo(690f * s, 470f * s); lineTo(690f * s, 430f * s)
                quadraticBezierTo(740f * s, 412f * s, 820f * s, 424f * s)
                quadraticBezierTo(920f * s, 408f * s, 1010f * s, 426f * s)
                quadraticBezierTo(1050f * s, 418f * s, 1080f * s, 432f * s)
                lineTo(1080f * s, 470f * s); close()
            }, nearGrass)
            // 地面花草（SVG 固定位置）
            drawPlantsVector(this, s)
            // 左侧绿树（SVG 四团叶 + 高光）
            drawTreeVector(this, s)

            // 小猫位置（往复）
            val catX = 280f * s + 520f * s * progress
            val catY = 300f * s + sin(progress * 12f) * 1.5f * s
            drawCat(this, catX, catY, progress)

            // 气泡
            bubble?.let { msg ->
                val style = TextStyle(fontSize = 13.sp, color = OnPrimaryContainer, fontWeight = FontWeight.Medium)
                val measured = textMeasurer.measure(msg, style)
                val bx = catX - measured.size.width / 2f
                val by = catY - 92f * s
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

/** SVG 风格地面花草：草丛 + 五瓣小花，按设计宽 1080 等比绘制。 */
private fun drawPlantsVector(scope: DrawScope, s: Float) {
    scope.apply {
        val tufts = listOf(30f, 56f, 82f, 982f, 958f, 1002f, 90f, 250f, 790f, 960f)
        tufts.forEachIndexed { i, tx ->
            val ty = if (i < 6) 318f * s else 444f * s
            val gx = tx * s
            drawPath(Path().apply {
                moveTo(gx, ty); quadraticBezierTo(gx - 5f * s, ty - 18f * s, gx - 10f * s, ty - 24f * s)
                quadraticBezierTo(gx - 3f * s, ty - 20f * s, gx, ty - 8f * s)
                quadraticBezierTo(gx + 3f * s, ty - 22f * s, gx + 10f * s, ty - 30f * s)
                quadraticBezierTo(gx + 6f * s, ty - 16f * s, gx + 5f * s, ty); close()
            }, Color(0xFF88B95C))
        }
        listOf(
            Triple(120f, 330f, 0xFFFFFFFF), Triple(138f, 334f, 0xFFF6B8C6),
            Triple(966f, 330f, 0xFFFFFFFF), Triple(950f, 333f, 0xFFF6B8C6),
        ).forEach { (fx, fy, color) ->
            val petal = Color(color)
            for (a in 0 until 5) {
                val ang = a * 2f * Math.PI.toFloat() / 5f
                drawCircle(petal, 4f * s, Offset((fx + kotlin.math.cos(ang) * 5f) * s, (fy + sin(ang) * 5f) * s))
            }
            drawCircle(Color(0xFFFFE9A3), 2.8f * s, Offset(fx * s, fy * s))
        }
    }
}

/** SVG 风格左侧绿树：树干 + 分叉枝条 + 四团叶 + 高光。 */
private fun drawTreeVector(scope: DrawScope, s: Float) {
    scope.apply {
        val trunk = Color(0xFF9A6647)
        drawPath(Path().apply {
            moveTo(84f * s, 160f * s); lineTo(94f * s, 160f * s)
            lineTo(96f * s, 312f * s); lineTo(82f * s, 312f * s); close()
        }, trunk)
        listOf(58f to 196f, 124f to 199f, 70f to 226f).forEach { (ex, ey) ->
            drawLine(trunk, Offset(90f * s, (if (ey > 220f) 248f else 228f) * s), Offset(ex * s, ey * s), strokeWidth = 7f * s)
        }
        drawCircle(Color(0xFFA3C469), 47f * s, Offset(90f * s, 118f * s))
        drawCircle(Color(0xFFA3C469), 47f * s, Offset(55f * s, 180f * s))
        drawCircle(Color(0xFFA3C469), 44f * s, Offset(126f * s, 180f * s))
        drawCircle(Color(0xFFA3C469), 63f * s, Offset(90f * s, 162f * s))
        drawCircle(Color(0xFFB4D17E).copy(alpha = 0.55f), 18f * s, Offset(74f * s, 146f * s))
    }
}

/** 小猫：四肢交替摆动、尾巴摇摆、眼睛平时睁开且周期性眨眼。 */
private fun drawCat(scope: DrawScope, x: Float, y: Float, progress: Float) {
    scope.apply {
        val white = Color(0xFFFFF3C4)   // 柔和淡黄（低饱和，贴合浅绿UI）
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
            Color(0xFFEAD9A6),
            Offset(x - 33.dp.toPx(), y - 17.dp.toPx() + tailSwing.dp.toPx()),
            Offset(x - 30.dp.toPx(), y - 18.dp.toPx() + tailSwing.dp.toPx()),
            strokeWidth = 5.dp.toPx(),
        )

        // 四肢：前后交替摆动，画在身体之前
        drawLeg(this, x - 11.dp.toPx(), y + 9.dp.toPx(), legSwing, Color(0xFFF5E7B4))
        drawLeg(this, x - 4.dp.toPx(),  y + 9.dp.toPx(), -legSwing, Color(0xFFF5E7B4))
        drawLeg(this, x + 6.dp.toPx(),  y + 9.dp.toPx(), -legSwing, white)
        drawLeg(this, x + 13.dp.toPx(), y + 9.dp.toPx(), legSwing, white)
        // 爪垫
        listOf(-11f, -4f, 6f, 13f).forEach { dx ->
            drawCircle(Color(0xFFF4C4CD), radius = 1.5.dp.toPx(), center = Offset(x + dx.dp.toPx(), y + 22.dp.toPx()))
        }

        // 身体 + 头
        drawOval(white, topLeft = Offset(x - 18.dp.toPx(), y - 2.dp.toPx()), size = Size(36.dp.toPx(), 23.dp.toPx()))
        drawCircle(Color(0xFFFFF6D2), radius = 11.5.dp.toPx(), center = Offset(x + 16.dp.toPx(), y - 10.dp.toPx()))
        // 耳朵（外白内粉）
        drawPath(Path().apply { moveTo(x + 7.dp.toPx(), y - 18.dp.toPx()); lineTo(x + 12.dp.toPx(), y - 31.dp.toPx()); lineTo(x + 19.dp.toPx(), y - 19.dp.toPx()); close() }, white)
        drawPath(Path().apply { moveTo(x + 20.dp.toPx(), y - 19.dp.toPx()); lineTo(x + 27.dp.toPx(), y - 31.dp.toPx()); lineTo(x + 30.dp.toPx(), y - 16.dp.toPx()); close() }, white)
        val pink = Color(0xFFF2C9BE)   // 柔和橘粉耳内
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
        drawOval(Color(0xFFFFF8DC), topLeft = Offset(x + 7.dp.toPx(), y + 2.dp.toPx()), size = Size(12.dp.toPx(), 8.dp.toPx()))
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
