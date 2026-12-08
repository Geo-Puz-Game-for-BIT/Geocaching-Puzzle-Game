// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.map

import com.bitse.geotreasure.core.model.MapEvent
import com.bitse.geotreasure.core.model.MapRenderState
import com.bitse.geotreasure.core.model.GeoPoint
import kotlinx.coroutines.flow.Flow

interface MapAdapter {
    fun render(state: MapRenderState)

    fun focusOn(point: GeoPoint)

    fun observeEvents(): Flow<MapEvent>

    fun release()
}
