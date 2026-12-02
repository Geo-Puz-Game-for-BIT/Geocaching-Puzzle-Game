package com.bitse.geotreasure.feature.map


import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationDisabled
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.bitse.geotreasure.core.model.LocationSample
import com.bitse.geotreasure.core.model.LocationSourceKind
import com.bitse.geotreasure.core.model.MapEvent
import com.bitse.geotreasure.core.ui.compactDescription
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.roundToInt
import java.util.Locale
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.bitse.geotreasure.core.ui.components.AppButton
import com.bitse.geotreasure.core.ui.components.AppTab
import com.bitse.geotreasure.core.ui.components.AppTabBar
import com.bitse.geotreasure.core.ui.components.BannerBar
import com.bitse.geotreasure.core.ui.components.BannerTone
import com.bitse.geotreasure.core.ui.components.BrandHeader
import com.bitse.geotreasure.core.ui.components.CampusSegmentedControl
import com.bitse.geotreasure.core.ui.components.LandmarkImage
import com.bitse.geotreasure.core.ui.components.ProtoMetaRow
import com.bitse.geotreasure.core.ui.components.REVEAL_HINT_TEXT
import com.bitse.geotreasure.core.ui.components.terrainOf
import com.bitse.geotreasure.core.ui.theme.AppText
import com.bitse.geotreasure.core.ui.theme.HairLine
import com.bitse.geotreasure.core.ui.theme.MapCanvas
import com.bitse.geotreasure.core.ui.theme.OnSurface
import com.bitse.geotreasure.core.ui.theme.OnSurfaceVariant
import com.bitse.geotreasure.core.ui.theme.Primary
import com.bitse.geotreasure.core.ui.theme.PrimaryContainer
import com.bitse.geotreasure.core.ui.theme.Radius
import com.bitse.geotreasure.core.ui.theme.Surface as BrandSurface
import com.bitse.geotreasure.core.model.LiangxiangTreasureCatalog
import com.bitse.geotreasure.core.map.MapCommandId
import com.bitse.geotreasure.core.map.MapDrawingArea
import com.bitse.geotreasure.core.map.MapExperienceAction
import com.bitse.geotreasure.core.map.MapExperienceController
import com.bitse.geotreasure.core.map.MapIdentityContext
import com.bitse.geotreasure.core.map.MapResourceStatus
import com.bitse.geotreasure.feature.uiworkpack.MapViewMode
import com.bitse.geotreasure.BuildConfig
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import com.bitse.geotreasure.core.map.CampusTransitReviewLoader
import com.bitse.geotreasure.core.map.CampusMapViewMode
import kotlinx.coroutines.delay

