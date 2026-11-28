package dev.velo.downloader.extensions

import dev.velo.downloader.data.db.ExtensionEntity

object ExtensionIds {
    const val YT_DLP = "ytdlp"
    const val ADBLOCK = "adblock"
    const val MEDIA_SNIFFER = "sniffer"
}

data class ExtensionDescriptor(
    val id: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val defaultEnabled: Boolean,
    val supportsOnlineUpdate: Boolean
)

data class ExtensionUiState(
    val descriptor: ExtensionDescriptor,
    val entity: ExtensionEntity,
    val isBusy: Boolean = false,
    val statusMessage: String? = null
)
