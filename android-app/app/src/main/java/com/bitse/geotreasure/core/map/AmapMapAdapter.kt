package com.bitse.geotreasure.core.map

import android.graphics.Color
import android.animation.ValueAnimator
import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.graphics.Point
import android.view.MotionEvent
import android.view.animation.DecelerateInterpolator
import com.amap.api.maps.model.CameraPosition
import com.amap.api.maps.AMap
import com.amap.api.maps.CameraUpdateFactory
import com.amap.api.maps.model.BitmapDescriptor
import com.amap.api.maps.model.BitmapDescriptorFactory
import com.amap.api.maps.model.Circle
import com.amap.api.maps.model.CircleOptions
import com.amap.api.maps.model.LatLng
import com.amap.api.maps.model.Marker
import com.amap.api.maps.model.MarkerOptions
import com.amap.api.maps.model.MyLocationStyle
import com.amap.api.maps.model.Polygon
import com.amap.api.maps.model.PolygonOptions
import com.bitse.geotreasure.core.location.offsetPoint
import com.bitse.geotreasure.core.model.CircularCheckInArea
import com.bitse.geotreasure.core.model.FogOfWarRules
import com.bitse.geotreasure.core.model.GeoPoint
import com.bitse.geotreasure.core.model.Landmark
import com.bitse.geotreasure.core.model.LocationSample
import com.bitse.geotreasure.core.model.MapEvent
import com.bitse.geotreasure.core.model.MapRenderState
import com.bitse.geotreasure.core.model.PolygonCheckInArea
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

