package dev.velo.downloader.ui.common

import java.util.Locale

object Formatters {
    private val URL_REGEX = Regex("https?://[^\\s\"'<>]+", RegexOption.IGNORE_CASE)

    fun extractFirstHttpUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        return URL_REGEX.find(text)?.value?.trimEnd('.', ',', ';', ')', ']')
    }

    fun extractAllHttpUrls(text: String?): List<String> {
        if (text.isNullOrBlank()) return emptyList()
        val seen = LinkedHashSet<String>()
        URL_REGEX.findAll(text).forEach { match ->
            val cleaned = match.value.trimEnd('.', ',', ';', ')', ']')
            if (cleaned.isNotBlank()) seen.add(cleaned)
        }
        return seen.toList()
    }

    private val DOWNLOADABLE_EXTENSIONS = listOf(
        ".zip", ".rar", ".7z", ".apk", ".mp4", ".mkv",
        ".mp3", ".pdf", ".iso", ".bin", ".tar", ".gz"
    )

    /**
     * True when the URL path points at a downloadable file (ignoring any
     * query string or fragment), mirroring the VIEW intent-filter in the
     * manifest. Such links open the add-download sheet; every other link
     * opens in the built-in browser, like a regular browser app.
     */
    fun isDownloadableFileUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val path = url.substringBefore('?').substringBefore('#').lowercase(Locale.US)
        return DOWNLOADABLE_EXTENSIONS.any { path.endsWith(it) }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes < 0L) return "Unknown"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatSpeed(bytesPerSec: Long): String {
        if (bytesPerSec <= 0L) return "0 KB/s"
        return "${formatBytes(bytesPerSec)}/s"
    }

    fun formatEta(seconds: Long): String {
        if (seconds < 0L) return "--"
        if (seconds < 60L) return "${seconds}s"
        val mins = seconds / 60L
        val remSec = seconds % 60L
        if (mins < 60L) return "${mins}m ${remSec}s"
        val hours = mins / 60L
        val remMin = mins % 60L
        return "${hours}h ${remMin}m"
    }

    fun formatDuration(seconds: Long): String {
        if (seconds <= 0L) return ""
        val h = seconds / 3600L
        val m = (seconds % 3600L) / 60L
        val s = seconds % 60L
        return if (h > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%d:%02d", m, s)
        }
    }
}
