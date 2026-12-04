package com.bitse.geotreasure.feature.uiworkpack

import com.bitse.geotreasure.core.model.GeoPoint
import kotlin.math.abs

/**
 * A1 三视野与校门交互 · 契约与纯逻辑（A_UI与交互工作包 2026-11-24）。
 *
 * 边界：A 只产生动作（MapViewIntent）并按状态表现；相机控制权归 B（B1）。
 * B 的 MapState/CameraIntent 接口尚未实现（G06 渲染路线未定），本文件只定义
 * A→B 动作与候选参数，不驱动真实相机。
 */

/** 三种主要视野（G01 统一口径）：全局 > 校区 > 跟随，可见范围依次递减。 */
enum class MapViewMode(val label: String) {
    GLOBAL("全局"),
    CAMPUS("校区"),
    FOLLOW("跟随"),
}

/** 跟随视野内部状态：跟随中 / 暂时查看（手动拖动后）。 */
enum class FollowPhase(val label: String) {
    FOLLOWING("跟随中"),
    TEMP_VIEW("暂时查看"),
}

/** 观察意图来源：区分用户手势与程序动画（B1：程序动画不算用户操作）。 */
enum class IntentSource { USER_TAP, PROGRAM }

/** 手势类型（A 上报给 B，回中计时由 B 管理）。 */
enum class MapGestureKind { DRAG, PINCH, TAP }

/**
 * A→B 动作清单。A 不持有相机状态，只发送意图；
 * B 唯一拥有相机控制策略（B1），回中计时、门判断、边界裁切均由 B 实现。
 */
sealed interface MapViewIntent {
    /** 选择主要视野。主动选择全局/校区/预览后不被空闲计时拉走（B1）。 */
    data class SelectMode(val mode: MapViewMode, val source: IntentSource = IntentSource.USER_TAP) : MapViewIntent

    /** 用户手势：立即暂停跟随追踪，由 B 重置空闲计时。 */
    data class UserGesture(val kind: MapGestureKind) : MapViewIntent

    /** 「回到我」：立即恢复跟随（临时查看态）。 */
    data object ResumeFollow : MapViewIntent

    /** 校区视野附加状态：预览其他校区。预览禁止业务写入（G04）。 */
    data class PreviewCampus(val campusName: String) : MapViewIntent

    /** 退出预览回到当前校区。 */
    data object ExitPreview : MapViewIntent

    /** 用户点击门入口，请求打开轻量详情卡（卡片打开时 B 暂停自动回中）。 */
    data object OpenGateCard : MapViewIntent

    /** 关闭门详情卡（关闭不影响定位与真实过门判断）。 */
    data object CloseGateCard : MapViewIntent
}

/**
 * A1 候选动效时长表（毫秒）。候选初值，须与 B 的 250–350ms 过门动效
 * 在同场景选样，不重复播放两段（工作包 A1 第 5 条）。
 * 同场景只播一段：跨视野切换用 A 的档位，过门反馈用 B 的档位。
 */
enum class ViewTransition(val durationMs: Int) {
    GLOBAL_TO_CAMPUS(550),
    CAMPUS_TO_FOLLOW(380),
    FOLLOW_TO_CAMPUS(550),
    FOLLOW_TO_GLOBAL(550),
    TEMP_VIEW_TO_FOLLOW(380),
    GATE_FEEDBACK_A(1000),
    GATE_FEEDBACK_B(300),
    ;

    companion object {
        /** 选段规则：同场景只选一段动效。reduceMotion 时返回 null（直接切换）。 */
        fun pickFor(scene: TransitionScene, reduceMotion: Boolean): ViewTransition? {
            if (reduceMotion) return null
            return when (scene) {
                TransitionScene.VIEW_MODE_SWITCH -> CAMPUS_TO_FOLLOW
                TransitionScene.GATE_CROSS_FEEDBACK -> GATE_FEEDBACK_B
            }
        }
    }
}

enum class TransitionScene { VIEW_MODE_SWITCH, GATE_CROSS_FEEDBACK }

// ---------------------------------------------------------------------------
// 门引导：常态 / 靠近（滞回），纯逻辑，独立于地标 visibleLandmarkIds（A 回执第 2 条）
// ---------------------------------------------------------------------------

/** 门引导层级：全局视野的简化连接标识 / 校区图常态 / 靠近强化引导。 */
enum class GateGuideLevel(val label: String) {
    /** 不在校区图上或距离过远：只显示简化连接标识。 */
    REMOTE("远端标识"),

    /** 校区图常态：门口一小段柔和亮光 + 名称。 */
    NORMAL("常态"),

    /** 靠近引导：亮光增强 + 「前往X校区」短文字 + 箭头。 */
    NEAR("靠近引导"),
}

/** 门引导视觉状态（按 G01 统一样式；显隐独立于地标 reveal 逻辑）。 */
data class GateGuideState(
    val gateId: String,
    val gateName: String,
    val targetCampusLabel: String,
    val level: GateGuideLevel,
    /** 定位不稳定时只显示「正在确认」，不得扩大门区伪装流畅（B 意见 7.2）。 */
    val positionUncertain: Boolean = false,
)

/**
 * 门引导滞回判定（候选值：进入 35m / 退出 50m，逐门实测调整；B 意见 7.2）。
 * 距离应到入口区域计算，不取门中心圆；本函数只做滞回，距离语义由 B 提供。
 */
