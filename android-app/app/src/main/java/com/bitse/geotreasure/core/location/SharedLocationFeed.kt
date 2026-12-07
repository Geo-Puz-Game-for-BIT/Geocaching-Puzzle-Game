package com.bitse.geotreasure.core.location

import kotlinx.coroutines.channels.SendChannel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** One session for continuous and one-shot consumers; no stale sample replay. */
internal class SharedLocationFeed<T>(
    private val start: ((T) -> Unit) -> Unit,
    private val stop: () -> Unit,
) {
    private val lock = Any()
    private val subscribers = linkedSetOf<SendChannel<T>>()
    private var generation = 0L
    private var running = false

    fun observe(): Flow<T> = callbackFlow {
        synchronized(lock) {
            subscribers.add(channel)
            if (!running) {
                val session = ++generation
                running = true
                try {
                    start { sample ->
                        synchronized(lock) {
                            if (running && generation == session) subscribers.forEach { it.trySend(sample) }
                        }
                    }
                } catch (error: Exception) {
                    subscribers.remove(channel)
                    running = false
                    generation++
                    runCatching(stop)
                    close(error)
                }
            }
        }
        awaitClose {
            synchronized(lock) {
                if (subscribers.remove(channel) && subscribers.isEmpty() && running) {
                    running = false
                    generation++
                    stop()
                }
            }
        }
    }

    /** Reserved for an explicit global stop; pages normally cancel their own collection. */
    fun stopAll() {
        synchronized(lock) {
            val old = subscribers.toList()
            subscribers.clear()
            generation++
            if (running) {
                running = false
                stop()
            }
            old.forEach { it.close() }
        }
    }
}
