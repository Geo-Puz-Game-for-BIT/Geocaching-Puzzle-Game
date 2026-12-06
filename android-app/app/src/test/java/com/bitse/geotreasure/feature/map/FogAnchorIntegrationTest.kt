package com.bitse.geotreasure.feature.map

import com.bitse.geotreasure.core.model.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Test

class FogAnchorIntegrationTest {
    @Test
    fun `projected anchor wins over landmark derived anchor`() {
        val projected = GeoPoint(39.740, 116.180)
        assertEquals(projected, fogRenderAnchor(emptyList(), projected, null))
    }

    @Test
    fun `explicit anchor wins over projected anchor`() {
        val projected = GeoPoint(39.740, 116.180)
        val explicit = GeoPoint(39.750, 116.190)
        assertEquals(explicit, fogRenderAnchor(emptyList(), projected, explicit))
    }

    @Test
    fun `falls back to landmark derived anchor`() {
        val derived = GeoPoint(39.734, 116.172)
        assertEquals(derived, fogRenderAnchor(emptyList(), null, null))
    }
}
