package dev.velo.downloader

import dev.velo.downloader.engine.SpeedLimiter
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedLimiterTest {

    @Test
    fun unlimitedSpeedLimiterPassesWithoutDelay() = runBlocking {
        val limiter = SpeedLimiter(0L)
        val start = System.currentTimeMillis()
        limiter.acquire(1_000_000)
        val elapsed = System.currentTimeMillis() - start
        assertTrue(elapsed < 100L)
    }

    @Test
    fun rateLimitedSpeedLimiterThrottlesBurst() = runBlocking {
        val limiter = SpeedLimiter(100_000L) // 100 KB/s
        val start = System.currentTimeMillis()
        limiter.acquire(30_000) // 30 KB should take ~300 ms
        val elapsed = System.currentTimeMillis() - start
        assertTrue("Expected throttling >= 150ms, got ${elapsed}ms", elapsed >= 150L)
    }
}
