package dev.velo.downloader.engine

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import java.io.File

data class StorageVolumeInfo(
    val isPrimary: Boolean,
    val description: String,
    val uuid: String?,
    val freeBytes: Long,
    val totalBytes: Long,
    val volume: StorageVolume
)

object StorageVolumeHelper {

    fun getAvailableVolumes(context: Context): List<StorageVolumeInfo> {
        val sm = context.getSystemService(Context.STORAGE_SERVICE) as? StorageManager
            ?: return emptyList()

        val extFilesDirs = context.getExternalFilesDirs(null)
        val mountedVolumes = sm.storageVolumes.filter { it.state == Environment.MEDIA_MOUNTED }

        return mountedVolumes.mapIndexed { index, vol ->
            val dir = resolveStatsDirectory(vol, extFilesDirs.getOrNull(index))
            val (free, total) = if (dir != null && dir.exists()) {
                runCatching {
                    val stat = StatFs(dir.absolutePath)
                    stat.availableBytes to stat.totalBytes
                }.getOrDefault(0L to 0L)
            } else {
                0L to 0L
            }

            val label = when {
                vol.isPrimary -> "Internal Storage"
                else -> vol.getDescription(context)?.takeIf { it.isNotBlank() } ?: "SD Card"
            }

            StorageVolumeInfo(
                isPrimary = vol.isPrimary,
                description = label,
                uuid = vol.uuid,
                freeBytes = free,
                totalBytes = total,
                volume = vol
            )
        }
    }

    fun createFolderPickerIntentForVolume(volume: StorageVolumeInfo?): Intent {
        return if (volume != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            volume.volume.createOpenDocumentTreeIntent()
        } else {
            Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        }
    }

    private fun resolveStatsDirectory(volume: StorageVolume, fallbackAppDir: File?): File? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            volume.directory?.let { return it }
        }
        if (volume.isPrimary) {
            return Environment.getDataDirectory()
        }
        return fallbackAppDir
    }
}
