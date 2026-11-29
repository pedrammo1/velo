package dev.velo.downloader.engine

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import dev.velo.downloader.data.db.FileCategory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object MediaStoreExporter {

    suspend fun exportToDownloads(
        context: Context,
        sourceFile: File,
        fileName: String,
        mimeType: String?,
        category: FileCategory,
        autoCategorize: Boolean,
        baseFolder: String = "Velo",
        customTreeUri: String? = null
    ): String = withContext(Dispatchers.IO) {
        if (!sourceFile.exists()) {
            throw java.io.IOException("Downloaded temporary file missing before export")
        }
        val resolvedMime = mimeType?.substringBefore(';')?.trim()?.ifBlank { null }
            ?: "application/octet-stream"

        if (!customTreeUri.isNullOrBlank()) {
            val safResult = exportToSafTree(
                context = context,
                sourceFile = sourceFile,
                treeUri = Uri.parse(customTreeUri),
                fileName = fileName,
                mimeType = resolvedMime,
                category = category,
                autoCategorize = autoCategorize
            )
            if (!safResult.isNullOrBlank()) {
                return@withContext safResult
            }
            throw java.io.IOException("Unable to write to selected folder or SD card — re-select folder in Settings")
        }

        val subFolder = if (autoCategorize) "$baseFolder/${category.label}" else baseFolder

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, resolvedMime)
                put(
                    MediaStore.Downloads.RELATIVE_PATH,
                    "${Environment.DIRECTORY_DOWNLOADS}/$subFolder"
                )
                put(MediaStore.Downloads.IS_PENDING, 1)
            }

            val resolver = context.contentResolver
            val uri: Uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw java.io.IOException("MediaStore refused file creation in Downloads/$subFolder")

            try {
                resolver.openOutputStream(uri)?.use { out ->
                    FileInputStream(sourceFile).use { input ->
                        input.copyTo(out, bufferSize = 64 * 1024)
                    }
                } ?: throw IllegalStateException("Unable to open MediaStore output stream")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Downloads.IS_PENDING, 0)
                }
                val updated = resolver.update(uri, doneValues, null, null)
                if (updated <= 0) {
                    throw java.io.IOException("Failed to finalize exported MediaStore entry")
                }
                sourceFile.delete()
                uri.toString()
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val downloadsDir = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS
            )
            val targetDir = File(downloadsDir, subFolder).apply { mkdirs() }
            val targetFile = uniqueTargetFile(targetDir, fileName)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(targetFile).use { out ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            }
            sourceFile.delete()
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                targetFile
            ).toString()
        }
    }

    private fun exportToSafTree(
        context: Context,
        sourceFile: File,
        treeUri: Uri,
        fileName: String,
        mimeType: String,
        category: FileCategory,
        autoCategorize: Boolean
    ): String? {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return null
        if (!root.exists() || !root.canWrite()) return null

        val targetDir = if (autoCategorize) {
            root.findFile(category.label)?.takeIf { it.isDirectory }
                ?: root.createDirectory(category.label)
                ?: root
        } else {
            root
        }

        val uniqueName = uniqueDocumentName(targetDir, fileName)
        // Use application/octet-stream when extension is already present so DocumentsProvider doesn't double-append it
        val creationMime = if (uniqueName.contains('.')) "application/octet-stream" else mimeType
        val doc = targetDir.createFile(creationMime, uniqueName) ?: return null

        return try {
            context.contentResolver.openOutputStream(doc.uri)?.use { out ->
                FileInputStream(sourceFile).use { input ->
                    input.copyTo(out, bufferSize = 64 * 1024)
                }
            } ?: throw IllegalStateException("Unable to open SAF output stream")
            sourceFile.delete()
            doc.uri.toString()
        } catch (e: Exception) {
            runCatching { doc.delete() }
            throw e
        }
    }

    private fun uniqueDocumentName(dir: DocumentFile, fileName: String): String {
        if (dir.findFile(fileName) == null) return fileName
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var counter = 1
        var candidate = "$base ($counter)$ext"
        while (dir.findFile(candidate) != null) {
            counter++
            candidate = "$base ($counter)$ext"
        }
        return candidate
    }

    private fun uniqueTargetFile(dir: File, fileName: String): File {
        var candidate = File(dir, fileName)
        if (!candidate.exists()) return candidate
        val dot = fileName.lastIndexOf('.')
        val base = if (dot > 0) fileName.substring(0, dot) else fileName
        val ext = if (dot > 0) fileName.substring(dot) else ""
        var counter = 1
        while (candidate.exists()) {
            candidate = File(dir, "$base ($counter)$ext")
            counter++
        }
        return candidate
    }
}