// 开发者调试入口：隐藏（A3 要求限定 debug 构建；代码保留，改 true 即恢复）。
private const val SHOW_DEV_DEBUG_ENTRY = false

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    viewModel: MapViewModel,
    onOpenLandmark: (String) -> Unit,
    onOpenPuzzle: () -> Unit,
    onOpenRecords: () -> Unit,
    onOpenAccount: (() -> Unit)? = null,
    onOpenWorkpack: (() -> Unit)? = null,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context.findActivity()
    val lifecycleOwner = LocalLifecycleOwner.current
    var focusRequest by remember { mutableStateOf<MapFocusRequest?>(null) }
    // 传送门：本次会话内已提示过的校区（不覆盖三视野，仅全局视野下自动提示一次）
    var portalPromptedZones by remember { mutableStateOf<Set<com.bitse.geotreasure.core.model.CampusZone>>(emptySet()) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val canAskAgain = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.ACCESS_FINE_LOCATION)
        } ?: false
        viewModel.onAction(MapAction.PermissionResult(granted, canAskAgain))
    }

    // B《给A_地图界面接入回执》接线：前台状态（Environment.foreground）
    var foreground by remember { mutableStateOf(true) }

    DisposableEffect(lifecycleOwner, context, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                foreground = true
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION,
                ) == PackageManager.PERMISSION_GRANTED
                viewModel.onAction(MapAction.PermissionSnapshot(granted))
            }
            if (event == Lifecycle.Event.ON_PAUSE) {
                foreground = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // ===== B 地图经验接线（MapExperienceBridge）=====
    // A 只派发动作，相机策略归 B 的纯 reducer；消费修订号 CameraIntent（程序动作不回传 Gesture）。
    val mapExperience = remember {
        val layout=context.assets.open("campus_maps/transit-review.json").bufferedReader().use { CampusTransitReviewLoader.forReview(it.readText()) }
        MapExperienceBridge(MapExperienceController(layout))
    }
    val experienceState by mapExperience.state.collectAsStateWithLifecycle()
    var mapWidth by remember { mutableStateOf(0) }
    var mapHeight by remember { mutableStateOf(0) }
    var headerHeight by remember { mutableStateOf(0) }
    var bottomHeight by remember { mutableStateOf(0) }
    val density=LocalDensity.current.density
    LaunchedEffect(mapWidth,mapHeight,headerHeight,bottomHeight) {
        if(mapWidth>0 && mapHeight>headerHeight+bottomHeight+40) {
            mapExperience.dispatch(MapExperienceAction.DrawingArea(MapDrawingArea(
                mapWidth.toDouble(),mapHeight.toDouble(),topPx=headerHeight.toDouble(),bottomPx=bottomHeight.toDouble())))
        }
    }

    // 资源键上报（B 第 4 条：north/east/south/school-overview 逻辑键；本轮底图 v12 均可渲染）

    // 身份映射（B_审核整改 代次协议：宿主唯一 adapter，只在权威状态流中调用）。
    // D 未落地：debug 授予可读地图演练接线；release 保持不可读（reducer 全程静默），等 D 交付。
    LaunchedEffect(Unit) {
        mapExperience.acceptIdentity(
            MapIdentityContext(
                accountId = if (BuildConfig.DEBUG) "debug-user" else null,
                identityGeneration = 0,
                canReadMap = BuildConfig.DEBUG,
            ),
        )
        listOf("school-overview", "north", "east", "south").forEach { key ->
            mapExperience.dispatch(MapExperienceAction.Resource(key, MapResourceStatus.READY))
        }
    }

    // 位置 → Position 动作（reducer 再做新鲜度/精度/速度门控）
    LaunchedEffect(uiState.userLocation) {
        uiState.userLocation?.let { sample ->
            mapExperience.dispatch(
                MapExperienceAction.Position(sample, mapExperience.state.value.account.generation),
            )
        }
    }

    // 环境：前台/地图可见/业务忙（C2 未实现，暂恒 false）/大卡片（地标详情卡打开）
    LaunchedEffect(foreground, uiState.selectedLandmarkId) {
        mapExperience.dispatch(
            MapExperienceAction.Environment(
                foreground = foreground,
                mapVisible = true,
                businessBusy = false,
                largeCard = uiState.selectedLandmarkId != null,
            ),
        )
    }

    // CameraIntent is now driven by the actual AMap adapter, never by a delay pretending to animate.

    // 空闲回中 Tick（B 策略：跟随态手势暂停 12s 后经 Tick 恢复）
    LaunchedEffect(Unit) {
        while (true) {
            delay(1_000)
            val s = mapExperience.state.value
            mapExperience.dispatch(MapExperienceAction.Tick(MapCommandId(s.account.generation, s.revision)))
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.effects.collectLatest { effect ->
            when (effect) {
                MapEffect.RequestLocationPermission -> permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION)
                MapEffect.OpenAppSettings -> context.startActivity(
                    Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    ),
                )

                is MapEffect.NavigateToLandmark -> onOpenLandmark(effect.landmarkId)
                is MapEffect.ShowMessage -> Unit
            }
        }
    }

    // P01 原型结构：品牌头图 + 地图内容区 + 原型底卡 + 底部三 Tab（探索/拼图/我的）
    var selectedCampus by remember { mutableStateOf(com.bitse.geotreasure.core.model.CampusZone.SOUTH) }
    LaunchedEffect(experienceState.browsingZone) { experienceState.browsingZone?.let {selectedCampus=it} }
    Column(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxWidth().weight(1f)) {
        val shouldUseAmap = !uiState.usingDemoMap && uiState.privacyAccepted
        // P01 迷雾（高德路径）：AMap 原生 marker 的屏幕坐标 + 地理锚定帧，供 FogOverlay 开孔与云场跟随地图
        var amapMarkerScreens by remember { mutableStateOf<Map<String, Offset>>(emptyMap()) }
        var amapFogFrame by remember { mutableStateOf<FogGeoFrame?>(null) }
        if (shouldUseAmap) {
            AmapMapContent(
                state = uiState.renderState.let { render ->
                    val zone=if(experienceState.viewMode==CampusMapViewMode.OVERVIEW)null else experienceState.browsingZone
                    render.copy(landmarks=render.landmarks.filter { zone==null || it.campusZone==zone },
                        userLocation=render.userLocation)
                },
                focusRequest = null,
                experience = experienceState,
                cameraController = mapExperience.controller,
                clipOutline = if(experienceState.viewMode==CampusMapViewMode.OVERVIEW) mapExperience.controller.layout.schoolOutline
                    else experienceState.browsingZone?.let {mapExperience.controller.layout.outlineFor(it)} ?: mapExperience.controller.layout.schoolOutline,
                onPointer = {mapExperience.dispatch(MapExperienceAction.Pointer(it))},
                onGesture = {mapExperience.dispatch(MapExperienceAction.Gesture)},
                onMapSize = { w,h -> mapWidth=w;mapHeight=h },
                onMarkerScreens = { amapMarkerScreens = it },
                onFogFrame = { amapFogFrame = it },
                onEvent = { event ->
                    when (event) {
                        is MapEvent.LandmarkSelected -> viewModel.onAction(MapAction.SelectLandmark(event.landmarkId))
                        is MapEvent.LandmarkMoved -> viewModel.onAction(MapAction.MoveDebugLandmark(event.landmarkId, event.point))
                        is MapEvent.CameraMoved -> Unit
                    }
                },
            )
            // P01 迷雾 v4（E「连续云层·步行开雾」）：云纹平铺 + 软件遮罩（校外恒1/校内0.35/
            // 羽化/揭雾），云场与遮罩锚定地理坐标（滑动/缩放跟随地图）；可见 marker 开小孔透出水滴
            if (!uiState.renderState.debugRevealAll) {
                FogOverlay(
                    landmarks = uiState.renderState.landmarks,
                    completedLandmarkIds = uiState.renderState.completedLandmarkIds,
                    exploredCenters = uiState.renderState.exploredCenters,
                    liveScoutCenter = uiState.renderState.liveScoutCenter,
                    holeScreenPos = { landmark -> amapMarkerScreens[landmark.id] },
                    markerScreenPos = amapMarkerScreens.filterKeys { id ->
                        id in uiState.renderState.visibleLandmarkIds && id !in uiState.renderState.completedLandmarkIds
                    },
                    geoFrame = amapFogFrame,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        } else {
            DemoMapContent(
                state = uiState.renderState,
                onLandmarkSelected = { viewModel.onAction(MapAction.SelectLandmark(it)) },
            )
        }

        // P01 原型顶部：品牌头图（右上是「我的记录」热区）+ 校区分段
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth().onSizeChanged { headerHeight=it.height },
        ) {
            // 状态栏 inset 已在 BrandHeader 内部处理：同色底铺到状态栏下，头图/头像热区整体下移
            // 2026-12-01：右上头像 → 正式账号中心（登录/恢复/锁定正式 UI）；「我的记录」走底部 Tab
            BrandHeader(onProfileClick = onOpenAccount ?: onOpenRecords)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MapCanvas)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CampusSegmentedControl(
                    selected = selectedCampus,
                    onSelect = { zone ->
                        selectedCampus = zone
                        viewModel.onAction(MapAction.ClearSelection)
                        mapExperience.selectView(MapViewMode.CAMPUS,zone.takeIf {it!=experienceState.roomFlow.room})
                    },
                )
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                    listOf(MapViewMode.GLOBAL to "全局",MapViewMode.CAMPUS to "当前校区",MapViewMode.FOLLOW to "跟随自己").forEach { (mode,label) ->
                        OutlinedButton(
                            onClick={viewModel.onAction(MapAction.ClearSelection);mapExperience.selectView(mode)},
                            enabled=mode==MapViewMode.GLOBAL || (experienceState.cameraZone!=null && experienceState.cameraLocation!=null),
                            modifier=Modifier.weight(1f),
                            contentPadding=androidx.compose.foundation.layout.PaddingValues(horizontal=4.dp,vertical=8.dp),
                        ) { Text(label+if(experienceState.viewMode==mode.toControllerMode() && experienceState.previewZone==null) " ✓" else "",fontSize=12.sp) }
                    }
                }
                Text(when {
                    experienceState.previewZone!=null -> "正在预览${when(experienceState.previewZone){com.bitse.geotreasure.core.model.CampusZone.NORTH->"北校区";com.bitse.geotreasure.core.model.CampusZone.SOUTH->"南校区";else->"东校区"}}，不增加探索记录"
                    experienceState.cameraLocation==null || experienceState.cameraZone==null -> "等待校内定位；可先查看全局或选择校区预览"
                    !experienceState.locationUsable -> "位置约±${experienceState.cameraLocation!!.accuracyMeters.toInt()}米；可跟随查看，暂不确认过门"
                    experienceState.gesturePaused -> "跟随已暂停；点击跟随自己回中，或静置约12秒自动恢复"
                    experienceState.viewMode==CampusMapViewMode.FOLLOW_USER -> "跟随自己 · 近距离视野"
                    else -> "可切换全局、当前校区和跟随自己"
                },fontSize=11.sp,color=OnSurfaceVariant)
            }
        }

        // 定位/隐私等状态横幅（功能性内容，原型无对应态时仍需保留）
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = (headerHeight/density).dp, start = 16.dp, end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (!uiState.privacyAccepted) {
                BannerBar(
                    text = "启用地图与定位：同意高德地图与定位服务后才会初始化 SDK。演示地图不会上传位置。",
                    tone = BannerTone.Warn,
                    icon = Icons.Rounded.Map,
                    actionLabel = "同意并继续",
                    onAction = { viewModel.onAction(MapAction.AcceptPrivacy) },
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)),
                )
            } else {
                PermissionBanner(
                    state = uiState.permissionState,
                    onRequest = { viewModel.onAction(MapAction.RequestLocationPermission) },
                    onOpenSettings = { viewModel.onAction(MapAction.OpenAppSettings) },
                )
            }
            uiState.message?.let { message ->
                BannerBar(
                    text = message,
                    tone = BannerTone.Error,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)),
                )
            }
            // 传送门（新增自动化功能，不覆盖三视野）：全局视野下到达某校区范围时提示一次，
            // 用户可选「传送」进入该校区寻宝（走 B 的 selectView 相机策略）或「暂不」。
            val portalZone = experienceState.cameraZone?.takeIf { zone ->
                experienceState.viewMode == CampusMapViewMode.OVERVIEW &&
                    experienceState.previewZone == null &&
                    zone !in portalPromptedZones
            }
            if (portalZone != null) {
                val zoneLabel = when (portalZone) {
                    com.bitse.geotreasure.core.model.CampusZone.NORTH -> "北校区"
                    com.bitse.geotreasure.core.model.CampusZone.EAST -> "东校区"
                    com.bitse.geotreasure.core.model.CampusZone.SOUTH -> "南校区"
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PrimaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("可传送至${zoneLabel}进行寻宝", fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                portalPromptedZones = portalPromptedZones + portalZone
                                mapExperience.selectView(MapViewMode.CAMPUS, portalZone)
                            }) { Text("传送") }
                            OutlinedButton(onClick = {
                                portalPromptedZones = portalPromptedZones + portalZone
                            }) { Text("暂不") }
                        }
                    }
                }
            }
            if (SHOW_DEV_DEBUG_ENTRY && uiState.debugEnabled) {
                OutlinedButton(onClick = { viewModel.onAction(MapAction.ToggleDebugPanel) }) {
                    Text(if (uiState.debugPanelExpanded) "关闭开发者调试" else "开发者调试")
                }
                if (uiState.debugPanelExpanded) {
                    if (onOpenWorkpack != null) {
                        OutlinedButton(onClick = onOpenWorkpack) {
                            Text("A 工作包演示（三视野/门/账号/生命周期）")
                        }
                    }
                    // B 地图经验接线演练：三视野选择派发 SelectView（模式表达意图，不用 zoom 反推）
                    Text("B 相机经验（MapExperienceController）", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MapViewMode.entries.forEach { mode ->
                            OutlinedButton(onClick = { mapExperience.selectView(mode) }) {
                                Text(
                                    mode.label + if (experienceState.viewMode == mode.toControllerMode()) " ✓" else "",
                                )
                            }
                        }
                    }
                    Text(
                        text = "revision=${experienceState.revision} · camera=" +
                            (experienceState.camera?.source?.name ?: "无") +
                            " · gates 可见=${experienceState.gates.visibleDoorIds.size} 引导=${experienceState.gates.guidingDoorId ?: "无"}" +
                            " · 暂停=${experienceState.let { mapExperience.controller.pauses(it).map { p -> p.name } }.ifEmpty { listOf("无") }}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    DeveloperMapDebugPanel(
                        state = uiState,
                        onAction = viewModel::onAction,
                        onCopyLocation = {
                            val location = uiState.userLocation ?: return@DeveloperMapDebugPanel
                            val landmarkId = uiState.selectedLandmarkId ?: return@DeveloperMapDebugPanel
                            val row = listOf(
                                landmarkId,
                                "%.6f".format(Locale.US, location.point.latitude),
                                "%.6f".format(Locale.US, location.point.longitude),
                                location.accuracyMeters.toString(),
                                location.capturedAt.toString(),
                            ).joinToString(",")
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText("地标坐标", row))
                        },
                    )
                }
            }
        }

        if (uiState.isLoading) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(16.dp).onSizeChanged { bottomHeight=it.height+32*density.toInt() },
                // bottom controls are measured below, separately from the tab bar.
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (shouldUseAmap) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.selectedLandmark?.let { landmark ->
                        FilledIconButton(
                            onClick = {
                                viewModel.onAction(MapAction.ClearSelection)
                                mapExperience.selectView(MapViewMode.CAMPUS,landmark.campusZone)
                            },
                            modifier = Modifier.size(52.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.secondary,
                            ),
                        ) {
                            Icon(Icons.Rounded.LocationOn, contentDescription = "查看选中藏点")
                        }
                    }
                    uiState.userLocation?.let { location ->
                        FilledIconButton(
                            onClick = {
                                viewModel.onAction(MapAction.ClearSelection)
                                mapExperience.selectView(MapViewMode.FOLLOW)
                            },
                            modifier = Modifier.size(52.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.primary,
                            ),
                        ) {
                            Icon(Icons.Rounded.MyLocation, contentDescription = "回到当前位置")
                        }
                    }
                }
            }
            uiState.selectedLandmark?.let { landmark ->
                LandmarkPanel(
                    landmarkId = landmark.id,
                    name = landmark.name,
                    difficulty = landmark.difficulty,
                    terrain = landmark.terrain,
                    completed = landmark.id in uiState.completedLandmarkIds,
                    distanceMeters = uiState.distanceToSelectedMeters,
                    onOpen = { viewModel.onAction(MapAction.OpenLandmark(landmark.id)) },
                    onClose = { viewModel.onAction(MapAction.ClearSelection) },
                )
            }
        }
    }

    AppTabBar(
        current = AppTab.Explore,
        shards = uiState.completedLandmarkIds.size,
        onSelect = { tab ->
            when (tab) {
                AppTab.Explore -> Unit
                AppTab.Puzzle -> onOpenPuzzle()
                AppTab.Records -> onOpenRecords()
            }
        },
    )
    }
}

