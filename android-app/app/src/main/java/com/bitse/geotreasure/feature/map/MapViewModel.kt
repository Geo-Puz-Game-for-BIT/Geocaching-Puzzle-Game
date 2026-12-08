// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.feature.map

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.bitse.geotreasure.core.account.AccountSession
import kotlinx.coroutines.flow.collectLatest
import com.bitse.geotreasure.app.ExplorationProgressStore
import com.bitse.geotreasure.core.common.AppResult
import com.bitse.geotreasure.core.location.LocationPrivacyManager
import com.bitse.geotreasure.core.location.LocationProvider
import com.bitse.geotreasure.core.location.distanceMeters
import com.bitse.geotreasure.core.model.CheckInArea
import com.bitse.geotreasure.core.model.FogOfWarRules
import com.bitse.geotreasure.core.model.CircularCheckInArea
import com.bitse.geotreasure.core.model.LocalOffsetMeters
import com.bitse.geotreasure.core.model.PolygonCheckInArea
import com.bitse.geotreasure.data.repository.LandmarkRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.abs

class MapViewModel(
    private val landmarkRepository: LandmarkRepository,
    private val locationProvider: LocationProvider,
    private val privacyManager: LocationPrivacyManager,
    private val explorationProgressStore: ExplorationProgressStore,
    hasAmapKey: Boolean,
    hasCloudApi: Boolean,
    debugEnabled: Boolean,
    private val accountSession: AccountSession? = null,
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(
        MapUiState(
            privacyAccepted = privacyManager.isAccepted.value,
            usingDemoMap = !hasAmapKey,
            usingDemoLandmarks = !hasCloudApi,
            debugEnabled = debugEnabled,
        ),
    )
    val uiState: StateFlow<MapUiState> = mutableUiState.asStateFlow()

    private val effectChannel = Channel<MapEffect>(capacity = Channel.BUFFERED)
    val effects = effectChannel.receiveAsFlow()

    private var locationJob: Job? = null
    private var locationWatchdogJob: Job? = null
    private val accountCatalog = if(hasCloudApi && accountSession!=null)AccountBoundLandmarks(landmarkRepository)else null

    init {
        viewModelScope.launch {
            explorationProgressStore.campusCompletion.collect { completion ->
                mutableUiState.update { it.copy(campusCompletion =
                    if (isCurrentCampusCompletion(completion)) completion
                    else com.bitse.geotreasure.core.model.CampusCompletionState()) }
            }
        }
        if(accountCatalog==null)loadLandmarks() else {
            viewModelScope.launch {
                accountCatalog.state.collect { catalog ->
                    mutableUiState.update { it.copy(landmarks=catalog.landmarks,isLoading=catalog.loading,landmarkMessage=catalog.message)
                        .withDiscoveredLandmarks().withUpdatedDistance() }
                }
            }
            viewModelScope.launch {
                var previous=com.bitse.geotreasure.core.account.AccountContext.SIGNED_OUT
                accountSession!!.context.collectLatest { context ->
                    if(previous.identity!=context.identity || context.isBlocked || context.identity==null)mutableUiState.update {
                        it.copy(landmarks=emptyList(),selectedLandmarkId=null,revealedLandmarkIds=emptySet(),exploredCenters=emptyList(),
                            debugAreaOverrides=emptyMap(),debugPointOverrides=emptyMap(),debugMoveSelected=false)
                    }
                    previous=context
                    accountCatalog.useAccount(context)
                }
            }
        }
        viewModelScope.launch {
            explorationProgressStore.completedLandmarkIds.collect { completedIds ->
                mutableUiState.update { it.copy(completedLandmarkIds = completedIds).withUpdatedDistance() }
            }
        }
    }

    fun onAction(action: MapAction) {
        when (action) {
            MapAction.AcceptPrivacy -> {
                privacyManager.accept()
                mutableUiState.update { it.copy(privacyAccepted = true) }
                startLocationIfReady()
            }

            MapAction.RequestLocationPermission -> {
                mutableUiState.update { it.copy(permissionRequestCount = it.permissionRequestCount + 1) }
                effectChannel.trySend(MapEffect.RequestLocationPermission)
            }

            MapAction.OpenAppSettings -> effectChannel.trySend(MapEffect.OpenAppSettings)
            MapAction.Retry -> {
                loadLandmarks()
                startLocationIfReady()
            }

            is MapAction.PermissionSnapshot -> {
                mutableUiState.update {
                    it.copy(
                        permissionState = if (action.granted) {
                            LocationPermissionState.GRANTED
                        } else {
                            when (it.permissionState) {
                                LocationPermissionState.GRANTED -> LocationPermissionState.DENIED
                                else -> it.permissionState
                            }
                        },
                    )
                }
                if (action.granted) {
                    startLocationIfReady()
                } else {
                    stopLocation()
                }
            }

            is MapAction.PermissionResult -> {
                val requestCount = mutableUiState.value.permissionRequestCount
                val permissionState = when {
                    action.granted -> LocationPermissionState.GRANTED
                    requestCount >= 2 && !action.canAskAgain -> LocationPermissionState.PERMANENTLY_DENIED
                    else -> LocationPermissionState.DENIED
                }
                mutableUiState.update { it.copy(permissionState = permissionState) }
                if (action.granted) {
                    startLocationIfReady()
                } else {
                    stopLocation()
                }
            }

            is MapAction.SelectLandmark -> selectLandmark(action.landmarkId)
            MapAction.ClearSelection -> mutableUiState.update {
                it.copy(selectedLandmarkId = null, debugMoveSelected = false).withUpdatedDistance()
            }
            is MapAction.MoveDebugLandmark -> mutableUiState.update { state ->
                if (!state.debugEnabled || !state.debugMoveSelected || state.selectedLandmarkId != action.landmarkId) {
                    state
                } else {
                    state.copy(debugPointOverrides = state.debugPointOverrides + (action.landmarkId to action.point))
                        .withUpdatedDistance()
                }
            }
            is MapAction.OpenLandmark -> effectChannel.trySend(MapEffect.NavigateToLandmark(action.landmarkId))
            MapAction.ToggleDebugPanel -> mutableUiState.update { it.copy(debugPanelExpanded = !it.debugPanelExpanded) }
            MapAction.ToggleDebugRevealAll -> mutableUiState.update { it.copy(debugRevealAll = !it.debugRevealAll) }
            MapAction.ToggleDebugScoutRange -> mutableUiState.update { it.copy(debugShowScoutRange = !it.debugShowScoutRange) }
            MapAction.ToggleDebugMoveSelected -> mutableUiState.update {
                if (it.selectedLandmarkId == null) it else it.copy(debugMoveSelected = !it.debugMoveSelected)
            }
            is MapAction.AdjustDebugRadius -> adjustDebugRadius(action.deltaMeters)
            is MapAction.SetDebugRangeShape -> setDebugRangeShape(action.shape)
            MapAction.DebugCompleteSelectedLandmark -> mutableUiState.update {
                it.copy(message = "模拟完成已停用，请通过真实打卡获得碎片。")
            }
            is MapAction.DismissCampusCelebration -> viewModelScope.launch {
                try {
                    explorationProgressStore.acknowledgeCampusCelebration(action.identity)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    mutableUiState.update { it.copy(message = "通关提示保存失败，请稍后重试。") }
                }
            }
        }
    }

    fun isCurrentCampusCompletion(state: com.bitse.geotreasure.core.model.CampusCompletionState): Boolean {
        val current = accountSession?.context?.value ?: return false
        return state.identity != null && state.identity == current.identity && !current.isBlocked &&
            (current.canUseProtected || current.canReadCacheOffline)
    }

    private fun loadLandmarks() {
        viewModelScope.launch {
            if(accountCatalog!=null){accountCatalog.reload();return@launch}
            mutableUiState.update { it.copy(isLoading = true, landmarkMessage = null) }
            when (val result = landmarkRepository.listLandmarks(center = null, radiusMeters = null)) {
                is AppResult.Success -> mutableUiState.update { state ->
                    state.copy(
                        isLoading = false,
                        landmarks = result.data,
                    ).withDiscoveredLandmarks().withUpdatedDistance()
                }

                is AppResult.Failure -> mutableUiState.update {
                    it.copy(isLoading = false, landmarkMessage = result.error.message)
                }
            }
        }
    }

    private fun selectLandmark(landmarkId: String) {
        mutableUiState.update {
            if (landmarkId !in it.visibleLandmarkIds && (!it.debugEnabled || it.landmarks.none { landmark -> landmark.id == landmarkId })) {
                return@update it
            }
            it.copy(
                selectedLandmarkId = if (it.selectedLandmarkId == landmarkId) null else landmarkId,
                debugMoveSelected = false,
            ).withUpdatedDistance()
        }
    }

    private fun adjustDebugRadius(deltaMeters: Double) {
        val state = mutableUiState.value
        val landmark = state.landmarks.firstOrNull { it.id == state.selectedLandmarkId } ?: return
        val currentArea = state.debugAreaOverrides[landmark.id] ?: landmark.checkInArea
        val nextRadius = (currentArea.debugRadiusMeters() + deltaMeters).coerceIn(20.0, 300.0)
        mutableUiState.update {
            it.copy(debugAreaOverrides = it.debugAreaOverrides + (landmark.id to currentArea.withDebugRadius(nextRadius)))
        }
    }

    private fun setDebugRangeShape(shape: DebugRangeShape) {
        val state = mutableUiState.value
        val landmark = state.landmarks.firstOrNull { it.id == state.selectedLandmarkId } ?: return
        val currentArea = state.debugAreaOverrides[landmark.id] ?: landmark.checkInArea
        val radius = currentArea.debugRadiusMeters()
        val nextArea = when (shape) {
            DebugRangeShape.CIRCLE -> CircularCheckInArea(radius)
            DebugRangeShape.RECTANGLE -> rectangleArea(radius)
        }
        mutableUiState.update {
            it.copy(debugAreaOverrides = it.debugAreaOverrides + (landmark.id to nextArea))
        }
    }

    private fun startLocationIfReady() {
        val state = mutableUiState.value
        if (!state.privacyAccepted || state.permissionState != LocationPermissionState.GRANTED) return
        if (locationJob?.isActive == true) return

        locationJob = viewModelScope.launch {
            scheduleLocationWatchdog()
            locationProvider.observeLocations()
                .catch { throwable ->
                    locationWatchdogJob?.cancel()
                    mutableUiState.update {
                        it.copy(
                            locationSignalActive = false,
                            message = throwable.message ?: "定位暂时不可用，请稍后重试。",
                        )
                    }
                }
                .collect { location ->
                    scheduleLocationWatchdog()
                    mutableUiState.update {
                        it.copy(
                            userLocation = location,
                            locationSignalActive = true,
                            message = null,
                            exploredCenters = updatedExploredCenters(it.exploredCenters, location, it.userLocation),
                        ).withDiscoveredLandmarks().withUpdatedDistance()
                    }
                }
        }
    }

    private fun stopLocation() {
        locationJob?.cancel()
        locationJob = null
        locationWatchdogJob?.cancel()
        locationWatchdogJob = null
        mutableUiState.update {
            it.copy(userLocation = null, locationSignalActive = false, distanceToSelectedMeters = null)
        }
    }

    private fun scheduleLocationWatchdog() {
        locationWatchdogJob?.cancel()
        locationWatchdogJob = viewModelScope.launch {
            delay(LOCATION_SIGNAL_TIMEOUT_MILLIS)
            mutableUiState.update { state ->
                state.copy(
                    locationSignalActive = false,
                    message = if (state.userLocation == null) {
                        "暂未获取到定位，请到开阔区域后重试。"
                    } else {
                        "定位信号暂时中断，地图保留上一次位置；请移动到开阔区域。"
                    },
                )
            }
        }
    }

    private fun MapUiState.withUpdatedDistance(): MapUiState {
        val location = userLocation ?: return copy(distanceToSelectedMeters = null)
        val landmark = selectedLandmark ?: return copy(distanceToSelectedMeters = null)
        return copy(distanceToSelectedMeters = distanceMeters(location.point, landmark.point))
    }

    private fun MapUiState.withDiscoveredLandmarks(): MapUiState {
        val location = userLocation ?: return this
        val newlyFound = discoverLandmarks(landmarksWithDebugOverrides, revealedLandmarkIds, location)
        if (newlyFound.isEmpty()) return this
        return copy(
            revealedLandmarkIds = revealedLandmarkIds + newlyFound.map { it.id },
            selectedLandmarkId = newlyFound.first().id,
        )
    }

    companion object {
        private const val LOCATION_SIGNAL_TIMEOUT_MILLIS = 12_000L

        fun factory(
            landmarkRepository: LandmarkRepository,
            locationProvider: LocationProvider,
            privacyManager: LocationPrivacyManager,
            explorationProgressStore: ExplorationProgressStore,
            hasAmapKey: Boolean,
            hasCloudApi: Boolean,
            debugEnabled: Boolean,
            accountSession: AccountSession? = null,
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = MapViewModel(
                landmarkRepository = landmarkRepository,
                locationProvider = locationProvider,
                privacyManager = privacyManager,
                explorationProgressStore = explorationProgressStore,
                hasAmapKey = hasAmapKey,
                hasCloudApi = hasCloudApi,
                debugEnabled = debugEnabled,
                accountSession = accountSession,
            ) as T
        }
    }

}

internal fun CheckInArea.debugRadiusMeters(): Double = when (this) {
    is CircularCheckInArea -> radiusMeters
    is PolygonCheckInArea -> vertices.maxOf { offset ->
        maxOf(abs(offset.eastMeters), abs(offset.northMeters))
    }
}

internal fun CheckInArea.withDebugRadius(radiusMeters: Double): CheckInArea = when (this) {
    is CircularCheckInArea -> CircularCheckInArea(radiusMeters)
    is PolygonCheckInArea -> rectangleArea(radiusMeters)
}

private fun rectangleArea(radiusMeters: Double): PolygonCheckInArea {
    val halfHeight = radiusMeters * 0.65
    return PolygonCheckInArea(
        listOf(
            LocalOffsetMeters(-radiusMeters, -halfHeight),
            LocalOffsetMeters(radiusMeters, -halfHeight),
            LocalOffsetMeters(radiusMeters, halfHeight),
            LocalOffsetMeters(-radiusMeters, halfHeight),
        ),
    )
}
