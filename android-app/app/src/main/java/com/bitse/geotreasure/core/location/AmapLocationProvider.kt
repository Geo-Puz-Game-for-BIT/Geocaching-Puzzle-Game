// AI辅助：Codex 参与地图与定位相关逻辑的实现、修订或接口核对，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.location

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.amap.api.location.AMapLocation
import com.amap.api.location.AMapLocationClient
import com.amap.api.location.AMapLocationClientOption
import com.amap.api.location.AMapLocationListener
import com.bitse.geotreasure.BuildConfig
import com.bitse.geotreasure.core.common.AppError
import com.bitse.geotreasure.core.common.AppResult
import com.bitse.geotreasure.core.model.GeoPoint
import com.bitse.geotreasure.core.model.LocationSample
import com.bitse.geotreasure.core.model.LocationSourceKind
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

private const val LOCATION_INTERVAL_MILLIS = 1_000L
private const val LOCATION_TIMEOUT_MILLIS = 12_000L

internal data class AmapLocationReading(
    val errorCode: Int,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val timeMillis: Long,
    val locationType: Int,
    val elapsedRealtimeNanos: Long? = null,
)

internal interface AmapLocationSession {
    fun setLocationListener(listener: (AmapLocationReading?) -> Unit)

    fun start()

    fun stop()

    fun destroy()
}

