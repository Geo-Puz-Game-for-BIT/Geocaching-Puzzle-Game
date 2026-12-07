package com.bitse.geotreasure.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.bitse.geotreasure.BuildConfig
import com.bitse.geotreasure.app.GeoTreasureApplication
import com.bitse.geotreasure.feature.camera.CameraScreen
import com.bitse.geotreasure.feature.camera.CameraViewModel
import com.bitse.geotreasure.feature.checkin.CheckInResultScreen
import com.bitse.geotreasure.feature.checkin.CheckInResultViewModel
import com.bitse.geotreasure.feature.landmark.LandmarkDetailScreen
import com.bitse.geotreasure.feature.landmark.LandmarkDetailViewModel
import com.bitse.geotreasure.feature.map.MapScreen
import com.bitse.geotreasure.feature.map.MapViewModel
import com.bitse.geotreasure.feature.puzzle.PuzzleScreen
import com.bitse.geotreasure.feature.puzzle.PuzzleViewModel
import com.bitse.geotreasure.feature.records.RecordsScreen
import com.bitse.geotreasure.core.ui.theme.AppFontStore
import com.bitse.geotreasure.core.ui.theme.AppFontOptions
import com.bitse.geotreasure.feature.records.RecordsViewModel
import com.bitse.geotreasure.feature.uiworkpack.AccountCenterScreen
import com.bitse.geotreasure.feature.uiworkpack.WorkpackDemoScreen
import com.bitse.geotreasure.core.model.LiangxiangTreasureCatalog

