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
 * 登录/注册页场景：设计资产 `design/preview/cat-scene.svg` 的 Compose 等价绘制。
 *
 * 纯 Compose Path 重现 SVG 矢量场景（左侧带枝条绿树、横向小路、地面花草、左右半透明
 * 残影与蓝色双向箭头），零新增依赖；主猫在小路上来回踱步，四肢交替摆动、尾巴摇摆、
 * 眼睛平时睁开且周期性眨眼。点击小猫弹出一次性气泡（三句随机）并播放慵懒「喵~」。
 * 只占标题上方独立区域，不与头方框重叠。
 */
@Composable
fun CatOnPath(
    modifier: Modifier = Modifier,
    catClickMessage: () -> String = { CAT_WORDS.random() },
) {
    val context = LocalContext.current
    val textMeasurer = rememberTextMeasurer()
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
                val now = System.currentTimeMillis()
                if (now - bubbleUntil > 300) {
                    bubble = catClickMessage()
                    bubbleUntil = now
                    sound.play()
                }
            },
        ) {
            val w = size.width
            val s = w / 1080f                       // SVG 设计宽 1080 → 等比缩放
            val roadTop = 348f * s
            val roadBottom = 462f * s

            // 远侧草地
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFFE4F0C4), Color(0xFFD2E5A8))),
                topLeft = Offset(0f, 300f * s), size = Size(w, 52f * s),
            )
            // 小路
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFFDDD9D1), Color(0xFFCFCDC4))),
                topLeft = Offset(0f, roadTop), size = Size(w, roadBottom - roadTop),
            )
            // 近侧草坡（两侧，中间露路面）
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

            drawTree(this, s)
            drawArrows(this, s)
            drawPlants(this, s)

            // 左右残影猫（静态，与 SVG 一致）
            drawCat(this, 280f * s, 300f * s, s, 0.5f, ghost = true, flip = false)
            drawCat(this, 800f * s, 300f * s, s, 0.5f, ghost = true, flip = true)

            // 主猫阴影
            drawOval(
                Color(0xFF5A5A50).copy(alpha = 0.16f),
                topLeft = Offset((536f - 158f) * s, (404f - 9f) * s),
                size = Size(316f * s, 18f * s),
            )
            // 主猫（走动）
            val catX = 530f * s + (progress - 0.5f) * 480f * s
            val catY = 300f * s + sin(progress * 12f) * 1.5f * s
            drawCat(this, catX, catY, s, progress)

            // 点击气泡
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

/** 左侧绿树（树干 + 分叉枝条 + 四团叶 + 高光）。 */
private fun drawTree(scope: DrawScope, s: Float) {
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

/** 蓝色双向箭头。 */
private fun drawArrows(scope: DrawScope, s: Float) {
    scope.apply {
        val arrow = Color(0xFF82BCE8)
        val ay = 314f * s
        listOf(372f to 202f to -1f, 706f to 876f to 1f).forEach { (pair, sign) ->
            val (start, end) = pair
            drawLine(arrow, Offset(start * s, ay), Offset(end * s, ay), strokeWidth = 11f * s)
            drawLine(arrow, Offset(end * s, ay), Offset((end + 26f * sign) * s, ay - 18f * s), strokeWidth = 11f * s)
            drawLine(arrow, Offset(end * s, ay), Offset((end + 26f * sign) * s, ay + 18f * s), strokeWidth = 11f * s)
        }
    }
}

/** 地面花草（固定位置，不闪烁）。 */
private fun drawPlants(scope: DrawScope, s: Float) {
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
        listOf(120f to 330f to Color(0xFFFFFFFF), 138f to 334f to Color(0xFFF6B8C6),
               966f to 330f to Color(0xFFFFFFFF), 950f to 333f to Color(0xFFF6B8C6)).forEach { (pair, color) ->
            val (fx, fy) = pair
            for (a in 0 until 5) {
                val ang = a * 2f * Math.PI.toFloat() / 5f
                drawCircle(color, 4f * s, Offset((fx + kotlin.math.cos(ang) * 5f) * s, (fy + sin(ang) * 5f) * s))
            }
            drawCircle(Color(0xFFFFE9A3), 2.8f * s, Offset(fx * s, fy * s))
        }
    }
}

/**
 * 小猫（设计稿 catShape 的 Compose 等价）。
 * [cx],[cy] 为身体中心（像素）；[ghost] 半透明残影；[flip] 左右镜像。
 */
