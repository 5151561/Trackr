package com.trackr.app

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.trackr.core.designsystem.theme.specs.ThemeSwitchStyle
import com.trackr.core.navigation.ScreenKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeTransitionHostTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun reducedMotion_switchesThemeStateImmediatelyWithoutSnapshotDelay() {
        var theme by mutableStateOf("Material")
        composeTestRule.setContent {
            ThemeTransitionHost(
                targetState = theme,
                style = ThemeSwitchStyle.SnapshotCrossfade,
                allowSnapshot = true,
                reducedMotion = true,
                captureSnapshot = { ImageBitmap(16, 16) },
            ) { rendered ->
                Text("theme_$rendered")
            }
        }
        composeTestRule.onNodeWithText("theme_Material").assertIsDisplayed()

        val beforeMs = composeTestRule.mainClock.currentTime
        theme = "Nothing"
        composeTestRule.waitForIdle()
        val elapsed = composeTestRule.mainClock.currentTime - beforeMs

        assertTrue("reducedMotion should switch immediately, elapsed=${elapsed}ms", elapsed <= 32L)
        composeTestRule.onNodeWithText("theme_Nothing").assertIsDisplayed()
        composeTestRule.onNodeWithTag(THEME_SNAPSHOT_OVERLAY_TAG).assertDoesNotExist()
    }

    @Test
    fun allowSnapshotFalse_degradesCleanlyToDirectSwitch() {
        var theme by mutableStateOf("Light")
        composeTestRule.setContent {
            ThemeTransitionHost(
                targetState = theme,
                style = ThemeSwitchStyle.SnapshotCrossfade,
                allowSnapshot = false,
                reducedMotion = false,
                captureSnapshot = { ImageBitmap(16, 16) },
            ) { rendered ->
                Text("theme_$rendered")
            }
        }
        composeTestRule.onNodeWithText("theme_Light").assertIsDisplayed()

        theme = "Dark"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("theme_Dark").assertIsDisplayed()
        composeTestRule.onNodeWithTag(THEME_SNAPSHOT_OVERLAY_TAG).assertDoesNotExist()
    }

    @Test
    fun successfulSnapshot_showsOverlayMidTransitionAndReleasesOnFinish() {
        var theme by mutableStateOf("Material")
        composeTestRule.setContent {
            ThemeTransitionHost(
                targetState = theme,
                style = ThemeSwitchStyle.SnapshotCrossfade,
                allowSnapshot = true,
                reducedMotion = false,
                fadeDurationMillis = 220,
                captureSnapshot = { ImageBitmap(16, 16) },
            ) { rendered ->
                Text("theme_$rendered")
            }
        }
        composeTestRule.onNodeWithText("theme_Material").assertIsDisplayed()

        composeTestRule.mainClock.autoAdvance = false
        theme = "Nothing"
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.onNodeWithText("theme_Nothing").assertIsDisplayed()
        composeTestRule.onNodeWithTag(THEME_SNAPSHOT_OVERLAY_TAG).assertIsDisplayed()

        composeTestRule.mainClock.advanceTimeBy(220L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("theme_Nothing").assertIsDisplayed()
        composeTestRule.onNodeWithTag(THEME_SNAPSHOT_OVERLAY_TAG).assertDoesNotExist()
    }

    @Test
    fun interruptingMidAnimationAt50ms_settlesOnLatestThemeAndReleasesOverlay() {
        var theme by mutableStateOf("T0")
        composeTestRule.setContent {
            ThemeTransitionHost(
                targetState = theme,
                style = ThemeSwitchStyle.SnapshotCrossfade,
                allowSnapshot = true,
                reducedMotion = false,
                fadeDurationMillis = 220,
                captureSnapshot = { ImageBitmap(16, 16) },
            ) { rendered ->
                Text("theme_$rendered")
            }
        }
        composeTestRule.onNodeWithText("theme_T0").assertIsDisplayed()

        composeTestRule.mainClock.autoAdvance = false
        theme = "T1"
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(50L)
        composeTestRule.onNodeWithTag(THEME_SNAPSHOT_OVERLAY_TAG).assertIsDisplayed()

        theme = "T2"
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(50L)
        composeTestRule.onNodeWithText("theme_T2").assertIsDisplayed()
        composeTestRule.onNodeWithTag(THEME_SNAPSHOT_OVERLAY_TAG).assertIsDisplayed()

        composeTestRule.mainClock.advanceTimeBy(300L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("theme_T2").assertIsDisplayed()
        composeTestRule.onNodeWithTag(THEME_SNAPSHOT_OVERLAY_TAG).assertDoesNotExist()
    }

    @Test
    fun enablingReducedMotionMidTransition_clearsOverlayImmediately() {
        var theme by mutableStateOf("T0")
        var reduced by mutableStateOf(false)
        composeTestRule.setContent {
            ThemeTransitionHost(
                targetState = theme,
                style = ThemeSwitchStyle.SnapshotCrossfade,
                allowSnapshot = true,
                reducedMotion = reduced,
                fadeDurationMillis = 220,
                captureSnapshot = { ImageBitmap(16, 16) },
            ) { rendered ->
                Text("theme_$rendered")
            }
        }
        composeTestRule.onNodeWithText("theme_T0").assertIsDisplayed()

        composeTestRule.mainClock.autoAdvance = false
        theme = "T1"
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(60L)
        composeTestRule.onNodeWithTag(THEME_SNAPSHOT_OVERLAY_TAG).assertIsDisplayed()

        reduced = true
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithText("theme_T1").assertIsDisplayed()
        composeTestRule.onNodeWithTag(THEME_SNAPSHOT_OVERLAY_TAG).assertDoesNotExist()
    }

    @Test
    fun captureFailureAndTimeout_degradeCleanlyToDirectSwitch() {
        var theme by mutableStateOf("T0")
        var shouldThrow by mutableStateOf(true)
        composeTestRule.setContent {
            ThemeTransitionHost(
                targetState = theme,
                style = ThemeSwitchStyle.SnapshotCrossfade,
                allowSnapshot = true,
                reducedMotion = false,
                captureTimeoutMillis = 60L,
                captureSnapshot = {
                    if (shouldThrow) error("capture failed")
                    delay(500L)
                    ImageBitmap(16, 16)
                },
            ) { rendered ->
                Text("theme_$rendered")
            }
        }
        composeTestRule.onNodeWithText("theme_T0").assertIsDisplayed()

        // 捕获抛异常 -> 直接降级显示 T1
        theme = "T1"
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("theme_T1").assertIsDisplayed()
        composeTestRule.onNodeWithTag(THEME_SNAPSHOT_OVERLAY_TAG).assertDoesNotExist()

        // 捕获超时 -> 推进虚拟时钟超过 60ms 超时阈值后降级显示 T2
        shouldThrow = false
        theme = "T2"
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("theme_T2").assertIsDisplayed()
        composeTestRule.onNodeWithTag(THEME_SNAPSHOT_OVERLAY_TAG).assertDoesNotExist()
    }

    @Test
    fun captureCancellationDuringRapidSwitch_doesNotCommitStaleTheme() {
        val firstCapture = CompletableDeferred<ImageBitmap?>()
        var captureCount = 0
        var theme by mutableStateOf("T0")
        composeTestRule.setContent {
            ThemeTransitionHost(
                targetState = theme,
                style = ThemeSwitchStyle.SnapshotCrossfade,
                allowSnapshot = true,
                reducedMotion = false,
                fadeDurationMillis = 120,
                captureSnapshot = {
                    captureCount += 1
                    if (captureCount == 1) firstCapture.await() else ImageBitmap(16, 16)
                },
            ) { rendered ->
                Text("theme_$rendered")
            }
        }
        composeTestRule.onNodeWithText("theme_T0").assertIsDisplayed()

        theme = "T1"
        composeTestRule.runOnIdle {
            theme = "T2"
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("theme_T2").assertIsDisplayed()
        composeTestRule.onNodeWithTag(THEME_SNAPSHOT_OVERLAY_TAG).assertDoesNotExist()
    }

    @Test
    fun shouldAllowThemeSnapshot_blocksNativeMapAndVisibleNativeTabBar() {
        assertTrue(shouldAllowThemeSnapshot(ScreenKey.Home, showTabBar = true, tabBarSupportsSnapshot = true))
        assertTrue(shouldAllowThemeSnapshot(ScreenKey.More, showTabBar = false, tabBarSupportsSnapshot = false))
        assertFalse(shouldAllowThemeSnapshot(ScreenKey.Home, showTabBar = true, tabBarSupportsSnapshot = false))
        assertFalse(shouldAllowThemeSnapshot(ScreenKey.RoutePlan, showTabBar = true, tabBarSupportsSnapshot = true))
        assertFalse(shouldAllowThemeSnapshot(ScreenKey.RoutePlan, showTabBar = false, tabBarSupportsSnapshot = true))
    }

    @Test
    fun realCapture_settlesOnLatestThemeWithinCaptureAndFadeBudget() {
        var theme by mutableStateOf("day")
        composeTestRule.setContent {
            ThemeTransitionHost(
                targetState = theme,
                style = ThemeSwitchStyle.SnapshotCrossfade,
                allowSnapshot = true,
                reducedMotion = false,
            ) { Text(it) }
        }
        composeTestRule.onNodeWithText("day").assertIsDisplayed()
        // Robolectric 可能不提交硬件绘制。覆盖实际图层路径以及没有绘制时的超时回退。
        theme = "night"
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(450L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("night").assertIsDisplayed()
        composeTestRule.onNodeWithTag(THEME_SNAPSHOT_OVERLAY_TAG).assertDoesNotExist()
    }
}
