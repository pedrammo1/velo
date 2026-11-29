package dev.velo.downloader.engine

import dev.velo.downloader.data.db.FileCategory
import dev.velo.downloader.data.db.SegmentEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.coroutines.coroutineContext

data class OriginSecurityTag(
    val originScheme: String,
    val originHost: String,
    val originPort: Int
)

class RangeValidationException(message: String) : IOException(message)

class RangeNotHonoredException(message: String) : IOException(message)

data class ProbeResult(
    val finalUrl: String,
    val fileName: String,
    val mimeType: String?,
    val category: FileCategory,
    val totalBytes: Long,
    val supportsRange: Boolean,
    val etag: String? = null,
    val lastModified: String? = null,
    val serverLatencyMs: Long = -1L
)

enum class LaneState {
    CONNECTING,
    RECEIVING,
    RETRYING,
    STOLEN_TAIL,
    DONE,
    IDLE
}

data class ConnectionLaneSnapshot(
    val laneIndex: Int,
    val startByte: Long,
    val endByte: Long,
    val downloadedBytes: Long,
    val speedBytesPerSec: Long,
    val state: LaneState,
    val errorHint: String? = null
)

data class SegmentSnapshot(
    val segmentIndex: Int,
    val startByte: Long = 0L,
    val endByte: Long = -1L,
    val downloadedBytes: Long,
    val isCompleted: Boolean
)

data class EngineProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long,
    val segments: List<SegmentSnapshot>,
    val lanes: List<ConnectionLaneSnapshot> = emptyList()
)

private class MutableSegment(
    val segmentIndex: Int,
    val startByte: Long,
    @Volatile var endByte: Long,
    @Volatile var downloadedBytes: Long,
    @Volatile var isCompleted: Boolean,
    var assignedLane: Int = -1
) {
    fun remainingBytes(): Long {
        if (isCompleted || endByte < startByte) return 0L
        return (endByte - (startByte + downloadedBytes) + 1L).coerceAtLeast(0L)
    }
}

private class LaneTracker(
    val laneIndex: Int,
    @Volatile var currentSegment: MutableSegment? = null,
    @Volatile var state: LaneState = LaneState.IDLE,
    @Volatile var errorHint: String? = null,
    @Volatile var bytesInWindow: Long = 0L,
    @Volatile var smoothedSpeed: Double = 0.0
)