class AmapLocationProvider internal constructor(
    private val isPrivacyAccepted: () -> Boolean,
    private val continuousSessionFactory: () -> AmapLocationSession,
    private val currentLocationSessionFactory: () -> AmapLocationSession,
    private val timeoutMillis: Long = LOCATION_TIMEOUT_MILLIS,
    private val now: () -> Instant = { Clock.System.now() },
    private val elapsedMillis: () -> Long = { SystemClock.elapsedRealtime() },
    private val log: (String) -> Unit = ::debugLog,
) : LocationProvider {
    constructor(context: Context, privacyManager: LocationPrivacyManager) : this(
        isPrivacyAccepted = { privacyManager.isAccepted.value },
        continuousSessionFactory = {
            AndroidAmapLocationSession(
                context = context.applicationContext,
                option = locationOption(isOnceLocation = false),
            )
        },
        currentLocationSessionFactory = {
            AndroidAmapLocationSession(
                context = context.applicationContext,
                option = locationOption(isOnceLocation = true),
            )
        },
    )

    @Volatile
    private var continuousSession: AmapLocationSession? = null

    @Volatile
    private var latestObservedLocation: ObservedLocation? = null
    private data class ObservedLocation(val owner: AmapLocationSession, val sample: LocationSample)
    private val oneShotLock = Any()
    private val oneShotClosers = linkedMapOf<AmapLocationSession, () -> Unit>()

    // One SDK session for every continuous subscriber. A page only owns its subscription.
    private val continuousFeed = SharedLocationFeed<LocationSample>(
        start = { emit ->
            check(isPrivacyAccepted()) { "AMap privacy consent is required before location starts" }
            val session = continuousSessionFactory()
            continuousSession = session
            val startedAt = elapsedMillis()
            var firstFixLogged = false
            session.setLocationListener { reading ->
                if (reading != null && reading.errorCode == 0) {
                    val sample = reading.toLocationSample()
                    if (continuousSession === session) {
                        latestObservedLocation = ObservedLocation(session, sample)
                    }
                    if (!firstFixLogged) {
                        firstFixLogged = true
                        log("first_fix elapsedMs=${elapsedMillis() - startedAt} source=${sample.source} accuracy=${sample.accuracyMeters}")
                    }
                    // SharedLocationFeed also rejects callbacks from an obsolete generation.
                    emit(sample)
                } else if (reading != null) {
                    log("sdk_error code=${reading.errorCode}")
                }
            }
            log("acquisition_start")
            session.start()
        },
        stop = {
            val session = continuousSession
            continuousSession = null
            latestObservedLocation = null
            if (session != null) {
                try { session.stop() } finally { session.destroy() }
            }
            log("acquisition_stop")
        },
    )

    override fun observeLocations(): Flow<LocationSample> = continuousFeed.observe()

    override suspend fun getCurrentLocation(): AppResult<LocationSample> {
        if (!isPrivacyAccepted()) {
            return AppResult.Failure(
                AppError(
                    code = "LOCATION_PERMISSION_REQUIRED",
                    message = "请先同意定位隐私说明并开启定位权限。",
                    retryable = true,
                ),
            )
        }

        latestObservedLocation
            ?.takeIf { it.owner === continuousSession && LocationFreshness.isFresh(it.sample, now()) }
            ?.let { return AppResult.Success(it.sample) }

        val sample = try {
            withTimeoutOrNull(timeoutMillis) {
                callbackFlow {
                    val session = currentLocationSessionFactory()
                    synchronized(oneShotLock) { oneShotClosers[session] = { close() } }
                    try {
                        session.setLocationListener { reading ->
                            if (reading != null && reading.errorCode == 0) {
                                trySend(reading.toLocationSample())
                            } else if (reading != null) {
                                log("one_shot_error code=${reading.errorCode}")
                            }
                        }
                        session.start()
                        awaitClose { }
                    } finally {
                        synchronized(oneShotLock) { oneShotClosers.remove(session) }
                        try { session.stop() } finally { session.destroy() }
                    }
                }.firstOrNull()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return AppResult.Failure(AppError(
                code = "LOCATION_UNAVAILABLE",
                message = "定位服务暂不可用，请检查定位权限后重试。",
                retryable = true,
            ))
        }

        return if (sample != null) {
            AppResult.Success(sample)
        } else {
            AppResult.Failure(
                AppError(
                    code = "LOCATION_TIMEOUT",
                    message = "定位超时，请移动到开阔区域后重试。",
                    retryable = true,
                ),
            )
        }
    }

    override fun stopLocationUpdates() {
        continuousFeed.stopAll()
        val closers = synchronized(oneShotLock) { oneShotClosers.values.toList() }
        closers.forEach { it() }
    }

}

private class AndroidAmapLocationSession(
    context: Context,
    option: AMapLocationClientOption,
) : AmapLocationSession {
    private var listener: AMapLocationListener? = null
    private val client = AMapLocationClient(context).apply {
        setLocationOption(option)
    }

    override fun setLocationListener(listener: (AmapLocationReading?) -> Unit) {
        val sdkListener = AMapLocationListener { location ->
            listener(location?.toReading())
        }
        this.listener = sdkListener
        client.setLocationListener(sdkListener)
    }

    override fun start() {
        client.startLocation()
    }

    override fun stop() {
        client.stopLocation()
    }

    override fun destroy() {
        try {
            listener?.let { client.unRegisterLocationListener(it) }
        } finally {
            listener = null
            client.onDestroy()
        }
    }
}

private fun locationOption(isOnceLocation: Boolean) = AMapLocationClientOption().apply {
    locationMode = AMapLocationClientOption.AMapLocationMode.Hight_Accuracy
    interval = LOCATION_INTERVAL_MILLIS
    this.isOnceLocation = isOnceLocation
    isNeedAddress = false
    setGpsFirst(false)
    setLocationCacheEnable(false)
    setSensorEnable(true)
    setWifiScan(true)
    setMockEnable(false)
}

private fun debugLog(message: String) {
    if (BuildConfig.DEBUG) Log.i("PinjiLocation", message)
}

private fun AMapLocation.toReading() = AmapLocationReading(
    errorCode = errorCode,
    latitude = latitude,
    longitude = longitude,
    accuracyMeters = accuracy,
    timeMillis = time,
    locationType = locationType,
    elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(),
)

private fun AmapLocationReading.toLocationSample() = LocationSample(
    point = GeoPoint(latitude, longitude),
    accuracyMeters = accuracyMeters,
    capturedAt = Instant.fromEpochMilliseconds(timeMillis),
    source = toSourceKind(),
    elapsedRealtimeNanos = elapsedRealtimeNanos,
)

private fun AmapLocationReading.toSourceKind(): LocationSourceKind = when (locationType) {
    AMapLocation.LOCATION_TYPE_GPS -> LocationSourceKind.GPS
    AMapLocation.LOCATION_TYPE_WIFI -> LocationSourceKind.WIFI
    AMapLocation.LOCATION_TYPE_CELL -> LocationSourceKind.CELL
    AMapLocation.LOCATION_TYPE_FIX_CACHE,
    AMapLocation.LOCATION_TYPE_LAST_LOCATION_CACHE,
    AMapLocation.LOCATION_TYPE_OFFLINE,
    -> LocationSourceKind.CACHE
    AMapLocation.LOCATION_TYPE_NETWORK,
    AMapLocation.LOCATION_TYPE_AMAP,
    AMapLocation.LOCATION_TYPE_SAME_REQ,
    AMapLocation.LOCATION_TYPE_COARSE_LOCATION,
    -> LocationSourceKind.NETWORK
    else -> LocationSourceKind.UNKNOWN
}
