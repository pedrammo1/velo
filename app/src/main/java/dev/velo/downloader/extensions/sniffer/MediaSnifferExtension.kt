package dev.velo.downloader.extensions.sniffer

import dev.velo.downloader.engine.FileCategoryResolver
import dev.velo.downloader.extensions.adblock.AdBlockEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.TimeUnit

enum class SniffedMediaType(val badge: String, val sortPriority: Int) {
    VIDEO("Video", 5),
    STREAM("Stream", 4),
    AUDIO("Audio", 3),
    ARCHIVE("Archive", 2),
    APP("APK", 2),
    DOCUMENT("Doc", 1)
}

data class SniffedMedia(
    val url: String,
    val fileName: String,
    val displayTitle: String,
    val formatLabel: String,
    val qualityLabel: String?,
    val host: String,
    val type: SniffedMediaType,
    val sizeBytes: Long = -1L,
    val isProbingSize: Boolean = false,
    val referer: String?,
    val userAgent: String?,
    val capturedAtMillis: Long = System.currentTimeMillis()
)

class MediaSnifferExtension(
    private val okHttpClient: OkHttpClient? = null,
    private val adBlockCheck: ((String, String?) -> Boolean)? = null
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val probeClient: OkHttpClient? by lazy {
        okHttpClient?.newBuilder()
            ?.connectTimeout(4, TimeUnit.SECONDS)
            ?.readTimeout(4, TimeUnit.SECONDS)
            ?.followRedirects(true)
            ?.build()
    }

    private val _captured = MutableStateFlow<List<SniffedMedia>>(emptyList())
    val captured: StateFlow<List<SniffedMedia>> = _captured.asStateFlow()

    companion object {
        private const val MIN_VIDEO_AD_FILTER_BYTES = 180L * 1024L

        private val EXT_TO_TYPE = mapOf(
            "mp4" to SniffedMediaType.VIDEO,
            "m4v" to SniffedMediaType.VIDEO,
            "webm" to SniffedMediaType.VIDEO,
            "mkv" to SniffedMediaType.VIDEO,
            "mov" to SniffedMediaType.VIDEO,
            "avi" to SniffedMediaType.VIDEO,
            "m3u8" to SniffedMediaType.STREAM,
            "mpd" to SniffedMediaType.STREAM,
            "mp3" to SniffedMediaType.AUDIO,
            "m4a" to SniffedMediaType.AUDIO,
            "flac" to SniffedMediaType.AUDIO,
            "ogg" to SniffedMediaType.AUDIO,
            "zip" to SniffedMediaType.ARCHIVE,
            "rar" to SniffedMediaType.ARCHIVE,
            "7z" to SniffedMediaType.ARCHIVE,
            "pdf" to SniffedMediaType.DOCUMENT,
            "apk" to SniffedMediaType.APP
        )

        private val AD_JUNK_PATH_HINTS = listOf(
            "/ads/",
            "/ad/",
            "/adserver",
            "/vast",
            "/vpaid",
            "preroll",
            "midroll",
            "postroll",
            "doubleclick",
            "googlesyndication",
            "popunder",
            "popads",
            "banner",
            "yektanet",
            "tapsell",
            "sabavision",
            "analytics",
            "telemetry",
            "tracker",
            "beacon",
            "pixel"
        )

        private val QUALITY_PATTERNS: List<Pair<Regex, String>> = listOf(
            Regex("""(?i)(?:^|[^0-9])(2160p|4k|uhd)(?:$|[^a-z0-9])""") to "4K 2160p",
            Regex("""(?i)(?:^|[^0-9])(1440p|2k|qhd)(?:$|[^a-z0-9])""") to "1440p QHD",
            Regex("""(?i)(?:^|[^0-9])(1080p|fullhd|fhd)(?:$|[^a-z0-9])""") to "1080p HD",
            Regex("""(?i)(?:^|[^0-9])(720p)(?:$|[^a-z0-9])""") to "720p HD",
            Regex("""(?i)(?:^|[^0-9])(540p)(?:$|[^a-z0-9])""") to "540p",
            Regex("""(?i)(?:^|[^0-9])(480p)(?:$|[^a-z0-9])""") to "480p SD",
            Regex("""(?i)(?:^|[^0-9])(360p)(?:$|[^a-z0-9])""") to "360p",
            Regex("""(?i)(?:^|[^0-9])(240p)(?:$|[^a-z0-9])""") to "240p",
            Regex("""(?i)(?:^|[^a-z0-9])(320k|320kbps)(?:$|[^a-z0-9])""") to "320 kbps",
            Regex("""(?i)(?:^|[^a-z0-9])(256k|256kbps)(?:$|[^a-z0-9])""") to "256 kbps",
            Regex("""(?i)(?:^|[^a-z0-9])(192k|192kbps)(?:$|[^a-z0-9])""") to "192 kbps",
            Regex("""(?i)(?:^|[^a-z0-9])(128k|128kbps)(?:$|[^a-z0-9])""") to "128 kbps"
        )

        fun detectQualityLabel(url: String, fileName: String, ext: String): String? {
            val combined = "$fileName $url"
            for ((regex, label) in QUALITY_PATTERNS) {
                if (regex.containsMatchIn(combined)) return label
            }
            return when (ext.lowercase(Locale.US)) {
                "m3u8" -> "HLS Stream"
                "mpd" -> "DASH Stream"
                else -> null
            }
        }

        fun isLikelyAdOrJunkMedia(url: String): Boolean {
            val lower = url.lowercase(Locale.US)
            return AD_JUNK_PATH_HINTS.any { lower.contains(it) }
        }

        fun buildCleanDisplayTitle(rawName: String): String {
            val decoded = runCatching {
                URLDecoder.decode(rawName, StandardCharsets.UTF_8.name())
            }.getOrDefault(rawName)
            val base = decoded.substringBeforeLast('.')
                .replace('.', ' ')
                .replace('_', ' ')
                .replace('-', ' ')
                .replace(Regex("""\s+"""), " ")
                .trim()
            return if (base.length >= 2) base else decoded
        }

        fun qualityRank(label: String?): Int = when {
            label == null -> 0
            label.contains("2160") || label.contains("4K") -> 80
            label.contains("1440") -> 70
            label.contains("1080") -> 60
            label.contains("720") -> 50
            label.contains("540") -> 40
            label.contains("480") -> 35
            label.contains("360") -> 25
            label.contains("240") -> 15
            label.contains("HLS") || label.contains("DASH") -> 30
            else -> 10
        }
    }

    fun inspectRequest(
        url: String,
        referer: String?,
        userAgent: String?,
        enabled: Boolean
    ) {
        if (!enabled) return
        val lower = url.lowercase(Locale.US)
        if (!lower.startsWith("http://") && !lower.startsWith("https://")) return

        val pageHost = referer?.let { AdBlockEngine.extractHost(it) }
        if (adBlockCheck?.invoke(url, pageHost) == true) return
        if (isLikelyAdOrJunkMedia(url)) return

        val cleanPath = lower.substringBefore('?').substringBefore('#')
        val ext = cleanPath.substringAfterLast('.', "")
        val type = EXT_TO_TYPE[ext] ?: return

        // Skip individual HLS/DASH tiny segment chunks (.ts, .m4s already excluded; also skip segment m3u8 chunks if duplicated)
        val rawName = runCatching {
            URLDecoder.decode(
                url.substringBefore('?').substringBefore('#').substringAfterLast('/', "media.$ext"),
                StandardCharsets.UTF_8.name()
            )
        }.getOrDefault("media.$ext").ifBlank { "media.$ext" }

        val current = _captured.value
        if (current.any { it.url == url }) return

        val host = runCatching { URI(url).host?.removePrefix("www.").orEmpty() }.getOrDefault("")
        val quality = detectQualityLabel(url, rawName, ext)
        val formatLabel = ext.uppercase(Locale.US)
        val canProbeSize = type != SniffedMediaType.STREAM && probeClient != null

        val entry = SniffedMedia(
            url = url,
            fileName = FileCategoryResolver.sanitizeFileName(rawName),
            displayTitle = buildCleanDisplayTitle(rawName),
            formatLabel = formatLabel,
            qualityLabel = quality,
            host = host,
            type = type,
            sizeBytes = -1L,
            isProbingSize = canProbeSize,
            referer = referer,
            userAgent = userAgent
        )

        updateCapturedList(listOf(entry) + current)

        if (canProbeSize) {
            scope.launch {
                probeMediaMetadata(entry)
            }
        }
    }

    private fun probeMediaMetadata(entry: SniffedMedia) {
        val client = probeClient ?: return
        var probedSize = -1L
        var probedFileName = entry.fileName
        var shouldDiscardAsTinyAd = false

        runCatching {
            val reqBuilder = Request.Builder().url(entry.url).head()
            if (!entry.referer.isNullOrBlank()) reqBuilder.header("Referer", entry.referer)
            if (!entry.userAgent.isNullOrBlank()) reqBuilder.header("User-Agent", entry.userAgent)
            client.newCall(reqBuilder.build()).execute().use { res ->
                if (res.isSuccessful) {
                    val contentLength = res.header("Content-Length")?.toLongOrNull() ?: -1L
                    val contentDisp = res.header("Content-Disposition")
                    val contentType = res.header("Content-Type")
                    if (contentLength > 0L) {
                        probedSize = contentLength
                        if (entry.type == SniffedMediaType.VIDEO && contentLength < MIN_VIDEO_AD_FILTER_BYTES) {
                            shouldDiscardAsTinyAd = true
                        }
                    }
                    if (!contentDisp.isNullOrBlank()) {
                        probedFileName = FileCategoryResolver.resolveFileName(entry.url, contentDisp, contentType)
                    }
                }
            }
        }

        val current = _captured.value
        if (shouldDiscardAsTinyAd) {
            _captured.value = current.filterNot { it.url == entry.url }
            return
        }

        val updated = current.map { item ->
            if (item.url == entry.url) {
                val updatedQuality = item.qualityLabel
                    ?: detectQualityLabel(item.url, probedFileName, item.formatLabel)
                item.copy(
                    fileName = probedFileName,
                    displayTitle = buildCleanDisplayTitle(probedFileName),
                    qualityLabel = updatedQuality,
                    sizeBytes = probedSize,
                    isProbingSize = false
                )
            } else {
                item
            }
        }
        updateCapturedList(updated)
    }

    private fun updateCapturedList(list: List<SniffedMedia>) {
        _captured.value = list
            .sortedWith(
                compareByDescending<SniffedMedia> { it.type.sortPriority }
                    .thenByDescending { it.sizeBytes > 0L }
                    .thenByDescending { qualityRank(it.qualityLabel) }
                    .thenByDescending { it.sizeBytes }
                    .thenByDescending { it.capturedAtMillis }
            )
            .take(40)
    }

    fun clear() {
        _captured.value = emptyList()
    }
}
