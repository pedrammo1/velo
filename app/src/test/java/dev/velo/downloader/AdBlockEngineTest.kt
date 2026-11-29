package dev.velo.downloader

import dev.velo.downloader.extensions.adblock.AdBlockEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun parsesAdGuardExceptionsCosmeticAndHostsCleanly() {
        val sample = listOf(
            "! Comment line",
            "# Another comment",
            "||ads.tracker.example^\$third-party",
            "||local.promo.test^\$domain=news.example.com",
            "@@||trusted.tracker.example^",
            "##.sponsored-feed-card",
            "news.example.com##.sticky-promo-banner",
            "0.0.0.0 banner.adnetwork.test",
            "127.0.0.1 localhost"
        ).joinToString("\n")

        val parsed = AdBlockEngine.parseFilterList(sample)
        assertTrue("ads.tracker.example" in parsed.thirdPartyBlockedHosts)
        assertTrue("ads.tracker.example" !in parsed.blockedHosts)
        assertTrue("local.promo.test" in parsed.domainScopedBlockedHosts["news.example.com"].orEmpty())
        assertTrue("banner.adnetwork.test" in parsed.blockedHosts)
        assertFalse("localhost" in parsed.blockedHosts)
        assertTrue("trusted.tracker.example" in parsed.exceptionHosts)
        assertTrue(".sponsored-feed-card" in parsed.genericCosmeticSelectors)
        assertEquals(setOf(".sticky-promo-banner"), parsed.domainCosmeticSelectors["news.example.com"])

        val engine = AdBlockEngine()
        engine.applyParsedRules(parsed)
        assertFalse(engine.shouldBlock("https://trusted.tracker.example/ping", "news.example.com"))
        // $third-party only blocks cross-site requests, not first-party
        assertTrue(engine.shouldBlock("https://ads.tracker.example/pixel.js", "news.example.com"))
        assertFalse(engine.shouldBlock("https://ads.tracker.example/app.js", "ads.tracker.example"))
        // $domain=news.example.com only blocks on news.example.com, not elsewhere
        assertTrue(engine.shouldBlock("https://local.promo.test/ad.js", "news.example.com"))
        assertFalse(engine.shouldBlock("https://local.promo.test/ad.js", "other.example.org"))

        val script = engine.buildCosmeticInjectionScript("news.example.com")
        assertNotNull(script)
        assertTrue(script!!.contains(".sticky-promo-banner"))
        assertTrue(script.contains(".sponsored-feed-card"))
        assertTrue(script.contains("insertRule"))
    }

    @Test
    fun whitelistedSiteSkipsNetworkBlockingAndCosmeticInjection() {
        val engine = AdBlockEngine()
        engine.setWhitelistedSites(setOf("allowed.example.com"))
        assertTrue(engine.isSiteWhitelisted("www.allowed.example.com"))
        assertFalse(
            engine.shouldBlock(
                "https://doubleclick.net/ads.js",
                "www.allowed.example.com"
            )
        )
        assertNull(engine.buildCosmeticInjectionScript("www.allowed.example.com"))
    }
}
