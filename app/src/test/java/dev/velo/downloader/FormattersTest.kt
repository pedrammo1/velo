package dev.velo.downloader

import dev.velo.downloader.data.prefs.AccentPalette
import dev.velo.downloader.data.prefs.DnsProvider
import dev.velo.downloader.data.prefs.ProxyType
import dev.velo.downloader.data.prefs.SearchEngine
import dev.velo.downloader.data.prefs.VeloSettings
import dev.velo.downloader.data.prefs.buildProxyUriOrNull
import dev.velo.downloader.engine.FileCategoryResolver
import dev.velo.downloader.extensions.sniffer.MediaSnifferExtension
import dev.velo.downloader.extensions.ytdlp.YtDlpSupport
import dev.velo.downloader.ui.common.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FormattersTest {

    @Test
    fun extractsDistinctHttpUrlsInOrder() {
        val input = """
            Check out https://example.com/a.zip, and also
            http://mirror.example.org/b.mp4;
            duplicate: https://example.com/a.zip
            https://cdn.example.net/file.apk)
        """.trimIndent()

        val extracted = Formatters.extractAllHttpUrls(input)
        assertEquals(
            listOf(
                "https://example.com/a.zip",
                "http://mirror.example.org/b.mp4",
                "https://cdn.example.net/file.apk"
            ),
            extracted
        )
    }

    @Test
    fun buildsProxyUriOnlyWhenValidAndEnabled() {
        assertNull(VeloSettings(proxyEnabled = false, proxyHost = "127.0.0.1", proxyPort = 1080).buildProxyUriOrNull())
        assertNull(VeloSettings(proxyEnabled = true, proxyHost = "   ", proxyPort = 1080).buildProxyUriOrNull())
        assertNull(VeloSettings(proxyEnabled = true, proxyHost = "127.0.0.1", proxyPort = 0).buildProxyUriOrNull())

        assertEquals(
            "http://127.0.0.1:8080",
            VeloSettings(proxyEnabled = true, proxyType = ProxyType.HTTP, proxyHost = "127.0.0.1", proxyPort = 8080).buildProxyUriOrNull()
        )
        assertEquals(
            "socks5://10.0.0.2:1080",
            VeloSettings(proxyEnabled = true, proxyType = ProxyType.SOCKS, proxyHost = "10.0.0.2", proxyPort = 1080).buildProxyUriOrNull()
        )
    }

    @Test
    fun defaultsSearchEngineToDuckDuckGo() {
        assertEquals(SearchEngine.DUCKDUCKGO, VeloSettings().searchEngine)
        assertEquals(SearchEngine.DUCKDUCKGO, SearchEngine.fromIdOrName(null))
    }

    @Test
    fun snifferDetectsQualityFiltersAdsAndCleansTitles() {
        assertEquals(
            "720p HD",
            MediaSnifferExtension.detectQualityLabel(
                "https://dl.movies.example/Inception.2010.720p.WEB-DL.mp4",
                "Inception.2010.720p.WEB-DL.mp4",
                "mp4"
            )
        )
        assertEquals(
            "1080p HD",
            MediaSnifferExtension.detectQualityLabel(
                "https://cdn.example/video_1080p.mkv",
                "video_1080p.mkv",
                "mkv"
            )
        )
        assertEquals(
            "HLS Stream",
            MediaSnifferExtension.detectQualityLabel(
                "https://stream.example/master.m3u8",
                "master.m3u8",
                "m3u8"
            )
        )
        assertTrue(MediaSnifferExtension.isLikelyAdOrJunkMedia("https://cdn.example/ads/preroll_promo.mp4"))
        assertFalse(MediaSnifferExtension.isLikelyAdOrJunkMedia("https://dl2.film.example/Movie.720p.mp4"))
        assertEquals(
            "Inception 2010 720p WEB DL",
            MediaSnifferExtension.buildCleanDisplayTitle("Inception.2010.720p.WEB-DL.mp4")
        )
    }

    @Test
    fun accentPaletteAndDnsProviderRoundTrip() {
        assertEquals(AccentPalette.COBALT, AccentPalette.fromIdOrName(null))
        assertEquals(AccentPalette.VIOLET, AccentPalette.fromIdOrName("violet"))
        assertEquals(DnsProvider.SYSTEM, DnsProvider.fromIdOrName(null))
        assertEquals("https://dns.adguard-dns.com/dns-query", DnsProvider.ADGUARD.dohUrl)
        assertEquals("https://cloudflare-dns.com/dns-query", DnsProvider.fromIdOrName("cloudflare").dohUrl)
    }

    @Test
    fun sanitizeFileNameTruncatesPersianUtf8WithinFilesystemByteLimit() {
        val longPersianName = "فایل_ویدیویی_بسیار_طولانی_".repeat(12) + "فیلم.mp4"
        val sanitized = FileCategoryResolver.sanitizeFileName(longPersianName)
        assertTrue(sanitized.endsWith(".mp4"))
        assertTrue(sanitized.toByteArray(Charsets.UTF_8).size <= 220)
    }

    @Test
    fun ytDlpDetectsHlsM3u8AndDashMpdStreams() {
        assertTrue(YtDlpSupport.isLikelyMediaSiteUrl("https://cdn.example.com/hls/master.m3u8?token=abc"))
        assertTrue(YtDlpSupport.isLikelyMediaSiteUrl("https://cdn.example.com/dash/manifest.mpd#t=10"))
        assertFalse(YtDlpSupport.isLikelyMediaSiteUrl("https://cdn.example.com/files/archive.zip"))
    }

    @Test
    fun downloadableFileUrlsOpenDownloadSheet() {
        assertTrue(Formatters.isDownloadableFileUrl("https://example.com/files/app.apk"))
        assertTrue(Formatters.isDownloadableFileUrl("https://example.com/movie.MKV?token=abc"))
        assertTrue(Formatters.isDownloadableFileUrl("http://mirror.example.org/archive.tar.gz#part"))
    }

    @Test
    fun webPageUrlsOpenInBrowser() {
        assertFalse(Formatters.isDownloadableFileUrl("https://example.com/article"))
        assertFalse(Formatters.isDownloadableFileUrl("https://example.com/watch?v=abc123"))
        assertFalse(Formatters.isDownloadableFileUrl("https://zip.example.com/page"))
        assertFalse(Formatters.isDownloadableFileUrl(null))
        assertFalse(Formatters.isDownloadableFileUrl(""))
    }
}
