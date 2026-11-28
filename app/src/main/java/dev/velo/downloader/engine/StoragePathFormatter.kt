package dev.velo.downloader.engine

import android.net.Uri
import android.provider.DocumentsContract

object StoragePathFormatter {

    fun formatTreeUri(uri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
        return formatTreeDocumentId(docId)
    }

    fun formatTreeDocumentId(docId: String?): String {
        if (docId.isNullOrBlank()) return "Custom Folder"
        val volume = docId.substringBefore(':', "")
        val relPath = docId.substringAfter(':', "").trim('/')

        val rootLabel = when {
            volume.equals("primary", ignoreCase = true) -> "Internal Storage"
            volume.equals("home", ignoreCase = true) -> "Documents"
            volume.isNotBlank() -> "SD Card"
            else -> "Storage"
        }

        if (relPath.isEmpty()) return rootLabel
        val formattedSegments = relPath.split('/').filter { it.isNotBlank() }.joinToString(" / ")
        return "$rootLabel / $formattedSegments"
    }
}
