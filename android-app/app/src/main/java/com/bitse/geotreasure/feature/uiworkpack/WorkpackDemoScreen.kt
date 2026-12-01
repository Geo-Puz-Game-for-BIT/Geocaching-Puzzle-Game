package com.bitse.geotreasure.feature.uiworkpack

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bitse.geotreasure.core.ui.components.BannerBar
import com.bitse.geotreasure.core.ui.components.BannerTone
import com.bitse.geotreasure.core.ui.components.InfoNote
import com.bitse.geotreasure.core.ui.components.OutlineCard
import com.bitse.geotreasure.core.ui.components.SectionTitle
import com.bitse.geotreasure.core.ui.theme.AppText
import com.bitse.geotreasure.core.ui.theme.HairLine
import com.bitse.geotreasure.core.ui.theme.OnSurface
import com.bitse.geotreasure.core.ui.theme.OnSurfaceVariant
import com.bitse.geotreasure.core.ui.theme.Primary
import com.bitse.geotreasure.core.ui.theme.Radius
import com.bitse.geotreasure.core.ui.theme.Surface as BrandSurface
import kotlin.math.roundToInt

/**
 * A 工作包演示枢纽（debug 构建可见，入口在地图调试面板）。
 * 页签：三视野 / 校门引导 / 账号恢复 / 生命周期。
 * 所有 mock 状态只驱动 UI 表现，不写死为业务成功；真实接口由 B/C/D 落地后替换。
 */
@Composable
fun WorkpackDemoScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var tab by remember { mutableIntStateOf(0) }
    val tabs = listOf("三视野", "校门引导", "账号恢复", "生命周期")
    Column(modifier = modifier.fillMaxSize().background(BrandSurface)) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("A 工作包演示", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = onBack) { Text("返回") }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            tabs.forEachIndexed { index, label ->
                FilterChip(selected = tab == index, onClick = { tab = index }, label = { Text(label) })
            }
        }
        when (tab) {
            0 -> ViewModeDemoTab(Modifier.fillMaxSize())
            1 -> GateGuideDemoTab(Modifier.fillMaxSize())
            2 -> AccountDemoTab(Modifier.fillMaxSize())
            else -> LifecycleDemoTab(Modifier.fillMaxSize())
        }
    }
}

// ---------------------------------------------------------------------------
// 页签一：三视野
// ---------------------------------------------------------------------------

