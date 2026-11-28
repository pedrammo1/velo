package dev.velo.downloader.engine

import android.app.Activity
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.documentfile.provider.DocumentFile
import dev.velo.downloader.data.db.DownloadEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

object FileActionHelper {

    private val EXTENSION_MIME_MAP = mapOf(
        "mp4" to "video/mp4",
        "m4v" to "video/mp4",
        "mkv" to "video/x-matroska",
        "webm" to "video/webm",
        "mov" to "video/quicktime",
        "avi" to "video/x-msvideo",
        "3gp" to "video/3gpp",
        "ts" to "video/mp2t",
        "mp3" to "audio/mpeg",
        "m4a" to "audio/mp4",
        "aac" to "audio/aac",
        "flac" to "audio/flac",
        "wav" to "audio/wav",
        "ogg" to "audio/ogg",
        "opus" to "audio/opus",
        "pdf" to "application/pdf",
        "zip" to "application/zip",
        "rar" to "application/vnd.rar",
        "7z" to "application/x-7z-compressed",
        "tar" to "application/x-tar",
        "gz" to "application/gzip",
        "apk" to "application/vnd.android.package-archive",
        "jpg" to "image/jpeg",
        "jpeg" to "image/jpeg",
        "png" to "image/png",
        "webp" to "image/webp",
        "gif" to "image/gif",
        "svg" to "image/svg+xml",
        "txt" to "text/plain",
        "log" to "text/plain",
        "csv" to "text/csv",
        "json" to "application/json",
        "xml" to "application/xml",
        "html" to "text/html",
        "doc" to "application/msword",
        "docx" to "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "xls" to "application/vnd.ms-excel",
        "xlsx" to "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "ppt" to "application/vnd.ms-powerpoint",
        "pptx" to "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "epub" to "application/epub+zip"
    )

    fun resolveMimeType(
        fileName: String,
        storedMime: String?,
        resolverMime: String? = null
    ): String {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        if (ext.isNotEmpty()) {
            EXTENSION_MIME_MAP[ext]?.let { return it }
            val sysMime = runCatching {
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
            }.getOrNull()
            if (!sysMime.isNullOrBlank() && sysMime != "application/octet-stream") {
                return sysMime
            }
        }

        val cleanResolver = resolverMime?.substringBefore(';')?.trim()
        if (!cleanResolver.isNullOrBlank() && cleanResolver != "application/octet-stream") {
            return cleanResolver
        }

        val cleanStored = storedMime?.substringBefore(';')?.trim()
        if (!cleanStored.isNullOrBlank() && cleanStored != "application/octet-stream") {
            return cleanStored
        }

        return "*/*"
    }

    fun isUriAccessible(context: Context, uri: Uri): Boolean {
        return runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { true } ?: false
        }.getOrDefault(false)
    }

    fun openFile(
        context: Context,
        uriString: String?,
        fileName: String,
        storedMime: String?,
        forceChooser: Boolean = false
    ) {
        if (uriString.isNullOrBlank()) {
            Toast.makeText(context, "File location is unavailable", Toast.LENGTH_SHORT).show()
            return
        }
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: run {
            Toast.makeText(context, "Invalid file URI", Toast.LENGTH_SHORT).show()
            return
        }

        if (!isUriAccessible(context, uri)) {
            Toast.makeText(context, "File not found on storage", Toast.LENGTH_SHORT).show()
            return
        }

        val resolverMime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
        val mime = resolveMimeType(fileName, storedMime, resolverMime)

        fun buildViewIntent(type: String): Intent {
            return Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, type)
                clipData = ClipData.newRawUri(fileName, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
        }

        fun buildChooser(inner: Intent): Intent {
            return Intent.createChooser(inner, "Open with").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
        }

        val primaryIntent = buildViewIntent(mime)
        if (forceChooser) {
            val started = runCatching { context.startActivity(buildChooser(primaryIntent)) }.isSuccess
            if (!started) {
                val fallback = runCatching { context.startActivity(buildChooser(buildViewIntent("*/*"))) }.isSuccess
                if (!fallback) {
                    Toast.makeText(context, "No app found to open this file", Toast.LENGTH_SHORT).show()
                }
            }
            return
        }

        val directStarted = runCatching { context.startActivity(primaryIntent) }.isSuccess
        if (directStarted) return

        val chooserStarted = runCatching {
            context.startActivity(buildChooser(buildViewIntent("*/*")))
        }.isSuccess
        if (!chooserStarted) {
            Toast.makeText(context, "No app found to open this file", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareFiles(context: Context, items: List<DownloadEntity>) {
        val accessible = items.mapNotNull { item ->
            val uriStr = item.outputUri ?: return@mapNotNull null
            val uri = runCatching { Uri.parse(uriStr) }.getOrNull() ?: return@mapNotNull null
            if (isUriAccessible(context, uri)) item to uri else null
        }

        if (accessible.isEmpty()) {
            Toast.makeText(context, "No shareable files found on storage", Toast.LENGTH_SHORT).show()
            return
        }

        val shareIntent = if (accessible.size == 1) {
            val (item, uri) = accessible.first()
            val resolverMime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            val mime = resolveMimeType(item.fileName, item.mimeType, resolverMime)
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(item.fileName, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            val uris = ArrayList(accessible.map { it.second })
            val clip = ClipData.newRawUri(accessible.first().first.fileName, uris.first()).apply {
                uris.drop(1).forEach { extraUri ->
                    addItem(ClipData.Item(extraUri))
                }
            }
            Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                type = "*/*"
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                clipData = clip
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }

        val chooserTitle = if (accessible.size == 1) {
            "Share ${accessible.first().first.fileName}"
        } else {
            "Share ${accessible.size} files"
        }
        val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        runCatching { context.startActivity(chooser) }.onFailure {
            Toast.makeText(context, "Unable to open share sheet", Toast.LENGTH_SHORT).show()
        }
    }

    suspend fun renameFile(
        context: Context,
        uriString: String?,
        newFileName: String
    ): Boolean = withContext(Dispatchers.IO) {
        val cleanName = FileCategoryResolver.sanitizeFileName(newFileName)
        if (uriString.isNullOrBlank() || cleanName.isBlank()) return@withContext false
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext false

        // 1. Try SAF DocumentFile rename
        val docRenamed = runCatching {
            DocumentFile.fromSingleUri(context, uri)?.renameTo(cleanName) == true
        }.getOrDefault(false)
        if (docRenamed) return@withContext true

        // 2. Try MediaStore DISPLAY_NAME update
        val mediaStoreUpdated = runCatching {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, cleanName)
            }
            context.contentResolver.update(uri, values, null, null) > 0
        }.getOrDefault(false)
        mediaStoreUpdated
    }
}
