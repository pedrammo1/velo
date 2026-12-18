package dev.velo.downloader.extensions.ytdlp

import android.content.Context
import android.util.Log
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

class YtDlpExtension : YtDlpEngine {
    private val initMutex = Mutex()
    @Volatile
    private var initialized = false

    override suspend fun ensureInitialized(context: Context): Result<String> = withContext(Dispatchers.IO) {
        initMutex.withLock {
            runCatching {
                val appCtx = context.applicationContext
                if (!initialized) {
                    YoutubeDL.getInstance().init(appCtx)
                    FFmpeg.getInstance().init(appCtx)
                    initialized = true
                }
                YoutubeDL.getInstance().version(appCtx)?.takeIf { it.isNotBlank() } ?: "Bundled"
            }.onFailure { err ->
                Log.e("VeloYtDlp", "Failed to initialize yt-dlp / FFmpeg", err)
            }
        }
    }

    override suspend fun update(
        context: Context,
        channel: String
    ): Result<Pair<String, String?>> = withContext(Dispatchers.IO) {
        runCatching {
            val appCtx = context.applicationContext
            ensureInitialized(appCtx).getOrThrow()
            val updateChannel = when (channel.uppercase(Locale.US)) {
                "NIGHTLY" -> YoutubeDL.UpdateChannel.NIGHTLY
                "MASTER" -> YoutubeDL.UpdateChannel.MASTER
                else -> YoutubeDL.UpdateChannel.STABLE
            }
            val status = YoutubeDL.getInstance().updateYoutubeDL(appCtx, updateChannel)
            val version = YoutubeDL.getInstance().version(appCtx)
            val label = when (status) {
                YoutubeDL.UpdateStatus.DONE -> "Updated to ${version ?: "latest"}"
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Already up to date (${version ?: "latest"})"
                null -> "Checked (${version ?: "ready"})"
            }
            label to version
        }
    }

    override suspend fun getInstalledVersion(context: Context): String? = withContext(Dispatchers.IO) {
        runCatching {
            YoutubeDL.getInstance().version(context.applicationContext)
        }.getOrNull()
    }

    override suspend fun extractMediaInfo(
        context: Context,
        url: String,
        proxyUrl: String? = null,
        referer: String? = null,
        userAgent: String? = null,
        cookie: String? = null
    ): Result<ExtractedMediaInfo> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized(context).getOrThrow()
            val request = YoutubeDLRequest(url).apply {
                if (!proxyUrl.isNullOrBlank()) addOption("--proxy", proxyUrl)
                if (!referer.isNullOrBlank()) addOption("--referer", referer)
                if (!userAgent.isNullOrBlank()) addOption("--user-agent", userAgent)
                if (!cookie.isNullOrBlank()) addOption("--add-header", "Cookie: $cookie")
            }
            val info = YoutubeDL.getInstance().getInfo(request)
            val title = info.title?.ifBlank { null } ?: "Velo Media"
            val duration = info.duration.toLong().coerceAtLeast(0L)
            ExtractedMediaInfo(
                url = url,
                title = title,
                uploader = info.uploader,
                durationSec = duration,
                thumbnailUrl = info.thumbnail,
                presets = YtDlpSupport.DEFAULT_PRESETS
            )
        }
    }

    override suspend fun download(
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
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            ensureInitialized(context).getOrThrow()
            outputDir.mkdirs()

            val request = YoutubeDLRequest(url)
            val template = File(outputDir, "$outputBaseName.%(ext)s").absolutePath
            request.addOption("-o", template)
            request.addOption("--no-mtime")
            request.addOption("--no-playlist")
            request.addOption("--newline")
            request.addOption("--continue")
            if (!proxyUrl.isNullOrBlank()) {
                request.addOption("--proxy", proxyUrl)
            }
            if (!referer.isNullOrBlank()) {
                request.addOption("--referer", referer)
            }
            if (!userAgent.isNullOrBlank()) {
                request.addOption("--user-agent", userAgent)
            }
            if (!cookie.isNullOrBlank()) {
                request.addOption("--add-header", "Cookie: $cookie")
            }
            if (rateLimitBytesPerSec > 0L) {
                request.addOption("--limit-rate", "${rateLimitBytesPerSec}")
            }
            if (audioOnly) {
                request.addOption("-x")
                request.addOption("--audio-format", "mp3")
                request.addOption("--audio-quality", "0")
            } else {
                request.addOption("-f", formatSelector)
                request.addOption("--merge-output-format", "mp4")
            }

            YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
                onProgress(progress, etaInSeconds, line)
            }

            val produced = outputDir.listFiles()
                ?.filter { it.isFile && it.name.startsWith(outputBaseName) && !it.name.endsWith(".part") }
                ?.maxByOrNull { it.lastModified() }
                ?: throw IllegalStateException("yt-dlp completed but output file was not found")

            produced
        }
    }

    override fun cancel(processId: String): Boolean {
        return runCatching {
            YoutubeDL.getInstance().destroyProcessById(processId)
        }.getOrDefault(false)
    }
}
