package dev.velo.downloader

import android.Manifest
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Smoke test: the app must launch and show its main screen without crashing.
 * Runs on a real device/emulator (connectedDebugAndroidTest) or in CI.
 *
 * MainActivity requests POST_NOTIFICATIONS on launch (API 33+); grant it up
 * front so the system permission dialog cannot pause the activity and hide
 * the Compose hierarchy from the test.
 */
@RunWith(AndroidJUnit4::class)
class MainActivitySmokeTest {

    private val composeRule = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val ruleChain: RuleChain = RuleChain
        .outerRule(GrantPermissionRule.grant(Manifest.permission.POST_NOTIFICATIONS))
        .around(composeRule)

    @Test
    fun appLaunchesAndShowsMainScreen() {
        composeRule.waitForIdle()
        composeRule.onRoot().assertExists()
    }
}
