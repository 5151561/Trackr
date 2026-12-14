package com.trackr.core.designsystem.component

import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.rememberSystemReducedMotion
import com.trackr.core.model.UiMode
import com.trackr.core.model.UxProfile
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrackrMotionContainersTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun panelTransition_rapidSwitchesSettleOnFinalStateWithoutStaleContent() {
        var step by mutableIntStateOf(0)
        composeTestRule.setContent {
            TrackrTheme(uiMode = UiMode.Standard, uxProfile = UxProfile.NothingOs, reducedMotion = false) {
                TrackrPanelTransition(
                    targetState = step,
                    depthOf = { it },
                ) { current ->
                    Text("panel_$current")
                }
            }
        }
        composeTestRule.onNodeWithText("panel_0").assertIsDisplayed()

        // 连续快速切换（打断前一个过渡）
        composeTestRule.mainClock.autoAdvance = false
        step = 1
        composeTestRule.mainClock.advanceTimeBy(50)
        step = 2
        composeTestRule.mainClock.advanceTimeBy(50)
        step = 0
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("panel_0").assertIsDisplayed()
        composeTestRule.onNodeWithText("panel_1").assertDoesNotExist()
        composeTestRule.onNodeWithText("panel_2").assertDoesNotExist()
    }

    @Test
    fun panelTransition_reducedMotionSwitchesImmediately() {
        var step by mutableIntStateOf(0)
        composeTestRule.setContent {
            TrackrTheme(uiMode = UiMode.Standard, uxProfile = UxProfile.MaterialDefault, reducedMotion = true) {
                TrackrPanelTransition(
                    targetState = step,
                    depthOf = { it },
                ) { current ->
                    Text("reduced_$current")
                }
            }
        }
        composeTestRule.waitForIdle()
        val beforeMs = composeTestRule.mainClock.currentTime
        step = 1
        composeTestRule.waitForIdle()

        val elapsed = composeTestRule.mainClock.currentTime - beforeMs
        assertTrue("reducedMotion should switch without animation delay, elapsed=${elapsed}ms", elapsed <= 32L)
        composeTestRule.onNodeWithText("reduced_1").assertIsDisplayed()
        composeTestRule.onNodeWithText("reduced_0").assertDoesNotExist()
    }

    @Test
    fun expandableSection_reducedMotionTogglesImmediately() {
        var expanded by mutableStateOf(true)
        composeTestRule.setContent {
            TrackrTheme(uiMode = UiMode.Standard, uxProfile = UxProfile.NothingOs, reducedMotion = true) {
                TrackrExpandableSection(expanded = expanded) {
                    Text("expandable_body")
                }
            }
        }
        composeTestRule.onNodeWithText("expandable_body").assertIsDisplayed()

        composeTestRule.waitForIdle()
        val beforeMs = composeTestRule.mainClock.currentTime
        expanded = false
        composeTestRule.waitForIdle()

        val elapsed = composeTestRule.mainClock.currentTime - beforeMs
        assertTrue("reducedMotion should collapse without animation delay, elapsed=${elapsed}ms", elapsed <= 32L)
        composeTestRule.onNodeWithText("expandable_body").assertDoesNotExist()
    }

    @Test
    fun panelTransition_animateSizeFalseSnapsHeightImmediately() {
        var tall by mutableStateOf(false)
        composeTestRule.setContent {
            TrackrTheme(uiMode = UiMode.Standard, uxProfile = UxProfile.MaterialDefault, reducedMotion = false) {
                TrackrPanelTransition(
                    targetState = tall,
                    depthOf = { if (it) 1 else 0 },
                    animateSize = false,
                    modifier = Modifier.testTag("no_size_anim_container"),
                ) { isTall ->
                    Box(Modifier.width(100.dp).height(if (isTall) 180.dp else 40.dp))
                }
            }
        }
        composeTestRule.onNodeWithTag("no_size_anim_container").assertHeightIsEqualTo(40.dp)

        // 切到 180dp 后仅推进极短时间（仍在 260ms 淡入淡出中途），若 SizeTransform 已正确置 null，容器高度应直接落到 180dp
        composeTestRule.mainClock.autoAdvance = false
        tall = true
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(32)
        composeTestRule.onNodeWithTag("no_size_anim_container").assertHeightIsEqualTo(180.dp)
    }

    @Test
    fun systemReducedMotion_updatesDynamicallyWhenAnimatorDurationScaleChanges() {
        var contextRef: android.content.Context? = null
        composeTestRule.setContent {
            contextRef = LocalContext.current
            val reduced = rememberSystemReducedMotion()
            Text("sys_reduced=$reduced")
        }
        val context = requireNotNull(contextRef)
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        context.contentResolver.notifyChange(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            null,
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("sys_reduced=false").assertIsDisplayed()

        // 运行期开启系统「移除动画」
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        context.contentResolver.notifyChange(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            null,
        )
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("sys_reduced=true").assertIsDisplayed()

        // 还原设置，避免影响同进程后续测试
        Settings.Global.putFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }
}
