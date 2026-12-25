package dev.velo.downloader

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import dev.velo.downloader.data.prefs.ThemeMode
import dev.velo.downloader.data.prefs.VeloPreferences
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Captures store/README screenshots on an emulator (see
 * .github/workflows/screenshots.yml). PNGs land in the app's external
 * files dir under "screenshots/" and are pulled by the workflow.
 */
@RunWith(AndroidJUnit4::class)
class ScreenshotsTest {

    private val composeRule = createEmptyComposeRule()

    @get:Rule
    val ruleChain: RuleChain = RuleChain
        .outerRule(GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS))
        .around(composeRule)

    private fun setTheme(mode: ThemeMode, amoled: Boolean) {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        runBlocking {
            val prefs = VeloPreferences(context)
            prefs.setThemeMode(mode)
            prefs.setAmoledBlack(amoled)
        }
    }

    private fun capture(name: String) {
        composeRule.waitForIdle()
        Thread.sleep(1200)
        composeRule.waitForIdle()
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dir = File(context.getExternalFilesDir(null), "screenshots").apply { mkdirs() }
        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
        FileOutputStream(File(dir, "$name.png")).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
    }

    private fun tapTab(label: String) {
        composeRule.onAllNodesWithText(label).onFirst().performClick()
        composeRule.waitForIdle()
        Thread.sleep(1000)
    }

    @Test
    fun captureLightScreenshots() {
        setTheme(ThemeMode.LIGHT, amoled = false)
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            Thread.sleep(1500)
            capture("01-downloads")
            tapTab("Browser")
            capture("03-browser-adblock")
            tapTab("Settings")
            capture("04-files-settings")
        }
    }

    @Test
    fun captureDarkAmoledScreenshot() {
        setTheme(ThemeMode.DARK, amoled = true)
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                composeRule.waitForIdle()
                Thread.sleep(1500)
                capture("02-dark-amoled")
            }
        } finally {
            setTheme(ThemeMode.LIGHT, amoled = false)
        }
    }
}