@Composable
private fun ViewModeDemoTab(modifier: Modifier = Modifier) {
    var mode by remember { mutableStateOf(MapViewMode.FOLLOW) }
    var followPhase by remember { mutableStateOf(FollowPhase.FOLLOWING) }
    var preview by remember { mutableStateOf<CampusPreviewState?>(null) }
    val intents = remember { mutableStateListOf<String>() }

    fun log(text: String) {
        intents.add(0, text)
        if (intents.size > 6) intents.removeAt(intents.size - 1)
    }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionTitle("三视野切换控件（点击 ≥48dp，文字+图标不只靠颜色）")
        ViewModeSwitcher(
            selected = mode,
            onSelect = { next ->
                mode = next
                preview = null
                followPhase = if (next == MapViewMode.FOLLOW) FollowPhase.FOLLOWING else followPhase
                log("→B SelectMode(${next.label})")
            },
        )
        // 视野范围单调性提示（全局 > 校区 > 跟随）
        val monotonicOk = ViewModeOrder.isMonotonic(listOf(MapViewMode.GLOBAL, MapViewMode.CAMPUS, MapViewMode.FOLLOW))
        Text(
            if (monotonicOk) "预设可见范围：全局 > 校区 > 跟随（单调性校验通过）" else "单调性校验失败！",
            style = AppText.small,
            color = if (monotonicOk) OnSurfaceVariant else MaterialTheme.colorScheme.error,
        )

        SectionTitle("跟随内状态（手动拖动 → 暂时查看）")
        FollowPhaseChip(
            phase = followPhase,
            onResumeFollow = {
                followPhase = FollowPhase.FOLLOWING
                log("→B ResumeFollow")
            },
        )
        if (mode == MapViewMode.FOLLOW) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("模拟手势：", style = AppText.small, color = OnSurfaceVariant)
                OutlinedButton(onClick = {
                    followPhase = FollowPhase.TEMP_VIEW
                    log("→B UserGesture(DRAG)（回中计时由 B 管理）")
                }) { Text("拖动地图") }
                Text(
                    "候选：${AUTO_RECENTER_IDLE_SECONDS_CANDIDATE}s 空闲自动回中（仅暂时查看态）",
                    style = AppText.caption,
                    color = OnSurfaceVariant,
                )
            }
        }

        SectionTitle("校区预览（校区视野的附加状态，不新增第四视野）")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = {
                preview = CampusPreviewState("东校区", isCurrentLocationCampus = false)
                log("→B PreviewCampus(东校区)（预览禁写）")
            }) { Text("预览东校区") }
            OutlinedButton(onClick = {
                preview = null
                log("→B ExitPreview")
            }) { Text("退出预览") }
        }
        preview?.let { CampusPreviewBanner(state = it, onExitPreview = { preview = null }) }

        SectionTitle("候选动效表（与 B 的 250–350ms 同场景选样，不播两段）")
        OutlineCard {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("全局→校区 ${ViewTransition.GLOBAL_TO_CAMPUS.durationMs}ms", style = AppText.small)
                Text("校区↔跟随 ${ViewTransition.CAMPUS_TO_FOLLOW.durationMs}ms", style = AppText.small)
                Text("跟随→全局 ${ViewTransition.FOLLOW_TO_GLOBAL.durationMs}ms", style = AppText.small)
                Text("过门反馈：B 档 ${ViewTransition.GATE_FEEDBACK_B.durationMs}ms（同场景不播 A 档 ${ViewTransition.GATE_FEEDBACK_A.durationMs}ms）", style = AppText.small)
                Text("减少动态效果：直接切换（pickFor 返回 null）", style = AppText.small, color = OnSurfaceVariant)
            }
        }

        SectionTitle("A→B 动作清单（最近 6 条）")
        if (intents.isEmpty()) {
            Text("尚未发送动作", style = AppText.small, color = OnSurfaceVariant)
        } else {
            intents.forEach {
                Surface(shape = Radius.card, color = BrandSurface, border = androidx.compose.foundation.BorderStroke(1.dp, HairLine), modifier = Modifier.fillMaxWidth()) {
                    Text(it, style = AppText.small, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
                }
            }
        }
        InfoNote(
            text = "A 只发动作、按状态表现；相机控制权与回中计时归 B（MapState/CameraIntent 落地后接线，当前为动作演示）。",
            icon = Icons.Rounded.SwapHoriz,
            modifier = Modifier.padding(bottom = 16.dp),
        )
    }
}

// ---------------------------------------------------------------------------
// 页签二：校门引导
// ---------------------------------------------------------------------------

@Composable
private fun GateGuideDemoTab(modifier: Modifier = Modifier) {
    var distance by remember { mutableStateOf(60.0) }
    var near by remember { mutableStateOf(false) }
    var uncertain by remember { mutableStateOf(false) }
    var cardOpen by remember { mutableStateOf(false) }

    // 滞回：进入 35m / 退出 50m（副作用收敛到 LaunchedEffect）
    LaunchedEffect(distance) {
        near = GateGuideHysteresis.evaluate(distance, near)
    }
    val level = if (near) GateGuideLevel.NEAR else GateGuideLevel.NORMAL
    val state = GateGuideState(
        gateId = "gate-demo-01",
        gateName = "良乡东门",
        targetCampusLabel = "东校区",
        level = level,
        positionUncertain = uncertain,
    )

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionTitle("门引导层级（显隐独立于地标 visibleLandmarkIds）")
        Surface(shape = Radius.card, color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().height(180.dp)) {
            Box(contentAlignment = Alignment.Center) {
                GateGuideMarker(
                    state = state,
                    onOpenCard = { cardOpen = true },
                )
            }
        }
        Text("距入口区域：${distance.roundToInt()}m", style = AppText.small, color = OnSurfaceVariant)
        Slider(
            value = distance.toFloat(),
            onValueChange = { distance = it.toDouble() },
            valueRange = 10f..80f,
        )
        Text(
            "滞回判定：进入 <${GateGuideHysteresis.ENTER_METERS.toInt()}m，退出 >${GateGuideHysteresis.EXIT_METERS.toInt()}m（当前=${
                if (near) "靠近引导" else "常态"
            }）",
            style = AppText.small,
            color = OnSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(checked = uncertain, onCheckedChange = { uncertain = it })
            Text("模拟定位不稳定（只显示「正在确认」，不扩大门区）", style = AppText.small)
        }
        if (cardOpen) {
            GateCardSummary(state = state, onClose = { cardOpen = false })
        }
        InfoNote(
            text = "引导 ≠ 过门：确认到达对侧才切换校区；亮光外有形状与文字信息，白天户外可辨认；小字 ${GATE_GUIDE_TEXT_SP}sp 起。",
            icon = Icons.Rounded.PauseCircle,
            modifier = Modifier.padding(bottom = 16.dp),
        )
    }
}

