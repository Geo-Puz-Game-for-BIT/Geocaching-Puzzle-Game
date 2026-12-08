// AI辅助：Codex 参与地图或定位回归用例的设计与代码修订，保留项目既有接口与注释。
// 核验依据：提交记录与测试及交付文档；本标注不代替真机验收。
package com.bitse.geotreasure.core.location

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class SharedLocationFeedTest {
    private class Source {
        var starts = 0
        var stops = 0
        val emissions = mutableListOf<(Int) -> Unit>()
        val started = CompletableDeferred<Unit>()
        val feed = SharedLocationFeed<Int>(start = { emit ->
            starts++; emissions.add(emit); started.complete(Unit)
        }, stop = { stops++ })
    }

    @Test fun `detail one-shot completes without stopping map or losing its next update`() = runBlocking {
        val source = Source(); val samples = mutableListOf<Int>()
        val map = launch { source.feed.observe().toList(samples) }
        source.started.await()
        val detail = async { source.feed.observe().first() }
        yield(); yield()
        source.emissions.last()(1)
        assertEquals(1, withTimeout(1_000) { detail.await() })
        assertEquals(1, source.starts); assertEquals(0, source.stops)
        source.emissions.last()(2); yield(); yield()
        assertEquals(listOf(1, 2), samples)
        map.cancelAndJoin(); assertEquals(1, source.stops)
    }

    @Test fun `one-shot timeout does not stop another subscriber`() = runBlocking {
        val source = Source(); val samples = mutableListOf<Int>()
        val map = launch { source.feed.observe().toList(samples) }; source.started.await()
        assertNull(withTimeoutOrNull(30) { source.feed.observe().first() })
        assertEquals(0, source.stops)
        source.emissions.last()(7); yield(); yield()
        assertEquals(listOf(7), samples)
        map.cancelAndJoin(); assertEquals(1, source.stops)
    }

    @Test fun `exiting map does not stop camera subscription`() = runBlocking {
        val source = Source()
        val map = launch { source.feed.observe().toList(mutableListOf()) }; source.started.await()
        val camera = async { source.feed.observe().first() }; yield(); yield()
        map.cancelAndJoin(); assertEquals(0, source.stops)
        source.emissions.last()(3)
        assertEquals(3, withTimeout(1_000) { camera.await() })
        yield(); assertEquals(1, source.stops)
    }

    @Test fun `late old callbacks cannot leak into a restarted session and samples are not replayed`() = runBlocking {
        val source = Source()
        val old = async { source.feed.observe().first() }; source.started.await()
        source.emissions[0](1); assertEquals(1, withTimeout(1_000) { old.await() }); yield()
        val next = async { source.feed.observe().first() }; yield(); yield()
        assertEquals(2, source.starts)
        source.emissions[0](99); yield(); assertFalse(next.isCompleted)
        source.emissions[1](2); assertEquals(2, withTimeout(1_000) { next.await() })
        yield(); assertEquals(2, source.stops)
    }

    @Test fun `explicit global stop closes consumers once and supports a new session`() = runBlocking {
        val source = Source()
        val a = launch { source.feed.observe().toList(mutableListOf()) }; source.started.await()
        val b = launch { source.feed.observe().toList(mutableListOf()) }; yield(); yield()
        source.feed.stopAll(); a.join(); b.join(); assertEquals(1, source.stops)
        source.feed.stopAll(); assertEquals(1, source.stops)
        val c = async { source.feed.observe().first() }; yield(); yield()
        source.emissions.last()(5); assertEquals(5, withTimeout(1_000) { c.await() })
        yield(); assertEquals(2, source.starts); assertEquals(2, source.stops)
    }
}
