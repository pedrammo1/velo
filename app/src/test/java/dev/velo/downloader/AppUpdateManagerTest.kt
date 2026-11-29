package dev.velo.downloader

import android.content.ContextWrapper
import dev.velo.downloader.engine.AppReleaseInfo
import dev.velo.downloader.engine.AppUpdateManager
import dev.velo.downloader.engine.ReleaseAssetInfo
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import kotlin.io.path.createTempDirectory

class AppUpdateManagerTest {

    @Test
    fun comparesSemanticVersionsAccurately() {
        assertTrue(AppUpdateManager.isNewerVersion("v2.2.0", "2.1.0"))
        assertTrue(AppUpdateManager.isNewerVersion("3.0.0", "2.9.9"))
        assertFalse(AppUpdateManager.isNewerVersion("v2.1.0", "2.1.0"))
        assertFalse(AppUpdateManager.isNewerVersion("2.1.9", "2.2.0"))
        assertFalse(AppUpdateManager.isNewerVersion("v2.2.0-rc1", "2.2.0"))
    }

    @Test
    fun selectsBestApkAssetForDeviceAbi() {
        val assets = listOf(
            ReleaseAssetInfo("Velo-v2.2.0-universal-release.apk", "https://example.com/uni.apk", 190_000_000L),
            ReleaseAssetInfo("Velo-v2.2.0-armeabi-v7a-release.apk", "https://example.com/v7.apk", 48_000_000L),
            ReleaseAssetInfo("Velo-v2.2.0-arm64-v8a-release.apk", "https://example.com/v8.apk", 54_000_000L)
        )

        assertEquals(
            "Velo-v2.2.0-arm64-v8a-release.apk",
            AppUpdateManager.selectBestApkAsset(assets, arrayOf("arm64-v8a", "armeabi-v7a"))?.name
        )
        assertEquals(
            "Velo-v2.2.0-armeabi-v7a-release.apk",
            AppUpdateManager.selectBestApkAsset(assets, arrayOf("armeabi-v7a", "armeabi"))?.name
        )
        assertEquals(
            "Velo-v2.2.0-universal-release.apk",
            AppUpdateManager.selectBestApkAsset(assets, arrayOf("x86_64"))?.name
        )
    }

    @Test
    fun verifiesApkSha256DigestOnDownloadAndRejectsMismatch() = runTest {
        val apkPayload = "velo-fake-apk-binary-payload-v3.1.0".toByteArray()
        val expectedSha256 = MessageDigest.getInstance("SHA-256")
            .digest(apkPayload)
            .joinToString("") { "%02x".format(it) }

        val server = MockWebServer()
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(apkPayload)))
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write("tampered-bytes".toByteArray())))
        server.start()

        val tempCache = createTempDirectory("velo_upd_cache_").toFile()
        val testContext = object : ContextWrapper(null) {
            override fun getCacheDir(): File = tempCache
        }

        try {
            val validRelease = AppReleaseInfo(
                tagName = "v3.2.0",
                versionName = "3.2.0",
                releaseNotes = "",
                apkAsset = ReleaseAssetInfo(
                    name = "Velo-v3.2.0-arm64-v8a-release.apk",
                    downloadUrl = server.url("/valid.apk").toString(),
                    sizeBytes = apkPayload.size.toLong(),
                    sha256Digest = expectedSha256
                )
            )
            val downloaded = AppUpdateManager.downloadUpdateApk(
                context = testContext,
                client = OkHttpClient(),
                release = validRelease
            ) { _, _ -> }.getOrThrow()
            assertTrue(downloaded.exists())
            assertEquals(apkPayload.size.toLong(), downloaded.length())
            assertEquals(1, server.requestCount)

            // Reusing already-verified cached APK avoids redundant HTTP request
            val cachedReuse = AppUpdateManager.downloadUpdateApk(
                context = testContext,
                client = OkHttpClient(),
                release = validRelease
            ) { _, _ -> }.getOrThrow()
            assertEquals(downloaded.absolutePath, cachedReuse.absolutePath)
            assertEquals(1, server.requestCount)

            // Downloading a new release asset whose payload mismatches expected SHA-256 fails closed
            val badRelease = validRelease.copy(
                tagName = "v3.2.1",
                versionName = "3.2.1",
                apkAsset = validRelease.apkAsset.copy(
                    name = "Velo-v3.2.1-arm64-v8a-release.apk",
                    downloadUrl = server.url("/tampered.apk").toString()
                )
            )
            val tamperedResult = AppUpdateManager.downloadUpdateApk(
                context = testContext,
                client = OkHttpClient(),
                release = badRelease
            ) { _, _ -> }
            assertTrue(tamperedResult.isFailure)
            assertTrue(tamperedResult.exceptionOrNull() is SecurityException)
            assertEquals(2, server.requestCount)

            // Fail-closed when SHA-256 digest is absent
            val noDigestRelease = validRelease.copy(
                apkAsset = validRelease.apkAsset.copy(sha256Digest = null)
            )
            val missingDigestResult = AppUpdateManager.downloadUpdateApk(
                context = testContext,
                client = OkHttpClient(),
                release = noDigestRelease
            ) { _, _ -> }
            assertTrue(missingDigestResult.isFailure)
            assertTrue(missingDigestResult.exceptionOrNull() is SecurityException)
        } finally {
            server.shutdown()
            tempCache.deleteRecursively()
        }
    }
}
