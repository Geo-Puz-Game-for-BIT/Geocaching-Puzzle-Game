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
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitse.geotreasure.core.ui.theme.OnPrimaryContainer
import kotlin.math.abs
import kotlin.math.sin

/**
 * 登录/注册页场景：SVG 矢量风格背景 + 原地持续跳动的绿色小青蛙
 * （设计参考 `design/preview/login-cat.html` 的 p5.js 实现）。
 * 点击青蛙弹出三句随机气泡（呱~ / 快登录吧~ / 一起寻宝吧~）并播放轻快「呱」声。
 * 只占标题上方独立区域，不与头方框重叠。零新增依赖。
 */
@Composable
fun FrogOnPath(
    modifier: Modifier = Modifier,
    frogClickMessage: () -> String = { FROG_WORDS.random() },
) {
    val context = LocalContext.current
    val textMeasurer = rememberTextMeasurer()
    val infinite = rememberInfiniteTransition(label = "frogHop")
    val hopProgress by infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "frogHopProgress",
    )
    var bubble by remember { mutableStateOf<String?>(null) }
    var bubbleUntil by remember { mutableStateOf(0L) }

    LaunchedEffect(bubble) {
        if (bubble != null) {
            kotlinx.coroutines.delay(1600)
            bubble = null
        }
    }
    val sound = remember { LazyRibbit(context) }
    // 原参考图抠图（assets/frog_ref.png）：异步加载，失败则回退到手绘青蛙
    val frogImage by produceState<ImageBitmap?>(initialValue = null, context) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                android.graphics.BitmapFactory.decodeStream(context.assets.open("frog_ref.png"))?.asImageBitmap()
            }.getOrNull()
        }
    }

    // 青蛙当前位置（原地，y 随跳跃起伏）
    val hop = abs(sin(hopProgress * Math.PI.toFloat())) * 16f

    Box(modifier = modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.TopCenter) {
        Canvas(
            modifier = Modifier.fillMaxWidth().height(150.dp).clickable {
                val now = System.currentTimeMillis()
                if (now - bubbleUntil > 300) {
                    bubble = frogClickMessage()
                    bubbleUntil = now
                    sound.play()
                }
            },
        ) {
            val w = size.width
            val h = size.height
            val s = w / 1080f
            val roadY = 348f * s

            // 远侧草地渐变
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFFE4F0C4), Color(0xFFD2E5A8))),
                topLeft = Offset(0f, 300f * s), size = Size(w, 52f * s),
            )
            // 小路渐变
            drawRect(
                Brush.verticalGradient(listOf(Color(0xFFDDD9D1), Color(0xFFCFCDC4))),
                topLeft = Offset(0f, roadY), size = Size(w, (462f - 348f) * s),
            )
            // 近侧草坡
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

            drawPlantsVector(this, s)
            drawTreeVector(this, s)

            // 青蛙（原地跳）
            val frogX = w * 0.5f
            val frogY = h * 0.79f - hop * s
            if (frogImage != null) {
                // 原图 986x582 → 显示宽约 168dp 等比高
                val fw = 168f * s / (w / 1080f)
                val fh = fw * 582f / 986f
                drawImage(
                    image = frogImage!!,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(frogImage!!.width, frogImage!!.height),
                    dstOffset = IntOffset((frogX - fw / 2f).toInt(), (frogY - fh + 10f * s).toInt()),
                    dstSize = IntSize(fw.toInt(), fh.toInt()),
                )
            } else {
                drawFrog(this, frogX, frogY, s, 1f - hop * 0.012f)
            }

            bubble?.let { msg ->
                val style = TextStyle(fontSize = 13.sp, color = OnPrimaryContainer, fontWeight = FontWeight.Medium)
                val measured = textMeasurer.measure(msg, style)
                val bx = frogX - measured.size.width / 2f
                val by = frogY - 70f * s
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
        listOf(Triple(120f, 330f, 0xFFFFFFFF), Triple(138f, 334f, 0xFFF6B8C6),
            Triple(966f, 330f, 0xFFFFFFFF), Triple(950f, 333f, 0xFFF6B8C6)).forEach { (fx, fy, color) ->
            val petal = Color(color)
            for (a in 0 until 5) {
                val ang = a * 2f * Math.PI.toFloat() / 5f
                drawCircle(petal, 4f * s, Offset((fx + kotlin.math.cos(ang) * 5f) * s, (fy + sin(ang) * 5f) * s))
            }
            drawCircle(Color(0xFFFFE9A3), 2.8f * s, Offset(fx * s, fy * s))
        }
    }
}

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

