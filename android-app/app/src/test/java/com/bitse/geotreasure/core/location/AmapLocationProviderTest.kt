package com.bitse.geotreasure.core.location

import com.bitse.geotreasure.core.common.AppResult
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AmapLocationProviderTest {
    @Test
    fun `current location request does not stop continuous subscription`() = runBlocking {
        val continuousSession = FakeAmapLocationSession()
        val currentLocationSession = FakeAmapLocationSession(reading = fix(39.7366, 116.1666))
        val provider = provider(continuousSession, currentLocationSession)
        val received = mutableListOf<com.bitse.geotreasure.core.model.LocationSample>()

        val continuousJob = launch {
            provider.observeLocations().collect(received::add)
        }
        continuousSession.awaitListener()

        val result = provider.getCurrentLocation()

        assertTrue(result is AppResult.Success)
        assertEquals(1, currentLocationSession.startCount)
        assertEquals(1, currentLocationSession.stopCount)
        assertEquals(1, currentLocationSession.destroyCount)
        assertEquals(0, continuousSession.stopCount)

        continuousSession.emit(fix(39.7367, 116.1667))
        yield()

        assertEquals(1, received.size)
        assertFalse(continuousSession.isStopped)
        continuousJob.cancelAndJoin()
    }

    @Test
    fun `fresh observed location is reused for current location`() = runBlocking {
        val continuousSession = FakeAmapLocationSession()
        val currentLocationSession = FakeAmapLocationSession(reading = fix(39.7300, 116.1600))
        val provider = provider(continuousSession, currentLocationSession)
        val received = mutableListOf<com.bitse.geotreasure.core.model.LocationSample>()

        val continuousJob = launch {
            provider.observeLocations().collect(received::add)
        }
        continuousSession.awaitListener()
        continuousSession.emit(fix(39.7366, 116.1666))
        yield()

        val result = provider.getCurrentLocation()

        assertTrue(result is AppResult.Success)
        assertEquals(39.7366, (result as AppResult.Success).data.point.latitude, 0.000001)
        assertEquals(116.1666, result.data.point.longitude, 0.000001)
        assertEquals(0, currentLocationSession.startCount)
        yield()
        assertEquals(1, received.size)
        continuousJob.cancelAndJoin()
    }

    private fun provider(
        continuousSession: FakeAmapLocationSession,
        currentLocationSession: FakeAmapLocationSession,
    ) = AmapLocationProvider(
        isPrivacyAccepted = { true },
        continuousSessionFactory = { continuousSession },
        currentLocationSessionFactory = { currentLocationSession },
    )

    private fun fix(latitude: Double, longitude: Double) = AmapLocationReading(
        errorCode = 0,
        latitude = latitude,
        longitude = longitude,
        accuracyMeters = 12f,
        timeMillis = System.currentTimeMillis(),
        locationType = 1,
        elapsedRealtimeNanos = null,
    )
}

private class FakeAmapLocationSession(
    private val reading: AmapLocationReading? = null,
) : AmapLocationSession {
    private var listener: ((AmapLocationReading?) -> Unit)? = null

    var startCount: Int = 0
        private set
    var stopCount: Int = 0
        private set
    var destroyCount: Int = 0
        private set
    val isStopped: Boolean
        get() = stopCount > 0

    override fun setLocationListener(listener: (AmapLocationReading?) -> Unit) {
        this.listener = listener
    }

    override fun start() {
        startCount += 1
        reading?.let { listener?.invoke(it) }
    }

    override fun stop() {
        stopCount += 1
    }

    override fun destroy() {
        destroyCount += 1
    }

    fun emit(reading: AmapLocationReading) {
        listener?.invoke(reading)
    }

    suspend fun awaitListener() {
        repeat(20) {
            if (listener != null) return
            yield()
        }
        error("Location listener was not registered")
    }
}
