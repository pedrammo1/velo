package dev.velo.downloader

import dev.velo.downloader.data.prefs.ProxyType
import dev.velo.downloader.data.prefs.VeloSettings
import dev.velo.downloader.data.prefs.buildProxyUriOrNull
import dev.velo.downloader.ui.common.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
}
