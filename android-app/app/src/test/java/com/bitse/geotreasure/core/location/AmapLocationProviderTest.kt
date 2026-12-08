// AI辅助：Codex 参与地图或定位回归用例的设计与代码修订，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.location

import com.bitse.geotreasure.core.common.AppResult
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AmapLocationProviderTest {
    @Test
    fun `continuous collectors share source until the final subscriber leaves`() = runBlocking {
        val continuous = FakeAmapLocationSession()
        val provider = provider(continuous, FakeAmapLocationSession())
        val a = launch { provider.observeLocations().collect {} }
        continuous.awaitListener()
        val samples = mutableListOf<com.bitse.geotreasure.core.model.LocationSample>()
        val b = launch { provider.observeLocations().collect(samples::add) }
        yield(); yield()
        assertEquals(1, continuous.startCount)
        a.cancelAndJoin()
        assertEquals(0, continuous.stopCount)
        continuous.emit(fix(39.7366, 116.1666))
        yield()
        assertEquals(1, samples.size)
        b.cancelAndJoin()
        assertEquals(1, continuous.stopCount)
        assertEquals(1, continuous.destroyCount)
    }

    @Test
    fun `timed out one-shot is destroyed and map still receives updates`() = runBlocking {
        val continuous = FakeAmapLocationSession()
        val current = FakeAmapLocationSession()
        val provider = AmapLocationProvider(
            isPrivacyAccepted = { true }, continuousSessionFactory = { continuous },
            currentLocationSessionFactory = { current }, timeoutMillis = 100,
            elapsedMillis = { 0L }, log = {},
        )
        val samples = mutableListOf<com.bitse.geotreasure.core.model.LocationSample>()
        val map = launch { provider.observeLocations().collect(samples::add) }
        continuous.awaitListener()
        assertTrue(provider.getCurrentLocation() is AppResult.Failure)
        assertEquals(1, current.stopCount)
        assertEquals(1, current.destroyCount)
        assertEquals(0, continuous.stopCount)
        continuous.emit(fix(39.7366, 116.1666)); yield()
        assertEquals(1, samples.size)
        map.cancelAndJoin()
    }

    @Test
    fun `cancelled one-shot releases only its own session`() = runBlocking {
        val continuous = FakeAmapLocationSession()
        val current = FakeAmapLocationSession()
        val provider = provider(continuous, current)
        val map = launch { provider.observeLocations().collect {} }
        continuous.awaitListener()
        val request = async { provider.getCurrentLocation() }
        current.awaitListener()
        request.cancelAndJoin()
        assertEquals(1, current.stopCount)
        assertEquals(1, current.destroyCount)
        assertEquals(0, continuous.stopCount)
        map.cancelAndJoin()
    }

    @Test
    fun `global stop closes map and pending one-shot without leaking sessions`() = runBlocking {
        val continuous = FakeAmapLocationSession()
        val current = FakeAmapLocationSession()
        val provider = provider(continuous, current)
        val map = launch { provider.observeLocations().collect {} }
        continuous.awaitListener()
        val request = async { provider.getCurrentLocation() }
        current.awaitListener()
        provider.stopLocationUpdates()
        withTimeout(1000) { map.join(); assertTrue(request.await() is AppResult.Failure) }
        assertEquals(1, continuous.destroyCount)
        assertEquals(1, current.destroyCount)
        provider.stopLocationUpdates()
        assertEquals(1, current.destroyCount)
    }

    @Test
    fun `stopped sessions late callback is not reused as a fresh current fix`() = runBlocking {
        val continuous = FakeAmapLocationSession()
        val current = FakeAmapLocationSession(reading = fix(39.7300, 116.1600))
        val provider = provider(continuous, current)
        val map = launch { provider.observeLocations().collect {} }
        continuous.awaitListener()
        continuous.emit(fix(39.7366, 116.1666)); yield()
        map.cancelAndJoin()
        continuous.emit(fix(39.7367, 116.1667))
        val result = provider.getCurrentLocation() as AppResult.Success
        assertEquals(39.7300, result.data.point.latitude, 0.000001)
        assertEquals(1, current.startCount)
    }

    @Test
    fun `expired observed sample requests a new fix without refreshing its timestamp`() = runBlocking {
        val continuous = FakeAmapLocationSession()
        val current = FakeAmapLocationSession(reading = fix(39.7300, 116.1600))
        val provider = provider(continuous, current)
        val map = launch { provider.observeLocations().collect {} }
        continuous.awaitListener()
        continuous.emit(fix(39.7366, 116.1666).copy(timeMillis = System.currentTimeMillis() - 30_000))
        yield()
        val result = provider.getCurrentLocation() as AppResult.Success
        assertEquals(39.7300, result.data.point.latitude, 0.000001)
        assertEquals(1, current.startCount)
        map.cancelAndJoin()
    }

    @Test
    fun `missing privacy consent does not initialize either sdk session`() = runBlocking {
        var creations = 0
        val provider = AmapLocationProvider(
            isPrivacyAccepted = { false },
            continuousSessionFactory = { creations++; FakeAmapLocationSession() },
            currentLocationSessionFactory = { creations++; FakeAmapLocationSession() },
            elapsedMillis = { 0L }, log = {},
        )
        assertTrue(provider.getCurrentLocation() is AppResult.Failure)
        assertEquals(0, creations)
    }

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
        elapsedMillis = { 0L },
        log = {},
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
