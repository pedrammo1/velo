package dev.velo.downloader.extensions.ytdlp

import android.content.Context
import java.io.File

/**
 * Flavor-neutral yt-dlp engine contract.
 *
 * The full flavor provides the real youtubedl-android backed implementation;
 * lite and foss use [NoOpYtDlpEngine] so shared code never references the
 * bundled binaries.
 */
interface YtDlpEngine {
    suspend fun ensureInitialized(context: Context): Result<String>

    suspend fun update(context: Context, channel: String): Result<Pair<String, String?>>

    suspend fun getInstalledVersion(context: Context): String?

    suspend fun extractMediaInfo(
        context: Context,
        url: String,
        proxyUrl: String? = null,
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null
    ): Result<ExtractedMediaInfo>

    suspend fun download(
        context: Context,
        url: String,
        formatSelector: String,
        audioOnly: Boolean,
        outputDir: File,
        outputBaseName: String,
        processId: String,
        proxyUrl: String? = null,
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null,
        rateLimitBytesPerSec: Long = 0L,
        onProgress: (progressPercent: Float, etaSeconds: Long, line: String) -> Unit
    ): Result<File>

    fun cancel(processId: String): Boolean
}

object NoOpYtDlpEngine : YtDlpEngine {
    private fun unavailable(): Result<Nothing> =
        Result.failure(IllegalStateException("yt-dlp is not included in this build"))

    override suspend fun ensureInitialized(context: Context): Result<String> = unavailable()

    override suspend fun update(context: Context, channel: String): Result<Pair<String, String?>> =
        unavailable()

    override suspend fun getInstalledVersion(context: Context): String? = null

    override suspend fun extractMediaInfo(
        context: Context,
        url: String,
        proxyUrl: String?,
        referer: String?,
        userAgent: String?,
        cookie: String?
    ): Result<ExtractedMediaInfo> = unavailable()

    override suspend fun download(
        context: Context,
        url: String,
        formatSelector: String,
        audioOnly: Boolean,
        outputDir: File,
        outputBaseName: String,
        processId: String,
        proxyUrl: String?,
        referer: String?,
        userAgent: String?,
        cookie: String?,
        rateLimitBytesPerSec: Long,
        onProgress: (progressPercent: Float, etaSeconds: Long, line: String) -> Unit
    ): Result<File> = unavailable()

    override fun cancel(processId: String): Boolean = false
}
