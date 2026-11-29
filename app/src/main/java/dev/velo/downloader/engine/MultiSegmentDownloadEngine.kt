package dev.velo.downloader.engine

import dev.velo.downloader.data.db.FileCategory
import dev.velo.downloader.data.db.SegmentEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import kotlin.coroutines.coroutineContext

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
        onProgress: suspend (EngineProgress) -> Unit
    ) = withContext(Dispatchers.IO) {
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
                                    poolLock = poolLock,
                                    tracker = tracker,
                                    referer = referer,
                                    userAgent = userAgent,
                                    cookie = cookie,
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
                }
            }

            channel.force(false)
        }

        val (finalDownloaded, finalSegSnaps, finalLaneSnaps) = synchronized(poolLock) {
            val sum = mutableSegments.sumOf { it.downloadedBytes }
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

    private suspend fun downloadSegmentWithRetry(
        url: String,
        segment: MutableSegment,
        poolLock: Any,
        tracker: LaneTracker,
        referer: String?,
        userAgent: String?,
        cookie: String?,
        writeAt: (offset: Long, buffer: ByteArray, length: Int) -> Unit
    ) {
        var attempt = 0

        while (true) {
            coroutineContext.ensureActive()
            val (startOffset, targetEnd, alreadyDone) = synchronized(poolLock) {
                if (segment.isCompleted) return
                if (segment.endByte >= segment.startByte && segment.remainingBytes() <= 0L) {
                    segment.isCompleted = true
                    return
                }
                Triple(
                    segment.startByte + segment.downloadedBytes,
                    segment.endByte,
                    segment.downloadedBytes
                )
            }

            try {
                if (tracker.state != LaneState.STOLEN_TAIL) {
                    tracker.state = LaneState.CONNECTING
                }

                val reqBuilder = buildRequest(url, referer, userAgent, cookie).get()
                if (targetEnd >= 0L) {
                    reqBuilder.header("Range", "bytes=$startOffset-$targetEnd")
                } else if (startOffset > 0L) {
                    reqBuilder.header("Range", "bytes=$startOffset-")
                }

                client.newCall(reqBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        val retryAfterSec = response.header("Retry-After")?.toLongOrNull()?.coerceIn(1L, 10L)
                        throw HttpStatusException(response.code, retryAfterSec)
                    }

                    // If server ignored Range when resuming from > 0, restart cleanly at 0
                    if (alreadyDone > 0L && response.code == 200 && segment.segmentIndex == 0) {
                        synchronized(poolLock) {
                            segment.downloadedBytes = 0L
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
                            var writePos = 0L
                            var bytesToWrite = 0
                            synchronized(poolLock) {
                                val rem = if (segment.endByte >= segment.startByte) {
                                    (segment.endByte - (segment.startByte + segment.downloadedBytes) + 1L).coerceAtLeast(0L)
                                } else {
                                    Long.MAX_VALUE
                                }
                                if (rem <= 0L) {
                                    segment.isCompleted = true
                                    return@use
                                }
                                bytesToWrite = minOf(read.toLong(), rem).toInt()
                                writePos = segment.startByte + segment.downloadedBytes
                                segment.downloadedBytes += bytesToWrite
                                tracker.bytesInWindow += bytesToWrite
                            }

                            speedLimiter.acquire(bytesToWrite)
                            writeAt(writePos, buffer, bytesToWrite)
                        }
                    }
                }

                synchronized(poolLock) {
                    segment.isCompleted = true
                }
                return
            } catch (e: IOException) {
                coroutineContext.ensureActive()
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

    private class HttpStatusException(val code: Int, val retryAfterSec: Long?) :
        IOException("HTTP $code")

    private fun buildRequest(
        url: String,
        referer: String?,
        userAgent: String?,
        cookie: String?
    ): Request.Builder {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent?.ifBlank { null } ?: DEFAULT_USER_AGENT)
        if (!referer.isNullOrBlank()) builder.header("Referer", referer)
        if (!cookie.isNullOrBlank()) builder.header("Cookie", cookie)
        return builder
    }
}
