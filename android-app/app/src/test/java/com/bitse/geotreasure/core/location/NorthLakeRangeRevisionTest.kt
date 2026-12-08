// AI辅助：Codex 参与地图或定位回归用例的设计与代码修订，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.location

import com.bitse.geotreasure.core.model.GeoPoint
import com.bitse.geotreasure.core.model.LiangxiangTreasureCatalog
import com.bitse.geotreasure.core.model.PolygonCheckInArea
import com.bitse.geotreasure.core.model.LocalOffsetMeters
import org.junit.Assert.*
import org.junit.Test

class NorthLakeRangeRevisionTest {
    @Test fun `lake keeps its identity anchor and reveals while adopting the five-point area`() {
        val lake = LiangxiangTreasureCatalog.landmarks.single { it.id == "lmk_north_lake" }
        assertEquals(GeoPoint(39.734934, 116.170196), lake.point)
        assertEquals(3, lake.revealPoints.size)
        assertEquals("fragment_north_lake", lake.fragmentId)
        val area = lake.checkInArea as PolygonCheckInArea
        assertEquals(5, area.vertices.size)
        assertEquals(0.637893, area.vertices[1].eastMeters, 0.000001)
        assertEquals(-101.998418, area.vertices[1].northMeters, 0.000001)
        assertEquals(195.0, area.vertices[2].eastMeters, 0.000001)
        assertEquals(101.0, area.vertices[3].northMeters, 0.000001)
        assertFalse(lake.coordinateVerified)
        // The small new southern triangle is included, while further south and
        // unchanged east/north boundaries stay excluded.
        assertTrue(containsArea(offsetPoint(lake.point, LocalOffsetMeters(0.64, -101.5)), lake.point, area))
        assertFalse(containsArea(offsetPoint(lake.point, LocalOffsetMeters(0.64, -102.3)), lake.point, area))
        assertFalse(containsArea(offsetPoint(lake.point, LocalOffsetMeters(196.0, 0.0)), lake.point, area))
        assertFalse(containsArea(offsetPoint(lake.point, LocalOffsetMeters(0.0, 102.0)), lake.point, area))
    }
}
