// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.map

import com.bitse.geotreasure.core.location.distanceMeters
import com.bitse.geotreasure.core.model.*
import kotlinx.datetime.Instant

/** One campus-side entrance of a shared road. Each physical gate can have multiple sides. */
data class CampusPortal(val id: String, val zone: CampusZone, val side: List<GeoPoint>, val minInteriorDepthMeters: Double = 0.0) {
    init { require(id.isNotBlank() && minInteriorDepthMeters.isFinite() && minInteriorDepthMeters >= 0) }
    fun matches(point: GeoPoint, layout: CampusMapLayout) = contains(side, point) &&
        layout.roomAt(point) == zone && distanceToEdge(layout.outlineFor(zone), point) >= minInteriorDepthMeters
}
/** Explicitly reviewed connected walking area, possibly a union of several polygons.
 * Outside roads are transit only; they are not a task campus or an exploration grant.
 */
data class CampusPassage(val id: String, val outlines: List<List<GeoPoint>>, val portals: List<CampusPortal>) {
    init {
        require(id.isNotBlank() && outlines.isNotEmpty() && outlines.all { it.size >= 3 })
        require(portals.size >= 2 && portals.map { it.id }.toSet().size == portals.size)
        require(portals.all { it.side.size >= 3 })
        (outlines + portals.map { it.side }).forEach { validateOutline(it) }
        require(portals.all { portal -> outlines.any { outlinesIntersect(it, portal.side) } }) { "Every portal must connect to the passage" }
        val reached = mutableSetOf(0)
        while (true) {
            val additions = outlines.indices.filter { i -> i !in reached && reached.any { j -> outlinesIntersect(outlines[i], outlines[j]) } }
            if (additions.isEmpty()) break
            reached.addAll(additions)
        }
        require(reached.size == outlines.size) { "Passage polygons are disconnected; review gaps before activation" }
    }
    fun containsPoint(point: GeoPoint) = outlines.any { contains(it, point) }
}

/** Polygon overlap/touch check, including edge crossings with no enclosed vertices.
 * The existing contains() uses a 0.5m boundary tolerance; this is not a road-gap buffer.
 */
internal fun outlinesIntersect(a: List<GeoPoint>, b: List<GeoPoint>): Boolean {
    if (a.any { contains(b, it) } || b.any { contains(a, it) }) return true
    fun cross(p: GeoPoint, q: GeoPoint, r: GeoPoint) =
        (q.longitude - p.longitude) * (r.latitude - p.latitude) - (q.latitude - p.latitude) * (r.longitude - p.longitude)
    return a.indices.any { i -> b.indices.any { j ->
        val p=a[i]; val q=a[(i+1)%a.size]; val r=b[j]; val s=b[(j+1)%b.size]
        cross(p,q,r)*cross(p,q,s)<0 && cross(r,s,p)*cross(r,s,q)<0
    } }
}
data class CampusPassageJourney(
    val passageId: String, val entryPortalId: String, val origin: CampusZone,
    val lastSample: LocationSample, val sawTransit: Boolean = false,
    val exitPortalId: String? = null, val exitFixes: Int = 0,
)

/** Shared roads permit entry A -> any physically reached exit in the SAME reviewed network.
 * No road is inferred from a fog polygon or a large school envelope.
 */
