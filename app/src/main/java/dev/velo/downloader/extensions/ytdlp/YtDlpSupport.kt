package dev.velo.downloader.extensions.ytdlp

import java.util.Locale

/**
 * Pure yt-dlp helpers shared by every distribution flavor.
 *
 * This object intentionally has no dependency on youtubedl-android so the
 * lite and foss flavors can reuse URL detection and format presets without
 * bundling the yt-dlp + FFmpeg binaries.
 */
object YtDlpSupport {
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
