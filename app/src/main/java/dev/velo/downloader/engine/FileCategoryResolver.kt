package dev.velo.downloader.engine

import dev.velo.downloader.data.db.FileCategory
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.Locale

object FileCategoryResolver {
    private val INVALID_FILENAME_CHARS = Regex("[\\\\/:*?\"<>|\\r\\n\\t]+")

    private val VIDEO_EXT = setOf("mp4", "mkv", "webm", "avi", "mov", "flv", "wmv", "m4v", "ts", "3gp")
    private val AUDIO_EXT = setOf("mp3", "m4a", "aac", "flac", "wav", "ogg", "opus", "wma", "alac")
    private val DOC_EXT = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "csv", "epub", "rtf")
    private val ARCHIVE_EXT = setOf("zip", "rar", "7z", "tar", "gz", "bz2", "xz", "iso", "img", "dmg")
    private val APP_EXT = setOf("apk", "apks", "xapk", "aab", "exe", "msi", "deb")
    private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "svg", "heic", "avif")

    fun resolveFileName(
        url: String,
        contentDisposition: String?,
        mimeType: String?
    ): String {
        val fromCd = parseContentDispositionFileName(contentDisposition)
        if (!fromCd.isNullOrBlank()) {
            return sanitizeFileName(fromCd)
        }

        val pathPart = url.substringBefore('?').substringBefore('#')
        val lastSegment = pathPart.substringAfterLast('/', "")
        val decoded = runCatching {
            URLDecoder.decode(lastSegment, StandardCharsets.UTF_8.name())
        }.getOrDefault(lastSegment)

        if (decoded.isNotBlank() && decoded.contains('.')) {
            return sanitizeFileName(decoded)
        }

        val ext = guessExtensionFromMime(mimeType)
        val base = decoded.takeIf { it.isNotBlank() && it.length <= 48 } ?: "velo_download"
        val nameWithExt = if (ext != null && !base.endsWith(".$ext", ignoreCase = true)) {
            "$base.$ext"
        } else {
            base
        }
        return sanitizeFileName(nameWithExt)
    }

    fun parseContentDispositionFileName(header: String?): String? {
        if (header.isNullOrBlank()) return null

        // RFC 5987: filename*=UTF-8''encoded%20name.zip
        val extMatch = Regex("filename\\*\\s*=\\s*([^']*)''([^;]+)", RegexOption.IGNORE_CASE)
            .find(header)
        if (extMatch != null) {
            val charsetName = extMatch.groupValues[1].ifBlank { "UTF-8" }
            val rawValue = extMatch.groupValues[2].trim().trim('"')
            val decoded = runCatching {
                URLDecoder.decode(rawValue, charsetName)
            }.getOrDefault(rawValue)
            if (decoded.isNotBlank()) return decoded
        }

        // Standard: filename="example.zip" or filename=example.zip
        val stdMatch = Regex("filename\\s*=\\s*\"([^\"]+)\"|filename\\s*=\\s*([^;\\s]+)", RegexOption.IGNORE_CASE)
            .find(header)
        val candidate = stdMatch?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }?.trim()
        return candidate?.takeIf { it.isNotBlank() }
    }

    fun sanitizeFileName(raw: String): String {
        val cleaned = raw.trim()
            .replace(INVALID_FILENAME_CHARS, "_")
            .trim('.')
            .ifBlank { "velo_download" }
        val utf8Bytes = cleaned.toByteArray(StandardCharsets.UTF_8)
        if (utf8Bytes.size <= MAX_FILENAME_UTF8_BYTES) return cleaned

        val dot = cleaned.lastIndexOf('.')
        val ext = if (dot > 0 && cleaned.length - dot <= 16) cleaned.substring(dot) else ""
        val extBytes = ext.toByteArray(StandardCharsets.UTF_8).size
        val baseBudget = (MAX_FILENAME_UTF8_BYTES - extBytes).coerceAtLeast(16)
        val basePart = if (ext.isNotEmpty()) cleaned.substring(0, dot) else cleaned

        val truncatedBase = truncateToUtf8Bytes(basePart, baseBudget).trimEnd('.').ifEmpty { "file" }
        return truncatedBase + ext
    }

    private fun truncateToUtf8Bytes(text: String, maxBytes: Int): String {
        if (maxBytes <= 0) return ""
        val sb = StringBuilder(text.length)
        var usedBytes = 0
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            val charCount = Character.charCount(cp)
            val cpBytes = text.substring(i, i + charCount).toByteArray(StandardCharsets.UTF_8).size
            if (usedBytes + cpBytes > maxBytes) break
            sb.appendCodePoint(cp)
            usedBytes += cpBytes
            i += charCount
        }
        return sb.toString()
    }

    private const val MAX_FILENAME_UTF8_BYTES = 220

    fun categorize(fileName: String, mimeType: String?): FileCategory {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return when {
            ext in VIDEO_EXT || mimeType?.startsWith("video/") == true -> FileCategory.VIDEO
            ext in AUDIO_EXT || mimeType?.startsWith("audio/") == true -> FileCategory.AUDIO
            ext in ARCHIVE_EXT -> FileCategory.ARCHIVE
            ext in APP_EXT || mimeType == "application/vnd.android.package-archive" -> FileCategory.APP
            ext in IMAGE_EXT || mimeType?.startsWith("image/") == true -> FileCategory.IMAGE
            ext in DOC_EXT || mimeType?.startsWith("text/") == true || mimeType == "application/pdf" ->
                FileCategory.DOCUMENT
            else -> FileCategory.OTHER
        }
    }

    private fun guessExtensionFromMime(mimeType: String?): String? {
        val clean = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US) ?: return null
        return when (clean) {
            "video/mp4" -> "mp4"
            "video/x-matroska" -> "mkv"
            "video/webm" -> "webm"
            "audio/mpeg" -> "mp3"
            "audio/mp4", "audio/aac" -> "m4a"
            "application/pdf" -> "pdf"
            "application/zip" -> "zip"
            "application/x-rar-compressed", "application/vnd.rar" -> "rar"
            "application/x-7z-compressed" -> "7z"
            "application/vnd.android.package-archive" -> "apk"
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> null
        }
    }
}