object CampusTransitFlow {
    fun update(state: CampusMapState, sample: LocationSample, now: Instant, layout: CampusMapLayout): CampusMapUpdate {
        if (layout.passages.isEmpty()) return CampusMapFlow.update(state, sample, now, layout)
        fun clear(warning: CampusBoundaryWarning? = null) = state.copy(journey = null, armedDoorId = null,
            candidateRoom = null, candidateFixes = 0, candidateFixAt = null, warning = warning)
        val age = now.toEpochMilliseconds() - sample.capturedAt.toEpochMilliseconds()
        if (age !in 0..5_000 || !sample.accuracyMeters.isFinite() || sample.accuracyMeters !in 0f..30f ||
            !sample.point.latitude.isFinite() || !sample.point.longitude.isFinite() ||
            sample.point.latitude !in -90.0..90.0 || sample.point.longitude !in -180.0..180.0) return CampusMapUpdate(clear())
        val current = state.room ?: return CampusMapFlow.update(state, sample, now, layout)
        val journey = state.journey
        if (journey == null) {
            val entries = layout.passages.flatMap { passage -> passage.portals.filter { it.zone == current && it.matches(sample.point, layout) }.map { passage to it } }
            if (entries.size > 1) return CampusMapUpdate(clear())
            val entry = entries.singleOrNull()
            if (entry != null) return CampusMapUpdate(clear().copy(armedDoorId = entry.second.id,
                journey = CampusPassageJourney(entry.first.id, entry.second.id, current, sample)))
            return CampusMapFlow.update(state, sample, now, layout)
        }
        if (sample.capturedAt <= journey.lastSample.capturedAt) return CampusMapUpdate(state)
        val gap = sample.capturedAt.toEpochMilliseconds() - journey.lastSample.capturedAt.toEpochMilliseconds()
        val passage = layout.passages.singleOrNull { it.id == journey.passageId }
            ?: return CampusMapUpdate(clear())
        if (gap > 15_000 || distanceMeters(journey.lastSample.point, sample.point) >
            12.0 * gap / 1000 + sample.accuracyMeters + journey.lastSample.accuracyMeters) return CampusMapUpdate(clear())
        val entry = passage.portals.single { it.id == journey.entryPortalId }
        val onEntry = contains(entry.side, sample.point)
        val exit = passage.portals.filter { it.id != entry.id && it.matches(sample.point, layout) }
            .singleOrNull() // ambiguous overlapping doors cannot confirm an exit
        if (!passage.containsPoint(sample.point) && !onEntry && exit == null)
            return CampusMapUpdate(clear(CampusBoundaryWarning.OUTSIDE_WITHOUT_GATE))
        // Do not bridge unmarked gaps or a different road just because samples are close.
        // This conservative straight-segment check may pause on sharp turns with sparse GPS.
        val previous = journey.lastSample.point
        val steps = (distanceMeters(previous, sample.point) / 2).toInt().coerceIn(1, 1000)
        for (i in 1 until steps) {
            val f = i.toDouble() / steps
            val p = GeoPoint(previous.latitude + (sample.point.latitude - previous.latitude) * f,
                previous.longitude + (sample.point.longitude - previous.longitude) * f)
            if (!passage.containsPoint(p) && passage.portals.none { contains(it.side, p) })
                return CampusMapUpdate(clear(CampusBoundaryWarning.OUTSIDE_WITHOUT_GATE))
        }
        val transit = journey.sawTransit || passage.containsPoint(sample.point) && !onEntry
        if (onEntry && journey.sawTransit) return CampusMapUpdate(clear()) // folded back
        if (exit != null && transit && layout.roomAt(sample.point) == exit.zone) {
            val count = if (journey.exitPortalId == exit.id) journey.exitFixes + 1 else 1
            if (count >= 2) return CampusMapUpdate(clear().copy(room = exit.zone),
                if (exit.zone == current) null else CampusDoorTransition(entry.id, current, exit.zone, exit.id, passage.id))
            return CampusMapUpdate(clear().copy(journey = journey.copy(lastSample = sample, sawTransit = transit,
                exitPortalId = exit.id, exitFixes = count), armedDoorId = entry.id,
                candidateRoom = exit.zone, candidateFixes = count, candidateFixAt = sample.capturedAt))
        }
        return CampusMapUpdate(clear().copy(armedDoorId = entry.id,
            journey = journey.copy(lastSample = sample, sawTransit = transit, exitPortalId = null, exitFixes = 0)))
    }
}
