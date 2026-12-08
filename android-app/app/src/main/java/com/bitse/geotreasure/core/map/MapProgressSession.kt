// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.map

import com.bitse.geotreasure.core.model.GeoPoint

enum class MapRestoreStatus { NOT_REQUESTED, LOADING, READY, FAILED }
data class MapRestoreToken(val generation: Long, val accountId: String, val request: Long)
data class MapExplorationSnapshot(
    val exploredCenters: List<GeoPoint>, val discoveredLandmarkIds: Set<String>, val snapshotId: String,
)
data class MapProgressPresentation(
    val account: MapAccountContext,
    val status: MapRestoreStatus = MapRestoreStatus.NOT_REQUESTED,
    val request: MapRestoreToken? = null,
    // null means unknown/unrestored, NOT genuine zero progress.
    val exploration: MapExplorationSnapshot? = null,
    val completedLandmarkIds: Set<String>? = null,
    val completionStatus: MapRestoreStatus = MapRestoreStatus.NOT_REQUESTED,
    val temporarySight: GeoPoint? = null,
    val error: String? = null,
)

/** In-memory boundary only. D owns session permissions; C owns completion and photos.
 * Does not read the legacy global completed_landmark_ids preference or write P2 exploration.
 */
class MapProgressSession {
    var state = MapProgressPresentation(MapAccountContext(null, 0, false))
        private set
    private var serial = 0L

    fun useAccount(context: MapAccountContext) {
        if (context == state.account) return
        require(context.generation > state.account.generation)
        state = MapProgressPresentation(context)
    }

    fun beginRestore(): MapRestoreToken {
        val a = state.account
        require(a.canReadMap && a.accountId != null)
        val token = MapRestoreToken(a.generation, a.accountId, ++serial)
        state = state.copy(status = MapRestoreStatus.LOADING, request = token, error = null)
        return token
    }

    fun restored(token: MapRestoreToken, snapshot: MapExplorationSnapshot): Boolean {
        if (!accepts(token)) return false
        require(snapshot.snapshotId.isNotBlank())
        require(snapshot.exploredCenters.all { it.latitude.isFinite() && it.longitude.isFinite() && it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 })
        state = state.copy(status = MapRestoreStatus.READY, exploration = snapshot.copy(
            exploredCenters = snapshot.exploredCenters.toList(), discoveredLandmarkIds = snapshot.discoveredLandmarkIds.toSet()), request = null, error = null)
        return true
    }

    fun failed(token: MapRestoreToken, message: String): Boolean {
        if (!accepts(token)) return false
        state = state.copy(status = MapRestoreStatus.FAILED, request = null, error = message)
        return true
    }

    /** C supplies its independently restored results, never overwriting B exploration fields. */
    fun completion(context: MapAccountContext, status: MapRestoreStatus, ids: Set<String>?): Boolean {
        if (context != state.account || !context.canReadMap) return false
        require(status != MapRestoreStatus.READY || ids != null)
        state = state.copy(completionStatus = status, completedLandmarkIds = if (status == MapRestoreStatus.READY) ids!!.toSet() else state.completedLandmarkIds)
        return true
    }

    fun sight(context: MapAccountContext, point: GeoPoint?): Boolean {
        if (context != state.account || !context.canReadMap) return false
        state = state.copy(temporarySight = point)
        return true
    }

    private fun accepts(token: MapRestoreToken) = state.account.canReadMap && state.request == token &&
        state.account.accountId == token.accountId && state.account.generation == token.generation
}
