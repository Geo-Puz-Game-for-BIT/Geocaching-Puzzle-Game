package com.bitse.geotreasure.core.location

import com.bitse.geotreasure.core.common.AppResult
import com.bitse.geotreasure.core.model.LocationSample
import kotlinx.coroutines.flow.Flow

interface LocationProvider {
    /** Cancel this collection to release only this consumer's subscription. */
    fun observeLocations(): Flow<LocationSample>

    suspend fun getCurrentLocation(): AppResult<LocationSample>

    /** Global stop for every consumer; do not call on an individual page's exit. */
    fun stopLocationUpdates()
}
