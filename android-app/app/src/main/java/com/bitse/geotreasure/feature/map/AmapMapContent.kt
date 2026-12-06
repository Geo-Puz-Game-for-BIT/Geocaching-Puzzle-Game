package com.bitse.geotreasure.feature.map

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import com.bitse.geotreasure.core.map.MapExperienceController
import com.bitse.geotreasure.core.map.MapExperienceState
import com.bitse.geotreasure.core.map.MapDrawingArea
import android.os.Bundle
import android.view.ViewConfiguration
import com.bitse.geotreasure.core.map.BoundedMapView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.amap.api.maps.MapView
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.bitse.geotreasure.core.map.AmapMapAdapter
import com.bitse.geotreasure.core.map.AmapRenderLocationSource
import com.bitse.geotreasure.core.map.CampusArtworkCatalog
import com.bitse.geotreasure.core.model.GeoPoint
import com.bitse.geotreasure.core.model.MapEvent
import com.bitse.geotreasure.core.model.MapRenderState
import kotlin.math.cos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** 单张校正底图解码内存预算（ARGB_8888 估算）：三张合计约 10MB，留足余量 */
private const val ARTWORK_DECODE_BUDGET_BYTES = 16L * 1024 * 1024

@Composable
fun AmapMapContent(
    state: MapRenderState,
    focusRequest: MapFocusRequest?,
    onEvent: (MapEvent) -> Unit,
    modifier: Modifier = Modifier,
    onMarkerScreens: (Map<String, Offset>) -> Unit = {},
    onPlayerScreen: (Offset?) -> Unit = {},
    onFogFrame: (FogGeoFrame) -> Unit = {},
    experience: MapExperienceState? = null,
    cameraController: MapExperienceController? = null,
    clipOutline: List<GeoPoint> = emptyList(),
    onPointer: (Boolean) -> Unit = {},
    onGesture: () -> Unit = {},
    onMapSize: (Int, Int) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember {
        BoundedMapView(context).apply { onCreate(Bundle()) }
    }
    val locationSource = remember { AmapRenderLocationSource() }
    val adapter = remember(mapView, locationSource) { AmapMapAdapter(mapView.map, locationSource) }
    var loaded by remember { mutableStateOf(false) }
    var pendingCamera by remember { mutableStateOf<com.bitse.geotreasure.core.map.CameraIntent?>(null) }
    var appliedCameraId by remember { mutableStateOf<com.bitse.geotreasure.core.map.MapCommandId?>(null) }
    var boundaryScreens by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var playerScreen by remember { mutableStateOf<Offset?>(null) }
    var fogFrame by remember { mutableStateOf<FogGeoFrame?>(null) }
    val latestBoundary by rememberUpdatedState(clipOutline)
    val pointerCallback by rememberUpdatedState(onPointer)
    val gestureCallback by rememberUpdatedState(onGesture)
    DisposableEffect(adapter, cameraController) {
        if(cameraController!=null)adapter.ownCamera(cameraController)
        mapView.handleBoundedTouch={adapter.handleTouch(it,ViewConfiguration.get(context).scaledTouchSlop.toFloat())}
        adapter.onPointer={pointerCallback(it)}
        adapter.onGesture={gestureCallback()}
        mapView.map.setOnMapLoadedListener { loaded=true }
        onDispose { mapView.handleBoundedTouch=null;mapView.map.setOnMapLoadedListener(null) }
    }
    LaunchedEffect(loaded, experience?.camera?.id, experience?.account,experience?.pointerDown,experience?.gesturePaused,experience?.largeCard,experience?.foreground) {
        if(pendingCamera?.id?.accountGeneration!=experience?.account?.generation)pendingCamera=null
        if(experience?.camera!=null)pendingCamera=experience.camera
        if(!loaded)return@LaunchedEffect
        val intent=experience?.camera ?: pendingCamera?.takeIf {appliedCameraId==null}
        if(experience?.pointerDown==true || experience?.gesturePaused==true || experience?.largeCard==true || experience?.foreground==false)adapter.cancelCamera()
        else if(intent!=null && experience!=null && intent.id!=appliedCameraId) {
            adapter.applyCamera(intent,experience.drawingArea)
            appliedCameraId=intent.id
        }
    }

    // P01 迷雾：把地标屏幕坐标与地理锚定帧回传给调用方
    // （FogOverlay 用屏幕坐标开孔、用锚定帧把云场「套在地图上」）
    val latestState by rememberUpdatedState(state)
    fun pushFogScreens() {
        boundaryScreens=latestBoundary.mapNotNull { adapter.screenPoint(it)?.let { p -> Offset(p.first,p.second) } }
        val screens = mutableMapOf<String, Offset>()
        latestState.landmarks.forEach { landmark ->
            adapter.screenPoint(landmark.point)?.let { point ->
                screens[landmark.id] = Offset(point.first, point.second)
            }
        }
        onMarkerScreens(screens)
        // 玩家定位屏幕坐标：与实时揭雾圆共用同一 adapter 投影，缩放/旋转/拖动始终对齐。
        val player = latestState.liveScoutCenter?.let { live ->
            adapter.screenPoint(live)?.let { p -> Offset(p.first, p.second) }
        }
        playerScreen = player
        onPlayerScreen(player)
        // 地理锚定帧：锚点 = 地标包围盒中心；pxPerMeter 用东向 500m 参考点实测投影求出；
        // bearingDegrees = 该东向参考向量的屏幕方向角（地图旋转手势会实时改变它，迷雾随之旋转）
        val anchor = fogAnchorPoint(latestState.landmarks)
        val origin = adapter.screenPoint(anchor) ?: return
        val radLat = Math.toRadians(anchor.latitude)
        val east = GeoPoint(
            latitude = anchor.latitude,
            longitude = anchor.longitude + 500.0 / (111_320.0 * cos(radLat)),
        )
        val eastScreen = adapter.screenPoint(east) ?: return
        val dxEast = eastScreen.first - origin.first
        val dyEast = eastScreen.second - origin.second
        val metersPx = kotlin.math.hypot(dxEast.toDouble(), dyEast.toDouble()) / 500.0
        if (metersPx > 1e-5) {
            val bearingDeg = Math.toDegrees(kotlin.math.atan2(dyEast.toDouble(), dxEast.toDouble())).toFloat()
            val frame = FogGeoFrame(
                Offset(origin.first, origin.second),
                metersPx.toFloat(),
                bearingDegrees = bearingDeg,
                anchorPoint = anchor,
            )
            fogFrame = frame
            onFogFrame(frame)
        }
    }

    LaunchedEffect(adapter) {
        adapter.observeEvents().collect { event ->
            onEvent(event)
            if (event is MapEvent.CameraMoved) pushFogScreens()
        }
    }

    // 地图初始化/首帧布局后 projection 才可用：前几帧轮询兜底
    LaunchedEffect(adapter) {
        repeat(6) { attempt ->
            delay(if (attempt == 0) 500L else 700L)
            pushFogScreens()
        }
    }

    LaunchedEffect(adapter, focusRequest) {
        focusRequest?.let { adapter.focusOn(it.point) }
    }
    LaunchedEffect(clipOutline,loaded) { pushFogScreens() }

    // P01 底图嵌入：三张校正插画按各自经纬度矩形铺在地图上（一次性安装，失败显式提示）
    var artworkError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(adapter, context) {
        val specs = runCatching { CampusArtworkCatalog.load(context) }
            .getOrElse { failure ->
                artworkError = "底图配置不可用：${failure.message ?: "解析失败"}"
                return@LaunchedEffect
            }
        adapter.prepareArtworkBase()
        var installed = 0
        specs.forEach { spec ->
            runCatching {
                val bitmap = withContext(Dispatchers.IO) {
                    check(spec.decodeByteEstimate() <= ARTWORK_DECODE_BUDGET_BYTES) {
                        "${spec.campusId} 解码内存估算 ${spec.decodeByteEstimate() / 1024 / 1024}MB 超出预算"
                    }
                    context.assets.open(spec.assetPath).use { stream ->
                        BitmapFactory.decodeStream(stream)
                    } ?: error("无法解码 ${spec.assetPath}")
                }
                val descriptor = BitmapDescriptorFactory.fromBitmap(bitmap)
                try {
                    adapter.installArtwork(spec, descriptor)
                } catch (failure: Throwable) {
                    // install 失败时 descriptor 仍归调用方释放
                    descriptor.recycle()
                    throw failure
                }
            }.onSuccess {
                installed++
            }.onFailure { failure ->
                if (failure is CancellationException) throw failure
                artworkError = "底图 ${spec.campusId} 加载失败：${failure.message ?: "未知错误"}"
            }
        }
        if (installed == 0) {
            artworkError = artworkError ?: "底图资源未安装"
        }
    }

    DisposableEffect(lifecycleOwner, mapView, adapter) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            adapter.release()
            mapView.onDestroy()
        }
    }

    Box(modifier.fillMaxSize()) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier.fillMaxSize().onSizeChanged { onMapSize(it.width,it.height) },
            update = {
                adapter.render(latestState)
                pushFogScreens()
            },
        )
        if(cameraController!=null) {
            // Decorative boundary mask: exterior is opaque. The live scout opening punches a
            // feathered hole in the SAME screen position as the fog reveal, so walking outside
            // still shows the underlying Amap tiles around the player.
            Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
                // 轮廓点不足时绝不绘制整屏遮罩，否则地图会被浅色铺满（真机「无地图」隐患）。
                if (boundaryScreens.size < 3 || boundaryScreens.size != clipOutline.size) return@Canvas
                val mask=Path().apply {
                    fillType=PathFillType.EvenOdd
                    addRect(Rect(0f,0f,size.width,size.height))
                    moveTo(boundaryScreens[0].x,boundaryScreens[0].y)
                    boundaryScreens.drop(1).forEach {lineTo(it.x,it.y)}
                    close()
                }
                drawPath(mask,Color(0xFFF3F1E9))
                val livePx = playerScreen
                if (livePx != null) {
                    // 与 ContinuousFogLayer 同半径（60m），用同一锚定帧的 pxPerMeter 换算像素。
                    val radiusPx = (fogFrame?.pxPerMeter ?: 1f) * FogMaskParams.TEMP_VIEW_RADIUS_M.toFloat()
                    if (radiusPx > 0f) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(Color.Black, Color.Black.copy(alpha = 0.35f), Color.Transparent),
                                center = livePx, radius = radiusPx,
                            ),
                            radius = radiusPx, center = livePx, blendMode = BlendMode.DstOut,
                        )
                    }
                }
            }
        }
        artworkError?.let { message ->
            // 资源不可用时明确报错，不静默冒充「底图已嵌入」
            Text(
                text = message,
                color = Color.White,
                fontSize = 12.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 96.dp, start = 16.dp, end = 16.dp)
                    .background(Color(0xCC7A2E1C), RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            )
        }
    }
}
