// AI辅助：Codex 参与地图或定位回归用例的设计与代码修订，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.location

import com.bitse.geotreasure.core.model.GeoPoint
import com.bitse.geotreasure.core.model.LiangxiangTreasureCatalog
import com.bitse.geotreasure.core.model.LocalOffsetMeters
import com.bitse.geotreasure.core.model.PolygonCheckInArea
import org.junit.Assert.*
import org.junit.Test

class ZongjiaoRangeRevisionTest {
    @Test fun `rebase preserves exported absolute boundary without moving the landmark`() {
        val landmark = LiangxiangTreasureCatalog.landmarks.single { it.id == "lmk_north_zongjiao" }
        assertEquals(GeoPoint(39.733317, 116.171304), landmark.point)
        val sourceAnchor = GeoPoint(39.73335827, 116.17129064)
        val original = listOf(
            LocalOffsetMeters(-87.71754396911221, -36.90779887319432),
            LocalOffsetMeters(2.168294948777565, -36.66158000244504),
            LocalOffsetMeters(87.70841812795005, -37.1027712240656),
            LocalOffsetMeters(87.48766057389354, 45.943378062793535),
            LocalOffsetMeters(-88.62435392051188, 46.59897367866382),
        )
        val area = landmark.checkInArea as PolygonCheckInArea
        assertEquals(original.size, area.vertices.size)
        original.zip(area.vertices).forEach { (source, rebased) ->
            assertTrue(distanceMeters(offsetPoint(sourceAnchor, source), offsetPoint(landmark.point, rebased)) < 0.001)
        }
        assertTrue(containsArea(offsetPoint(landmark.point, LocalOffsetMeters(0.0, 49.0)), landmark.point, area))
        assertFalse(containsArea(offsetPoint(landmark.point, LocalOffsetMeters(0.0, 52.0)), landmark.point, area))
        assertFalse(containsArea(offsetPoint(landmark.point, LocalOffsetMeters(0.0, -40.0)), landmark.point, area))
        assertFalse(landmark.coordinateVerified)
    }
}
