package dev.velo.downloader

import dev.velo.downloader.extensions.ytdlp.YtDlpProgressParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class YtDlpProgressParserTest {

    @Test
    fun parsesStandardYtDlpProgressLineWithSpeedAndSize() {
        val line = "[download]  42.5% of 100.00MiB at  4.00MiB/s ETA 00:14"
        val stats = YtDlpProgressParser.parse(
            progressPercent = 42.5f,
            etaSeconds = 14L,
            line = line
        )

        val expectedTotal = (100.0 * 1024.0 * 1024.0).toLong()
        val expectedSpeed = (4.0 * 1024.0 * 1024.0).toLong()
        assertEquals(42.5f, stats.percent, 0.01f)
        assertEquals(expectedTotal, stats.totalBytes)
        assertEquals(expectedSpeed, stats.speedBytesPerSec)
        assertEquals(14L, stats.etaSeconds)
        assertTrue(stats.downloadedBytes in (expectedTotal * 42 / 100)..(expectedTotal * 43 / 100))
    }

    @Test
    fun parsesApproximateSizeAndFallsBackCleanlyWhenMissing() {
        val approxLine = "[download]  50.0% of ~ 10.00KiB at 500.00B/s ETA 00:10"
        val approx = YtDlpProgressParser.parse(50f, 10L, approxLine)
        assertEquals(10_240L, approx.totalBytes)
        assertEquals(5_120L, approx.downloadedBytes)
        assertEquals(500L, approx.speedBytesPerSec)

        val fallback = YtDlpProgressParser.parse(75f, 5L, "[download] Destination: video.mp4")
        assertEquals(-1L, fallback.totalBytes)
        assertEquals(7_500L, fallback.downloadedBytes)
        assertEquals(0L, fallback.speedBytesPerSec)
    }
}