object GateGuideHysteresis {
    const val ENTER_METERS: Double = 35.0
    const val EXIT_METERS: Double = 50.0

    fun evaluate(
        distanceToGateMeters: Double,
        currentlyNear: Boolean,
        enterMeters: Double = ENTER_METERS,
        exitMeters: Double = EXIT_METERS,
    ): Boolean = when {
        currentlyNear -> distanceToGateMeters < exitMeters
        else -> distanceToGateMeters < enterMeters
    }

    /** 多门同时接近时取距离最小且层级最高的一个，避免箭头来回跳（稳定优先级）。 */
    fun pickStableGate(
        candidates: List<GateGuideState>,
        distances: Map<String, Double>,
    ): GateGuideState? = candidates
        .filter { distances.containsKey(it.gateId) }
        .maxByOrNull { it.level.ordinal }
        ?.let { primary ->
            val sameLevel = candidates.filter { it.level == primary.level }
            sameLevel.minByOrNull { abs(distances.getValue(it.gateId)) } ?: primary
        }
}

/** 跟随内自动回中的 UI 侧门控（计时本体归 B；A 只上报这些抑制原因）。 */
enum class AutoRecenterBlocker(val label: String) {
    NONE("无"),
    GESTURE_HOLD("手指按住"),
    CARD_OPEN("详情卡打开"),
    PREVIEW("预览其他校区"),
    BACKGROUND("应用在后台"),
    LOCATION_UNAVAILABLE("定位不可用"),
}

// ---------------------------------------------------------------------------
// A3 消费的生命周期契约（实际状态源归 B/C；本处为 A 侧只读契约与判定纯逻辑）
// ---------------------------------------------------------------------------

/** C2 提供的「业务忙」可观察状态（A 据此抑制过门过场与导航抢占）。 */
enum class BusinessActivityKind(val label: String) {
    NONE("空闲"),
    CAMERA("拍照中"),
    UPLOAD("上传中"),
    SUBMIT("提交检查中"),
    RESULT_QUERY("结果查询中"),
    UNKNOWN_SEAL("UNKNOWN 待封存"),
}

data class BusinessBusyState(
    val kind: BusinessActivityKind = BusinessActivityKind.NONE,
    val isMapForeground: Boolean = true,
)

object LifecycleRules {
    /**
     * 业务进行中或地图不在前台 → 抑制过门过场动画，不抢导航、不补播。
     * 返回地图按 B 最新状态直接显示（工作包 A3 第 2 条）。
     */
    fun shouldSuppressGateAnimation(state: BusinessBusyState): Boolean =
        state.kind != BusinessActivityKind.NONE || !state.isMapForeground

    /** 自动回中允许判定：任一抑制原因命中即不回中（B1 第 3 条）。 */
    fun canAutoRecenter(blocker: AutoRecenterBlocker): Boolean =
        blocker == AutoRecenterBlocker.NONE

    /** 旧计时/旧动画回调失效：只有最新一代（generation）的回调可消费。 */
    fun isStaleCallback(callbackGeneration: Int, currentGeneration: Int): Boolean =
        callbackGeneration != currentGeneration
}

// ---------------------------------------------------------------------------
// 校区预览（校区视野的附加状态，不增加第四个主要视野）
// ---------------------------------------------------------------------------

/** 预览态视觉约束数据（A 回执第 3 条：常驻横幅 + 降饱和 + 交互禁用）。 */
data class CampusPreviewState(
    val previewCampusName: String,
    val isCurrentLocationCampus: Boolean = false,
) {
    /** 横幅文案：始终标注「非当前位置」，未发现任务不因预览泄漏。 */
    val bannerText: String
        get() = if (isCurrentLocationCampus) {
            "正在查看 · $previewCampusName"
        } else {
            "正在预览 · $previewCampusName（非当前位置）"
        }
}

/** 三视野切换的视野范围单调性校验：全局 > 校区 > 跟随（B 意见 3 节末）。 */
object ViewModeOrder {
    private val rank = mapOf(
        MapViewMode.GLOBAL to 2,
        MapViewMode.CAMPUS to 1,
        MapViewMode.FOLLOW to 0,
    )

    fun isMonotonic(candidate: List<MapViewMode>): Boolean {
        val values = candidate.map { rank.getValue(it) }
        return values.zipWithNext().all { (a, b) -> a > b }
    }
}

/** 跟随尺度候选值（米/屏幕短边，180–250m，实测调整；不是开雾/发现/打卡半径）。 */
const val FOLLOW_VIEW_SPAN_METERS_CANDIDATE: Double = 200.0

/** 门入口点击区下限（A 回执第 2 条：≥48dp）。 */
const val GATE_TOUCH_TARGET_DP: Int = 48

/** 门引导小字下限（B 意见 7.1：12–14sp 起试，不能变成看不清的装饰）。 */
const val GATE_GUIDE_TEXT_SP: Int = 13

/** 空闲自动回中候选值（秒）：只在跟随内「暂时查看」态生效。 */
const val AUTO_RECENTER_IDLE_SECONDS_CANDIDATE: Int = 12

/** 空闲占位：预览校区的安全示例坐标（仅 UI 演示用，不写入任何业务状态）。 */
val DEMO_PREVIEW_CENTER: GeoPoint = GeoPoint(latitude = 39.963, longitude = 116.311)
