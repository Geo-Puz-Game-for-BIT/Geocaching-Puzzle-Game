// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.location

import com.bitse.geotreasure.core.common.AppResult
import com.bitse.geotreasure.core.model.LocationSample
import kotlinx.coroutines.flow.Flow

interface LocationProvider {
    /** Cancel this collection to release only this consumer's subscription. */
    fun observeLocations(): Flow<LocationSample>

    suspend fun getCurrentLocation(): AppResult<LocationSample>

    /** Global stop for every consumer; do not call on an individual page's exit. */
    fun stopLocationUpdates()
}
