package dev.velo.downloader.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

enum class DownloadStatus {
    QUEUED,
    CONNECTING,
    DOWNLOADING,
    PAUSED,
    MERGING,
    COMPLETED,
    FAILED,
    CANCELED,
    SCHEDULED
}

enum class FileCategory(val label: String) {
    VIDEO("Videos"),
    AUDIO("Audio"),
    DOCUMENT("Docs"),
    ARCHIVE("Archives"),
    APP("Apps"),
    IMAGE("Images"),
    OTHER("Other")
}

enum class DownloadEngineType {
    MULTI_SEGMENT,
    YT_DLP
}

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val url: String,
    val fileName: String,
    val mimeType: String? = null,
    val category: FileCategory = FileCategory.OTHER,
    val engineType: DownloadEngineType = DownloadEngineType.MULTI_SEGMENT,
    val ytDlpFormat: String? = null,
    val totalBytes: Long = -1L,
    val downloadedBytes: Long = 0L,
    val speedBytesPerSec: Long = 0L,
    val etaSeconds: Long = -1L,
    val segmentCount: Int = 8,
    val supportsRange: Boolean = false,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val errorMessage: String? = null,
    val referer: String? = null,
    val userAgent: String? = null,
    val cookie: String? = null,
    val partFilePath: String = "",
    val outputUri: String? = null,
    val targetTreeUri: String? = null,
    val thumbnailUrl: String? = null,
    val scheduledAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val completedAtMillis: Long? = null,
    val etag: String? = null,
    val lastModified: String? = null,
    val serverLatencyMs: Long = -1L,
    val expectedChecksum: String? = null,
    val priority: Int = 1
) {
    val progressFraction: Float
        get() = when {
            status == DownloadStatus.COMPLETED -> 1f
            totalBytes > 0L -> (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val isActive: Boolean
        get() = status == DownloadStatus.CONNECTING ||
            status == DownloadStatus.DOWNLOADING ||
            status == DownloadStatus.MERGING
}

@Entity(
    tableName = "segments",
    foreignKeys = [
        ForeignKey(
            entity = DownloadEntity::class,
            parentColumns = ["id"],
            childColumns = ["downloadId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("downloadId")]
)
data class SegmentEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val downloadId: Long,
    val segmentIndex: Int,
    val startByte: Long,
    val endByte: Long,
    val downloadedBytes: Long = 0L,
    val isCompleted: Boolean = false
) {
    val totalLength: Long
        get() = if (endByte >= startByte) (endByte - startByte + 1L) else 0L

    val progressFraction: Float
        get() {
            if (isCompleted) return 1f
            val len = totalLength
            return if (len > 0L) (downloadedBytes.toFloat() / len.toFloat()).coerceIn(0f, 1f) else 0f
        }
}

@Entity(tableName = "extensions")
data class ExtensionEntity(
    @PrimaryKey
    val id: String,
    val enabled: Boolean,
    val installedVersion: String? = null,
    val channel: String = "STABLE",
    val autoUpdate: Boolean = true,
    val lastUpdatedMillis: Long = 0L,
    val ruleCount: Int = 0
)

data class DownloadWithSegments(
    @Embedded val download: DownloadEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "downloadId"
    )
    val segments: List<SegmentEntity>
)
