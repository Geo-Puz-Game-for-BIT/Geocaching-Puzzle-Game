package com.bitse.geotreasure.core.map

import org.junit.Assert.*
import org.junit.Test

class MapCameraScaleTest {
    @Test fun `pinch is clamped before rendering and reversing at boundary responds immediately`() {
        var zoom=16f
        repeat(50){zoom=MapCameraScale.pinchZoom(zoom,10.0,100.0,16f)}
        assertEquals(16f,zoom,0f)
        zoom=MapCameraScale.pinchZoom(zoom,110.0,100.0,16f)
        assertTrue(zoom>16f)
        repeat(50){zoom=MapCameraScale.pinchZoom(zoom,200.0,100.0,16f)}
        assertEquals(20f,zoom,0f)
        zoom=MapCameraScale.pinchZoom(zoom,90.0,100.0,16f)
        assertTrue(zoom<20f)
    }
    @Test fun `global fit cannot be dragged away and zoomed-in pan stays inside school envelope`() {
        val outline=listOf(
            com.bitse.geotreasure.core.model.GeoPoint(39.73,116.17),
            com.bitse.geotreasure.core.model.GeoPoint(39.73,116.18),
            com.bitse.geotreasure.core.model.GeoPoint(39.74,116.18),
            com.bitse.geotreasure.core.model.GeoPoint(39.74,116.17))
        val intent=CameraIntent(MapCommandId(1,1),CameraSource.MODE,CampusMapViewMode.OVERVIEW,
            com.bitse.geotreasure.core.model.GeoPoint(39.735,116.175),1200.0,1300.0,.5,.5,outline,450)
        val west=MapCameraScale.browseCenter(intent,com.bitse.geotreasure.core.model.GeoPoint(39.5,115.0),15f,15f)
        val east=MapCameraScale.browseCenter(intent,com.bitse.geotreasure.core.model.GeoPoint(40.0,117.0),15f,15f)
        assertEquals(west.latitude,east.latitude,.000001)
        assertEquals(west.longitude,east.longitude,.000001)
        val close=MapCameraScale.browseCenter(intent,com.bitse.geotreasure.core.model.GeoPoint(40.0,117.0),15f,18f)
        assertTrue(close.longitude<116.18 && close.latitude<39.74)
        assertTrue(close.longitude>116.175)
        var atEdge=close
        repeat(100) {
            atEdge=MapCameraScale.browseCenter(intent,atEdge.copy(longitude=atEdge.longitude+.01),15f,18f)
            assertEquals(close.longitude,atEdge.longitude,.000001)
        }
        val reversed=MapCameraScale.browseCenter(intent,atEdge.copy(longitude=atEdge.longitude-.00001),15f,18f)
        assertTrue(reversed.longitude<atEdge.longitude)
    }
    @Test fun `follow zoom is closer than campus then school and same metres survive density change`() {
        val global=MapCameraScale.zoom(39.73,2400.0,1000.0)
        val campus=MapCameraScale.zoom(39.73,800.0,1000.0)
        val follow=MapCameraScale.zoom(39.73,220.0,1000.0)
        assertTrue(global<campus && campus<follow)
        assertEquals(1f,MapCameraScale.zoom(39.73,800.0,2000.0)-campus,.0001f)
    }
    @Test fun `invalid dimensions are rejected and zoom remains finite`() {
        assertThrows(IllegalArgumentException::class.java){MapCameraScale.zoom(39.73,0.0,1000.0)}
        assertTrue(MapCameraScale.zoom(85.0,1.0,1000.0).isFinite())
    }
}
