// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.map

import com.bitse.geotreasure.core.location.distanceMeters
import com.bitse.geotreasure.core.model.CampusZone
import com.bitse.geotreasure.core.model.GeoPoint
import com.bitse.geotreasure.core.model.LocationSample
import kotlinx.datetime.Instant

enum class MapResourceStatus { NOT_CONFIGURED, LOADING, READY, FAILED }
enum class FollowPause { GESTURE, POINTER_DOWN, LARGE_CARD, BACKGROUND, BUSINESS_BUSY, LOCATION, OUTSIDE, RESOURCE, ACCOUNT }
enum class CameraSource { MODE, LOCATION, IDLE_RETURN, GATE, VIEWPORT, RECOVERY }

/** Pixel insets supplied by A. Center is the center of the unobscured map area. */
data class MapDrawingArea(
    val widthPx: Double, val heightPx: Double,
    val leftPx: Double = 0.0, val topPx: Double = 0.0,
    val rightPx: Double = 0.0, val bottomPx: Double = 0.0,
) {
    init {
        require(listOf(widthPx, heightPx, leftPx, topPx, rightPx, bottomPx).all { it.isFinite() })
        require(widthPx > leftPx + rightPx && heightPx > topPx + bottomPx)
        require(listOf(leftPx, topPx, rightPx, bottomPx).all { it >= 0 })
    }
    val usableWidth get() = widthPx - leftPx - rightPx
    val usableHeight get() = heightPx - topPx - bottomPx
    val anchorX get() = (leftPx + usableWidth / 2) / widthPx
    val anchorY get() = (topPx + usableHeight / 2) / heightPx
}

data class MapAccountContext(val accountId: String?, val generation: Long, val canReadMap: Boolean)
data class MapCommandId(val accountGeneration: Long, val revision: Long)

/** Renderer must clip ALL layers to clipOutline at EVERY frame, filling the rest with neutral background. */
data class CameraIntent(
    val id: MapCommandId, val source: CameraSource, val mode: CampusMapViewMode,
    val center: GeoPoint, val visibleWidthMeters: Double, val visibleHeightMeters: Double,
    val anchorX: Double, val anchorY: Double, val clipOutline: List<GeoPoint>,
    val durationMillis: Long,
)
data class GatePresentation(
    val visibleDoorIds: Set<String> = emptySet(), val guidingDoorId: String? = null,
    val candidateDoorId: String? = null,
)
data class GateAnimation(val id: MapCommandId, val transition: CampusDoorTransition)

data class MapExperienceState(
    val account: MapAccountContext = MapAccountContext(null, 0, false),
    val roomFlow: CampusMapState = CampusMapState(),
    val previewZone: CampusZone? = null,
    val reliableLocation: LocationSample? = null,
    val cameraLocation: LocationSample? = null,
    val cameraZone: CampusZone? = null,
    val lastAcceptedAt: Instant? = null,
    val locationUsable: Boolean = false,
    val foreground: Boolean = true, val mapVisible: Boolean = true,
    val businessBusy: Boolean = false, val pointerDown: Boolean = false, val largeCard: Boolean = false,
    val gesturePaused: Boolean = false, val idleDeadlineMillis: Long? = null,
    val revision: Long = 0, val camera: CameraIntent? = null,
    val resources: Map<String, MapResourceStatus> = emptyMap(),
    val drawingArea: MapDrawingArea = MapDrawingArea(1080.0, 1920.0),
    val gates: GatePresentation = GatePresentation(), val gateAnimation: GateAnimation? = null,
    val recoveryZone: CampusZone? = null, val recoveryFixes: Int = 0, val recovering: Boolean = true,
) {
    val browsingZone get() = previewZone ?: roomFlow.room ?: cameraZone
    val viewMode get() = roomFlow.viewMode
}