@Composable
private fun DeveloperMapDebugPanel(
    state: MapUiState,
    onAction: (MapAction) -> Unit,
    onCopyLocation: () -> Unit,
) {
    val context = LocalContext.current
    var landmarkMenuExpanded by remember { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        shape = MaterialTheme.shapes.small,
    ) {
        Column(
            modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState()).padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("地图调试", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Box {
                OutlinedButton(onClick = { landmarkMenuExpanded = true }) {
                    Text(state.selectedLandmark?.name ?: "选择调试地标")
                }
                DropdownMenu(expanded = landmarkMenuExpanded, onDismissRequest = { landmarkMenuExpanded = false }) {
                    state.landmarksWithDebugOverrides.forEach { landmark ->
                        DropdownMenuItem(
                            text = { Text(landmark.name) },
                            onClick = {
                                landmarkMenuExpanded = false
                                if (state.selectedLandmarkId != landmark.id) onAction(MapAction.SelectLandmark(landmark.id))
                            },
                        )
                    }
                }
            }
            val location = state.userLocation
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (location == null) {
                        "已探索 ${state.exploredCenters.size} 点 · 等待定位"
                    } else {
                        "已探索 ${state.exploredCenters.size} 点 · ${location.source.displayName()} ±${location.accuracyMeters.roundToInt()}m\n" +
                            "${"%.6f".format(Locale.US, location.point.latitude)}, ${"%.6f".format(Locale.US, location.point.longitude)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = onCopyLocation,
                    enabled = !state.usingDemoMap && state.locationSignalActive &&
                        location?.source == LocationSourceKind.GPS && location.accuracyMeters <= 20f &&
                        state.selectedLandmarkId != null,
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = "复制选中地标的当前 GCJ-02 坐标")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { onAction(MapAction.ToggleDebugRevealAll) }) {
                    Text(if (state.debugRevealAll) "恢复迷雾" else "显示全图")
                }
                Button(onClick = { onAction(MapAction.ToggleDebugScoutRange) }) {
                    Text(if (state.debugShowScoutRange) "隐藏侦查圈" else "显示侦查圈")
                }
            }
            state.selectedLandmark?.let { landmark ->
                Text("调试地标：${landmark.name}", style = MaterialTheme.typography.bodySmall)
                Text(landmark.checkInArea.compactDescription(), style = MaterialTheme.typography.bodySmall)
                if (!state.usingDemoMap) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { onAction(MapAction.ToggleDebugMoveSelected) }) {
                            Text(if (state.debugMoveSelected) "结束拖动" else "拖动地标")
                        }
                        Text(
                            if (state.debugMoveSelected) "长按地图标记并拖动" else "仅本次会话生效",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    Text(
                        "当前 GCJ-02：${"%.6f".format(Locale.US, landmark.point.latitude)}, " +
                            "${"%.6f".format(Locale.US, landmark.point.longitude)}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    IconButton(onClick = {
                        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(
                            ClipData.newPlainText(
                                "调试地标坐标",
                                "${landmark.id},${"%.6f".format(Locale.US, landmark.point.latitude)}," +
                                    "${"%.6f".format(Locale.US, landmark.point.longitude)}",
                            ),
                        )
                    }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = "复制调试地标坐标")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onAction(MapAction.AdjustDebugRadius(-10.0)) }) {
                        Text("范围 -10m")
                    }
                    OutlinedButton(onClick = { onAction(MapAction.AdjustDebugRadius(10.0)) }) {
                        Text("范围 +10m")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(onClick = { onAction(MapAction.SetDebugRangeShape(DebugRangeShape.CIRCLE)) }) {
                        Text("圆形")
                    }
                    OutlinedButton(onClick = { onAction(MapAction.SetDebugRangeShape(DebugRangeShape.RECTANGLE)) }) {
                        Text("矩形")
                    }
                    OutlinedButton(onClick = { onAction(MapAction.DebugCompleteSelectedLandmark) }) {
                        Text("完成地标")
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionBanner(
    state: LocationPermissionState,
    onRequest: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    when (state) {
        LocationPermissionState.UNKNOWN -> BannerBar(
            text = "显示当前位置：允许精确定位后可查看距离、精度和到点范围。",
            tone = BannerTone.Info,
            icon = Icons.Rounded.MyLocation,
            actionLabel = "授权定位",
            onAction = onRequest,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)),
        )

        LocationPermissionState.DENIED -> BannerBar(
            text = "定位权限已拒绝：地图仍可浏览；重新授权后才会计算你与地标的距离。",
            tone = BannerTone.Warn,
            icon = Icons.Rounded.LocationDisabled,
            actionLabel = "再次授权",
            onAction = onRequest,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)),
        )

        LocationPermissionState.PERMANENTLY_DENIED -> BannerBar(
            text = "需要在系统设置中授权：定位权限已被永久拒绝，请打开应用设置并允许精确位置。",
            tone = BannerTone.Error,
            icon = Icons.Rounded.Settings,
            actionLabel = "打开设置",
            onAction = onOpenSettings,
            modifier = Modifier.clip(RoundedCornerShape(12.dp)),
        )

        LocationPermissionState.GRANTED -> Unit
    }
}

