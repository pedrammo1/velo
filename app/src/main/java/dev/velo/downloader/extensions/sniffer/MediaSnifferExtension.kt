package dev.velo.downloader.extensions.sniffer

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class SniffedMediaType(val badge: String) {
    VIDEO("Video"),
    STREAM("Stream"),
    AUDIO("Audio"),
    ARCHIVE("Archive"),
    DOCUMENT("Doc"),
    APP("APK")
}

data class SniffedMedia(
    val url: String,
    val fileName: String,
    val type: SniffedMediaType,
    val referer: String?,
    val userAgent: String?,
    val capturedAtMillis: Long = System.currentTimeMillis()
)

class MediaSnifferExtension {
    private val _captured = MutableStateFlow<List<SniffedMedia>>(emptyList())
    val captured: StateFlow<List<SniffedMedia>> = _captured.asStateFlow()

    companion object {
        private val EXT_TO_TYPE = mapOf(
            "mp4" to SniffedMediaType.VIDEO,
            "webm" to SniffedMediaType.VIDEO,
            "mkv" to SniffedMediaType.VIDEO,
            "mov" to SniffedMediaType.VIDEO,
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

        val cleanPath = lower.substringBefore('?').substringBefore('#')
        val ext = cleanPath.substringAfterLast('.', "")
        val type = EXT_TO_TYPE[ext] ?: return

        val rawName = url.substringBefore('?').substringBefore('#')
            .substringAfterLast('/', "media.$ext")
            .ifBlank { "media.$ext" }

        val current = _captured.value
        if (current.any { it.url == url }) return

        val entry = SniffedMedia(
            url = url,
            fileName = rawName,
            type = type,
            referer = referer,
            userAgent = userAgent
        )
        _captured.value = (listOf(entry) + current).take(40)
    }

    fun clear() {
        _captured.value = emptyList()
    }
}
