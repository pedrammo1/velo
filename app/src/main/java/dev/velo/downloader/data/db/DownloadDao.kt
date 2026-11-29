package dev.velo.downloader.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadDao {
    @Transaction
    @Query("SELECT * FROM downloads ORDER BY createdAtMillis DESC")
    fun observeAllWithSegments(): Flow<List<DownloadWithSegments>>

    @Transaction
    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun getWithSegments(id: Long): DownloadWithSegments?

    @Query("SELECT * FROM downloads WHERE id = :id")
    suspend fun getById(id: Long): DownloadEntity?

    @Query("SELECT * FROM downloads WHERE status IN (:statuses) ORDER BY priority DESC, createdAtMillis ASC")
    suspend fun getByStatuses(statuses: List<DownloadStatus>): List<DownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDownload(entity: DownloadEntity): Long

    @Update
    suspend fun updateDownload(entity: DownloadEntity)

    @Query(
        "UPDATE downloads SET status = :status, speedBytesPerSec = :speed, etaSeconds = :eta, " +
            "downloadedBytes = :downloadedBytes, errorMessage = :error WHERE id = :id"
    )
    suspend fun updateProgress(
        id: Long,
        status: DownloadStatus,
        downloadedBytes: Long,
        speed: Long,
        eta: Long,
        error: String? = null
    )

    @Query(
        "UPDATE downloads SET fileName = :fileName, mimeType = :mimeType, category = :category, " +
            "totalBytes = :totalBytes, supportsRange = :supportsRange, segmentCount = :segmentCount, " +
            "partFilePath = :partFilePath WHERE id = :id"
    )
    suspend fun updateProbeMetadata(
        id: Long,
        fileName: String,
        mimeType: String?,
        category: FileCategory,
        totalBytes: Long,
        supportsRange: Boolean,
        segmentCount: Int,
        partFilePath: String
    )

    @Query(
        "UPDATE downloads SET status = :status, outputUri = :outputUri, downloadedBytes = :downloadedBytes, " +
            "speedBytesPerSec = 0, etaSeconds = 0, completedAtMillis = :completedAt, cookie = null WHERE id = :id"
    )
    suspend fun markCompleted(
        id: Long,
        status: DownloadStatus = DownloadStatus.COMPLETED,
        outputUri: String?,
        downloadedBytes: Long,
        completedAt: Long = System.currentTimeMillis()
    )

    @Query(
        "UPDATE downloads SET url = :newUrl, referer = :referer, cookie = :cookie, " +
            "etag = null, lastModified = null, errorMessage = null, status = :status WHERE id = :id"
    )
    suspend fun updateLinkAndStatus(
        id: Long,
        newUrl: String,
        referer: String?,
        cookie: String?,
        status: DownloadStatus = DownloadStatus.QUEUED
    )

    @Query("UPDATE downloads SET status = :status, speedBytesPerSec = 0, etaSeconds = -1 WHERE id = :id")
    suspend fun updateStatus(id: Long, status: DownloadStatus)

    @Query("UPDATE downloads SET totalBytes = :totalBytes WHERE id = :id")
    suspend fun updateTotalBytes(id: Long, totalBytes: Long)

    @Query("UPDATE downloads SET fileName = :fileName WHERE id = :id")
    suspend fun updateFileName(id: Long, fileName: String)

    @Query("UPDATE downloads SET etag = :etag, lastModified = :lastModified, serverLatencyMs = :latencyMs WHERE id = :id")
    suspend fun updateServerValidationMetadata(id: Long, etag: String?, lastModified: String?, latencyMs: Long)

    @Query("UPDATE downloads SET priority = :priority WHERE id = :id")
    suspend fun updatePriority(id: Long, priority: Int)

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteDownload(id: Long)

    @Query("SELECT * FROM segments WHERE downloadId = :downloadId ORDER BY segmentIndex ASC")
    suspend fun getSegments(downloadId: Long): List<SegmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegments(segments: List<SegmentEntity>)

    @Query("DELETE FROM segments WHERE downloadId = :downloadId")
    suspend fun deleteSegmentsForDownload(downloadId: Long)

    @Transaction
    suspend fun replaceSegments(downloadId: Long, segments: List<SegmentEntity>) {
        deleteSegmentsForDownload(downloadId)
        insertSegments(segments)
    }

    @Query(
        "UPDATE segments SET downloadedBytes = :downloadedBytes, isCompleted = :isCompleted " +
            "WHERE downloadId = :downloadId AND segmentIndex = :segmentIndex"
    )
    suspend fun updateSegmentProgress(
        downloadId: Long,
        segmentIndex: Int,
        downloadedBytes: Long,
        isCompleted: Boolean
    )

    @Query("SELECT * FROM extensions ORDER BY id ASC")
    fun observeExtensions(): Flow<List<ExtensionEntity>>

    @Query("SELECT * FROM extensions WHERE id = :id")
    suspend fun getExtension(id: String): ExtensionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExtension(entity: ExtensionEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertExtensionsIgnore(entities: List<ExtensionEntity>)
}