sealed interface MapExperienceAction {
    data class Account(val context: MapAccountContext) : MapExperienceAction
    data class Position(val sample: LocationSample, val generation: Long) : MapExperienceAction
    data class SelectView(val mode: CampusMapViewMode, val preview: CampusZone? = null) : MapExperienceAction
    data class Resource(val assetKey: String, val status: MapResourceStatus) : MapExperienceAction
    data class DrawingArea(val area: MapDrawingArea) : MapExperienceAction
    data class Environment(val foreground: Boolean, val mapVisible: Boolean, val businessBusy: Boolean, val largeCard: Boolean) : MapExperienceAction
    data class Pointer(val down: Boolean) : MapExperienceAction
    data object Gesture : MapExperienceAction
    data class Tick(val expected: MapCommandId) : MapExperienceAction
    data class AnimationFinished(val id: MapCommandId) : MapExperienceAction
}

data class MapExperiencePolicy(
    val idleMillis: Long = 12_000, val followShortSideMeters: Double = 220.0,
    val guidanceEnterMeters: Double = 35.0, val guidanceExitMeters: Double = 50.0,
    val recoveryGapMillis: Long = 30_000, val maxSpeedMetersPerSecond: Double = 12.0,
) {
    init {
        require(idleMillis > 0 && recoveryGapMillis > 5_000)
        require(followShortSideMeters.isFinite() && followShortSideMeters > 0)
        require(guidanceEnterMeters >= 0 && guidanceExitMeters > guidanceEnterMeters)
        require(maxSpeedMetersPerSecond.isFinite() && maxSpeedMetersPerSecond > 0)
    }
}

/** Pure reducer: B owns camera policy; A dispatches actions and consumes revisioned intents.
 * No navigation, account authentication, persistence, exploration write or SDK side effects here.
 * now must be supplied consistently by the host. Never feed interpolated visual positions here.
 */
class MapExperienceController(val layout: CampusMapLayout, val policy: MapExperiencePolicy = MapExperiencePolicy()) {
    private fun asset(s: MapExperienceState): String? = if (s.viewMode == CampusMapViewMode.OVERVIEW) layout.overviewAssetKey
        else s.browsingZone?.let { zone -> layout.rooms.first { it.zone == zone }.vectorAssetKey }

    fun pauses(s: MapExperienceState): Set<FollowPause> = buildSet {
        if (!s.account.canReadMap) add(FollowPause.ACCOUNT)
        if (!s.foreground || !s.mapVisible) add(FollowPause.BACKGROUND)
        if (s.businessBusy) add(FollowPause.BUSINESS_BUSY)
        if (s.largeCard) add(FollowPause.LARGE_CARD)
        if (s.pointerDown) add(FollowPause.POINTER_DOWN)
        if (s.gesturePaused) add(FollowPause.GESTURE)
        if (s.cameraLocation==null) add(FollowPause.LOCATION)
        if (s.cameraZone==null || s.cameraZone!=s.browsingZone) add(FollowPause.OUTSIDE)
        if (s.resources[asset(s)] != MapResourceStatus.READY) add(FollowPause.RESOURCE)
    }

    /** A must hide a stale/outside user instead of drawing an old point as current.
     * Preview of another campus never places the actual user in that preview.
     */
    fun liveUserPoint(s: MapExperienceState): GeoPoint? {
        if (!s.account.canReadMap || !s.locationUsable || s.recovering) return null
        val point = s.reliableLocation?.point ?: return null
        val actual = layout.roomAt(point) ?: return null
        if (actual != s.roomFlow.room) return null
        if (s.viewMode != CampusMapViewMode.OVERVIEW && actual != s.browsingZone) return null
        return point
    }

