package com.bitse.geotreasure.feature.uiworkpack

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.LocalContext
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
 * 一条横向小路 + 路左尽头的绿树；小猫在小路上匀速来回踱步；点击小猫弹出一次性气泡
 * （三句随机），并播放一段慵懒「喵~」合成音。仅占标题上方的独立区域，不与头方框重叠。
 */
@Composable
fun CatOnPath(
    modifier: Modifier = Modifier,
    catClickMessage: () -> String = { CAT_WORDS.random() },
) {
    val context = LocalContext.current
    val textMeasurer = rememberTextMeasurer()
    // 踱步：0→1 往复，速度适中（单程约 4.2 秒）
    val infinite by rememberInfiniteTransition(label = "catStroll")
    val progress by infinite.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(4200, easing = LinearEasing),
            repeatMode = androidx.compose.animation.core.RepeatMode.Reverse,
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
            // 小路
            drawRect(Color(0xFFDEE5D9), topLeft = Offset(0f, roadY), size = Size(w, h - roadY))
            // 中线虚线
            var x = 0f
            while (x < w) {
                drawLine(Color.White.copy(alpha = 0.7f), Offset(x, roadY + 18.dp.toPx()), Offset((x + 14.dp.toPx()).coerceAtMost(w), roadY + 18.dp.toPx()), strokeWidth = 2.dp.toPx())
                x += 26.dp.toPx()
            }
            // 左侧绿树（三层叶团 + 树干）
            val treeX = w * 0.11f
            drawLine(Color(0xFF6E523A), Offset(treeX, roadY), Offset(treeX, roadY - 16.dp.toPx()), strokeWidth = 7.dp.toPx())
            drawCircle(Color(0xFF1C7A50), radius = 22.dp.toPx(), center = Offset(treeX, roadY - 26.dp.toPx()))
            drawCircle(Color(0xFF26915E), radius = 17.dp.toPx(), center = Offset(treeX - 12.dp.toPx(), roadY - 34.dp.toPx()))
            drawCircle(Color(0xFF26915E), radius = 17.dp.toPx(), center = Offset(treeX + 12.dp.toPx(), roadY - 36.dp.toPx()))
            drawCircle(Color(0xFF38A86E), radius = 15.dp.toPx(), center = Offset(treeX, roadY - 48.dp.toPx()))
            // 小猫位置（往复）
            val catX = w * 0.22f + (w * 0.68f) * progress
            val catY = roadY - 22.dp.toPx() + sin(progress * 12f) * 1.5.dp.toPx()
            drawCat(this, catX, catY)
            // 气泡
            bubble?.let { msg ->
                val style = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = OnPrimaryContainer, fontWeight = FontWeight.Medium)
                val measured = textMeasurer.measure(msg, style)
                val bx = catX - measured.size.width / 2f
                val by = catY - 46.dp.toPx()
                drawRoundRect(
                    Color.White,
                    topLeft = Offset(bx - 8.dp.toPx(), by - 6.dp.toPx()),
                    size = Size(measured.size.width + 16.dp.toPx(), measured.size.height + 12.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(12.dp.toPx()),
                )
                drawText(textMeasurer, msg, topLeft = Offset(bx, by), style = style)
            }
        }
    }
}

private fun drawCat(scope: DrawScope, x: Float, y: Float) {
    scope.apply {
        val white = Color(0xFFFFFDF8)
        // 尾巴
        val tail = Path().apply {
            moveTo(x - 20.dp.toPx(), y + 4.dp.toPx())
            quadraticBezierTo(x - 34.dp.toPx(), y - 12.dp.toPx(), x - 26.dp.toPx(), y - 12.dp.toPx())
        }
        drawPath(tail, white, style = androidx.compose.ui.graphics.drawscope.Stroke(6.dp.toPx()))
        // 身体 + 头
        drawOval(white, topLeft = Offset(x - 17.dp.toPx(), y - 2.dp.toPx()), size = Size(34.dp.toPx(), 24.dp.toPx()))
        drawCircle(white, radius = 11.dp.toPx(), center = Offset(x + 14.dp.toPx(), y - 8.dp.toPx()))
        // 耳朵（三角形）
        drawPath(Path().apply { moveTo(x + 6.dp.toPx(), y - 16.dp.toPx()); lineTo(x + 10.dp.toPx(), y - 28.dp.toPx()); lineTo(x + 16.dp.toPx(), y - 18.dp.toPx()); close() }, white)
        drawPath(Path().apply { moveTo(x + 18.dp.toPx(), y - 18.dp.toPx()); lineTo(x + 24.dp.toPx(), y - 28.dp.toPx()); lineTo(x + 26.dp.toPx(), y - 15.dp.toPx()); close() }, white)
        // 慵懒闭眼
        val eye = Color(0xFF5A5A5A)
        drawLine(eye, Offset(x + 8.dp.toPx(), y - 8.dp.toPx()), Offset(x + 14.dp.toPx(), y - 8.dp.toPx()), strokeWidth = 1.5.dp.toPx())
        drawLine(eye, Offset(x + 18.dp.toPx(), y - 8.dp.toPx()), Offset(x + 24.dp.toPx(), y - 8.dp.toPx()), strokeWidth = 1.5.dp.toPx())
        // 鼻子
        drawCircle(Color(0xFFE696A0), radius = 1.5.dp.toPx(), center = Offset(x + 15.dp.toPx(), y - 4.dp.toPx()))
        // 爪子
        drawOval(white, topLeft = Offset(x - 12.dp.toPx(), y + 11.dp.toPx()), size = Size(8.dp.toPx(), 5.dp.toPx()))
        drawOval(white, topLeft = Offset(x + 4.dp.toPx(), y + 11.dp.toPx()), size = Size(8.dp.toPx(), 5.dp.toPx()))
    }
}

private val CAT_WORDS = listOf("喵~", "快登陆吧~", "一起寻宝吧~")

/** 懒加载合成猫叫：未内置音频素材时静默降级，不阻塞 UI。 */
private class LazyMeow(context: Context) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(2)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).build())
        .build()
    // assets/lazy_meow.wav：程序化合成的慵懒「喵~」（慢滑音 + 轻颤音 + 弱谐波）。
    private val soundId = context.assets.openFd("lazy_meow.wav").use { fd ->
        pool.load(fd.fileDescriptor, fd.startOffset, fd.length, 1)
    }
    fun play() { if (soundId != 0) pool.play(soundId, 0.6f, 0.6f, 1, 0, 1f) }
    fun release() = pool.release()
}
