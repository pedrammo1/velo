package dev.velo.downloader.extensions.ytdlp

import java.util.Locale

data class YtDlpProgressStats(
    val percent: Float,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val speedBytesPerSec: Long,
    val etaSeconds: Long
)

object YtDlpProgressParser {
    private val LINE_REGEX = Regex(
        """(\d+(?:\.\d+)?)%\s+of\s+~?\s*([\d.]+)\s*(KiB|MiB|GiB|KB|MB|GB|B)(?:\s+at\s+([\d.]+)\s*(KiB|MiB|GiB|KB|MB|GB|B)/s)?""",
        RegexOption.IGNORE_CASE
    )

    fun parse(
        progressPercent: Float,
        etaSeconds: Long,
        line: String
    ): YtDlpProgressStats {
        val match = LINE_REGEX.find(line)
        val parsedPercent = match?.groupValues?.getOrNull(1)?.toFloatOrNull()
        val effectivePercent = (parsedPercent ?: progressPercent).coerceIn(0f, 100f)

        val totalVal = match?.groupValues?.getOrNull(2)?.toDoubleOrNull()
        val totalUnit = match?.groupValues?.getOrNull(3)
        val totalBytes = if (totalVal != null && totalUnit != null) {
            toBytes(totalVal, totalUnit)
        } else {
            -1L
        }

        val speedVal = match?.groupValues?.getOrNull(4)?.toDoubleOrNull()
        val speedUnit = match?.groupValues?.getOrNull(5)
        val speedBytes = if (speedVal != null && speedUnit != null && speedUnit.isNotBlank()) {
            toBytes(speedVal, speedUnit)
        } else {
            0L
        }

        val effectiveTotal = if (totalBytes > 0L) totalBytes else 10_000L
        val downloadedBytes = ((effectivePercent / 100f) * effectiveTotal).toLong()
            .coerceIn(0L, effectiveTotal)

        return YtDlpProgressStats(
            percent = effectivePercent,
            totalBytes = totalBytes,
            downloadedBytes = downloadedBytes,
            speedBytesPerSec = speedBytes,
            etaSeconds = etaSeconds
        )
    }

    private fun toBytes(value: Double, unit: String): Long {
        val multiplier = when (unit.uppercase(Locale.US)) {
            "B" -> 1.0
            "KB" -> 1_000.0
            "KIB" -> 1_024.0
            "MB" -> 1_000_000.0
            "MIB" -> 1_024.0 * 1_024.0
            "GB" -> 1_000_000_000.0
            "GIB" -> 1_024.0 * 1_024.0 * 1_024.0
            else -> 1.0
        }
        return (value * multiplier).toLong().coerceAtLeast(0L)
    }
}
