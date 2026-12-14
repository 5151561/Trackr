package com.trackr.ui.motion

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.trackr.core.designsystem.component.LocalSharedTransitionScope
import com.trackr.core.designsystem.component.TrackrPanelTransition
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.UiMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalSharedTransitionApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TrackrSharedElementsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun sharedOriginRegistry_disambiguatesOriginsAndRejectsMismatches() {
        val registry = SharedOriginRegistry()
        assertNull(registry.resolveLineKey("shanghai", "71", "s5"))

        val favKey = TrackrSharedKey.LineBadge(SharedOrigin.HomeFavorite, "shanghai", "71", "s5", "stop_f1")
        val nearbyKey = TrackrSharedKey.LineBadge(SharedOrigin.HomeNearby, "shanghai", "71", "s5", "nearby_s5:71")
        assertNotEquals(favKey, nearbyKey)

        registry.recordLineOpen(favKey)
        assertEquals(favKey, registry.resolveLineKey("shanghai", "71", "s5"))
        assertEquals(true, registry.isActiveLineKey(favKey))
        // 详情页消费单次入场来源后，新进入不会误复用，但返回共享锚点仍保持活跃直至详情页释放
        registry.clearIfCurrent(favKey)
        assertNull(registry.resolveLineKey("shanghai", "71", "s5"))
        assertEquals(true, registry.isActiveLineKey(favKey))
        registry.releaseActiveAnchor(favKey)
        assertEquals(false, registry.isActiveLineKey(favKey))

        registry.recordLineOpen(favKey)
        assertNull(registry.resolveLineKey("shanghai", "71", "s9"))
        assertNull(registry.resolveLineKey("beijing", "71", "s5"))
        assertNull(registry.resolveLineKey("shanghai", "99", "s5"))

        val stopKey = TrackrSharedKey.LineBadge(SharedOrigin.StopDetail, "", "71", "s5", "row_71")
        registry.recordLineOpen(stopKey)
        assertEquals(stopKey, registry.resolveLineKey("shanghai", "71", "s5"))

        registry.clearIfCurrent(favKey)
        assertEquals(stopKey, registry.resolveLineKey("shanghai", "71", "s5"))
        registry.clearIfCurrent(stopKey)
        assertNull(registry.resolveLineKey("shanghai", "71", "s5"))
    }

    @Test
    fun sharedBoundsInPanelTransition_handlesMatchMidFrameAndDisappearedTarget() {
        var step by mutableStateOf(0)
        var targetDisappeared by mutableStateOf(false)
        val busKey = TrackrSharedKey.BusItem(lineId = "line_1", busId = "bus_A")

        composeTestRule.setContent {
            TrackrTheme {
                SharedTransitionLayout {
                    CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                        TrackrPanelTransition(
                            targetState = step,
                            depthOf = { it },
                        ) { rendered ->
                            when (rendered) {
                                0 -> Text(
                                    text = "list_bus_A",
                                    modifier = Modifier.trackrSharedBounds(busKey, clipShape = CircleShape),
                                )
                                else -> Text(
                                    text = if (targetDisappeared) "bus_gone" else "follow_bus_A",
                                    modifier = Modifier.trackrSharedBounds(
                                        key = if (targetDisappeared) null else busKey,
                                        clipShape = CircleShape,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
        composeTestRule.onNodeWithText("list_bus_A").assertIsDisplayed()

        composeTestRule.mainClock.autoAdvance = false
        step = 1
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.onNodeWithText("follow_bus_A").assertExists()



        // 过渡尚未结束时模拟后台轮询车辆消失：目标 key 置 null 后正常降级，无崩溃或残影
        targetDisappeared = true
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(600L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("bus_gone").assertIsDisplayed()
    }

    @Test
    fun reducedMotionAndElderMode_andMissingScope_degradeWithoutCrash() {
        var mode by mutableStateOf(UiMode.Standard)
        var reduced by mutableStateOf(true)
        var step by mutableStateOf(0)
        val busKey = TrackrSharedKey.BusItem(lineId = "line_1", busId = "bus_B")

        composeTestRule.setContent {
            TrackrTheme(uiMode = mode, reducedMotion = reduced) {
                // 无 SharedTransitionLayout 外层时也能安全退化为 no-op
                TrackrPanelTransition(targetState = step, depthOf = { it }) { rendered ->
                    Text(
                        text = "step_$rendered",
                        modifier = Modifier.trackrSharedBounds(busKey),
                    )
                }
            }
        }
        composeTestRule.onNodeWithText("step_0").assertIsDisplayed()

        step = 1
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("step_1").assertIsDisplayed()

        reduced = false
        mode = UiMode.Elder
        step = 0
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("step_0").assertIsDisplayed()
    }
}
