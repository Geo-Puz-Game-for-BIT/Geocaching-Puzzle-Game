// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.feature.map

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.bitse.geotreasure.core.location.localOffsetMeters
import com.bitse.geotreasure.core.model.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil

private const val CloudAsset = "fog-cloud-texture.png"
private const val CloudWidthM = 1190f
private const val CloudHeightM = 1100f
private const val MaskPixelsPerMeter = 0.75f
private const val BoundaryFeatherM = 81.7f
private const val FeatherSteps = 24
private const val UnexploredRevealAlpha = 57
private const val ScatteredLightAlpha = 145
private const val ScatteredLightColor = 0xFFAAB880
private const val CloudBackingColor = 0xFF949E87
private const val CloudRedGain = 0.92f
private const val CloudGreenGain = 0.96f
private const val CloudBlueGain = 0.95f
private const val CompletedFeatherM = 26f
private const val ExploredOpeningStrength = 0.42f
private const val LiveOpeningStrength = 0.82f
private const val MarkerCutoutRadiusDp = 38 // 覆盖 36dp 水滴图标全形，边界处不被雾羽化边缘压住

/** Screen position and local map scale at the same geographic anchor. */
internal data class ContinuousFogFrame(
    val anchor: GeoPoint,
    val originScreen: Offset,
    val pixelsPerMeterX: Float,
    val pixelsPerMeterY: Float,
    val bearingDegrees: Float,
)

/** Radius comes from the existing exploration rules, in ground meters. */
internal data class ContinuousFogOpening(val center: GeoPoint, val radiusM: Float)

/** Standalone layer. The caller supplies the existing gameplay state and campus coordinates. */
@Composable
internal fun ContinuousFogLayer(
    frame: ContinuousFogFrame?,
    campusFences: List<List<GeoPoint>>,
    explored: List<ContinuousFogOpening>,
    live: ContinuousFogOpening?,
    completedAreas: List<List<GeoPoint>>,
    modifier: Modifier = Modifier,
    markerCenters: Collection<Offset> = emptyList(),
    schoolCompleted: Boolean = false,
) {
    val assets = LocalContext.current.assets
    val cloud by produceState<Bitmap?>(null, assets) {
        value = withContext(Dispatchers.IO) {
            try {
                assets.open(CloudAsset).use { stream ->
                    BitmapFactory.decodeStream(stream)?.let(::featherCloud)
                }
            } catch (_: java.io.IOException) {
                null
            }
        }
    }
    val anchor = frame?.anchor
    val completionAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (schoolCompleted) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(900), label = "campusCompletionReveal",
    )
    val boundary = remember(anchor, campusFences) {
        anchor?.let { buildBoundary(it, campusFences) }
    }
    val seen = remember(anchor, explored) {
        anchor?.let { origin ->
            explored.mapNotNull { openingBrush(origin, it, ExploredOpeningStrength) }
        }.orEmpty()
    }
    val current = remember(anchor, live) {
        if (anchor != null && live != null) openingBrush(anchor, live, LiveOpeningStrength) else null
    }
    val completed = remember(anchor, boundary, completedAreas) {
        if (anchor != null && boundary != null) buildCompleted(anchor, boundary, completedAreas) else null
    }

    Canvas(modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        drawIntoCanvas { canvas ->
            val target = canvas.nativeCanvas
            // 地理帧未就绪时不要涂满整屏（否则地图被灰绿底覆盖，真机表现为「无地图」）。
            if (frame == null || frame.pixelsPerMeterX <= 0f || frame.pixelsPerMeterY <= 0f) return@drawIntoCanvas
            target.drawColor(CloudBackingColor.toInt())
            val viewport = RectF(0f, 0f, size.width, size.height)
                val transform = groundToScreen(frame)
                val saved = target.save()
                target.concat(transform)
                cloud?.let { drawCloud(target, it) }
                val groundViewport = viewportInGround(transform, viewport)
                if (boundary != null) {
                    drawFogScattering(target, groundViewport, boundary)
                    // 历史探索/打卡揭雾仍严格限制在校界内；实时揭雾单独拆出，允许跨校界连续。
                    drawReveal(target, groundViewport, boundary, RevealContent(seen, completed))
                }
                // 实时揭雾独立于校区遮罩：羽化圆可跨校界，校外临时可见、走过后由云场重新覆盖。
                current?.let { drawLiveReveal(target, it) }
                // AI辅助：只清除校园多边形内的雾，外围遮罩保持。
                if (schoolCompleted && completionAlpha > 0f && boundary != null) {
                    target.drawPath(boundary.path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = android.graphics.Color.BLACK
                        alpha = (completionAlpha * 255).toInt().coerceIn(0, 255)
                        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
                    })
                }
            target.restoreToCount(saved)
            if (markerCenters.isNotEmpty()) {
                // 不限制校界：边界处地标两侧都可能有雾，开孔需跨校界才能让图标完整透出。
                drawMarkerCutouts(target, markerCenters, MarkerCutoutRadiusDp.dp.toPx())
            }
        }
    }
}

