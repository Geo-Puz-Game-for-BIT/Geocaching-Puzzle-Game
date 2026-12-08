package com.bitse.geotreasure.feature.map

import com.bitse.geotreasure.core.model.CampusFences
import com.bitse.geotreasure.core.model.CampusZone
import com.bitse.geotreasure.core.model.LiangxiangTreasureCatalog
import org.junit.Assert.*
import org.junit.Test

class DebugRevealPreviewTest {
    private val baseline = MapUiState(
        debugEnabled = true,
        landmarks = LiangxiangTreasureCatalog.landmarks,
        revealedLandmarkIds = setOf("lmk_south_boya"),
        completedLandmarkIds = setOf("lmk_east_qinyuan"),
    )

    @Test fun `each campus preview reveals only its polygon and landmarks plus genuine progress`() {
        CampusZone.entries.forEach { zone ->
            val state = baseline.withDebugReveal(zone = zone)
            assertEquals(listOf(CampusFences.zones.getValue(zone)), state.renderState.debugRevealAreas)
            assertEquals(baseline.visibleLandmarkIds + baseline.landmarks.filter { it.campusZone == zone }.map { it.id },
                state.renderState.visibleLandmarkIds)
            assertEquals(baseline.completedLandmarkIds, state.completedLandmarkIds)
            assertEquals(baseline.revealedLandmarkIds, state.revealedLandmarkIds)
            assertEquals(baseline.exploredCenters, state.exploredCenters)
            assertEquals(baseline.landmarks, state.landmarks)
        }
    }

    @Test fun `school preview reveals loaded catalog without fabricating checkins or location`() {
        val state = baseline.withDebugReveal(all = true)
        assertEquals(baseline.landmarks.map { it.id }.toSet(), state.renderState.visibleLandmarkIds)
        assertEquals(CampusFences.allPolygons, state.renderState.debugRevealAreas)
        assertEquals(baseline.completedLandmarkIds, state.renderState.completedLandmarkIds)
        assertEquals(baseline.revealedLandmarkIds, state.renderState.revealedLandmarkIds)
        assertNull(state.userLocation)
        assertNull(state.renderState.liveScoutCenter)
    }

    @Test fun `restore returns original visibility and switching campus replaces previous scope`() {
        val north = baseline.withDebugReveal(all = true).withDebugReveal(zone = CampusZone.NORTH)
        assertFalse(north.debugRevealAll)
        assertEquals(CampusZone.NORTH, north.debugRevealZone)
        val restored = north.withDebugReveal()
        assertEquals(baseline, restored)
        assertTrue(restored.debugRevealAreas.isEmpty())
    }

    @Test fun `non debug state rejects actions and ignores stale debug flags`() {
        val normal = baseline.copy(debugEnabled = false)
        assertEquals(normal, normal.withDebugReveal(all = true))
        assertEquals(normal, normal.withDebugReveal(zone = CampusZone.NORTH))
        val stale = normal.copy(debugRevealAll = true, debugRevealZone = CampusZone.NORTH)
        assertEquals(normal.visibleLandmarkIds, stale.visibleLandmarkIds)
        assertTrue(stale.renderState.debugRevealAreas.isEmpty())
        assertFalse(stale.renderState.debugRevealAll)
    }

    @Test fun `empty loaded catalog stays empty even when preview is enabled`() {
        val state = MapUiState(debugEnabled = true).withDebugReveal(all = true)
        assertTrue(state.visibleLandmarkIds.isEmpty())
        assertTrue(state.completedLandmarkIds.isEmpty())
    }
}
