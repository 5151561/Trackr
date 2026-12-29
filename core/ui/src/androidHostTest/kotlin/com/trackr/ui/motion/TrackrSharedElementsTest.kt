package com.trackr.ui.motion

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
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
    fun busSharedOriginState_mountsOnDemandAndIsolatesRapidSwitch() {
        val originState = BusSharedOriginState()
        val keyA = TrackrSharedKey.BusItem("line_1", "bus_A")
        val keyB = TrackrSharedKey.BusItem("line_1", "bus_B")

        assertEquals(false, originState.isActive(keyA))
        assertEquals(false, originState.isActive(keyB))

        originState.activate(keyA)
        assertEquals(true, originState.isActive(keyA))
        assertEquals(false, originState.isActive(keyB))

        // 快速从 A 切到 B：随后 A 退场释放不得误清 B
        originState.activate(keyB)
        originState.release(keyA)
        assertEquals(false, originState.isActive(keyA))
        assertEquals(true, originState.isActive(keyB))

        // B 退出后回到 0 挂载
        originState.release(keyB)
        assertEquals(false, originState.isActive(keyB))
    }

    @Test
    fun onDemandSharedLauncher_nonSharedActionCancelsPendingSharedActionAndReleasesAnchor() {
        val executed = mutableListOf<String>()
        val released = mutableListOf<String>()
        lateinit var launcher: OnDemandSharedLauncher

        composeTestRule.setContent {
            TrackrTheme {
                SharedTransitionLayout {
                    CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                        launcher = rememberOnDemandSharedLauncher()
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.autoAdvance = false

        // 先点带共享元素的 A（等待下一帧）
        launcher(
            hasAnchor = true,
            activate = {},
            canProceed = { true },
            release = { released += "A" },
            action = { executed += "A" },
        )
        // 下一帧到达前，再点不带共享元素的 B（立即执行，且必须取消 A 并释放 A 的锚点）
        launcher(
            hasAnchor = false,
            activate = {},
            canProceed = { true },
            release = { released += "B" },
            action = { executed += "B" },
        )
        assertEquals(listOf("B"), executed)
        assertEquals(listOf("A"), released)

        // 推进多帧，A 不得晚于 B 执行
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(listOf("B"), executed)
        assertEquals(listOf("A"), released)
    }

    @Test
    fun onDemandSharedLauncher_disposeBeforeNextFrameCancelsAndReleasesAnchor() {
        val executed = mutableListOf<String>()
        val released = mutableListOf<String>()
        var mounted by mutableStateOf(true)
        lateinit var launcher: OnDemandSharedLauncher

        composeTestRule.setContent {
            TrackrTheme {
                SharedTransitionLayout {
                    CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                        if (mounted) {
                            launcher = rememberOnDemandSharedLauncher()
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        composeTestRule.mainClock.autoAdvance = false

        launcher(
            hasAnchor = true,
            activate = {},
            canProceed = { true },
            release = { released += "A" },
            action = { executed += "A" },
        )
        // 等待下一帧期间离开组合：必须可靠释放锚点且不再执行 A
        mounted = false
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.mainClock.advanceTimeByFrame()

        assertEquals(emptyList<String>(), executed)
        assertEquals(listOf("A"), released)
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