private data class Boundary(val path: Path, val mask: Bitmap, val bounds: RectF)
private data class OpeningBrush(val center: Offset, val radius: Float, val gradient: Shader)
private data class RevealContent(
    val explored: List<OpeningBrush>,
    val completed: Bitmap?,
)

private fun groundPoint(anchor: GeoPoint, point: GeoPoint): Offset {
    val offset = localOffsetMeters(anchor, point)
    return Offset(offset.eastMeters.toFloat(), -offset.northMeters.toFloat())
}

private fun groundPath(anchor: GeoPoint, polygons: List<List<GeoPoint>>): Path? {
    val path = Path()
    polygons.filter { it.size >= 3 }.forEach { polygon ->
        val first = groundPoint(anchor, polygon.first())
        val zone = Path()
        zone.moveTo(first.x, first.y)
        polygon.drop(1).forEach {
            val vertex = groundPoint(anchor, it)
            zone.lineTo(vertex.x, vertex.y)
        }
        zone.close()
        path.op(zone, Path.Op.UNION)
    }
    return path.takeUnless { it.isEmpty }
}

private fun buildBoundary(anchor: GeoPoint, fences: List<List<GeoPoint>>): Boundary? {
    val path = groundPath(anchor, fences) ?: return null
    val bounds = RectF()
    path.computeBounds(bounds, true)
    if (bounds.isEmpty) return null
    val width = ceil(bounds.width() * MaskPixelsPerMeter).toInt().coerceIn(1, 4096)
    val height = ceil(bounds.height() * MaskPixelsPerMeter).toInt().coerceIn(1, 4096)
    val mask = Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8)
    val canvas = AndroidCanvas(mask)
    canvas.scale(width / bounds.width(), height / bounds.height())
    canvas.translate(-bounds.left, -bounds.top)

    canvas.clipPath(path)
    canvas.drawColor(AndroidColor.BLACK)
    val contour = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.BLACK
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC)
    }
    // The inside half of each stroke approximates smoothstep of distance to the fence.
    // At the actual fence both transmission and its slope tend to zero.
    for (step in FeatherSteps downTo 1) {
        val outerDistance = step.toFloat() / FeatherSteps
        val midpoint = (step - 0.5f) / FeatherSteps
        contour.strokeWidth = BoundaryFeatherM * 2f * outerDistance
        contour.alpha = (255f * midpoint * midpoint * (3f - 2f * midpoint)).toInt()
        canvas.drawPath(path, contour)
    }
    return Boundary(path, mask, bounds)
}

private fun buildCompleted(anchor: GeoPoint, boundary: Boundary, areas: List<List<GeoPoint>>): Bitmap? {
    val path = groundPath(anchor, areas) ?: return null
    val mask = Bitmap.createBitmap(boundary.mask.width, boundary.mask.height, Bitmap.Config.ALPHA_8)
    val canvas = AndroidCanvas(mask)
    canvas.scale(mask.width / boundary.bounds.width(), mask.height / boundary.bounds.height())
    canvas.translate(-boundary.bounds.left, -boundary.bounds.top)
    canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.BLACK
        maskFilter = BlurMaskFilter(CompletedFeatherM, BlurMaskFilter.Blur.NORMAL)
    })
    return mask
}

private fun openingBrush(anchor: GeoPoint, opening: ContinuousFogOpening, strength: Float): OpeningBrush? {
    if (!opening.radiusM.isFinite() || opening.radiusM <= 0f) return null
    val center = groundPoint(anchor, opening.center)
    val radius = opening.radiusM
    return OpeningBrush(center, radius, RadialGradient(
        center.x, center.y, radius,
        intArrayOf((255 * strength).toInt() shl 24, (255 * strength * 0.30f).toInt() shl 24, AndroidColor.TRANSPARENT),
        floatArrayOf(0f, 0.45f, 1f),
        Shader.TileMode.CLAMP,
    ))
}

private fun featherCloud(cloud: Bitmap): Bitmap {
    val softened = Bitmap.createBitmap(cloud.width, cloud.height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(softened)
    val bounds = RectF(0f, 0f, cloud.width.toFloat(), cloud.height.toFloat())
    val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        colorFilter = ColorMatrixColorFilter(floatArrayOf(
            CloudRedGain, 0f, 0f, 0f, 0f,
            0f, CloudGreenGain, 0f, 0f, 0f,
            0f, 0f, CloudBlueGain, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ))
    }
    canvas.drawBitmap(cloud, null, bounds, paint)
    paint.colorFilter = null
    paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    // Feather the sheet into the broad cloud field, independently of the campus mask.
    canvas.drawRect(bounds, paint.apply {
        shader = marginGradient(bounds.left, bounds.right, 0f, 0f, 0.09f)
    })
    canvas.drawRect(bounds, paint.apply {
        shader = marginGradient(0f, 0f, bounds.top, bounds.bottom, 0.12f)
    })
    return softened
}