// ---------------------------------------------------------------------------
// 页签三：账号恢复
// ---------------------------------------------------------------------------

@Composable
private fun AccountDemoTab(modifier: Modifier = Modifier) {
    val source = remember { MockAccountStateSource() }
    val account by source.state.collectAsState()
    var moduleStates by remember {
        mutableStateOf(
            listOf(
                ModuleRecoveryState(RecoveryModule.MAP_PROGRESS, ModuleLoadPhase.LOADING),
                ModuleRecoveryState(RecoveryModule.EXPLORATION, ModuleLoadPhase.READY, "已恢复", 3),
                ModuleRecoveryState(RecoveryModule.PUZZLE, ModuleLoadPhase.EMPTY, "服务端确认真空"),
            ),
        )
    }
    var loggedOut by remember { mutableStateOf(false) }
    var loginInvalidReason by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionTitle("账号状态（D1 六类；当前为 mock 状态源）")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "${account.phase.label} · ${account.accountId} · 会话代次 ${account.sessionVersion}",
                style = AppText.small.copy(fontWeight = FontWeight.Bold),
                color = OnSurface,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = {
                source.switchAccount("demo-user-${(1..99).random()}")
                loggedOut = false
            }) { Text("切换账号") }
        }
        // 生命周期 key 演示：账号/代次变化 → 整棵页面树 keyed 重建
        Text(
            "生命周期 key = ${account.lifecycleKey}（账号变更时按 key 重建页面树，清旧可见状态；不删除 C 封存草稿）",
            style = AppText.caption,
            color = OnSurfaceVariant,
        )
        // 状态→页面映射
        Text(
            "页面映射 → ${AccountPageRouter.pageFor(account.phase).label}",
            style = AppText.small,
            color = Primary,
        )

        SectionTitle("切到指定状态")
        FlowRowChips(
            options = AccountWorkpackPhase.entries.map { it.label },
            selectedLabel = account.phase.label,
            onSelect = { label ->
                val phase = AccountWorkpackPhase.entries.first { it.label == label }
                source.setPhase(
                    phase,
                    invalidReason = if (phase == AccountWorkpackPhase.INVALID_RELOGIN) "账号已在其他设备登录，请重新登录" else null,
                )
            },
        )

        when (AccountPageRouter.pageFor(account.phase)) {
            AccountPage.LOGIN -> {
                LoginRegisterWorkpackScreen(
                    invalidReason = loginInvalidReason ?: account.invalidReason,
                    onLoginSuccess = {
                        source.bumpSession()
                        source.setPhase(AccountWorkpackPhase.VALID_ONLINE)
                        loggedOut = false
                    },
                )
            }
            AccountPage.BOOTSTRAP -> BannerBar("初始化中：不渲染业务页面", BannerTone.Info)
            AccountPage.BUSINESS, AccountPage.BUSINESS_READONLY -> {
                if (account.phase == AccountWorkpackPhase.OFFLINE_READONLY) {
                    OfflineReadonlyBanner()
                }
                SectionTitle("分模块恢复（四态）")
                FlowRowChips(
                    options = ModuleLoadPhase.entries.map { it.label },
                    selectedLabel = null,
                    onSelect = { label ->
                        val phase = ModuleLoadPhase.entries.first { it.label == label }
                        // 演示：改第一模块状态（错误态不当作零）
                        moduleStates = moduleStates.mapIndexed { i, s ->
                            if (i == 0) s.copy(phase = phase, detail = if (phase == ModuleLoadPhase.ERROR_RETRY) "SCF InsufficientBalance（模拟）" else "") else s
                        }
                    },
                )
                moduleStates.forEach { s ->
                    Text(
                        "· ${s.module.label}：${s.phase.label}${if (RecoveryRules.mayShowCount(s) && s.itemCount != null) "（${s.itemCount} 条）" else if (!RecoveryRules.mayShowCount(s)) "（计数隐藏：未恢复不当作零）" else ""}",
                        style = AppText.small,
                        color = if (s.phase.isError) MaterialTheme.colorScheme.error else OnSurface,
                    )
                }
                if (loggedOut) {
                    BannerBar("演示「退出待确认」：请切到「退出待确认」状态查看遮罩页", BannerTone.Warn)
                }
                OutlinedButton(onClick = { loggedOut = true; source.setPhase(AccountWorkpackPhase.LOGOUT_PENDING) }) {
                    Text("（演示）发起退出")
                }
            }
            AccountPage.LOCKED -> AccountLockedScreen(
                phase = account.phase,
                hint = null,
                onRetryUnlock = { source.setPhase(AccountWorkpackPhase.VALID_ONLINE) },
            )
            AccountPage.LOGOUT_LOCK -> AccountLockedScreen(
                phase = account.phase,
                hint = account.pendingLogoutHint ?: "退出请求未完成 · 可重试；未收到服务端终态前不显示登录页",
                onRetryUnlock = { source.setPhase(AccountWorkpackPhase.VALID_ONLINE); loggedOut = false },
            )
        }
        InfoNote(
            text = "登录/注册接口归 D2；恢复数据源归 C3。mock 状态源仅驱动 UI 表现，不写死为业务成功。",
            icon = Icons.Rounded.SwapHoriz,
            modifier = Modifier.padding(bottom = 16.dp),
        )
    }
}

