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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.Instant

class AmapLocationProvider(
    context: Context,
    private val privacyManager: LocationPrivacyManager,
) : LocationProvider {
    private val appContext = context.applicationContext
    private var client: AMapLocationClient? = null
    private var activeListener: AMapLocationListener? = null
    private val feed = SharedLocationFeed<LocationSample>(
        start = { emit ->
            check(privacyManager.isAccepted.value) { "AMap privacy consent is required before location starts" }
            val sdk = getOrCreateClient()
            val acquisitionStartedAt = SystemClock.elapsedRealtime()
            var firstFixLogged = false
            val listener = AMapLocationListener { location ->
                if (location != null && location.errorCode == 0) {
                    if (!firstFixLogged) {
                        firstFixLogged = true
                        debugLog("first_fix elapsedMs=${SystemClock.elapsedRealtime() - acquisitionStartedAt} source=${location.toSourceKind()} accuracy=${location.accuracy}")
                    }
                    emit(LocationSample(
                        point = GeoPoint(location.latitude, location.longitude),
                        accuracyMeters = location.accuracy,
                        capturedAt = Instant.fromEpochMilliseconds(location.time),
                        source = location.toSourceKind(),
                        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos(),
                    ))
                } else if (location != null) {
                    // Do not log coordinates, keys, tokens or SDK locationDetail.
                    debugLog("sdk_error code=${location.errorCode} source=${location.toSourceKind()}")
                }
            }
            activeListener = listener
            sdk.setLocationListener(listener)
            debugLog("acquisition_start")
            sdk.startLocation()
        },
        stop = {
            val listener = activeListener
            activeListener = null
            client?.let { sdk ->
                try { sdk.stopLocation() }
                finally { if (listener != null) sdk.unRegisterLocationListener(listener) }
            }
            debugLog("acquisition_stop")
        },
    )

    override fun observeLocations(): Flow<LocationSample> = feed.observe()

    override suspend fun getCurrentLocation(): AppResult<LocationSample> {
        val sample = withTimeoutOrNull(LOCATION_TIMEOUT_MILLIS) {
            observeLocations().first()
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
        feed.stopAll()
    }

    private fun getOrCreateClient(): AMapLocationClient = client ?: AMapLocationClient(appContext).also {
        it.setLocationOption(
            AMapLocationClientOption().apply {
                locationMode = AMapLocationClientOption.AMapLocationMode.Hight_Accuracy
                interval = LOCATION_INTERVAL_MILLIS
                isOnceLocation = false
                isNeedAddress = false
                // Keep GPS + network high accuracy, without holding back a first network fix.
                setGpsFirst(false)
                setLocationCacheEnable(false)
                setSensorEnable(true)
                setWifiScan(true)
                setMockEnable(false)
            },
        )
        client = it
    }

    companion object {
        private const val LOCATION_INTERVAL_MILLIS = 1_000L
        private const val LOCATION_TIMEOUT_MILLIS = 12_000L
    }

    private fun debugLog(message: String) {
        if (BuildConfig.DEBUG) Log.i("PinjiLocation", message)
    }
}

private fun AMapLocation.toSourceKind(): LocationSourceKind = when (locationType) {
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
