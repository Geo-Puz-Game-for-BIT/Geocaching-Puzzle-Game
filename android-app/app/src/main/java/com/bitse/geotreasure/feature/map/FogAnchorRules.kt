// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.feature.map

import com.bitse.geotreasure.core.model.GeoPoint
import com.bitse.geotreasure.core.model.Landmark

/** Projection metadata owns the anchor, not the caller's potentially different landmark subset. */
internal fun fogRenderAnchor(landmarks: List<Landmark>, projected: GeoPoint?, explicit: GeoPoint?): GeoPoint =
    explicit ?: projected ?: fogAnchorPoint(landmarks)
