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
import java.util.concurrent.atomic.AtomicLongArray
import kotlin.coroutines.coroutineContext

data class ProbeResult(
    val finalUrl: String,
    val fileName: String,
    val mimeType: String?,
    val category: FileCategory,
    val totalBytes: Long,
    val supportsRange: Boolean
)

data class SegmentSnapshot(
    val segmentIndex: Int,
    val downloadedBytes: Long,
    val isCompleted: Boolean
)

data class EngineProgress(
    val downloadedBytes: Long,
    val totalBytes: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long,
    val segments: List<SegmentSnapshot>
)

class MultiSegmentDownloadEngine(
    private val client: OkHttpClient,
    private val speedLimiter: SpeedLimiter = SpeedLimiter()
) {
    companion object {
        const val MIN_SEGMENT_BYTES = 256L * 1024L
        private const val BUFFER_SIZE = 32 * 1024
        private const val MAX_RETRIES = 5
        private const val DEFAULT_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.0.0 Mobile Safari/537.36"
    }

    suspend fun probe(
        url: String,
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null
    ): ProbeResult = withContext(Dispatchers.IO) {
        val headRequest = buildRequest(url, referer, userAgent, cookie)
            .head()
            .build()

        var finalUrl = url
        var contentDisposition: String? = null
        var mimeType: String? = null
        var totalBytes = -1L
        var supportsRange = false

        runCatching {
            client.newCall(headRequest).execute().use { response ->
                finalUrl = response.request.url.toString()
                if (response.isSuccessful) {
                    contentDisposition = response.header("Content-Disposition")
                    mimeType = response.header("Content-Type")?.substringBefore(';')?.trim()
                    totalBytes = response.header("Content-Length")?.toLongOrNull() ?: -1L
                    supportsRange = response.header("Accept-Ranges")
                        ?.equals("bytes", ignoreCase = true) == true
                }
            }
        }

        // Fall back to a 1-byte Range GET if HEAD failed or returned incomplete metadata
        if (totalBytes <= 0L || !supportsRange) {
            val probeRangeRequest = buildRequest(finalUrl, referer, userAgent, cookie)
                .header("Range", "bytes=0-0")
                .get()
                .build()

            client.newCall(probeRangeRequest).execute().use { response ->
                finalUrl = response.request.url.toString()
                if (contentDisposition == null) {
                    contentDisposition = response.header("Content-Disposition")
                }
                if (mimeType == null) {
                    mimeType = response.header("Content-Type")?.substringBefore(';')?.trim()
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
            supportsRange = supportsRange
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

        val progressArray = AtomicLongArray(segments.size)
        val completedFlags = BooleanArray(segments.size)
        segments.forEachIndexed { idx, seg ->
            progressArray.set(idx, seg.downloadedBytes)
            completedFlags[idx] = seg.isCompleted
        }

        RandomAccessFile(partFile, "rw").use { raf ->
            if (totalBytes > 0L && raf.length() != totalBytes) {
                raf.setLength(totalBytes)
            }
            val channel = raf.channel

            coroutineScope {
                var lastEmitTime = System.currentTimeMillis()
                var lastBytesSnapshot = sumArray(progressArray)
                var smoothedSpeed = 0.0

                val monitorJob = async {
                    while (true) {
                        delay(450L)
                        val now = System.currentTimeMillis()
                        val currentTotal = sumArray(progressArray)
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

                        val snapshots = segments.mapIndexed { idx, seg ->
                            SegmentSnapshot(
                                segmentIndex = seg.segmentIndex,
                                downloadedBytes = progressArray.get(idx),
                                isCompleted = completedFlags[idx]
                            )
                        }
                        onProgress(
                            EngineProgress(
                                downloadedBytes = currentTotal,
                                totalBytes = totalBytes,
                                speedBytesPerSec = speedLong,
                                etaSeconds = eta,
                                segments = snapshots
                            )
                        )
                    }
                }

                try {
                    val jobs = segments.mapIndexed { idx, segment ->
                        async {
                            if (segment.isCompleted) return@async
                            downloadSegmentWithRetry(
                                url = url,
                                segment = segment,
                                initialDownloaded = segment.downloadedBytes,
                                referer = referer,
                                userAgent = userAgent,
                                cookie = cookie,
                                onBytesWritten = { totalSegBytes ->
                                    progressArray.set(idx, totalSegBytes)
                                },
                                onSegmentComplete = {
                                    completedFlags[idx] = true
                                },
                                writeAt = { offset, buffer, length ->
                                    val byteBuffer = ByteBuffer.wrap(buffer, 0, length)
                                    var pos = offset
                                    while (byteBuffer.hasRemaining()) {
                                        pos += channel.write(byteBuffer, pos)
                                    }
                                }
                            )
                        }
                    }
                    jobs.awaitAll()
                } finally {
                    monitorJob.cancel()
                }
            }

            channel.force(false)
        }

        val finalDownloaded = sumArray(progressArray)
        val finalSnapshots = segments.mapIndexed { idx, seg ->
            SegmentSnapshot(
                segmentIndex = seg.segmentIndex,
                downloadedBytes = progressArray.get(idx),
                isCompleted = true
            )
        }
        onProgress(
            EngineProgress(
                downloadedBytes = finalDownloaded,
                totalBytes = totalBytes,
                speedBytesPerSec = 0L,
                etaSeconds = 0L,
                segments = finalSnapshots
            )
        )
    }

    private suspend fun downloadSegmentWithRetry(
        url: String,
        segment: SegmentEntity,
        initialDownloaded: Long,
        referer: String?,
        userAgent: String?,
        cookie: String?,
        onBytesWritten: (Long) -> Unit,
        onSegmentComplete: () -> Unit,
        writeAt: (offset: Long, buffer: ByteArray, length: Int) -> Unit
    ) {
        var downloaded = initialDownloaded
        var attempt = 0

        while (true) {
            coroutineContext.ensureActive()
            val expectedLen = segment.totalLength
            if (expectedLen > 0L && downloaded >= expectedLen) {
                onSegmentComplete()
                return
            }

            try {
                val reqBuilder = buildRequest(url, referer, userAgent, cookie).get()
                val startOffset = segment.startByte + downloaded
                if (segment.endByte >= 0L) {
                    reqBuilder.header("Range", "bytes=$startOffset-${segment.endByte}")
                } else if (startOffset > 0L) {
                    reqBuilder.header("Range", "bytes=$startOffset-")
                }

                client.newCall(reqBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IOException("HTTP ${response.code} on segment ${segment.segmentIndex}")
                    }
                    // If server ignored Range when resuming from > 0, restart cleanly at 0
                    if (startOffset > 0L && response.code == 200 && segment.segmentIndex == 0) {
                        downloaded = 0L
                        onBytesWritten(0L)
                    }

                    val body = response.body ?: throw IOException("Empty response body")
                    val stream = body.byteStream()
                    val buffer = ByteArray(BUFFER_SIZE)
                    var writePos = segment.startByte + downloaded

                    while (true) {
                        coroutineContext.ensureActive()
                        val read = stream.read(buffer)
                        if (read == -1) break
                        if (read > 0) {
                            speedLimiter.acquire(read)
                            writeAt(writePos, buffer, read)
                            writePos += read
                            downloaded += read
                            onBytesWritten(downloaded)
                        }
                    }
                }
                onSegmentComplete()
                return
            } catch (e: IOException) {
                coroutineContext.ensureActive()
                attempt++
                if (attempt >= MAX_RETRIES) throw e
                delay(minOf(1000L * attempt * attempt, 8000L))
            }
        }
    }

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

    private fun sumArray(arr: AtomicLongArray): Long {
        var total = 0L
        for (i in 0 until arr.length()) {
            total += arr.get(i)
        }
        return total
    }
}