class MultiSegmentDownloadEngine(
    private val client: OkHttpClient,
    private val speedLimiter: SpeedLimiter = SpeedLimiter()
) {
    companion object {
        const val MIN_SEGMENT_BYTES = 256L * 1024L
        const val MIN_STEAL_BYTES = 512L * 1024L
        private const val BUFFER_SIZE = 32 * 1024
        private const val MAX_RETRIES = 6
        private val NON_RETRYABLE_HTTP_CODES = setOf(400, 401, 403, 404, 410, 416, 451)
        private val CONTENT_RANGE_REGEX =
            Regex("""bytes\s+(\d+)-(\d+|\*)/(\d+|\*)""", RegexOption.IGNORE_CASE)
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
    }

    suspend fun probe(
        url: String,
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null
    ): ProbeResult = withContext(Dispatchers.IO) {
        val headStartNs = System.nanoTime()
        val headRequest = buildRequest(url, referer, userAgent, cookie)
            .head()
            .build()

        var finalUrl = url
        var contentDisposition: String? = null
        var mimeType: String? = null
        var totalBytes = -1L
        var supportsRange = false
        var etag: String? = null
        var lastModified: String? = null
        var serverLatencyMs = -1L

        runCatching {
            client.newCall(headRequest).execute().use { response ->
                serverLatencyMs = ((System.nanoTime() - headStartNs) / 1_000_000L).coerceAtLeast(1L)
                finalUrl = response.request.url.toString()
                if (response.isSuccessful) {
                    contentDisposition = response.header("Content-Disposition")
                    mimeType = response.header("Content-Type")?.substringBefore(';')?.trim()
                    totalBytes = response.header("Content-Length")?.toLongOrNull() ?: -1L
                    supportsRange = response.header("Accept-Ranges")
                        ?.equals("bytes", ignoreCase = true) == true
                    etag = response.header("ETag")?.trim()?.takeIf { it.isNotEmpty() }
                    lastModified = response.header("Last-Modified")?.trim()?.takeIf { it.isNotEmpty() }
                }
            }
        }

        // Fall back to a 1-byte Range GET if HEAD failed or returned incomplete metadata
        if (totalBytes <= 0L || !supportsRange) {
            val rangeStartNs = System.nanoTime()
            val probeRangeRequest = buildRequest(finalUrl, referer, userAgent, cookie)
                .header("Range", "bytes=0-0")
                .get()
                .build()

            client.newCall(probeRangeRequest).execute().use { response ->
                val rangeLatency = ((System.nanoTime() - rangeStartNs) / 1_000_000L).coerceAtLeast(1L)
                if (serverLatencyMs <= 0L) serverLatencyMs = rangeLatency
                finalUrl = response.request.url.toString()
                if (contentDisposition == null) {
                    contentDisposition = response.header("Content-Disposition")
                }
                if (mimeType == null) {
                    mimeType = response.header("Content-Type")?.substringBefore(';')?.trim()
                }
                if (etag == null) {
                    etag = response.header("ETag")?.trim()?.takeIf { it.isNotEmpty() }
                }
                if (lastModified == null) {
                    lastModified = response.header("Last-Modified")?.trim()?.takeIf { it.isNotEmpty() }
                }
                val contentRange = response.header("Content-Range")
                if (response.code == 206 && contentRange != null) {
                    supportsRange = true
                    val rangeTotal = contentRange.substringAfterLast('/', "").toLongOrNull()
                    if (rangeTotal != null && rangeTotal > 0L) {
                        totalBytes = rangeTotal
                    }
                } else if (response.isSuccessful) {
                    val len = response.header("Content-Length")?.toLongOrNull() ?: -1L
                    if (len > 0L) totalBytes = len
                    if (!supportsRange) {
                        supportsRange = response.header("Accept-Ranges")
                            ?.equals("bytes", ignoreCase = true) == true
                    }
                } else if (!response.isSuccessful) {
                    throw IOException("Server returned HTTP ${response.code}")
                }
            }
        }

        val resolvedName = FileCategoryResolver.resolveFileName(finalUrl, contentDisposition, mimeType)
        val category = FileCategoryResolver.categorize(resolvedName, mimeType)
        ProbeResult(
            finalUrl = finalUrl,
            fileName = resolvedName,
            mimeType = mimeType,
            category = category,
            totalBytes = totalBytes,
            supportsRange = supportsRange,
            etag = etag,
            lastModified = lastModified,
            serverLatencyMs = serverLatencyMs
        )
    }

    fun calculateSegments(
        downloadId: Long,
        totalBytes: Long,
        requestedSegments: Int,
        supportsRange: Boolean
    ): List<SegmentEntity> {
        if (totalBytes <= 0L || !supportsRange || requestedSegments <= 1) {
            val end = if (totalBytes > 0L) totalBytes - 1L else -1L
            return listOf(
                SegmentEntity(
                    downloadId = downloadId,
                    segmentIndex = 0,
                    startByte = 0L,
                    endByte = end,
                    downloadedBytes = 0L,
                    isCompleted = false
                )
            )
        }

        val maxSensible = (totalBytes / MIN_SEGMENT_BYTES).toInt().coerceAtLeast(1)
        val count = requestedSegments.coerceIn(1, maxSensible)
        if (count == 1) {
            return listOf(
                SegmentEntity(
                    downloadId = downloadId,
                    segmentIndex = 0,
                    startByte = 0L,
                    endByte = totalBytes - 1L,
                    downloadedBytes = 0L,
                    isCompleted = false
                )
            )
        }

        val chunkSize = totalBytes / count
        return (0 until count).map { index ->
            val start = index * chunkSize
            val end = if (index == count - 1) totalBytes - 1L else ((index + 1) * chunkSize - 1L)
            SegmentEntity(
                downloadId = downloadId,
                segmentIndex = index,
                startByte = start,
                endByte = end,
                downloadedBytes = 0L,
                isCompleted = false
            )
        }
    }

    suspend fun download(
        url: String,
        partFile: File,
        totalBytes: Long,
        segments: List<SegmentEntity>,
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null,
        ifRange: String? = null,
        allowSingleStreamFallback: Boolean = true,
        onProgress: suspend (EngineProgress) -> Unit
    ): Unit = withContext(Dispatchers.IO) {
        partFile.parentFile?.mkdirs()

        val poolLock = Any()
        val mutableSegments = segments.map { seg ->
            MutableSegment(
                segmentIndex = seg.segmentIndex,
                startByte = seg.startByte,
                endByte = seg.endByte,
                downloadedBytes = seg.downloadedBytes,
                isCompleted = seg.isCompleted
            )
        }.toMutableList()

        val canWorkSteal = segments.size > 1 && totalBytes > 0L
        val trackers = List(segments.size) { idx -> LaneTracker(laneIndex = idx) }

        fun totalDownloaded(): Long = synchronized(poolLock) {
            mutableSegments.sumOf { it.downloadedBytes }
        }

        fun claimInitialOrSteal(laneIdx: Int): Pair<MutableSegment, Boolean>? = synchronized(poolLock) {
            // Prefer own unassigned segment slot first
            val direct = mutableSegments.getOrNull(laneIdx)
            if (direct != null && !direct.isCompleted && direct.assignedLane == -1) {
                direct.assignedLane = laneIdx
                return@synchronized direct to false
            }

            // Pick any other unclaimed incomplete segment
            val unclaimed = mutableSegments.firstOrNull { !it.isCompleted && it.assignedLane == -1 }
            if (unclaimed != null) {
                unclaimed.assignedLane = laneIdx
                return@synchronized unclaimed to false
            }

            if (!canWorkSteal) return@synchronized null

            // Dynamic Tail Work-Stealing (from Ketch & MDM): help the slowest active range!
            val victim = mutableSegments
                .filter { !it.isCompleted && it.endByte >= it.startByte }
                .maxByOrNull { it.remainingBytes() }
                ?: return@synchronized null

            val rem = victim.remainingBytes()
            if (rem < MIN_STEAL_BYTES * 2L) return@synchronized null

            val victimCursor = victim.startByte + victim.downloadedBytes
            val half = rem / 2L
            val newVictimEnd = victimCursor + half - 1L
            val stolenStart = newVictimEnd + 1L
            val stolenEnd = victim.endByte

            if (stolenStart > stolenEnd) return@synchronized null
            victim.endByte = newVictimEnd

            val stolenSeg = MutableSegment(
                segmentIndex = mutableSegments.size,
                startByte = stolenStart,
                endByte = stolenEnd,
                downloadedBytes = 0L,
                isCompleted = false,
                assignedLane = laneIdx
            )
            mutableSegments.add(stolenSeg)
            stolenSeg to true
        }

        try {
            RandomAccessFile(partFile, "rw").use { raf ->
                if (totalBytes > 0L && raf.length() != totalBytes) {
                    raf.setLength(totalBytes)
                }
                val channel = raf.channel

                coroutineScope {
                    var lastEmitTime = System.currentTimeMillis()
                    var lastBytesSnapshot = totalDownloaded()
                    var smoothedSpeed = 0.0

                    val monitorJob = async {
                        while (true) {
                            delay(450L)
                            val now = System.currentTimeMillis()
                            val currentTotal = totalDownloaded()
                            val dtSec = ((now - lastEmitTime).coerceAtLeast(1L)) / 1000.0
                            val instantSpeed = ((currentTotal - lastBytesSnapshot).coerceAtLeast(0L)) / dtSec
                            smoothedSpeed = if (smoothedSpeed <= 0.0) {
                                instantSpeed
                            } else {
                                smoothedSpeed * 0.65 + instantSpeed * 0.35
                            }
                            val speedLong = smoothedSpeed.toLong()
                            val eta = if (totalBytes > 0L && speedLong > 0L) {
                                ((totalBytes - currentTotal).coerceAtLeast(0L)) / speedLong
                            } else {
                                -1L
                            }

                            lastEmitTime = now
                            lastBytesSnapshot = currentTotal

                            val (segSnaps, laneSnaps) = synchronized(poolLock) {
                                val snaps = mutableSegments.map { s ->
                                    SegmentSnapshot(
                                        segmentIndex = s.segmentIndex,
                                        startByte = s.startByte,
                                        endByte = s.endByte,
                                        downloadedBytes = s.downloadedBytes,
                                        isCompleted = s.isCompleted
                                    )
                                }
                                val lSnaps = trackers.map { t ->
                                    val seg = t.currentSegment
                                    val laneInstSpeed = (t.bytesInWindow / dtSec)
                                    t.bytesInWindow = 0L
                                    t.smoothedSpeed = if (t.state == LaneState.DONE || t.state == LaneState.IDLE) {
                                        0.0
                                    } else if (t.smoothedSpeed <= 0.0) {
                                        laneInstSpeed
                                    } else {
                                        t.smoothedSpeed * 0.6 + laneInstSpeed * 0.4
                                    }
                                    ConnectionLaneSnapshot(
                                        laneIndex = t.laneIndex,
                                        startByte = seg?.startByte ?: 0L,
                                        endByte = seg?.endByte ?: -1L,
                                        downloadedBytes = seg?.downloadedBytes ?: 0L,
                                        speedBytesPerSec = t.smoothedSpeed.toLong(),
                                        state = t.state,
                                        errorHint = t.errorHint
                                    )
                                }
                                snaps to lSnaps
                            }

                            onProgress(
                                EngineProgress(
                                    downloadedBytes = currentTotal,
                                    totalBytes = totalBytes,
                                    speedBytesPerSec = speedLong,
                                    etaSeconds = eta,
                                    segments = segSnaps,
                                    lanes = laneSnaps
                                )
                            )
                        }
                    }

                    try {
                        val jobs = trackers.map { tracker ->
                            async {
                                while (true) {
                                    coroutineContext.ensureActive()
                                    val claimed = claimInitialOrSteal(tracker.laneIndex) ?: break
                                    val (seg, isStolen) = claimed
                                    tracker.currentSegment = seg
                                    tracker.errorHint = null
                                    tracker.state = if (isStolen) LaneState.STOLEN_TAIL else LaneState.CONNECTING

                                    downloadSegmentWithRetry(
                                        url = url,
                                        segment = seg,
                                        totalSegmentCount = segments.size,
                                        expectedTotalBytes = totalBytes,
                                        poolLock = poolLock,
                                        tracker = tracker,
                                        referer = referer,
                                        userAgent = userAgent,
                                        cookie = cookie,
                                        ifRange = ifRange,
                                        writeAt = { offset, buffer, length ->
                                            val byteBuffer = ByteBuffer.wrap(buffer, 0, length)
                                            var pos = offset
                                            while (byteBuffer.hasRemaining()) {
                                                pos += channel.write(byteBuffer, pos)
                                            }
                                        }
                                    )
                                }
                                tracker.state = LaneState.DONE
                            }
                        }
                        jobs.awaitAll()
                    } finally {
                        monitorJob.cancel()
                        withContext(NonCancellable) {
                            val (sum, snaps, lSnaps) = synchronized(poolLock) {
                                val sList = mutableSegments.map { s ->
                                    SegmentSnapshot(
                                        segmentIndex = s.segmentIndex,
                                        startByte = s.startByte,
                                        endByte = s.endByte,
                                        downloadedBytes = s.downloadedBytes,
                                        isCompleted = s.isCompleted
                                    )
                                }
                                val lList = trackers.map { t ->
                                    val seg = t.currentSegment
                                    ConnectionLaneSnapshot(
                                        laneIndex = t.laneIndex,
                                        startByte = seg?.startByte ?: 0L,
                                        endByte = seg?.endByte ?: -1L,
                                        downloadedBytes = seg?.downloadedBytes ?: 0L,
                                        speedBytesPerSec = 0L,
                                        state = t.state,
                                        errorHint = t.errorHint
                                    )
                                }
                                Triple(mutableSegments.sumOf { it.downloadedBytes }, sList, lList)
                            }
                            if (sum > 0L) {
                                runCatching {
                                    onProgress(
                                        EngineProgress(
                                            downloadedBytes = sum,
                                            totalBytes = totalBytes,
                                            speedBytesPerSec = 0L,
                                            etaSeconds = -1L,
                                            segments = snaps,
                                            lanes = lListOrEmpty(lSnaps)
                                        )
                                    )
                                }
                            }
                        }
                    }
                }

                channel.force(false)
            }
        } catch (e: RangeNotHonoredException) {
            if (allowSingleStreamFallback && mutableSegments.size > 1) {
                val fallbackSeg = SegmentEntity(
                    downloadId = segments.first().downloadId,
                    segmentIndex = 0,
                    startByte = 0L,
                    endByte = if (totalBytes > 0L) totalBytes - 1L else -1L,
                    downloadedBytes = 0L,
                    isCompleted = false
                )
                download(
                    url = url,
                    partFile = partFile,
                    totalBytes = totalBytes,
                    segments = listOf(fallbackSeg),
                    referer = referer,
                    userAgent = userAgent,
                    cookie = cookie,
                    ifRange = null,
                    allowSingleStreamFallback = false,
                    onProgress = onProgress
                )
                return@withContext
            }
            throw e
        }

        val (finalDownloaded, finalSegSnaps, finalLaneSnaps) = synchronized(poolLock) {
            val allComplete = mutableSegments.all { s ->
                s.isCompleted && (s.endByte < s.startByte || s.remainingBytes() <= 0L)
            }
            val sum = mutableSegments.sumOf { it.downloadedBytes }
            if (totalBytes > 0L && (!allComplete || sum != totalBytes)) {
                throw IOException("Incomplete transfer ($sum / $totalBytes bytes)")
            }
            val snaps = mutableSegments.map { s ->
                SegmentSnapshot(
                    segmentIndex = s.segmentIndex,
                    startByte = s.startByte,
                    endByte = s.endByte,
                    downloadedBytes = s.downloadedBytes,
                    isCompleted = true
                )
            }
            val lSnaps = trackers.map { t ->
                val seg = t.currentSegment
                ConnectionLaneSnapshot(
                    laneIndex = t.laneIndex,
                    startByte = seg?.startByte ?: 0L,
                    endByte = seg?.endByte ?: -1L,
                    downloadedBytes = seg?.downloadedBytes ?: 0L,
                    speedBytesPerSec = 0L,
                    state = LaneState.DONE
                )
            }
            Triple(sum, snaps, lSnaps)
        }

        onProgress(
            EngineProgress(
                downloadedBytes = finalDownloaded,
                totalBytes = totalBytes,
                speedBytesPerSec = 0L,
                etaSeconds = 0L,
                segments = finalSegSnaps,
                lanes = finalLaneSnaps
            )
        )
    }

    private fun lListOrEmpty(list: List<ConnectionLaneSnapshot>): List<ConnectionLaneSnapshot> = list

    private suspend fun downloadSegmentWithRetry(
        url: String,
        segment: MutableSegment,
        totalSegmentCount: Int,
        expectedTotalBytes: Long,
        poolLock: Any,
        tracker: LaneTracker,
        referer: String?,
        userAgent: String?,
        cookie: String?,
        ifRange: String?,
        writeAt: (offset: Long, buffer: ByteArray, length: Int) -> Unit
    ) {
        var attempt = 0

        while (true) {
            coroutineContext.ensureActive()
            val (startOffset, targetEnd) = synchronized(poolLock) {
                if (segment.isCompleted) return
                if (segment.endByte >= segment.startByte && segment.remainingBytes() <= 0L) {
                    segment.isCompleted = true
                    return
                }
                (segment.startByte + segment.downloadedBytes) to segment.endByte
            }

            try {
                if (tracker.state != LaneState.STOLEN_TAIL) {
                    tracker.state = LaneState.CONNECTING
                }

                val sentRangeHeader = targetEnd >= 0L || startOffset > 0L
                val reqBuilder = buildRequest(url, referer, userAgent, cookie).get()
                if (targetEnd >= 0L) {
                    reqBuilder.header("Range", "bytes=$startOffset-$targetEnd")
                } else if (startOffset > 0L) {
                    reqBuilder.header("Range", "bytes=$startOffset-")
                }
                if (sentRangeHeader && !ifRange.isNullOrBlank()) {
                    reqBuilder.header("If-Range", ifRange)
                }

                var receivedThisCall = 0L
                val call = client.newCall(reqBuilder.build())
                val cancelHandle = coroutineContext[Job]?.invokeOnCompletion { cause ->
                    if (cause is CancellationException) {
                        call.cancel()
                    }
                }
                try {
                    call.execute().use { response ->
                        if (!response.isSuccessful) {
                            val retryable = response.code !in NON_RETRYABLE_HTTP_CODES
                            val retryAfterSec = parseRetryAfterSeconds(response.header("Retry-After"))
                            throw HttpStatusException(response.code, retryAfterSec, retryable)
                        }

                        if (sentRangeHeader) {
                            when (response.code) {
                                206 -> {
                                    val parsedRange = parseContentRange(response.header("Content-Range"))
                                        ?: throw RangeValidationException(
                                            "Missing or invalid Content-Range header for $startOffset-$targetEnd"
                                        )
                                    val (respStart, respEnd, respTotal) = parsedRange
                                    if (respStart != startOffset ||
                                        (respEnd != null && (respEnd < startOffset || (targetEnd >= 0L && respEnd > targetEnd))) ||
                                        (respTotal != null && expectedTotalBytes > 0L && respTotal != expectedTotalBytes)
                                    ) {
                                        throw RangeValidationException(
                                            "Mismatched Content-Range: expected $startOffset-$targetEnd/$expectedTotalBytes, got $respStart-$respEnd/$respTotal"
                                        )
                                    }
                                }
                                200 -> {
                                    if (segment.segmentIndex == 0 && totalSegmentCount == 1) {
                                        synchronized(poolLock) {
                                            segment.downloadedBytes = 0L
                                        }
                                    } else {
                                        throw RangeNotHonoredException(
                                            "Server returned HTTP 200 instead of 206 for range $startOffset-$targetEnd"
                                        )
                                    }
                                }
                                else -> {
                                    throw RangeValidationException(
                                        "Unexpected HTTP ${response.code} for byte-range request"
                                    )
                                }
                            }
                        }

                        val body = response.body ?: throw IOException("Empty response body")
                        val stream = body.byteStream()
                        val buffer = ByteArray(BUFFER_SIZE)
                        tracker.state = LaneState.RECEIVING
                        tracker.errorHint = null

                        while (true) {
                            coroutineContext.ensureActive()
                            val read = stream.read(buffer)
                            if (read == -1) break
                            if (read > 0) {
                                val (writePos, plannedWrite) = synchronized(poolLock) {
                                    val rem = if (segment.endByte >= segment.startByte) {
                                        (segment.endByte - (segment.startByte + segment.downloadedBytes) + 1L).coerceAtLeast(0L)
                                    } else {
                                        Long.MAX_VALUE
                                    }
                                    if (rem <= 0L) {
                                        segment.isCompleted = true
                                        return@use
                                    }
                                    (segment.startByte + segment.downloadedBytes) to minOf(read.toLong(), rem).toInt()
                                }

                                if (plannedWrite <= 0) break

                                speedLimiter.acquire(plannedWrite)
                                coroutineContext.ensureActive()

                                // Re-check endByte in case work-stealing shrank this segment while throttled
                                val safeWriteCount = synchronized(poolLock) {
                                    if (segment.endByte < segment.startByte) {
                                        plannedWrite
                                    } else {
                                        val remAfterThrottle = (segment.endByte - writePos + 1L).coerceAtLeast(0L)
                                        minOf(plannedWrite.toLong(), remAfterThrottle).toInt()
                                    }
                                }
                                if (safeWriteCount <= 0) {
                                    synchronized(poolLock) {
                                        if (segment.remainingBytes() <= 0L) segment.isCompleted = true
                                    }
                                    break
                                }

                                writeAt(writePos, buffer, safeWriteCount)

                                synchronized(poolLock) {
                                    segment.downloadedBytes += safeWriteCount
                                    tracker.bytesInWindow += safeWriteCount
                                }
                                receivedThisCall += safeWriteCount
                                attempt = 0
                            }
                        }
                    }
                } finally {
                    cancelHandle?.dispose()
                }

                val finished = synchronized(poolLock) {
                    if (segment.endByte < segment.startByte) {
                        segment.isCompleted = true
                        true
                    } else {
                        val rem = segment.remainingBytes()
                        if (rem <= 0L) {
                            segment.isCompleted = true
                            true
                        } else {
                            false
                        }
                    }
                }
                if (finished) return

                // Short 206 chunk ended cleanly after delivering bytes: immediately continue from updated offset
                if (receivedThisCall > 0L) {
                    continue
                }
                throw IOException("Premature EOF with ${synchronized(poolLock) { segment.remainingBytes() }} bytes remaining")
            } catch (e: IOException) {
                coroutineContext.ensureActive()
                if (e is RangeValidationException || e is RangeNotHonoredException) {
                    tracker.state = LaneState.DONE
                    tracker.errorHint = e.message
                    throw e
                }
                if (e is HttpStatusException && !e.retryable) {
                    tracker.state = LaneState.DONE
                    tracker.errorHint = e.message
                    throw e
                }
                attempt++
                val isRateLimited = e is HttpStatusException && (e.code == 429 || e.code == 503)
                tracker.state = LaneState.RETRYING
                tracker.errorHint = e.message
                if (attempt >= MAX_RETRIES) throw e
                val backoffMs = if (isRateLimited && (e as HttpStatusException).retryAfterSec != null) {
                    e.retryAfterSec!! * 1000L
                } else {
                    minOf(900L * attempt * attempt, 8000L)
                }
                delay(backoffMs)
            }
        }
    }

    private class HttpStatusException(
        val code: Int,
        val retryAfterSec: Long?,
        val retryable: Boolean = true
    ) : IOException("HTTP $code")

    private fun parseContentRange(header: String?): Triple<Long, Long?, Long?>? {
        if (header.isNullOrBlank()) return null
        val match = CONTENT_RANGE_REGEX.find(header.trim()) ?: return null
        val start = match.groupValues[1].toLongOrNull() ?: return null
        val end = match.groupValues[2].toLongOrNull()
        val total = match.groupValues[3].toLongOrNull()
        return Triple(start, end, total)
    }

    private fun parseRetryAfterSeconds(header: String?): Long? {
        val trimmed = header?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        trimmed.toLongOrNull()?.let { return it.coerceIn(1L, 60L) }
        return runCatching {
            val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("GMT")
            }
            val targetMs = fmt.parse(trimmed)?.time ?: return null
            val diffSec = (targetMs - System.currentTimeMillis()) / 1000L
            diffSec.coerceIn(1L, 60L)
        }.getOrNull()
    }

    private fun buildRequest(
        url: String,
        referer: String?,
        userAgent: String?,
        cookie: String?
    ): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("Accept-Encoding", "identity")
            .header("User-Agent", userAgent?.ifBlank { null } ?: DEFAULT_USER_AGENT)
        if (!referer.isNullOrBlank()) builder.header("Referer", referer)
        if (!cookie.isNullOrBlank()) {
            builder.header("Cookie", cookie)
            url.toHttpUrlOrNull()?.let { parsed ->
                builder.tag(
                    OriginSecurityTag::class.java,
                    OriginSecurityTag(parsed.scheme, parsed.host, parsed.port)
                )
            }
        }
        return builder
    }
}