@Composable
fun GeoTreasureNavHost() {
    val navController = rememberNavController()
    val application = LocalContext.current.applicationContext as GeoTreasureApplication
    val container = application.container
    // 字体偏好存储（与 MainActivity 共用同一 DataStore 文件，切换后全局即时生效）
    val fontStore = remember { AppFontStore(application) }
    // 设置页「开发者调试」入口：从我的页跳地图时展开调试面板（面板本身在地图页，入口不在地图显示）
    var debugPanelOpen by remember { mutableStateOf(false) }
    // 真实账号态（D 的 AccountSession）：我的页面账号名随登录/换号刷新
    val accountContext by container.accountSession.context.collectAsState()

    NavHost(navController = navController, startDestination = AppRoutes.MAP) {
        composable(AppRoutes.MAP) {
            val mapViewModel: MapViewModel = viewModel(
                factory = MapViewModel.factory(
                    landmarkRepository = container.landmarkRepository,
                    locationProvider = container.locationProvider,
                    privacyManager = container.privacyManager,
                    explorationProgressStore = container.explorationProgressStore,
                    hasAmapKey = BuildConfig.HAS_AMAP_KEY,
                    hasCloudApi = BuildConfig.HAS_CLOUD_API,
                    debugEnabled = BuildConfig.DEBUG,
                ),
            )
            MapScreen(
                viewModel = mapViewModel,
                onOpenLandmark = { navController.navigate(AppRoutes.landmarkDetail(it)) },
                onOpenPuzzle = { navController.navigate(AppRoutes.puzzle(LiangxiangTreasureCatalog.PUZZLE_ID)) },
                onOpenRecords = { navController.navigate(AppRoutes.RECORDS) },
                onOpenAccount = { navController.navigate(AppRoutes.ACCOUNT) },
                onOpenWorkpack = { navController.navigate(AppRoutes.WORKPACK) },
                openDebugPanel = debugPanelOpen,
                onDebugPanelConsumed = { debugPanelOpen = false },
            )
        }
        composable(
            route = AppRoutes.LANDMARK_DETAIL,
            arguments = listOf(navArgument("landmarkId") { type = NavType.StringType }),
        ) { entry ->
            val landmarkId = requireNotNull(entry.arguments?.getString("landmarkId"))
            val detailViewModel: LandmarkDetailViewModel = viewModel(
                factory = LandmarkDetailViewModel.factory(
                    landmarkId = landmarkId,
                    repository = container.landmarkRepository,
                    locationProvider = container.locationProvider,
                ),
            )
            LandmarkDetailScreen(
                viewModel = detailViewModel,
                onBack = navController::popBackStack,
                onOpenCamera = { id, attemptId -> navController.navigate(AppRoutes.camera(id, attemptId)) },
            )
        }
        composable(
            route = AppRoutes.CAMERA,
            arguments = listOf(
                navArgument("landmarkId") { type = NavType.StringType },
                navArgument("attemptId") { type = NavType.StringType },
            ),
        ) { entry ->
            val landmarkId = requireNotNull(entry.arguments?.getString("landmarkId"))
            val attemptId = requireNotNull(entry.arguments?.getString("attemptId"))
            val cameraViewModel: CameraViewModel = viewModel(
                factory = CameraViewModel.factory(
                    landmarkId = landmarkId,
                    attemptId = attemptId,
                    draftStore = container.checkInDraftStore,
                    cameraManager = container.createCameraManager(),
                    checkInRepository = container.checkInRepository,
                    submitCoordinator = container.submitCoordinator,
                    progressStore = container.explorationProgressStore,
                    locationProvider = container.locationProvider,
                    faceQualityChecker = container.createFaceQualityChecker(),
                    landmarkRepository = container.landmarkRepository,
                    accountSession = container.accountSession,
                ),
            )
            CameraScreen(
                viewModel = cameraViewModel,
                onBack = navController::popBackStack,
                onResult = { checkInId, completedLandmarkId ->
                    navController.navigate(AppRoutes.checkInResult(checkInId, completedLandmarkId))
                },
                onOpenDraft = { draftLandmarkId, draftAttemptId ->
                    // C-2：续用旧草稿，替换当前 camera 入口，避免旧弹窗残留
                    navController.navigate(AppRoutes.camera(draftLandmarkId, draftAttemptId)) {
                        popUpTo(AppRoutes.CAMERA) { inclusive = true }
                    }
                },
            )
        }
        composable(
            route = AppRoutes.CHECK_IN_RESULT,
            arguments = listOf(
                navArgument("checkInId") { type = NavType.StringType },
                navArgument("landmarkId") { type = NavType.StringType },
            ),
        ) { entry ->
            val checkInId = requireNotNull(entry.arguments?.getString("checkInId"))
            val landmarkId = requireNotNull(entry.arguments?.getString("landmarkId"))
            val resultViewModel: CheckInResultViewModel = viewModel(
                factory = CheckInResultViewModel.factory(
                    checkInId = checkInId,
                    landmarkId = landmarkId,
                    completedLandmarkIds = container.explorationProgressStore.completedLandmarkIds,
                ),
            )
            CheckInResultScreen(
                viewModel = resultViewModel,
                onOpenPuzzle = { navController.navigate(AppRoutes.puzzle(it)) },
                onOpenMap = {
                    navController.navigate(AppRoutes.MAP) {
                        popUpTo(AppRoutes.MAP) { inclusive = false }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(
            route = AppRoutes.PUZZLE,
            arguments = listOf(navArgument("puzzleId") { type = NavType.StringType }),
        ) { entry ->
            val puzzleId = requireNotNull(entry.arguments?.getString("puzzleId"))
            val puzzleViewModel: PuzzleViewModel = viewModel(
                factory = PuzzleViewModel.factory(puzzleId, container.explorationProgressStore),
            )
            PuzzleScreen(
                viewModel = puzzleViewModel,
                onBack = navController::popBackStack,
                onOpenMap = {
                    navController.navigate(AppRoutes.MAP) {
                        popUpTo(AppRoutes.MAP) { inclusive = false }
                        launchSingleTop = true
                    }
                },
                onOpenRecords = { navController.navigate(AppRoutes.RECORDS) },
            )
        }
        composable(AppRoutes.RECORDS) {
            val recordsViewModel: RecordsViewModel = viewModel(
                factory = RecordsViewModel.factory(container.explorationProgressStore),
            )
            RecordsScreen(
                viewModel = recordsViewModel,
                accountId = accountContext.identity?.accountId.orEmpty(),
                onBack = navController::popBackStack,
                onOpenMap = {
                    navController.navigate(AppRoutes.MAP) {
                        popUpTo(AppRoutes.MAP) { inclusive = false }
                        launchSingleTop = true
                    }
                },
                onOpenPuzzle = { navController.navigate(AppRoutes.puzzle(LiangxiangTreasureCatalog.PUZZLE_ID)) },
                onAccountCenter = { navController.navigate(AppRoutes.ACCOUNT) },
                fontOptions = AppFontOptions,
                currentFontKey = fontStore.selectedKey.collectAsState().value,
                onSelectFont = { fontStore.select(it) },
                onOpenDebug = {
                    debugPanelOpen = true
                    navController.navigate(AppRoutes.MAP) { popUpTo(AppRoutes.MAP) { inclusive = false }; launchSingleTop = true }
                },
            )
        }
        // 账号中心（正式产品入口，2026-12-01）：地图右上头像进入；登录/恢复/锁定为正式 UI
        composable(AppRoutes.ACCOUNT) {
            AccountCenterScreen(
                controller = container.accountRuntimeController,
                onBack = navController::popBackStack,
                onOpenRecords = { navController.navigate(AppRoutes.RECORDS) },
            )
        }
        // A 工作包演示页（2026-11-24 A_UI与交互工作包）：仅从 debug 调试面板进入
        composable(AppRoutes.WORKPACK) {
            WorkpackDemoScreen(onBack = navController::popBackStack)
        }
    }
}
