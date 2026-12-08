// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.feature.map

import com.bitse.geotreasure.core.map.CameraIntent
import com.bitse.geotreasure.core.map.CampusMapDoor
import com.bitse.geotreasure.core.map.CampusMapLayout
import com.bitse.geotreasure.core.map.CampusMapRoom
import com.bitse.geotreasure.core.map.CampusMapViewMode
import com.bitse.geotreasure.core.map.MapAccountAdapter
import com.bitse.geotreasure.core.map.MapAccountContext
import com.bitse.geotreasure.core.map.MapExperienceAction
import com.bitse.geotreasure.core.map.MapExperienceController
import com.bitse.geotreasure.core.map.MapExperienceState
import com.bitse.geotreasure.core.map.MapIdentityContext
import com.bitse.geotreasure.core.model.CampusFences
import com.bitse.geotreasure.core.model.CampusZone
import com.bitse.geotreasure.core.model.GeoPoint
import com.bitse.geotreasure.feature.uiworkpack.MapViewMode
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

/**
 * A 侧宿主桥（B《给A_地图界面接入回执》2026-12-01 第 1–3 条）：
 * - A 只派发 [MapExperienceAction]，相机策略归 B 的纯 reducer 所有；
 * - 消费最新 [CameraIntent]：程序相机动作不回传为 Gesture（B 第 2 条）；
 * - [MapAccountAdapter] 宿主生命周期内唯一实例（B_审核整改 2026-12-01 代次协议）。
 * 门动画/相机动画完成回执由宿主在动画结束时派发 [MapExperienceAction.AnimationFinished]。
 */
class MapExperienceBridge(
    val controller: MapExperienceController,
    private val now: () -> Instant = { Clock.System.now() },
) {
    private val mutableState = MutableStateFlow(MapExperienceState())

    /** 最新经验状态（含 gates/preview/pauses 所需全部字段）。 */
    val state: StateFlow<MapExperienceState> = mutableState.asStateFlow()

    /** 每次归约产生的新相机意图（revision 化，旧意图凭 id 失效）。 */
    val cameraIntents = MutableSharedFlow<CameraIntent>(extraBufferCapacity = 16)

    /** 宿主唯一账号适配器：只在 D 的串行权威状态流中调用（B_审核整改 接线示例）。 */
    val accountAdapter = MapAccountAdapter()
    val progressSession = com.bitse.geotreasure.core.map.MapProgressSession()

    /** 最近一次派发产生的 CameraIntent（同步读取用；测试与调试面板）。 */
    @Volatile
    var lastCameraIntent: CameraIntent? = null
        private set

    /** D 权威身份 → 地图账号上下文映射；null 表示过期身份，宿主丢弃并记录（不派发）。 */
    fun acceptIdentity(identity: MapIdentityContext): MapAccountContext? {
        val mapped = accountAdapter.accept(identity)
        if (mapped != null) {
            dispatch(MapExperienceAction.Account(mapped))
            progressSession.useAccount(mapped)
        }
        return mapped
    }

    /** 统一入口：所有动作经此处进入 B 的 reducer。 */
    fun dispatch(action: MapExperienceAction) {
        val next = controller.reduce(mutableState.value, action, now())
        if (next === mutableState.value) return
        mutableState.value = next
        val camera = next.camera
        when {
            // 新意图：更新引用并发出（消费方凭 revision 化 id 使用）
            camera != null && camera != lastCameraIntent -> {
                lastCameraIntent = camera
                cameraIntents.tryEmit(camera)
            }
            // reducer 撤销相机（手势/环境/代次变化）：旧意图同步失效，防止陈旧引用被继续消费
            camera == null && lastCameraIntent != null -> lastCameraIntent = null
        }
    }

    /** 便捷：三视野/预览选择（B 第 1 条：模式表达用户意图，不用 zoom 反推）。 */
    fun selectView(mode: MapViewMode, preview: CampusZone? = null) {
        dispatch(MapExperienceAction.SelectView(mode.toControllerMode(), preview))
    }
}

/** A1 三视野 ↔ B 视野枚举的唯一映射点。 */
fun MapViewMode.toControllerMode(): CampusMapViewMode = when (this) {
    MapViewMode.GLOBAL -> CampusMapViewMode.OVERVIEW
    MapViewMode.CAMPUS -> CampusMapViewMode.CAMPUS_OVERVIEW
    MapViewMode.FOLLOW -> CampusMapViewMode.FOLLOW_USER
}

/**
 * 调试候选布局：由围界唯一真源 [CampusFences]（2026-11-14 实测校准）构造。
 * 仅为 debug 接线演练提供 roomAt/outline；门与廊道数据等 B/E 交付后由
 * `CampusTransitReviewLoader.forReview`（pinji-transit-review/1）替换。
 */
fun debugCampusLayoutFromFences(): CampusMapLayout {
    val allPoints = CampusFences.allPolygons.flatten()
    require(allPoints.isNotEmpty())
    val minLat = allPoints.minOf { it.latitude }
    val maxLat = allPoints.maxOf { it.latitude }
    val minLng = allPoints.minOf { it.longitude }
    val maxLng = allPoints.maxOf { it.longitude }
    val schoolOutline = listOf(
        GeoPoint(minLat, minLng), GeoPoint(minLat, maxLng),
        GeoPoint(maxLat, maxLng), GeoPoint(maxLat, minLng),
    )
    val assetKeys = mapOf(
        CampusZone.NORTH to "north",
        CampusZone.EAST to "east",
        CampusZone.SOUTH to "south",
    )
    return CampusMapLayout(
        schoolOutline = schoolOutline,
        overviewAssetKey = "school-overview",
        rooms = CampusFences.zones.map { (zone, outline) ->
            CampusMapRoom(zone, outline, assetKeys.getValue(zone))
        },
        doors = emptyList<CampusMapDoor>(),
    )
}