// ---------------------------------------------------------------------------
// 页签四：生命周期
// ---------------------------------------------------------------------------

@Composable
private fun LifecycleDemoTab(modifier: Modifier = Modifier) {
    var busy by remember { mutableStateOf(BusinessActivityKind.NONE) }
    var mapForeground by remember { mutableStateOf(true) }
    var blocker by remember { mutableStateOf(AutoRecenterBlocker.NONE) }

    val suppress = LifecycleRules.shouldSuppressGateAnimation(BusinessBusyState(busy, mapForeground))
    val canRecenter = LifecycleRules.canAutoRecenter(blocker)

    Column(
        modifier = modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        SectionTitle("业务忙状态（C2 可观察状态，A 只读）")
        FlowRowChips(
            options = BusinessActivityKind.entries.map { it.label },
            selectedLabel = busy.label,
            onSelect = { label -> busy = BusinessActivityKind.entries.first { it.label == label } },
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(checked = mapForeground, onCheckedChange = { mapForeground = it })
            Text("地图页在前台", style = AppText.small)
        }
        if (suppress) {
            BannerBar(
                text = "过门过场已抑制：业务进行中或地图不在前台，不抢导航、不播过门；返回地图按 B 最新状态直接显示，不补播旧动画。",
                tone = BannerTone.Warn,
            )
        } else {
            BannerBar("空闲：过门反馈可正常播放（B 档 ${ViewTransition.GATE_FEEDBACK_B.durationMs}ms）", BannerTone.Info)
        }

        SectionTitle("自动回中抑制原因（计时本体归 B）")
        FlowRowChips(
            options = AutoRecenterBlocker.entries.map { it.label },
            selectedLabel = blocker.label,
            onSelect = { label -> blocker = AutoRecenterBlocker.entries.first { it.label == label } },
        )
        Text(
            if (canRecenter) "允许自动回中" else "不回中：${blocker.label}",
            style = AppText.small,
            color = if (canRecenter) OnSurface else MaterialTheme.colorScheme.error,
        )

        SectionTitle("旧回调失效")
        var gen by remember { mutableIntStateOf(1) }
        Text(
            "当前代次 gen=$gen；gen=1 的旧回调${if (LifecycleRules.isStaleCallback(1, gen)) "已失效（不消费）" else "有效"}",
            style = AppText.small,
        )
        OutlinedButton(onClick = { gen += 1 }) { Text("新代次 +1（旧计时/旧动画回调失效）") }
        InfoNote(
            text = "调试入口（显示全图/拖动地标/本演示页）均限定 debug 构建；正式包由 BuildConfig.DEBUG 门控。",
            icon = Icons.Rounded.SwapHoriz,
            modifier = Modifier.padding(bottom = 16.dp),
        )
    }
}

// ---------------------------------------------------------------------------
// 通用：横向流式选择 chips
// ---------------------------------------------------------------------------

@Composable
private fun FlowRowChips(
    options: List<String>,
    selectedLabel: String?,
    onSelect: (String) -> Unit,
) {
    // 简单两列网格替代 ExperimentalLayoutApi 的 FlowRow，避免实验 API
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.chunked(3).forEach { rowOptions ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowOptions.forEach { option ->
                    FilterChip(
                        selected = option == selectedLabel,
                        onClick = { onSelect(option) },
                        label = { Text(option) },
                    )
                }
            }
        }
    }
}