@Composable
private fun LandmarkPanel(
    landmarkId: String,
    name: String,
    difficulty: Int,
    terrain: Int,
    distanceMeters: Double?,
    completed: Boolean,
    onOpen: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // P01 原型底卡：拖拽柄 + 64dp 缩略图 + 标题行 + 「约 X m · ★★☆ · 地形」+ 整宽「查看任务」
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = BrandSurface,
        contentColor = OnSurface,
    ) {
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 14.dp)) {
            // 拖拽柄（原型 36×4 #CFD8CF）
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color(0xFFCFD8CF)),
            )
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                LandmarkImage(
                    landmarkId = landmarkId,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(10.dp)),
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        name,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = OnSurface,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        REVEAL_HINT_TEXT,
                        fontSize = 12.5.sp,
                        color = OnSurfaceVariant,
                    )
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            distanceMeters?.let { "约 ${it.roundToInt()} m" } ?: "走近后揭晓",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = OnSurfaceVariant,
                        )
                        ProtoMetaRow(
                            difficulty = difficulty,
                            terrain = terrain,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    if (completed) {
                        Spacer(Modifier.height(3.dp))
                        Text("已打卡", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Primary)
                    }
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "取消选中地标")
                }
            }
            Spacer(Modifier.height(12.dp))
            AppButton(
                text = "查看任务",
                onClick = onOpen,
            )
        }
    }
}
private fun LocationSourceKind.displayName(): String = when (this) {
    LocationSourceKind.GPS -> "GPS"
    LocationSourceKind.WIFI -> "Wi-Fi"
    LocationSourceKind.CELL -> "基站"
    LocationSourceKind.NETWORK -> "网络"
    LocationSourceKind.CACHE -> "缓存"
    LocationSourceKind.DEMO -> "演示"
    LocationSourceKind.UNKNOWN -> "未知来源"
}

private fun LocationSample.isReliableForCheckIn(): Boolean =
    source == LocationSourceKind.GPS && accuracyMeters <= 30f

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