private fun drawCat(
    scope: DrawScope,
    cx: Float,
    cy: Float,
    s: Float,
    progress: Float,
    ghost: Boolean = false,
    flip: Boolean = false,
) {
    scope.apply {
        // 设计稿基准：身体中心 (530,300)，坐标转换到目标位置
        fun X(v: Float) = cx + (v - 530f) * s * (if (flip) -1f else 1f)
        fun Y(v: Float) = cy + (v - 300f) * s
        val body = if (ghost) Color(0xFFFDFDF8).copy(alpha = 0.26f) else Color(0xFFFFFDF8)
        val outline = if (ghost) Color(0xFFCFCFC9).copy(alpha = 0.18f) else Color(0xFF8C8C84)
        val lightBody = if (ghost) body else Color(0xFFF1F0EA)
        val pink = if (ghost) body else Color(0xFFF4C2CD)
        val eye = if (ghost) outline else Color(0xFF4A4A46)
        val blinking = !ghost && System.currentTimeMillis() % 3400L < 170L
        val legSwing = sin(progress * 24f) * 3f
        val tailSwing = sin(progress * 20f + 1f) * 9f

        // 尾巴（双线轮廓）
        val tail = Path().apply {
            moveTo(X(452f), Y(308f))
            cubicTo(X(430f), Y(296f), X(410f), Y(272f), X(404f), Y(246f))
            cubicTo(X(400f), Y(228f), X(408f), Y(216f), X(419f), Y(216f))
            cubicTo(X(430f), Y(216f), X(434f), Y(227f), X(430f), Y(240f))
            cubicTo(X(424f), Y(262f), X(440f), Y(282f), X(462f), Y(292f))
        }
        drawPath(tail, outline, style = Stroke(16f * s))
        drawPath(tail, body, style = Stroke(12.5f * s))

        // 远侧后腿
        drawPath(Path().apply {
            moveTo(X(474f), Y(338f)); lineTo(X(450f), Y(390f)); lineTo(X(456f), Y(401f))
            lineTo(X(474f), Y(401f)); lineTo(X(483f), Y(364f)); close()
        }, lightBody)
        // 身体
        drawPath(Path().apply {
            moveTo(X(428f), Y(300f))
            cubicTo(X(434f), Y(276f), X(462f), Y(258f), X(504f), Y(254f))
            cubicTo(X(550f), Y(250f), X(590f), Y(260f), X(610f), Y(278f))
            cubicTo(X(620f), Y(287f), X(625f), Y(299f), X(620f), Y(313f))
            cubicTo(X(614f), Y(328f), X(596f), Y(340f), X(562f), Y(344f))
            cubicTo(X(522f), Y(349f), X(478f), Y(342f), X(452f), Y(330f))
            cubicTo(X(438f), Y(323f), X(429f), Y(312f), X(428f), Y(300f)); close()
        }, body, style = Stroke(2.2f * s))

        // 四肢摆动
        fun leg(ox: Float, oy: Float, deg: Float, color: Color) {
            rotate(deg, pivot = Offset(X(ox), Y(oy))) {
                drawRect(color, topLeft = Offset(X(ox) - 3f * s, Y(oy)), size = Size(6f * s, 13f * s))
            }
        }
        leg(484f, 334f, legSwing, body)
        leg(596f, 318f, -legSwing, body)
        leg(474f, 338f, -legSwing, lightBody)
        leg(586f, 320f, legSwing, lightBody)

        // 头
        drawCircle(body, 30f * s, Offset(X(641f), Y(271f)), style = Stroke(2.2f * s))
        // 耳朵
        drawPath(Path().apply {
            moveTo(X(619f), Y(251f)); lineTo(X(614f), Y(224f)); lineTo(X(637f), Y(245f)); close()
        }, body, style = Stroke(2.1f * s))
        drawPath(Path().apply {
            moveTo(X(648f), Y(244f)); lineTo(X(663f), Y(222f)); lineTo(X(669f), Y(252f)); close()
        }, body, style = Stroke(2.1f * s))
        drawPath(Path().apply {
            moveTo(X(622f), Y(248f)); lineTo(X(619f), Y(234f)); lineTo(X(631f), Y(246f)); close()
        }, pink)
        drawPath(Path().apply {
            moveTo(X(651f), Y(246f)); lineTo(X(662f), Y(232f)); lineTo(X(665f), Y(250f)); close()
        }, pink)

        // 眼睛
        if (!ghost && blinking) {
            drawLine(eye, Offset(X(646f), Y(269f)), Offset(X(658f), Y(269f)), strokeWidth = 1.6f * s)
            drawLine(eye, Offset(X(663f), Y(269f)), Offset(X(675f), Y(269f)), strokeWidth = 1.6f * s)
        } else if (!ghost) {
            drawCircle(eye, 3.4f * s, Offset(X(652f), Y(269f)))
            drawCircle(Color.White, 1.1f * s, Offset(X(653.2f), Y(267.8f)))
        }

        // 鼻子 + 嘴 + 胡须
        drawCircle(pink, 2.1f * s, Offset(X(669f), Y(280f)))
        if (!ghost) {
            drawLine(Color(0xFF9C7B79), Offset(X(669f), Y(282f)), Offset(X(669f), Y(286f)), strokeWidth = 1.2f * s)
            listOf(279f, 283f).forEach { yy ->
                drawLine(Color(0xFFBEBEB8), Offset(X(660f), Y(yy)), Offset(X(636f), Y(yy - 5f)), strokeWidth = 1f * s)
                drawLine(Color(0xFFBEBEB8), Offset(X(678f), Y(yy)), Offset(X(702f), Y(yy - 5f)), strokeWidth = 1f * s)
            }
        }
        // 胸口浅绒
        drawOval(Color(0xFFFFFFFF).copy(alpha = if (ghost) 0.26f else 0.85f),
            topLeft = Offset(X(609f), Y(293f)), size = Size(22f * s, 14f * s))
    }
}

private val CAT_WORDS = listOf("喵~", "快登陆吧~", "一起寻宝吧~")

/** 懒加载慵懒猫叫：assets/lazy_meow.wav（慢滑音 + 轻颤音 + 弱谐波）。 */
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
