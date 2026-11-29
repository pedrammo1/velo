package dev.velo.downloader

import dev.velo.downloader.data.db.FileCategory
import dev.velo.downloader.engine.FileCategoryResolver
import dev.velo.downloader.engine.MultiSegmentDownloadEngine
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

class MultiSegmentEngineTest {

    @Test
    fun calculateSegmentsSplitsEvenlyAndCoversFullRange() {
        val engine = MultiSegmentDownloadEngine(OkHttpClient())
        val total = 4L * 1024L * 1024L + 137L // 4 MB + odd tail
        val segments = engine.calculateSegments(
            downloadId = 1L,
            totalBytes = total,
            requestedSegments = 8,
            supportsRange = true
        )

        assertEquals(8, segments.size)
        assertEquals(0L, segments.first().startByte)
        assertEquals(total - 1L, segments.last().endByte)

        val summedLength = segments.sumOf { it.totalLength }
        assertEquals(total, summedLength)

        for (i in 0 until segments.lastIndex) {
            assertEquals(segments[i].endByte + 1L, segments[i + 1].startByte)
        }
    }

    @Test
    fun calculateSegmentsFallsBackToSingleWhenRangeUnsupported() {
        val engine = MultiSegmentDownloadEngine(OkHttpClient())
        val segments = engine.calculateSegments(
            downloadId = 2L,
            totalBytes = 10_000_000L,
            requestedSegments = 16,
            supportsRange = false
        )
        assertEquals(1, segments.size)
        assertEquals(0L, segments.first().startByte)
        assertEquals(9_999_999L, segments.first().endByte)
    }

    @Test
    fun fileCategoryResolverParsesRfc5987AndCategories() {
        val cd = "attachment; filename*=UTF-8''Velo%20Release%201.0.apk"
        val resolved = FileCategoryResolver.resolveFileName(
            url = "https://example.com/download?id=99",
            contentDisposition = cd,
            mimeType = "application/vnd.android.package-archive"
        )
        assertEquals("Velo Release 1.0.apk", resolved)
        assertEquals(FileCategory.APP, FileCategoryResolver.categorize(resolved, null))
    }

    @Test
    fun multiSegmentDownloadAndResumeProducesByteExactFile() = runTest {
        val payload = ByteArray(1_600_000) { idx -> ((idx * 31 + 7) and 0xFF).toByte() }
        val failOnceCounter = AtomicInteger(0)

        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.method == "HEAD") {
                    return MockResponse()
                        .setResponseCode(200)
                        .addHeader("Content-Length", payload.size.toString())
                        .addHeader("Accept-Ranges", "bytes")
                        .addHeader("Content-Disposition", "attachment; filename=\"test-bundle.bin\"")
                }

                // Inject one transient 500 error to verify segment retry recovery
                if (failOnceCounter.getAndIncrement() == 2) {
                    return MockResponse().setResponseCode(500)
                }

