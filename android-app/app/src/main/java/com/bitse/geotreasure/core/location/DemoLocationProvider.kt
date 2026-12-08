// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.location

import android.os.SystemClock
import com.bitse.geotreasure.core.common.AppResult
import com.bitse.geotreasure.core.model.LiangxiangTreasureCatalog
import com.bitse.geotreasure.core.model.LocationSample
import com.bitse.geotreasure.core.model.LocationSourceKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.datetime.Clock

class DemoLocationProvider : LocationProvider {
    private val location = MutableStateFlow(createSample())

    override fun observeLocations(): Flow<LocationSample> = location

    override suspend fun getCurrentLocation(): AppResult<LocationSample> =
        AppResult.Success(location.value)

    override fun stopLocationUpdates() = Unit

    private fun createSample() = LocationSample(
        point = LiangxiangTreasureCatalog.landmarks.first().point,
        accuracyMeters = 18f,
        capturedAt = Clock.System.now(),
        source = LocationSourceKind.DEMO,
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(),
    )
}
