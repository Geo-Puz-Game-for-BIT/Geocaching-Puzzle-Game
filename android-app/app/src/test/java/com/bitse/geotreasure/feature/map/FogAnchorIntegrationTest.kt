package com.bitse.geotreasure.feature.map

import com.bitse.geotreasure.core.model.CampusZone
import com.bitse.geotreasure.core.model.GeoPoint
import com.bitse.geotreasure.core.model.LiangxiangTreasureCatalog
import org.junit.Assert.*
import org.junit.Test

class FogAnchorIntegrationTest {
    @Test fun `campus-filtered map frame keeps exact anchor when fog receives whole-school landmarks`() {
        val all=LiangxiangTreasureCatalog.landmarks
        val east=all.filter { it.campusZone==CampusZone.EAST }
        val projected=fogAnchorPoint(east)
        assertNotEquals(projected,fogAnchorPoint(all))
        assertEquals(projected,fogRenderAnchor(all,projected,null))
        assertEquals(projected,fogRenderAnchor(emptyList(),projected,null))
    }
    @Test fun `demo explicit projection origin wins and old frames retain fallback`() {
        val all=LiangxiangTreasureCatalog.landmarks
        val origin=DemoMapProjection(all).originPoint
        assertEquals(origin,fogRenderAnchor(all,GeoPoint(39.7,116.1),origin))
        assertEquals(fogAnchorPoint(all),fogRenderAnchor(all,null,null))
    }
}
