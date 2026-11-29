package dev.velo.downloader.engine

import android.app.Activity
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import dev.velo.downloader.data.db.DownloadEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

data class FileChecksums(
    val md5: String,
    val sha256: String
)

object FileActionHelper {
    private val helperScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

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

    fun resolveShareableUri(
        context: Context,
        uriString: String,
        fileName: String,
        copyFallbackToCache: Boolean
    ): Uri? {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        val authority = "${context.packageName}.fileprovider"

        if (uri.scheme.equals("file", ignoreCase = true)) {
            val file = uri.path?.let { File(it) } ?: return null
            if (!file.exists()) return null
            return runCatching { FileProvider.getUriForFile(context, authority, file) }.getOrNull()
        }

        if (uri.authority == authority) {
            return if (isUriAccessible(context, uri)) uri else null
        }

        if (uri.authority == MediaStore.AUTHORITY) {
            val realFile = queryMediaStoreFile(context, uri)
            if (realFile != null && realFile.exists() && realFile.canRead()) {
                val fpUri = runCatching { FileProvider.getUriForFile(context, authority, realFile) }.getOrNull()
                if (fpUri != null) return fpUri
            }
            if (!copyFallbackToCache && isUriAccessible(context, uri)) {
                return uri
            }
        }

        if (!copyFallbackToCache) {
            return if (isUriAccessible(context, uri)) uri else null
        }

        // Copy SAF / inaccessible stream to open_cache so FileProvider gives external apps exact filename + read access
        return copyUriToOpenCache(context, uri, fileName, authority)
    }

