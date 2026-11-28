package dev.velo.downloader

import dev.velo.downloader.engine.AppUpdateManager
import dev.velo.downloader.engine.ReleaseAssetInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
}
