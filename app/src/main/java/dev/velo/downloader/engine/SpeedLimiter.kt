package dev.velo.downloader.engine

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Thread-safe token-bucket rate limiter shared across active download segments.
 * A limit <= 0 disables throttling with near-zero overhead.
 */
class SpeedLimiter(
    @Volatile var limitBytesPerSec: Long = 0L
) {
    private val mutex = Mutex()
    private var availableTokens: Double = 0.0
    private var lastRefillNanos: Long = System.nanoTime()

    suspend fun acquire(bytes: Int) {
        val limit = limitBytesPerSec
        if (limit <= 0L || bytes <= 0) return

        var waitMillis = 0L
        mutex.withLock {
            val now = System.nanoTime()
            val elapsedSec = ((now - lastRefillNanos).coerceAtLeast(0L)) / 1_000_000_000.0
            lastRefillNanos = now

            val maxBurst = limit.toDouble()
            availableTokens = (availableTokens + elapsedSec * limit.toDouble()).coerceAtMost(maxBurst)
            availableTokens -= bytes.toDouble()

            if (availableTokens < 0.0) {
                waitMillis = ((-availableTokens / limit.toDouble()) * 1000.0).toLong().coerceAtLeast(1L)
            }
        }

        if (waitMillis > 0L) {
            delay(waitMillis)
        }
    }
}