                val rangeHeader = request.getHeader("Range")
                if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                    val spec = rangeHeader.removePrefix("bytes=").split("-")
                    val start = spec[0].toInt()
                    val end = spec[1].toIntOrNull() ?: (payload.size - 1)
                    val slice = payload.copyOfRange(start, end + 1)
                    val buf = Buffer().write(slice)
                    return MockResponse()
                        .setResponseCode(206)
                        .addHeader("Content-Range", "bytes $start-$end/${payload.size}")
                        .addHeader("Content-Length", slice.size.toString())
                        .setBody(buf)
                }

                return MockResponse()
                    .setResponseCode(200)
                    .setBody(Buffer().write(payload))
            }
        }
        server.start()

        try {
            val engine = MultiSegmentDownloadEngine(OkHttpClient())
            val url = server.url("/test-bundle.bin").toString()
            val probe = engine.probe(url)

            assertEquals("test-bundle.bin", probe.fileName)
            assertEquals(payload.size.toLong(), probe.totalBytes)
            assertTrue(probe.supportsRange)

            val initialSegments = engine.calculateSegments(
                downloadId = 10L,
                totalBytes = probe.totalBytes,
                requestedSegments = 4,
                supportsRange = probe.supportsRange
            )
            assertEquals(4, initialSegments.size)

            val tempFile = File.createTempFile("velo_test_", ".part")
            tempFile.deleteOnExit()

            // Simulate first segment already partially downloaded (resume scenario)
            val preDownloaded = 50_000
            tempFile.writeBytes(payload.copyOfRange(0, preDownloaded) + ByteArray(payload.size - preDownloaded))
            val resumedSegments = initialSegments.mapIndexed { idx, seg ->
                if (idx == 0) seg.copy(downloadedBytes = preDownloaded.toLong()) else seg
            }

            var lastBytes = 0L
            engine.download(
                url = probe.finalUrl,
                partFile = tempFile,
                totalBytes = probe.totalBytes,
                segments = resumedSegments
            ) { progress ->
                lastBytes = progress.downloadedBytes
            }

            assertEquals(payload.size.toLong(), lastBytes)
            assertArrayEquals(payload, tempFile.readBytes())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun workStealingMultiSegmentCapturesEtagLatencyAndLiveLanes() = runBlocking {
        val payload = ByteArray(2_600_000) { ((it * 7) % 251).toByte() }
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                if (request.method == "HEAD") {
                    return MockResponse()
                        .setResponseCode(200)
                        .addHeader("Accept-Ranges", "bytes")
                        .addHeader("Content-Length", payload.size.toString())
                        .addHeader("ETag", "\"v1-etag\"")
                        .addHeader("Last-Modified", "Wed, 21 Oct 2026 07:28:00 GMT")
                }

                val rangeHeader = request.getHeader("Range")
                if (rangeHeader != null && rangeHeader.startsWith("bytes=")) {
                    val spec = rangeHeader.removePrefix("bytes=").split("-")
                    val start = spec[0].toInt()
                    val end = spec[1].toIntOrNull() ?: (payload.size - 1)
                    val slice = payload.copyOfRange(start, end + 1)
                    return MockResponse()
                        .setResponseCode(206)
                        .addHeader("ETag", "\"v1-etag\"")
                        .addHeader("Content-Range", "bytes $start-$end/${payload.size}")
                        .addHeader("Content-Length", slice.size.toString())
                        .setBody(Buffer().write(slice))
                }

                return MockResponse()
                    .setResponseCode(200)
                    .setBody(Buffer().write(payload))
            }
        }
        server.start()

        try {
            val engine = MultiSegmentDownloadEngine(OkHttpClient())
            val probe = engine.probe(server.url("/steal-test.bin").toString())

            assertEquals("\"v1-etag\"", probe.etag)
            assertEquals("Wed, 21 Oct 2026 07:28:00 GMT", probe.lastModified)
            assertTrue(probe.serverLatencyMs >= 0L)
            assertTrue(probe.supportsRange)

            val initialSegments = engine.calculateSegments(
                downloadId = 20L,
                totalBytes = probe.totalBytes,
                requestedSegments = 4,
                supportsRange = probe.supportsRange
            )
            assertEquals(4, initialSegments.size)

            val tempFile = File.createTempFile("velo_steal_", ".part")
            tempFile.deleteOnExit()

            var observedLanes = false
            var lastBytes = 0L
            engine.download(
                url = probe.finalUrl,
                partFile = tempFile,
                totalBytes = probe.totalBytes,
                segments = initialSegments
            ) { progress ->
                lastBytes = progress.downloadedBytes
                if (progress.lanes.isNotEmpty()) {
                    observedLanes = true
                }
            }

            assertEquals(payload.size.toLong(), lastBytes)
            assertTrue(observedLanes)
            assertArrayEquals(payload, tempFile.readBytes())
        } finally {
            server.shutdown()
        }
    }
}
