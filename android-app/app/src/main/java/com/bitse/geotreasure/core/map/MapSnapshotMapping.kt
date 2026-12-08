// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.map

import com.bitse.geotreasure.core.model.GeoPoint

enum class MapSnapshotSource { SERVER_CONFIRMED, ACCOUNT_LOCAL_CONFIRMED }
data class MapSnapshotInput(
    val accountId: String,
    val source: MapSnapshotSource,
    val exploredCenters: List<GeoPoint>?,
    val discoveredLandmarkIds: Set<String>?,
    /** Server snapshot/version, or revision persisted with this account's local snapshot. */
    val revision: String?,
)

/** null is pending/unsupported, not a genuine empty history. No P2 writes or implicit inference. */
object MapSnapshotMapping {
    fun confirmed(context: MapAccountContext, input: MapSnapshotInput): MapExplorationSnapshot? {
        if (!context.canReadMap || context.accountId == null || input.accountId != context.accountId) return null
        val centers = input.exploredCenters ?: return null
        val discovered = input.discoveredLandmarkIds ?: return null
        val revision = input.revision?.takeIf { it.isNotBlank() } ?: return null
        require(centers.all { it.latitude.isFinite() && it.longitude.isFinite() && it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 })
        require(discovered.none { it.isBlank() })
        return MapExplorationSnapshot(centers.toList(), discovered.toSet(), "${input.source.name}:$revision")
    }
}
