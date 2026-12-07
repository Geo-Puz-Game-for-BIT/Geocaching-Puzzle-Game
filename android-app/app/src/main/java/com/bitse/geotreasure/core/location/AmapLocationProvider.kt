package com.bitse.geotreasure.core.location

import android.content.Context
import android.os.SystemClock
import com.amap.api.location.AMapLocation
import com.amap.api.location.AMapLocationClient
import com.amap.api.location.AMapLocationClientOption
import com.bitse.geotreasure.core.common.AppError
import com.bitse.geotreasure.core.common.AppResult
import com.bitse.geotreasure.core.model.GeoPoint
import com.bitse.geotreasure.core.model.LocationSample
import com.bitse.geotreasure.core.model.LocationSourceKind
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant

private const val LOCATION_INTERVAL_MILLIS = 1_000L
private const val LOCATION_TIMEOUT_MILLIS = 12_000L
private const val GPS_FIRST_TIMEOUT_MILLIS = 10_000L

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

    private var continuousSession: AmapLocationSession? = null

    @Volatile
    private var latestObservedLocation: LocationSample? = null

    override fun observeLocations(): Flow<LocationSample> = callbackFlow {
        if (!isPrivacyAccepted()) {
            close(IllegalStateException("AMap privacy consent is required before location starts"))
            return@callbackFlow
        }

        val session = getOrCreateContinuousSession()
        session.setLocationListener { reading ->
            if (reading != null && reading.errorCode == 0) {
                val sample = reading.toLocationSample()
                latestObservedLocation = sample
                trySend(sample)
            }
        }
        session.start()
        awaitClose { session.stop() }
    }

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
            ?.takeIf { LocationFreshness.isFresh(it, Clock.System.now()) }
            ?.let { return AppResult.Success(it) }

        val session = currentLocationSessionFactory()
        val sample = try {
            withTimeoutOrNull(LOCATION_TIMEOUT_MILLIS) {
                callbackFlow {
                    session.setLocationListener { reading ->
                        if (reading != null && reading.errorCode == 0) {
                            trySend(reading.toLocationSample())
                        }
                    }
                    session.start()
                    awaitClose { session.stop() }
                }.first()
            }
        } finally {
            session.destroy()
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
        continuousSession?.stop()
    }

    private fun getOrCreateContinuousSession(): AmapLocationSession =
        continuousSession ?: continuousSessionFactory().also { continuousSession = it }
}

private class AndroidAmapLocationSession(
    context: Context,
    option: AMapLocationClientOption,
) : AmapLocationSession {
    private val client = AMapLocationClient(context).apply {
        setLocationOption(option)
    }

    override fun setLocationListener(listener: (AmapLocationReading?) -> Unit) {
        client.setLocationListener { location ->
            listener(location?.toReading())
        }
    }

    override fun start() {
        client.startLocation()
    }

    override fun stop() {
        client.stopLocation()
    }

    override fun destroy() {
        client.onDestroy()
    }
}

private fun locationOption(isOnceLocation: Boolean) = AMapLocationClientOption().apply {
    locationMode = AMapLocationClientOption.AMapLocationMode.Hight_Accuracy
    interval = LOCATION_INTERVAL_MILLIS
    this.isOnceLocation = isOnceLocation
    isNeedAddress = false
    setGpsFirst(true)
    setGpsFirstTimeout(GPS_FIRST_TIMEOUT_MILLIS)
    setLocationCacheEnable(false)
    setSensorEnable(true)
    setWifiScan(true)
    setMockEnable(false)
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
