package dev.velo.downloader

import dev.velo.downloader.extensions.adblock.AdBlockEngine
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockEngineTest {

    @Test
    fun blocksKnownAdAndTrackerDomainsAndSubdomains() {
        val engine = AdBlockEngine()
        assertTrue(
            engine.shouldBlock(
                "https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js",
                "example.com"
            )
        )
        assertTrue(
            engine.shouldBlock(
                "https://sub.doubleclick.net/pixel",
                "news.com"
            )
        )
        assertTrue(
            engine.shouldBlock(
                "https://cdn.taboola.com/libtrc/loader.js",
                "blog.org"
            )
        )
    }

    @Test
    fun allowsLegitimateFirstPartyAndTrustedUrls() {
        val engine = AdBlockEngine()
        assertFalse(engine.shouldBlock("https://github.com/pedrammo1/velo", "github.com"))
        assertFalse(engine.shouldBlock("https://releases.ubuntu.com/24.04/ubuntu.iso", "ubuntu.com"))
        assertFalse(engine.shouldBlock("https://example.com/assets/app.js", "example.com"))
    }

    @Test
    fun parsesAdGuardAndHostsFormatListsCleanly() {
        val sample = listOf(
            "! Comment line",
            "# Another comment",
            "||ads.tracker.example^\$third-party",
            "0.0.0.0 banner.adnetwork.test",
            "127.0.0.1 localhost"
        ).joinToString("\n")

        val parsed = AdBlockEngine.parseHostsOrAdGuardList(sample)
        assertTrue("ads.tracker.example" in parsed)
        assertTrue("banner.adnetwork.test" in parsed)
        assertFalse("localhost" in parsed)
    }
}