    fun reduce(old: MapExperienceState, action: MapExperienceAction, now: Instant): MapExperienceState {
        val ms = now.toEpochMilliseconds()
        if (action is MapExperienceAction.Account) {
            if (action.context == old.account) return old
            require(action.context.generation > old.account.generation) { "Account context generations must increase, including logout/lock" }
            return MapExperienceState(account = action.context, resources = old.resources, drawingArea = old.drawingArea,
                foreground=old.foreground,mapVisible=old.mapVisible,businessBusy=old.businessBusy)
        }
        if (!old.account.canReadMap) return when(action) {
            is MapExperienceAction.Resource -> old.copy(resources=old.resources+(action.assetKey to action.status))
            is MapExperienceAction.DrawingArea -> old.copy(drawingArea=action.area)
            is MapExperienceAction.Environment -> old.copy(foreground=action.foreground,mapVisible=action.mapVisible,businessBusy=action.businessBusy,largeCard=action.largeCard)
            else -> old
        }
        var s = if (old.locationUsable && old.reliableLocation?.let { ms - it.capturedAt.toEpochMilliseconds() !in 0..5_000 } == true)
            invalidateLocation(old) else old
        if(s.cameraLocation?.let {ms-it.capturedAt.toEpochMilliseconds() !in 0..5_000}==true)
            s=s.copy(cameraLocation=null,cameraZone=null)
        var source = CameraSource.VIEWPORT
        when (action) {
            is MapExperienceAction.Account -> error("handled above")
            is MapExperienceAction.Position -> {
                if (action.generation != s.account.generation) return old
                val sample = action.sample
                val age = ms - sample.capturedAt.toEpochMilliseconds()
                if(age in 0..5_000 && sample.accuracyMeters.isFinite() && sample.accuracyMeters in 0f..100f &&
                    sample.point.latitude.isFinite() && sample.point.longitude.isFinite() && sample.point.latitude in -90.0..90.0 && sample.point.longitude in -180.0..180.0 &&
                    (s.cameraLocation==null || sample.capturedAt>s.cameraLocation!!.capturedAt)) {
                    s=s.copy(cameraLocation=sample,cameraZone=layout.roomAt(sample.point))
                }
                if (age !in 0..5_000 || !sample.accuracyMeters.isFinite() || sample.accuracyMeters !in 0f..30f ||
                    !sample.point.latitude.isFinite() || !sample.point.longitude.isFinite() ||
                    sample.point.latitude !in -90.0..90.0 || sample.point.longitude !in -180.0..180.0
                ) {
                    val invalidated=invalidateLocation(s)
                    // A usable camera-only fix must not postpone the existing idle-return deadline.
                    return issueCamera(if(s.cameraLocation!=null)invalidated.copy(idleDeadlineMillis=s.idleDeadlineMillis)else invalidated,CameraSource.LOCATION)
                }
                val previous = s.reliableLocation
                // Reject replayed, duplicated and implausibly fast samples without arming a door.
                if (s.lastAcceptedAt != null && sample.capturedAt <= s.lastAcceptedAt!!) return s
                val gap = previous?.let { sample.capturedAt.toEpochMilliseconds() - it.capturedAt.toEpochMilliseconds() }
                val recovering = s.recovering || gap == null || gap > policy.recoveryGapMillis
                if (!recovering &&
                    distanceMeters(previous.point, sample.point) > policy.maxSpeedMetersPerSecond * gap / 1000 + previous.accuracyMeters + sample.accuracyMeters
                ) return invalidateLocation(s)
                s = s.copy(reliableLocation = sample, lastAcceptedAt = sample.capturedAt, locationUsable = true)
                if (recovering) {
                    val zone = layout.roomAt(sample.point)
                    val priorFixes = if (gap == null || gap > policy.recoveryGapMillis) 0 else s.recoveryFixes
                    val count = if (zone != null && zone == s.recoveryZone) priorFixes + 1 else if (zone != null) 1 else 0
                    if(count>=2 && zone!=s.roomFlow.room) source=CameraSource.RECOVERY
                    s = s.copy(recovering = count < 2, recoveryZone = zone, recoveryFixes = count,
                        roomFlow = if (count >= 2) CampusMapState(room = zone, viewMode = s.viewMode) else s.roomFlow.copy(armedDoorId = null, candidateRoom = null, candidateFixes = 0, journey = null),
                        gateAnimation = null)
                } else {
                    val update = CampusTransitFlow.update(s.roomFlow, sample, now, layout)
                    val event = update.transition
                    s = s.copy(roomFlow = update.state)
                    if (event != null) {
                        s = s.copy(revision = s.revision + 1, gateAnimation = if (s.foreground && s.mapVisible && !s.businessBusy && s.previewZone == null && s.viewMode != CampusMapViewMode.OVERVIEW)
                            GateAnimation(MapCommandId(s.account.generation, s.revision + 1), event) else null)
                        source = CameraSource.GATE
                    }
                }
                s = s.copy(gates = guidance(s))
                if (source != CameraSource.GATE && source != CameraSource.RECOVERY) source = CameraSource.LOCATION
            }
            is MapExperienceAction.SelectView -> {
                if (action.mode != CampusMapViewMode.OVERVIEW && action.preview == null && s.browsingZone == null) return old
                require(action.preview == null || action.mode == CampusMapViewMode.CAMPUS_OVERVIEW)
                s = s.copy(roomFlow = s.roomFlow.copy(viewMode = action.mode), previewZone = action.preview,
                    gesturePaused = false, idleDeadlineMillis = null, gateAnimation = null)
                source = CameraSource.MODE
            }
            is MapExperienceAction.Resource -> s = s.copy(resources = s.resources + (action.assetKey to action.status))
            is MapExperienceAction.DrawingArea -> s = s.copy(drawingArea = action.area)
            is MapExperienceAction.Environment -> {
                s = s.copy(foreground = action.foreground, mapVisible = action.mapVisible,
                    businessBusy = action.businessBusy, largeCard = action.largeCard, gateAnimation = null,
                    idleDeadlineMillis = if (action.foreground && action.mapVisible && !action.businessBusy && !action.largeCard && s.gesturePaused) ms + policy.idleMillis else null)
            }
            is MapExperienceAction.Pointer -> {
                s = s.copy(pointerDown = action.down,
                    idleDeadlineMillis = if (!action.down && s.gesturePaused) ms + policy.idleMillis else null)
                if(action.down || s.viewMode!=CampusMapViewMode.FOLLOW_USER || s.gesturePaused)return cancelCamera(s)
            }
            MapExperienceAction.Gesture -> return cancelCamera(s.copy(gesturePaused = s.viewMode == CampusMapViewMode.FOLLOW_USER,
                idleDeadlineMillis = if (!s.pointerDown && s.viewMode == CampusMapViewMode.FOLLOW_USER) ms + policy.idleMillis else null,
                gateAnimation = null))
            is MapExperienceAction.Tick -> {
                if (action.expected != MapCommandId(old.account.generation, old.revision)) return s
                if (s.locationUsable && s.reliableLocation?.let { ms - it.capturedAt.toEpochMilliseconds() > 5_000 } != false) s = invalidateLocation(s)
                if (s.viewMode != CampusMapViewMode.FOLLOW_USER || s.idleDeadlineMillis == null || ms < s.idleDeadlineMillis ||
                    pauses(s).any { it != FollowPause.GESTURE }) return if (s == old) old else cancelCamera(s)
                s = s.copy(gesturePaused = false, idleDeadlineMillis = null)
                source = CameraSource.IDLE_RETURN
            }
            is MapExperienceAction.AnimationFinished -> {
                if (action.id != s.gateAnimation?.id) return old
                return s.copy(gateAnimation = null)
            }
        }
        // Invalidate timers and render callbacks even when a new command cannot be issued.
        s = s.copy(revision = s.revision + 1, camera = null)
        if (s.idleDeadlineMillis == null && s.gesturePaused && pauses(s).all { it == FollowPause.GESTURE }) {
            s = s.copy(idleDeadlineMillis = ms + policy.idleMillis)
        }
        return issueCamera(s, source)
    }

