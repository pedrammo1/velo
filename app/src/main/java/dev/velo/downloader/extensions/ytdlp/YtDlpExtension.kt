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

class YtDlpExtension {
    private val initMutex = Mutex()
    @Volatile
    private var initialized = false

    companion object {
        private val MEDIA_HOST_HINTS = listOf(
            "youtube.com",
            "youtu.be",
            "youtube-nocookie.com",
            "instagram.com",
            "tiktok.com",
            "twitter.com",
            "x.com",
            "reddit.com",
            "redd.it",
            "vimeo.com",
            "soundcloud.com",
            "twitch.tv",
            "facebook.com",
            "fb.watch",
            "dailymotion.com",
            "pinterest.com",
            "aparat.com",
            "bilibili.com",
            "rumble.com"
        )

        fun isLikelyMediaSiteUrl(url: String): Boolean {
            val lower = url.lowercase(Locale.US)
            if (!lower.startsWith("http://") && !lower.startsWith("https://")) return false
            val pathNoQuery = lower.substringBefore('?').substringBefore('#')
            if (pathNoQuery.endsWith(".m3u8") || pathNoQuery.endsWith(".mpd")) {
                return true
            }
            val host = lower.substringAfter("://").substringBefore('/').substringBefore(':')
            return MEDIA_HOST_HINTS.any { hint ->
                host == hint || host.endsWith(".$hint")
            }
        }

        val DEFAULT_PRESETS: List<YtDlpFormatPreset> = listOf(
            YtDlpFormatPreset(
                id = "best_mp4",
                label = "Best Quality",
                subtitle = "MP4 Video + Audio",
                formatSelector = "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best",
                audioOnly = false,
                extHint = "mp4"
            ),
            YtDlpFormatPreset(
                id = "1080p",
                label = "1080p HD",
                subtitle = "Full HD MP4",
                formatSelector = "bestvideo[height<=1080][ext=mp4]+bestaudio[ext=m4a]/best[height<=1080]",
                audioOnly = false,
                extHint = "mp4"
            ),
            YtDlpFormatPreset(
                id = "720p",
                label = "720p",
                subtitle = "Balanced Size",
                formatSelector = "bestvideo[height<=720][ext=mp4]+bestaudio[ext=m4a]/best[height<=720]",
                audioOnly = false,
                extHint = "mp4"
            ),
            YtDlpFormatPreset(
                id = "480p",
                label = "480p",
                subtitle = "Data Saver",
                formatSelector = "bestvideo[height<=480]+bestaudio/best[height<=480]",
                audioOnly = false,
                extHint = "mp4"
            ),
            YtDlpFormatPreset(
                id = "audio_mp3",
                label = "Audio MP3",
                subtitle = "High-Quality Audio",
                formatSelector = "bestaudio/best",
                audioOnly = true,
                extHint = "mp3"
            )
        )
    }

    suspend fun ensureInitialized(context: Context): Result<String> = withContext(Dispatchers.IO) {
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

    suspend fun update(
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

    suspend fun getInstalledVersion(context: Context): String? = withContext(Dispatchers.IO) {
        runCatching {
            YoutubeDL.getInstance().version(context.applicationContext)
        }.getOrNull()
    }

    suspend fun extractMediaInfo(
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
                presets = DEFAULT_PRESETS
            )
        }
    }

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

    fun cancel(processId: String): Boolean {
        return runCatching {
            YoutubeDL.getInstance().destroyProcessById(processId)
        }.getOrDefault(false)
    }
}
