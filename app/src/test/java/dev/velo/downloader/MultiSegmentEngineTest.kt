package dev.velo.downloader

import dev.velo.downloader.data.db.FileCategory
import dev.velo.downloader.data.db.SegmentEntity
import dev.velo.downloader.engine.FileCategoryResolver
import dev.velo.downloader.engine.MultiSegmentDownloadEngine
import dev.velo.downloader.engine.OriginSecurityTag
import dev.velo.downloader.engine.RangeNotHonoredException
import dev.velo.downloader.engine.RangeValidationException
import dev.velo.downloader.engine.SpeedLimiter
import okhttp3.HttpUrl.Companion.toHttpUrl
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.Buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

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
    fun workStealingMultiSegmentCapturesEtagLatencyAndLiveLanes() = runTest {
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

    @Test
    fun multiSegmentFallsBackCleanlyWhenServerIgnoresRangeWith200() = runTest {
        val payload = ByteArray(1_400_000) { ((it * 13) % 241).toByte() }
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                return MockResponse()
                    .setResponseCode(200)
                    .addHeader("Content-Length", payload.size.toString())
                    .setBody(Buffer().write(payload))
            }
        }
        server.start()

        try {
            val client = OkHttpClient.Builder().protocols(listOf(Protocol.HTTP_1_1)).build()
            val engine = MultiSegmentDownloadEngine(client)
            val url = server.url("/no-range.bin").toString()
            val segments = engine.calculateSegments(30L, payload.size.toLong(), 4, supportsRange = true)
            assertEquals(4, segments.size)

            val strictFile = File.createTempFile("velo_strict200_", ".part").apply { deleteOnExit() }
            try {
                engine.download(
                    url = url,
                    partFile = strictFile,
                    totalBytes = payload.size.toLong(),
                    segments = segments,
                    allowSingleStreamFallback = false
                ) {}
                fail("Expected RangeNotHonoredException when server ignores Range with 200")
            } catch (_: RangeNotHonoredException) {
                // expected
            }

            val fallbackFile = File.createTempFile("velo_fallback200_", ".part").apply { deleteOnExit() }
            var reported = 0L
            engine.download(
                url = url,
                partFile = fallbackFile,
                totalBytes = payload.size.toLong(),
                segments = segments,
                allowSingleStreamFallback = true
            ) { progress ->
                reported = progress.downloadedBytes
            }

            assertEquals(payload.size.toLong(), reported)
            assertArrayEquals(payload, fallbackFile.readBytes())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun mismatchedContentRangeStartFailsInsteadOfCorrupting() = runTest {
        val payload = ByteArray(1_200_000) { (it % 199).toByte() }
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val slice = payload.copyOfRange(0, 100_000)
                return MockResponse()
                    .setResponseCode(206)
                    .addHeader("Content-Range", "bytes 999999-${999999 + slice.size - 1}/${payload.size}")
                    .addHeader("Content-Length", slice.size.toString())
                    .setBody(Buffer().write(slice))
            }
        }
        server.start()

        try {
            val engine = MultiSegmentDownloadEngine(OkHttpClient())
            val seg = SegmentEntity(
                downloadId = 31L,
                segmentIndex = 0,
                startByte = 0L,
                endByte = payload.size - 1L,
                downloadedBytes = 0L,
                isCompleted = false
            )
            val partFile = File.createTempFile("velo_badrange_", ".part").apply { deleteOnExit() }
            try {
                engine.download(
                    url = server.url("/bad-range.bin").toString(),
                    partFile = partFile,
                    totalBytes = payload.size.toLong(),
                    segments = listOf(seg)
                ) {}
                fail("Expected RangeValidationException for mismatched Content-Range")
            } catch (_: RangeValidationException) {
                // expected
            }
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun short206ChunkedResponsesCompleteByteExact() = runTest {
        val payload = ByteArray(260_000) { ((it * 5) % 233).toByte() }
        val maxChunkPer206 = 65_536
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val spec = request.getHeader("Range")!!.removePrefix("bytes=").split("-")
                val start = spec[0].toInt()
                val reqEnd = spec[1].toInt()
                val end = minOf(reqEnd, start + maxChunkPer206 - 1, payload.size - 1)
                val slice = payload.copyOfRange(start, end + 1)
                return MockResponse()
                    .setResponseCode(206)
                    .addHeader("Content-Range", "bytes $start-$end/${payload.size}")
                    .addHeader("Content-Length", slice.size.toString())
                    .setBody(Buffer().write(slice))
            }
        }
        server.start()

        try {
            val engine = MultiSegmentDownloadEngine(OkHttpClient())
            val seg = SegmentEntity(
                downloadId = 32L,
                segmentIndex = 0,
                startByte = 0L,
                endByte = payload.size - 1L,
                downloadedBytes = 0L,
                isCompleted = false
            )
            val partFile = File.createTempFile("velo_short206_", ".part").apply { deleteOnExit() }
            var lastBytes = 0L
            engine.download(
                url = server.url("/short-chunk.bin").toString(),
                partFile = partFile,
                totalBytes = payload.size.toLong(),
                segments = listOf(seg)
            ) { progress ->
                lastBytes = progress.downloadedBytes
            }

            assertEquals(payload.size.toLong(), lastBytes)
            assertArrayEquals(payload, partFile.readBytes())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun nonRetryable404FailsImmediatelyWithoutRetrying() = runTest {
        val attempts = AtomicInteger(0)
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                attempts.incrementAndGet()
                return MockResponse().setResponseCode(404)
            }
        }
        server.start()

        try {
            val engine = MultiSegmentDownloadEngine(OkHttpClient())
            val seg = SegmentEntity(
                downloadId = 33L,
                segmentIndex = 0,
                startByte = 0L,
                endByte = 4095L,
                downloadedBytes = 0L,
                isCompleted = false
            )
            val partFile = File.createTempFile("velo_404_", ".part").apply { deleteOnExit() }
            try {
                engine.download(
                    url = server.url("/missing.bin").toString(),
                    partFile = partFile,
                    totalBytes = 4096L,
                    segments = listOf(seg)
                ) {}
                fail("Expected HTTP 404 failure")
            } catch (e: IOException) {
                assertTrue(e.message?.contains("404") == true)
            }
            assertEquals(1, attempts.get())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun pauseDuringSpeedThrottlingNeverOvercountsBytesAndResumesByteExact() = runBlocking {
        val payload = ByteArray(768_000) { ((it + 1) * 3 % 251).toByte() }
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val range = request.getHeader("Range")
                if (range != null && range.startsWith("bytes=")) {
                    val spec = range.removePrefix("bytes=").split("-")
                    val start = spec[0].toInt()
                    val end = spec[1].toIntOrNull() ?: (payload.size - 1)
                    val slice = payload.copyOfRange(start, end + 1)
                    return MockResponse()
                        .setResponseCode(206)
                        .addHeader("Content-Range", "bytes $start-$end/${payload.size}")
                        .addHeader("Content-Length", slice.size.toString())
                        .setBody(Buffer().write(slice))
                }
                return MockResponse().setResponseCode(200).setBody(Buffer().write(payload))
            }
        }
        server.start()

        try {
            val limiter = SpeedLimiter(limitBytesPerSec = 64_000L)
            val engine = MultiSegmentDownloadEngine(OkHttpClient(), limiter)
            val seg = SegmentEntity(
                downloadId = 34L,
                segmentIndex = 0,
                startByte = 0L,
                endByte = payload.size - 1L,
                downloadedBytes = 0L,
                isCompleted = false
            )
            val partFile = File.createTempFile("velo_throttle_", ".part").apply { deleteOnExit() }
            val savedSnap = AtomicReference<dev.velo.downloader.engine.SegmentSnapshot?>(null)

            val job = async(Dispatchers.IO) {
                engine.download(
                    url = server.url("/throttled.bin").toString(),
                    partFile = partFile,
                    totalBytes = payload.size.toLong(),
                    segments = listOf(seg)
                ) { progress ->
                    savedSnap.set(progress.segments.firstOrNull())
                }
            }

            var waited = 0
            while ((savedSnap.get()?.downloadedBytes ?: 0L) <= 0L && waited < 40) {
                delay(100L)
                waited++
            }
            job.cancel()
            try {
                job.await()
            } catch (_: CancellationException) {
                // expected on pause
            }

            val pausedBytes = (savedSnap.get()?.downloadedBytes ?: 0L).toInt()
            assertTrue("Expected non-zero partial bytes before pause (got $pausedBytes)", pausedBytes in 1 until payload.size)

            val diskBytes = partFile.readBytes()
            val expectedPrefix = payload.copyOfRange(0, pausedBytes)
            assertArrayEquals(
                "All reported downloadedBytes must already be written cleanly to disk",
                expectedPrefix,
                diskBytes.copyOfRange(0, pausedBytes)
            )

            // Resume at full speed and confirm byte-exact file
            limiter.limitBytesPerSec = 0L
            val resumedSeg = seg.copy(downloadedBytes = pausedBytes.toLong(), isCompleted = false)
            var finalBytes = 0L
            engine.download(
                url = server.url("/throttled.bin").toString(),
                partFile = partFile,
                totalBytes = payload.size.toLong(),
                segments = listOf(resumedSeg)
            ) { progress ->
                finalBytes = progress.downloadedBytes
            }

            assertEquals(payload.size.toLong(), finalBytes)
            assertArrayEquals(payload, partFile.readBytes())
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun mismatchedContentRangeTotalFailsInsteadOfWriting() = runTest {
        val payload = ByteArray(1_200_000) { (it % 173).toByte() }
        val server = MockWebServer()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val slice = payload.copyOfRange(0, 1000)
                return MockResponse()
                    .setResponseCode(206)
                    .addHeader("Content-Range", "bytes 0-999/999999")
                    .addHeader("Content-Length", slice.size.toString())
                    .setBody(Buffer().write(slice))
            }
        }
        server.start()

        try {
            val engine = MultiSegmentDownloadEngine(OkHttpClient())
            val seg = SegmentEntity(
                downloadId = 35L,
                segmentIndex = 0,
                startByte = 0L,
                endByte = payload.size - 1L,
                downloadedBytes = 0L,
                isCompleted = false
            )
            val partFile = File.createTempFile("velo_badtotal_", ".part").apply { deleteOnExit() }
            try {
                engine.download(
                    url = server.url("/bad-total.bin").toString(),
                    partFile = partFile,
                    totalBytes = payload.size.toLong(),
                    segments = listOf(seg)
                ) {}
                fail("Expected RangeValidationException when Content-Range total disagrees")
            } catch (_: RangeValidationException) {
                // expected
            }
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun redirectSecurityInterceptorStripsCookiesOnDowngradeAndCrossHost() {
        val httpsOrigin = OriginSecurityTag("https", "files.example.com", 443)
        assertFalse(
            VeloApp.shouldStripSensitiveHeaders(
                httpsOrigin,
                "https://files.example.com/archive.zip".toHttpUrl()
            )
        )
        assertTrue(
            "HTTPS -> HTTP downgrade on same host must strip cookies",
            VeloApp.shouldStripSensitiveHeaders(
                httpsOrigin,
                "http://files.example.com/archive.zip".toHttpUrl()
            )
        )
        assertTrue(
            "Cross-host redirect must strip cookies",
            VeloApp.shouldStripSensitiveHeaders(
                httpsOrigin,
                "https://cdn.otherdomain.net/archive.zip".toHttpUrl()
            )
        )

        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody("ok"))
        server.start()
        try {
            val client = OkHttpClient.Builder()
                .addNetworkInterceptor(VeloApp.createRedirectSecurityInterceptor())
                .build()
            val req = okhttp3.Request.Builder()
                .url(server.url("/downgrade.bin"))
                .header("Cookie", "session=secret123")
                .header("Authorization", "Bearer topsecret")
                .tag(
                    OriginSecurityTag::class.java,
                    OriginSecurityTag("https", server.hostName, server.port)
                )
                .get()
                .build()
            client.newCall(req).execute().use { assertEquals(200, it.code) }
            val recorded = server.takeRequest()
            assertEquals(null, recorded.getHeader("Cookie"))
            assertEquals(null, recorded.getHeader("Authorization"))
        } finally {
            server.shutdown()
        }
    }
}