internal class AmapMapAdapter(
    private val map: AMap,
    private val locationSource: AmapRenderLocationSource,
) : MapAdapter {
    private val events = MutableSharedFlow<MapEvent>(extraBufferCapacity = 8)
    private val artworkOverlay = CampusArtworkOverlay(map)
    private var artworkBasePrepared = false
    private val landmarkOverlays = mutableMapOf<String, LandmarkOverlay>()
    // P01 地标水滴（对齐原型 dropPin）：绿底白勾（已打卡）/ 绿底白问号（未打卡），锚点=水滴尖端
    private val pinSizePx = LandmarkPinBitmaps.pinSizePx()
    private val donePinIcon by lazy { BitmapDescriptorFactory.fromBitmap(LandmarkPinBitmaps.create(isDone = true, widthPx = pinSizePx)) }
    private val todoPinIcon by lazy { BitmapDescriptorFactory.fromBitmap(LandmarkPinBitmaps.create(isDone = false, widthPx = pinSizePx)) }
    private var cameraInitialized = false
    private var cameraFocusedOnUser = false
    private var renderedLocation: LocationSample? = null
    private var renderedLiveScoutCenter: GeoPoint? = null
    private var renderedDebugShowScoutRange = false
    private var scoutCircle: Circle? = null
    private var debugDraggableLandmarkId: String? = null
    private var selectedLandmarkId: String? = null
    private var ownedCamera = false
    private var cameraAnimator: ValueAnimator? = null
    private var frameIntent: CameraIntent? = null
    private var frameZoom = 16f
    private var gestureZoomFloor = 16f
    private var controller: MapExperienceController? = null
    private var downX = 0f
    private var downY = 0f
    private var gesturing = false
    private var lastX = 0f
    private var lastY = 0f
    private var lastSpan: Double? = null
    private var anchorX = 0
    private var anchorY = 0
    var onPointer: (Boolean) -> Unit = {}
    var onGesture: () -> Unit = {}

    fun ownCamera(controller: MapExperienceController) {
        this.controller = controller
        ownedCamera = true
        map.uiSettings.isRotateGesturesEnabled = false
        map.uiSettings.isTiltGesturesEnabled = false
        // Native scroll/pinch/fling must not move first and be corrected afterwards.
        map.uiSettings.isScrollGesturesEnabled = false
        map.uiSettings.isZoomGesturesEnabled = false
        map.setOnMapTouchListener(null)
    }

    /** Called from BoundedMapView BEFORE native dispatch. Returns true only for actual gestures. */
    fun handleTouch(event: MotionEvent, touchSlopPx: Float): Boolean {
        if (!ownedCamera) return false
        fun span() = if(event.pointerCount>=2) kotlin.math.hypot(
            (event.getX(1)-event.getX(0)).toDouble(),(event.getY(1)-event.getY(0)).toDouble()) else null
        when(event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX=event.x; downY=event.y;lastX=event.x;lastY=event.y;lastSpan=null;gesturing=false
                cancelCamera();onPointer(true)
                return false
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if(!gesturing){gesturing=true;onGesture()}
                lastSpan=span();lastX=event.x;lastY=event.y
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if(!gesturing && kotlin.math.hypot(event.x-downX,event.y-downY)>touchSlopPx){gesturing=true;onGesture()}
                if(!gesturing)return false
                val intent=frameIntent
                if(intent!=null) {
                    val position=map.cameraPosition
                    val currentSpan=span()
                    val zoom=if(currentSpan!=null && lastSpan!=null)MapCameraScale.pinchZoom(position.zoom,currentSpan,lastSpan!!,gestureZoomFloor) else position.zoom
                    // Query the actual projected target, rather than assuming cameraPosition.target
                    // always projects to the custom UI anchor on every SDK/device.
                    val targetScreen=map.projection.toScreenLocation(position.target)
                    val target=if(event.pointerCount==1)map.projection.fromScreenLocation(Point(
                        (targetScreen.x-(event.x-lastX)).toInt(),(targetScreen.y-(event.y-lastY)).toInt())) else position.target
                    val browse=intent.copy(mode=CampusMapViewMode.CAMPUS_OVERVIEW)
                    val proposed=GeoPoint(target.latitude,target.longitude)
                    val envelope=MapCameraScale.browseCenter(browse,proposed,frameZoom,zoom)
                    val center=controller?.constrainFrame(browse,envelope) ?: envelope
                    // Only the constrained target is ever submitted. No native momentum or rebound.
                    map.moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition(LatLng(center.latitude,center.longitude),zoom,0f,0f)))
                    lastSpan=currentSpan
                }
                lastX=event.x;lastY=event.y
                return true
            }
            MotionEvent.ACTION_POINTER_UP -> {
                val remaining=if(event.actionIndex==0)1 else 0
                lastX=event.getX(remaining);lastY=event.getY(remaining);lastSpan=null
                return gesturing
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasGesture=gesturing
                lastSpan=null;onPointer(false)
                return wasGesture
            }
        }
        return gesturing
    }

    fun cancelCamera() { cameraAnimator?.cancel(); map.stopAnimation() }

    fun applyCamera(intent: CameraIntent, area: MapDrawingArea) {
        cancelCamera()
        frameIntent=intent
        anchorX=(area.widthPx*intent.anchorX).toInt();anchorY=(area.heightPx*intent.anchorY).toInt()
        map.setPointToCenter(anchorX,anchorY)
        // Use the SDK's actual screen projection: Android map tiles scale with density.
        // A CSS/256px Mercator formula alone zooms ~3x too close on a 3x-density phone.
        val current=map.cameraPosition
        val probe=offsetPoint(GeoPoint(current.target.latitude,current.target.longitude),com.bitse.geotreasure.core.model.LocalOffsetMeters(100.0,0.0))
        val a=screenPoint(GeoPoint(current.target.latitude,current.target.longitude))
        val b=screenPoint(probe)
        val probePixels=if(a!=null&&b!=null)kotlin.math.hypot(b.first-a.first,b.second-a.second).toDouble()else 0.0
        val targetZoom=if(probePixels>1.0) (current.zoom+kotlin.math.log2(100.0/probePixels*area.usableWidth/intent.visibleWidthMeters)).toFloat().coerceIn(3f,20f)
            else MapCameraScale.zoom(intent.center.latitude,intent.visibleWidthMeters,area.usableWidth)
        frameZoom=targetZoom
        gestureZoomFloor=targetZoom
        // Fit-school/campus is the farthest permitted view; never allow a farther zoom-out.
        // Permit a smooth preset zoom-in before tightening the new floor at animation end.
        map.setMinZoomLevel(minOf(targetZoom,current.zoom))
        map.setMaxZoomLevel(20f)
        val start=map.cameraPosition
        val animator=ValueAnimator.ofFloat(0f,1f)
        cameraAnimator=animator
        animator.duration=intent.durationMillis
        animator.interpolator=DecelerateInterpolator()
        animator.addListener(object : AnimatorListenerAdapter() {
            private var cancelled=false
            override fun onAnimationCancel(animation: Animator) { cancelled=true }
            override fun onAnimationEnd(animation: Animator) {
                if(cameraAnimator===animation) {
                    // Interrupting a zoom-in must stop where touched, never snap to its final zoom.
                    gestureZoomFloor=if(cancelled)minOf(frameZoom,map.cameraPosition.zoom)else frameZoom
                    map.setMinZoomLevel(gestureZoomFloor)
                }
            }
        })
        animator.addUpdateListener {
            val t=it.animatedValue as Float
            val p=com.bitse.geotreasure.core.model.GeoPoint(
                start.target.latitude+(intent.center.latitude-start.target.latitude)*t,
                start.target.longitude+(intent.center.longitude-start.target.longitude)*t)
            // Every program frame obeys the same geographic constraint. Follow keeps user centered.
            val center=controller?.constrainFrame(intent.copy(mode=CampusMapViewMode.CAMPUS_OVERVIEW),p) ?: intent.center
            map.moveCamera(CameraUpdateFactory.newCameraPosition(CameraPosition(
                LatLng(center.latitude,center.longitude),start.zoom+(targetZoom-start.zoom)*t,0f,0f)))
        }
        animator.start()
    }

    init {
        map.setLocationSource(locationSource)
        map.myLocationStyle = MyLocationStyle()
            .myLocationType(MyLocationStyle.LOCATION_TYPE_LOCATION_ROTATE_NO_CENTER)
            .radiusFillColor(Color.TRANSPARENT)
            .strokeColor(Color.TRANSPARENT)
            .strokeWidth(0f)
            .interval(LOCATION_INTERVAL_MILLIS)
            // 新玩家图标由 Compose 绘制在雾层之上；隐藏 SDK 原生蓝箭头避免被雾盖住/双图标。
            .showMyLocation(false)
        map.isMyLocationEnabled = true
        map.uiSettings.isZoomControlsEnabled = false
        map.uiSettings.isCompassEnabled = true
        map.setOnMarkerClickListener { marker ->
            val landmarkId = marker.`object` as? String ?: return@setOnMarkerClickListener false
            if (!ownedCamera && selectedLandmarkId != landmarkId) focusOn(GeoPoint(marker.position.latitude, marker.position.longitude))
            events.tryEmit(MapEvent.LandmarkSelected(landmarkId))
            true
        }
        map.setOnMarkerDragListener(object : AMap.OnMarkerDragListener {
            override fun onMarkerDragStart(marker: Marker?) = Unit
            override fun onMarkerDrag(marker: Marker?) = Unit
            override fun onMarkerDragEnd(marker: Marker?) {
                val landmarkId = marker?.`object` as? String ?: return
                if (landmarkId != debugDraggableLandmarkId) return
                events.tryEmit(MapEvent.LandmarkMoved(
                    landmarkId,
                    GeoPoint(marker.position.latitude, marker.position.longitude),
                ))
            }
        })
        map.setOnCameraChangeListener(object : AMap.OnCameraChangeListener {
            override fun onCameraChange(position: com.amap.api.maps.model.CameraPosition?) {
                position?.target?.let { target ->
                    events.tryEmit(MapEvent.CameraMoved(GeoPoint(target.latitude, target.longitude)))
                }
            }

            override fun onCameraChangeFinish(position: com.amap.api.maps.model.CameraPosition?) {
                position?.target?.let { target ->
                    events.tryEmit(MapEvent.CameraMoved(GeoPoint(target.latitude, target.longitude)))
                }
            }
        })
    }

    override fun render(state: MapRenderState) {
        selectedLandmarkId = state.selectedLandmarkId
        debugDraggableLandmarkId = state.debugDraggableLandmarkId
        reconcileLandmarks(
            state.landmarks.filter { it.id in state.visibleLandmarkIds },
            state.selectedLandmarkId,
            state.completedLandmarkIds,
        )
        // 旧深灰迷雾（FogPolygonOverlay）已退役：卡通云迷雾由 MapScreen 在本视图之上叠加 FogOverlay 实现
        if (
            state.userLocation != renderedLocation ||
            state.liveScoutCenter != renderedLiveScoutCenter ||
            state.debugShowScoutRange != renderedDebugShowScoutRange
        ) {
            locationSource.update(state.userLocation)
            updateScoutCircle(state)
            renderedLocation = state.userLocation
            renderedLiveScoutCenter = state.liveScoutCenter
            renderedDebugShowScoutRange = state.debugShowScoutRange
        }
        if (!ownedCamera && !cameraFocusedOnUser && state.userLocation != null) {
            val point = state.userLocation.point
            map.moveCamera(CameraUpdateFactory.newLatLngZoom(LatLng(point.latitude, point.longitude), DEFAULT_ZOOM))
            cameraInitialized = true
            cameraFocusedOnUser = true
        } else if (!ownedCamera && !cameraInitialized) {
            val focus = state.userLocation?.point ?: state.landmarks.firstOrNull()?.point
            focus?.let {
                map.moveCamera(
                    CameraUpdateFactory.newLatLngZoom(LatLng(it.latitude, it.longitude), DEFAULT_ZOOM),
                )
                cameraInitialized = true
            }
        }
    }

    private fun reconcileLandmarks(
        landmarks: List<Landmark>,
        selectedLandmarkId: String?,
        completedLandmarkIds: Set<String>,
    ) {
        val incomingIds = landmarks.mapTo(mutableSetOf()) { it.id }
        landmarkOverlays.keys
            .filterNot(incomingIds::contains)
            .forEach { landmarkId ->
                landmarkOverlays.remove(landmarkId)?.remove()
            }

        landmarks.forEach { landmark ->
            val selected = landmark.id == selectedLandmarkId
            val done = landmark.id in completedLandmarkIds
            val existing = landmarkOverlays[landmark.id]
            if (existing == null) {
                landmarkOverlays[landmark.id] = createLandmarkOverlay(landmark, selected, done)
            } else if (existing.landmark != landmark || existing.selected != selected ||
                existing.done != done ||
                existing.marker.isDraggable != (landmark.id == debugDraggableLandmarkId)) {
                existing.update(landmark, selected, done)
            }
        }
    }

    private fun createLandmarkOverlay(
        landmark: Landmark,
        selected: Boolean,
        done: Boolean,
    ): LandmarkOverlay {
        val marker = map.addMarker(
            MarkerOptions()
                .position(LatLng(landmark.point.latitude, landmark.point.longitude))
                .title(landmark.name)
                .icon(pinIcon(done))
                .anchor(0.5f, LandmarkPinBitmaps.ANCHOR_Y)
                .draggable(landmark.id == debugDraggableLandmarkId),
        ).apply {
            `object` = landmark.id
        }
        return LandmarkOverlay(marker, createAreaOverlay(landmark, selected), landmark, selected, done)
    }

    private fun createAreaOverlay(landmark: Landmark, selected: Boolean): AreaOverlay = when (val area = landmark.checkInArea) {
        is CircularCheckInArea -> CircleAreaOverlay(
            map.addCircle(
                CircleOptions()
                    .center(LatLng(landmark.point.latitude, landmark.point.longitude))
                    .radius(area.radiusMeters)
                    .applyAreaStyle(selected),
            ),
        )

        is PolygonCheckInArea -> PolygonAreaOverlay(
            map.addPolygon(
                PolygonOptions()
                    .addAll(areaPoints(landmark, area))
                    .applyAreaStyle(selected),
            ),
        )
    }

    private fun CircleOptions.applyAreaStyle(selected: Boolean) =
        strokeWidth(if (selected) 4f else 2f)
            .strokeColor(if (selected) SELECTED_STROKE_COLOR else DEFAULT_STROKE_COLOR)
            .fillColor(if (selected) SELECTED_FILL_COLOR else DEFAULT_FILL_COLOR)

    private fun PolygonOptions.applyAreaStyle(selected: Boolean) =
        strokeWidth(if (selected) 4f else 2f)
            .strokeColor(if (selected) SELECTED_STROKE_COLOR else DEFAULT_STROKE_COLOR)
            .fillColor(if (selected) SELECTED_FILL_COLOR else DEFAULT_FILL_COLOR)

    private fun areaPoints(
        landmark: Landmark,
        area: PolygonCheckInArea,
    ): List<LatLng> = area.vertices.map { offset ->
        val point = offsetPoint(landmark.point, offset)
        LatLng(point.latitude, point.longitude)
    }

    private fun updateAreaOverlay(
        overlay: AreaOverlay,
        landmark: Landmark,
        selected: Boolean,
    ): AreaOverlay = when {
        overlay is CircleAreaOverlay && landmark.checkInArea is CircularCheckInArea -> overlay.apply {
            circle.center = LatLng(landmark.point.latitude, landmark.point.longitude)
            circle.radius = landmark.checkInArea.radiusMeters
            circle.strokeWidth = if (selected) 4f else 2f
            circle.strokeColor = if (selected) SELECTED_STROKE_COLOR else DEFAULT_STROKE_COLOR
            circle.fillColor = if (selected) SELECTED_FILL_COLOR else DEFAULT_FILL_COLOR
        }

        overlay is PolygonAreaOverlay && landmark.checkInArea is PolygonCheckInArea -> overlay.apply {
            polygon.points = areaPoints(landmark, landmark.checkInArea)
            polygon.strokeWidth = if (selected) 4f else 2f
            polygon.strokeColor = if (selected) SELECTED_STROKE_COLOR else DEFAULT_STROKE_COLOR
            polygon.fillColor = if (selected) SELECTED_FILL_COLOR else DEFAULT_FILL_COLOR
        }

        else -> {
            overlay.remove()
            createAreaOverlay(landmark, selected)
        }
    }

    private fun pinIcon(done: Boolean) = if (done) donePinIcon else todoPinIcon

    private fun updateScoutCircle(state: MapRenderState) {
        val liveScoutCenter = state.liveScoutCenter
        if (!state.debugShowScoutRange || liveScoutCenter == null) {
            scoutCircle?.remove()
            scoutCircle = null
        } else {
            val center = LatLng(liveScoutCenter.latitude, liveScoutCenter.longitude)
            if (scoutCircle == null) {
                scoutCircle = map.addCircle(
                    CircleOptions()
                        .center(center)
                        .radius(FogOfWarRules.SCOUT_RADIUS_METERS)
                        .strokeWidth(3f)
                        .strokeColor(SCOUT_STROKE_COLOR)
                        .fillColor(SCOUT_FILL_COLOR)
                        .zIndex(SCOUT_Z_INDEX),
                )
            } else {
                scoutCircle?.center = center
                scoutCircle?.radius = FogOfWarRules.SCOUT_RADIUS_METERS
            }
        }
    }

    private fun LandmarkOverlay.update(landmark: Landmark, selected: Boolean, done: Boolean) {
        val position = LatLng(landmark.point.latitude, landmark.point.longitude)
        marker.position = position
        marker.title = landmark.name
        marker.setIcon(pinIcon(done))
        marker.isDraggable = landmark.id == debugDraggableLandmarkId
        areaOverlay = updateAreaOverlay(areaOverlay, landmark, selected)
        this.landmark = landmark
        this.selected = selected
        this.done = done
    }

    override fun focusOn(point: GeoPoint) {
        if (ownedCamera) return
        cameraFocusedOnUser = true
        map.stopAnimation()
        map.animateCamera(
            CameraUpdateFactory.newLatLngZoom(
                LatLng(point.latitude, point.longitude),
                DEFAULT_ZOOM,
            ),
            CAMERA_ANIMATION_MILLIS,
            null,
        )
        cameraInitialized = true
    }

    override fun observeEvents(): Flow<MapEvent> = events.asSharedFlow()

    /** 地理坐标 → 屏幕像素（MapView 坐标系）；地图未就绪或投影不可用时返回 null */
    fun screenPoint(point: GeoPoint): Pair<Float, Float>? = try {
        val screen = map.projection.toScreenLocation(LatLng(point.latitude, point.longitude))
        screen.x.toFloat() to screen.y.toFloat()
    } catch (_: Exception) {
        null
    }

    /**
     * P01 底图嵌入：收敛高德原生底图元素，让校正插画成为唯一的风格层。
     * 关闭 3D 楼块/室内图/文字标注，并锁定正俯视（校正图是正射视角，倾斜会露馅）。
     */
    fun prepareArtworkBase() {
        if (artworkBasePrepared) return
        map.showMapText(false)
        map.showBuildings(false)
        map.showIndoorMap(false)
        map.uiSettings.isTiltGesturesEnabled = false
        map.moveCamera(CameraUpdateFactory.changeTilt(0f))
        artworkBasePrepared = true
    }

    /** 安装一张校正底图；由 AmapMapContent 在 MapView 就绪后调用一次，不在 render() 中重复调用 */
    fun installArtwork(spec: CampusArtworkSpec, image: BitmapDescriptor) {
        artworkOverlay.install(spec, image, ARTWORK_Z_INDEX)
    }

    override fun release() {
        cancelCamera()
        map.setOnMapTouchListener(null)
        // 必须在 MapView.onDestroy 之前释放：先移除覆盖物，再回收图片
        artworkOverlay.clear()
        map.isMyLocationEnabled = false
        locationSource.deactivate()
        landmarkOverlays.values.forEach(LandmarkOverlay::remove)
        landmarkOverlays.clear()
        scoutCircle?.remove()
        scoutCircle = null
        map.setOnMarkerClickListener(null)
        map.setOnMarkerDragListener(null)
        map.setOnCameraChangeListener(null)
    }

    private data class LandmarkOverlay(
        val marker: Marker,
        var areaOverlay: AreaOverlay,
        var landmark: Landmark,
        var selected: Boolean,
        var done: Boolean,
    ) {
        fun remove() {
            marker.remove()
            areaOverlay.remove()
        }
    }

    private sealed interface AreaOverlay {
        fun remove()
    }

    private data class CircleAreaOverlay(val circle: Circle) : AreaOverlay {
        override fun remove() = circle.remove()
    }

    private data class PolygonAreaOverlay(val polygon: Polygon) : AreaOverlay {
        override fun remove() = polygon.remove()
    }

    companion object {
        private const val DEFAULT_ZOOM = 17f
        private const val CAMERA_ANIMATION_MILLIS = 220L
        private const val LOCATION_INTERVAL_MILLIS = 1_000L
        private const val SCOUT_Z_INDEX = 31f
        // 校正底图压在最底下：低于打卡区域/侦查圈（31f），也不参与迷雾（Compose 层在其上）
        private const val ARTWORK_Z_INDEX = 0f
        private val SCOUT_STROKE_COLOR = 0xCC66D7B0.toInt()
        private val SCOUT_FILL_COLOR = 0x2266D7B0
        // 选中态橙色打卡区框（历史遗留的“参考地表范围”标注）已去除：全透明，选中地标时不再显示方框。
        private val SELECTED_STROKE_COLOR = 0x00000000.toInt()
        private val DEFAULT_STROKE_COLOR = 0xAA1C7C54.toInt()
        private const val SELECTED_FILL_COLOR = 0x00000000
        private const val DEFAULT_FILL_COLOR = 0x161C7C54
    }
}