/** 绿色小青蛙（深绿描边 + 浅绿肚 + 鼓眼 + 脚趾 + 粉色涟漪）。 */
private fun drawFrog(scope: DrawScope, x: Float, y: Float, s: Float, squash: Float) {
    scope.apply {
        val u = 0.85f * s                     // 单位缩放：青蛙设计尺寸约 100×70
        val G = Color(0xFF7FBF4A)
        val GD = Color(0xFF5E9E38)
        val GL = Color(0xFFCDE8A0)
        val LINE = Color(0xFF2F5A28)
        // 粉色涟漪
        drawOval(Color(0xFFF0BEC8).copy(alpha = 0.5f),
            topLeft = Offset(x - 46f * u, y + 12f * u), size = Size(92f * u, 12f * u))
        // 后腿蹲坐
        drawOval(GD, topLeft = Offset(x + 13f * u, y - 6f * u), size = Size(34f * u, 24f * u))
        drawOval(G, topLeft = Offset(x + 27f * u, y + 10f * u), size = Size(22f * u, 8f * u))
        // 前腿 + 脚趾
        listOf(-14f, 6f).forEach { dx ->
            drawRect(GD, topLeft = Offset(x + (dx - 2f) * u, y - 4f * u), size = Size(6f * u, 18f * u))
            drawOval(G, topLeft = Offset(x + (dx - 8f) * u, y + 12f * u), size = Size(16f * u, 6f * u))
        }
        for (i in -2..2) {
            drawLine(LINE, Offset(x + i * 5f * u, y + 16f * u), Offset(x + i * 6f * u + 2f * u, y + 22f * u), strokeWidth = 1f * u)
        }
        // 身体（背绿 + 浅绿腹）
        drawOval(G, topLeft = Offset(x - 32f * u, (y - 25f * u) * squash), size = Size(64f * u, 46f * u * squash))
        drawOval(GL, topLeft = Offset(x - 26f * u, y - 8f * u), size = Size(44f * u, 28f * u * squash))
        // 头
        drawOval(G, topLeft = Offset(x - 37f * u, (y - 39f * u) * squash), size = Size(54f * u, 38f * u * squash))
        // 嘴角线
        drawLine(LINE, Offset(x - 36f * u, y - 14f * u), Offset(x + 8f * u, y - 13f * u), strokeWidth = 1.2f * u)
        // 鼓眼 + 黑珠 + 白高光
        listOf(-24f to -36f, 2f to -38f).forEach { (ex, ey) ->
            drawCircle(G, 10f * u, Offset(x + ex * u, (y + ey * u) * squash))
            drawCircle(Color(0xFF3C3228), 6f * u, Offset(x + ex * u, (y + ey * u) * squash))
            drawCircle(Color.White, 2.5f * u, Offset(x + (ex + 2f) * u, (y + ey - 3f) * u * squash))
        }
        // 鼻孔 + 腮红
        drawCircle(LINE, 1.2f * u, Offset(x - 16f * u, y - 26f * u))
        drawOval(Color(0xFFF0B4B4).copy(alpha = 0.35f),
            topLeft = Offset(x - 35f * u, y - 25f * u), size = Size(10f * u, 6f * u))
    }
}

private val FROG_WORDS = listOf("呱~", "快登录吧~", "一起寻宝吧~")

/** 轻快「呱」声（程序化合成低频短滑音，assets 缺失时静默降级）。 */
private class LazyRibbit(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
        .build()
    private val soundId = runCatching {
        context.assets.openFd("frog_ribbit.wav").use { fd -> pool.load(fd.fileDescriptor, fd.startOffset, fd.length, 1) }
    }.getOrDefault(0)
    fun play() { if (soundId != 0) pool.play(soundId, 0.6f, 0.6f, 1, 0, 1f) }
    fun release() = pool.release()
}