    private fun cancelCamera(s: MapExperienceState) = s.copy(revision = s.revision + 1, camera = null)
    private fun invalidateLocation(s: MapExperienceState) = cancelCamera(s.copy(locationUsable = false, idleDeadlineMillis = null,
        gates = GatePresentation(), roomFlow = s.roomFlow.copy(armedDoorId = null, candidateRoom = null, candidateFixes = 0, candidateFixAt = null, journey = null)))

    private fun guidance(s: MapExperienceState): GatePresentation {
        val room = s.roomFlow.room ?: return GatePresentation()
        val point = s.reliableLocation?.point ?: return GatePresentation()
        val portalSides = layout.passages.flatMap { it.portals }.filter { it.zone == room }.associate { it.id to it.side }
        val sides = layout.doors.mapNotNull { door -> door.sideFor(room)?.let { door.id to it } }.toMap() + portalSides
        val visible = sides.keys
        fun near(id: String, meters: Double) = sides[id]?.let { contains(it, point) || distanceToEdge(it, point) <= meters } == true
        val guiding = s.gates.guidingDoorId?.takeIf { near(it, policy.guidanceExitMeters) }
            ?: visible.filter { near(it, policy.guidanceEnterMeters) }
                .minWithOrNull(compareBy<String> { distanceToEdge(sides.getValue(it), point) }.thenBy { it })
        return GatePresentation(visible, guiding, s.roomFlow.armedDoorId)
    }