private fun drawCloud(canvas: AndroidCanvas, cloud: Bitmap) {
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    // Extend the same cloud field for the three-campus overview without mirrored seams.
    canvas.drawBitmap(cloud, null, RectF(-1910f, -1160f, 1440f, 1440f), paint)
    canvas.drawBitmap(
        cloud, null,
        RectF(-CloudWidthM / 2, -CloudHeightM / 2, CloudWidthM / 2, CloudHeightM / 2),
        paint,
    )
}

private fun marginGradient(x0: Float, x1: Float, y0: Float, y1: Float, margin: Float) =
    LinearGradient(
        x0, y0, x1, y1,
        intArrayOf(0, AndroidColor.BLACK, AndroidColor.BLACK, 0),
        floatArrayOf(0f, margin, 1f - margin, 1f),
        Shader.TileMode.CLAMP,
    )

private fun groundToScreen(frame: ContinuousFogFrame) = Matrix().apply {
    setTranslate(frame.originScreen.x, frame.originScreen.y)
    preRotate(frame.bearingDegrees)
    preScale(frame.pixelsPerMeterX, frame.pixelsPerMeterY)
}

private fun viewportInGround(transform: Matrix, viewport: RectF): RectF {
    val inverse = Matrix()
    transform.invert(inverse)
    return RectF(viewport).also { inverse.mapRect(it) }
}

private fun drawMarkerCutouts(
    canvas: AndroidCanvas,
    markers: Collection<Offset>,
    radius: Float,
) {
    val state = canvas.save()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }
    markers.forEach { position ->
        paint.shader = RadialGradient(
            position.x, position.y, radius,
            intArrayOf(AndroidColor.BLACK, AndroidColor.BLACK, AndroidColor.TRANSPARENT),
            floatArrayOf(0f, 0.8f, 1f),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(position.x, position.y, radius, paint)
    }
    canvas.restoreToCount(state)
}

private fun drawFogScattering(canvas: AndroidCanvas, viewport: RectF, boundary: Boundary) {
    if (!RectF.intersects(viewport, boundary.bounds)) return
    val saved = canvas.save()
    canvas.clipPath(boundary.path)
    // The same inward feather softens the cloud shadows as the underlying map comes through.
    val light = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        alpha = ScatteredLightAlpha
        colorFilter = PorterDuffColorFilter(ScatteredLightColor.toInt(), PorterDuff.Mode.SRC_IN)
    }
    canvas.drawBitmap(boundary.mask, null, boundary.bounds, light)
    canvas.restoreToCount(saved)
}

private fun drawReveal(canvas: AndroidCanvas, viewport: RectF, boundary: Boundary, reveals: RevealContent) {
    if (!viewport.intersect(boundary.bounds)) return
    val saved = canvas.save()
    // Hard protection for the real exterior. Every visible gradient is on the inside.
    canvas.clipPath(boundary.path)
    val removeFog = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    val layer = canvas.saveLayer(viewport, removeFog)
    val brush = Paint(Paint.ANTI_ALIAS_FLAG).apply { alpha = UnexploredRevealAlpha }
    canvas.drawRect(viewport, brush)
    brush.alpha = 255
    reveals.completed?.let { canvas.drawBitmap(it, null, boundary.bounds, brush) }
    reveals.explored.forEach { drawOpening(canvas, it, brush) }
    brush.shader = null
    brush.isFilterBitmap = true
    brush.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    canvas.drawBitmap(boundary.mask, null, boundary.bounds, brush)
    canvas.restoreToCount(layer)
    canvas.restoreToCount(saved)
}

private fun drawLiveReveal(canvas: AndroidCanvas, live: OpeningBrush) {
    // 与校界内揭雾相同的 DST_OUT 羽化圆，但不 clipPath(boundary.path)：
    // 定位点走出校区后，圆仍随人移动并透出底图；离开后云场自然重新覆盖，历史规则不变。
    val erase = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        shader = live.gradient
    }
    canvas.drawCircle(live.center.x, live.center.y, live.radius, erase)
}

private fun drawOpening(canvas: AndroidCanvas, opening: OpeningBrush, brush: Paint) {
    brush.shader = opening.gradient
    canvas.drawCircle(opening.center.x, opening.center.y, opening.radius, brush)
}
