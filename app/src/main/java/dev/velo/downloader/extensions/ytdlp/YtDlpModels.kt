package dev.velo.downloader.extensions.ytdlp

data class YtDlpFormatPreset(
    val id: String,
    val label: String,
    val subtitle: String,
    val formatSelector: String,
    val audioOnly: Boolean,
    val extHint: String
)

data class ExtractedMediaInfo(
    val url: String,
    val title: String,
    val uploader: String?,
    val durationSec: Long,
    val thumbnailUrl: String?,
    val presets: List<YtDlpFormatPreset>
)