    private fun issueCamera(s: MapExperienceState, source: CameraSource): MapExperienceState {
        if (!s.foreground || !s.mapVisible || s.businessBusy || s.largeCard || s.pointerDown || s.resources[asset(s)] != MapResourceStatus.READY) return s
        if (s.viewMode == CampusMapViewMode.FOLLOW_USER && pauses(s).isNotEmpty()) return s
        // A location callback updates the blue dot, not an actively browsed overview camera.
        if (source == CameraSource.LOCATION && s.viewMode != CampusMapViewMode.FOLLOW_USER) return s
        val outline = if (s.viewMode == CampusMapViewMode.OVERVIEW) layout.schoolOutline else layout.outlineFor(s.browsingZone ?: return s)
        val origin = outline.first()
        val offsets = outline.map { com.bitse.geotreasure.core.location.localOffsetMeters(origin, it) }
        val width = offsets.maxOf { it.eastMeters } - offsets.minOf { it.eastMeters }
        val height = offsets.maxOf { it.northMeters } - offsets.minOf { it.northMeters }
        val aspect = s.drawingArea.usableWidth / s.drawingArea.usableHeight
        val follow = s.viewMode == CampusMapViewMode.FOLLOW_USER
        val center = if (follow) s.cameraLocation!!.point else com.bitse.geotreasure.core.location.offsetPoint(origin,
            com.bitse.geotreasure.core.model.LocalOffsetMeters((offsets.minOf { it.eastMeters } + offsets.maxOf { it.eastMeters }) / 2,
                (offsets.minOf { it.northMeters } + offsets.maxOf { it.northMeters }) / 2))
        // Keep follow smaller than campus fit, including for very small test/sample campuses.
        val shortSide = minOf(policy.followShortSideMeters, minOf(width, height) * 0.65)
        val h = if (follow) shortSide / minOf(1.0, aspect) else maxOf(height, width / aspect) * 1.08
        val intent = CameraIntent(MapCommandId(s.account.generation, s.revision), source, s.viewMode, center,
            h * aspect, h, s.drawingArea.anchorX, s.drawingArea.anchorY, outline,
            if (source == CameraSource.LOCATION) 180 else if (source == CameraSource.GATE) 300 else 450)
        return s.copy(camera = intent)
    }

    /** Apply to every interpolated frame AND user pan/inertia. Follow keeps center; renderer supplies blank pixels outside polygon. */
    fun constrainFrame(intent: CameraIntent, proposed: GeoPoint): GeoPoint {
        require(proposed.latitude.isFinite() && proposed.longitude.isFinite())
        if (intent.mode == CampusMapViewMode.FOLLOW_USER) return intent.center
        if (contains(intent.clipOutline, proposed)) return proposed
        val origin = intent.clipOutline.first()
        val p = com.bitse.geotreasure.core.location.localOffsetMeters(origin, proposed)
        val vertices = intent.clipOutline.map { com.bitse.geotreasure.core.location.localOffsetMeters(origin, it) }
        val nearest = vertices.indices.map { i ->
            val a = vertices[i]; val b = vertices[(i + 1) % vertices.size]
            val dx = b.eastMeters - a.eastMeters; val dy = b.northMeters - a.northMeters
            val t = if (dx * dx + dy * dy == 0.0) 0.0 else ((p.eastMeters - a.eastMeters) * dx + (p.northMeters - a.northMeters) * dy).div(dx * dx + dy * dy).coerceIn(0.0, 1.0)
            com.bitse.geotreasure.core.model.LocalOffsetMeters(a.eastMeters + t * dx, a.northMeters + t * dy)
        }.minBy { (it.eastMeters - p.eastMeters) * (it.eastMeters - p.eastMeters) + (it.northMeters - p.northMeters) * (it.northMeters - p.northMeters) }
        return com.bitse.geotreasure.core.location.offsetPoint(origin, nearest)
    }
}
