// AI辅助：Codex 参与地图或定位回归用例的设计与代码修订，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.location

import com.bitse.geotreasure.core.model.GeoPoint
import com.bitse.geotreasure.core.model.LocationSample
import com.bitse.geotreasure.core.model.LocationSourceKind
import kotlinx.datetime.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationFreshnessTest {

    private val now = Instant.fromEpochMilliseconds(1_000_000_000_000L)

    private fun sample(ageSeconds: Long): LocationSample = LocationSample(
        point = GeoPoint(39.0, 116.0),
        accuracyMeters = 10f,
        capturedAt = Instant.fromEpochMilliseconds(now.toEpochMilliseconds() - ageSeconds * 1000L),
        source = LocationSourceKind.GPS,
    )

    @Test
    fun nullSample_isNotFresh() {
        assertFalse(LocationFreshness.isFresh(null, now))
    }

    @Test
    fun ageWithinWindow_isFresh() {
        assertTrue(LocationFreshness.isFresh(sample(0L), now))
        assertTrue(LocationFreshness.isFresh(sample(5L), now))
    }

    @Test
    fun ageBeyondWindow_isStale() {
        assertFalse(LocationFreshness.isFresh(sample(6L), now))
    }

    @Test
    fun fractionalSecondBeyondWindow_isStale() {
        val expired = sample(5L).copy(
            capturedAt = Instant.fromEpochMilliseconds(now.toEpochMilliseconds() - 5_001),
        )
        assertFalse(LocationFreshness.isFresh(expired, now))
    }

    @Test
    fun fractionalSecondInFuture_isNotFresh() {
        val future = sample(0L).copy(
            capturedAt = Instant.fromEpochMilliseconds(now.toEpochMilliseconds() + 1),
        )
        assertFalse(LocationFreshness.isFresh(future, now))
    }

    @Test
    fun futureTimestamp_isNotFresh() {
        val future = LocationSample(
            point = GeoPoint(39.0, 116.0),
            accuracyMeters = 10f,
            capturedAt = Instant.fromEpochMilliseconds(now.toEpochMilliseconds() + 1000L),
            source = LocationSourceKind.GPS,
        )
        assertFalse(LocationFreshness.isFresh(future, now))
    }
}