    @Suppress("DEPRECATION")
    private fun queryMediaStoreFile(context: Context, uri: Uri): File? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DATA),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val colIdx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                    if (colIdx >= 0) {
                        val path = cursor.getString(colIdx)
                        if (!path.isNullOrBlank()) return@use File(path)
                    }
                }
                null
            }
        }.getOrNull()
    }

    private fun copyUriToOpenCache(
        context: Context,
        sourceUri: Uri,
        fileName: String,
        authority: String
    ): Uri? {
        return runCatching {
            val cacheDir = File(context.cacheDir, "open_cache").apply { mkdirs() }
            val cutoff = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
            cacheDir.listFiles()?.forEach { old ->
                if (old.isFile && old.lastModified() < cutoff) old.delete()
            }
            val safeName = FileCategoryResolver.sanitizeFileName(fileName)
            val dest = File(cacheDir, safeName)
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(dest).use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            } ?: return null
            FileProvider.getUriForFile(context, authority, dest)
        }.getOrNull()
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

        val parsedRaw = runCatching { Uri.parse(uriString) }.getOrNull()
        val resolverMime = parsedRaw?.let { runCatching { context.contentResolver.getType(it) }.getOrNull() }
        val mime = resolveMimeType(fileName, storedMime, resolverMime)
        val isApk = mime == "application/vnd.android.package-archive"

        if (isApk && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            Toast.makeText(
                context,
                "Allow Velo to install apps, then tap Open again",
                Toast.LENGTH_LONG
            ).show()
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(permIntent) }
            return
        }

        helperScope.launch {
            val primaryUri = resolveShareableUri(
                context = context,
                uriString = uriString,
                fileName = fileName,
                copyFallbackToCache = isApk
            )
            if (primaryUri == null) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "File not found on storage", Toast.LENGTH_SHORT).show()
                }
                return@launch
            }

            val launchedPrimary = withContext(Dispatchers.Main) {
                launchViewIntent(context, primaryUri, fileName, mime, forceChooser)
            }
            if (launchedPrimary) return@launch

            val cachedUri = resolveShareableUri(
                context = context,
                uriString = uriString,
                fileName = fileName,
                copyFallbackToCache = true
            )
            if (cachedUri != null && cachedUri != primaryUri) {
                val launchedCached = withContext(Dispatchers.Main) {
                    launchViewIntent(context, cachedUri, fileName, mime, forceChooser)
                }
                if (launchedCached) return@launch
            }

            val fallbackUri = cachedUri ?: primaryUri
            val launchedFallback = withContext(Dispatchers.Main) {
                mime != "*/*" && launchViewIntent(context, fallbackUri, fileName, "*/*", forceChooser = true)
            }
            if (!launchedFallback) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "No app found to open $fileName", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun launchViewIntent(
        context: Context,
        uri: Uri,
        fileName: String,
        mime: String,
        forceChooser: Boolean
    ): Boolean {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            clipData = ClipData.newRawUri(fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        grantPermissionsToMatchingPackages(context, viewIntent, uri)

        val target = if (forceChooser) {
            Intent.createChooser(viewIntent, "Open with").apply {
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            viewIntent
        }
        return runCatching { context.startActivity(target) }.isSuccess
    }

    private fun grantPermissionsToMatchingPackages(context: Context, intent: Intent, uri: Uri) {
        runCatching {
            val matches = context.packageManager.queryIntentActivities(
                intent,
                PackageManager.MATCH_DEFAULT_ONLY
            )
            matches.forEach { info ->
                context.grantUriPermission(
                    info.activityInfo.packageName,
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
        }
    }

    fun shareFiles(context: Context, items: List<DownloadEntity>) {
        val resolved = items.mapNotNull { item ->
            val uriStr = item.outputUri ?: return@mapNotNull null
            val shareUri = resolveShareableUri(
                context = context,
                uriString = uriStr,
                fileName = item.fileName,
                copyFallbackToCache = false
            ) ?: return@mapNotNull null
            item to shareUri
        }

        if (resolved.isEmpty()) {
            Toast.makeText(context, "No shareable files found on storage", Toast.LENGTH_SHORT).show()
            return
        }

        val shareIntent = if (resolved.size == 1) {
            val (item, uri) = resolved.first()
            val resolverMime = runCatching { context.contentResolver.getType(uri) }.getOrNull()
            val mime = resolveMimeType(item.fileName, item.mimeType, resolverMime)
            Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(item.fileName, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } else {
            val uris = ArrayList(resolved.map { it.second })
            val clip = ClipData.newRawUri(resolved.first().first.fileName, uris.first()).apply {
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

        val chooserTitle = if (resolved.size == 1) {
            "Share ${resolved.first().first.fileName}"
        } else {
            "Share ${resolved.size} files"
        }
        val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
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

        val docRenamed = runCatching {
            DocumentFile.fromSingleUri(context, uri)?.renameTo(cleanName) == true
        }.getOrDefault(false)
        if (docRenamed) return@withContext true

        val mediaStoreUpdated = runCatching {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, cleanName)
            }
            context.contentResolver.update(uri, values, null, null) > 0
        }.getOrDefault(false)
        mediaStoreUpdated
    }

    suspend fun computeChecksums(
        context: Context,
        uriString: String?
    ): FileChecksums? = withContext(Dispatchers.IO) {
        if (uriString.isNullOrBlank()) return@withContext null
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
        runCatching {
            val md5Digest = MessageDigest.getInstance("MD5")
            val shaDigest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            context.contentResolver.openInputStream(uri)?.use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    md5Digest.update(buffer, 0, read)
                    shaDigest.update(buffer, 0, read)
                }
            } ?: return@withContext null

            FileChecksums(
                md5 = md5Digest.digest().joinToString("") { "%02x".format(it) },
                sha256 = shaDigest.digest().joinToString("") { "%02x".format(it) }
            )
        }.getOrNull()
    }

    suspend fun computeChecksumsForFile(file: File): FileChecksums? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        runCatching {
            val md5Digest = MessageDigest.getInstance("MD5")
            val shaDigest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            file.inputStream().use { input ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    md5Digest.update(buffer, 0, read)
                    shaDigest.update(buffer, 0, read)
                }
            }
            FileChecksums(
                md5 = md5Digest.digest().joinToString("") { "%02x".format(it) },
                sha256 = shaDigest.digest().joinToString("") { "%02x".format(it) }
            )
        }.getOrNull()
    }
}
