package com.trackr.ui.motion

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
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

    @Composable
    private fun IsolatedCandidateRow(
        index: Int,
        key: TrackrSharedKey.LineBadge,
        registry: SharedOriginRegistry,
        onRecompose: (Int) -> Unit,
    ) {
        SideEffect { onRecompose(index) }
        Text(
            text = "row_$index",
            modifier = Modifier.trackrLineOriginSharedBounds(key = key, originRegistry = registry),
        )
    }

    @Test
    fun lineOriginSharedBounds_isolatesRecompositionPerKey() {
        val registry = SharedOriginRegistry(denseListsEnabled = true)
        val keys = (1..4).map { idx ->
            TrackrSharedKey.LineBadge(SharedOrigin.HomeNearby, "shanghai", "line_$idx", "s1", "inst_$idx")
        }
        val recompositions = IntArray(keys.size)
        val onRecompose: (Int) -> Unit = { idx -> recompositions[idx]++ }

        composeTestRule.setContent {
            TrackrTheme {
                SharedTransitionLayout {
                    CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                        Column {
                            keys.forEachIndexed { index, key ->
                                IsolatedCandidateRow(
                                    index = index,
                                    key = key,
                                    registry = registry,
                                    onRecompose = onRecompose,
                                )
                            }
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        val baseline = recompositions.copyOf()

        // 点击第 0 条线路：仅第 0 条重组以挂载 sharedBounds，无关行 1..3 不重组
        registry.recordLineOpen(keys[0])
        Snapshot.sendApplyNotifications()
        composeTestRule.waitForIdle()

        assertEquals(baseline[0] + 1, recompositions[0])
        for (i in 1 until keys.size) {
            assertEquals("Row $i should not recompose when row 0 is activated", baseline[i], recompositions[i])
        }

        // 释放第 0 条：同样只影响第 0 条
        registry.releaseActiveAnchor(keys[0])
        Snapshot.sendApplyNotifications()
        composeTestRule.waitForIdle()

        assertEquals(baseline[0] + 2, recompositions[0])
        for (i in 1 until keys.size) {
            assertEquals("Row $i should not recompose when row 0 is released", baseline[i], recompositions[i])
        }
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
    fun onDemandBusSharedBounds_interpolatesBoundsMidFrame() {
        val originState = BusSharedOriginState()
        var step by mutableStateOf(0)
        val busKey = TrackrSharedKey.BusItem("line_1", "bus_04")

        composeTestRule.setContent {
            TrackrTheme {
                SharedTransitionLayout(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalSharedTransitionScope provides this) {
                        TrackrPanelTransition(
                            targetState = step,
                            depthOf = { it },
                            modifier = Modifier.fillMaxSize(),
                        ) { rendered ->
                            Box(Modifier.fillMaxSize()) {
                                if (rendered == 0) {
                                    Text(
                                        text = "plate_04",
                                        modifier = Modifier
                                            .align(Alignment.TopStart)
                                            .padding(top = 12.dp, start = 12.dp)
                                            .trackrBusOriginSharedBounds(busKey, originState)
                                            .testTag("src_plate_04"),
                                    )
                                } else {
                                    Text(
                                        text = "plate_04",
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(bottom = 12.dp, end = 12.dp)
                                            .trackrSharedBounds(busKey)
                                            .testTag("dst_plate_04"),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()
        val startBounds = composeTestRule.onNodeWithTag("src_plate_04").getUnclippedBoundsInRoot()

        composeTestRule.mainClock.autoAdvance = false
        // 第 1 帧：先点亮源端单个锚点（与 rememberOnDemandSharedLauncher 一致），让 SharedElement 记录起点 bounds
        originState.activate(busKey)
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeByFrame()

        // 下一帧：启动面板切换，验证 SharedElement 从起点向终点完成真实几何插值
        step = 1
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(100L)
        composeTestRule.mainClock.advanceTimeByFrame()

        val midBounds = composeTestRule.onNodeWithTag("dst_plate_04").getUnclippedBoundsInRoot()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.mainClock.advanceTimeByFrame()
        val endBounds = composeTestRule.onNodeWithTag("dst_plate_04").getUnclippedBoundsInRoot()

        // 验证共享元素真实完成了位置过渡（中间帧落在起点与终点之间，而非直接跳变）
        assertEquals(
            "Expected endBounds.top (${endBounds.top}) > startBounds.top (${startBounds.top}) + 100.dp",
            true,
            endBounds.top > startBounds.top + 100.dp,
        )
        assertEquals(
            "Expected midBounds.top (${midBounds.top}) strictly between start (${startBounds.top}) and end (${endBounds.top})",
            true,
            midBounds.top > startBounds.top && midBounds.top < endBounds.top,
        )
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

    @Test
    fun preActivateLineAnchor_skipsExtraFrameWhenMountedAndCleansUpOnCancel() {
        val registry = SharedOriginRegistry()
        val key = TrackrSharedKey.LineBadge(SharedOrigin.HomeFavorite, "putian", "331", "s1", "stop_331")

        // 1. 按下预激活后取消（如滑动）：未触发导航时立即释放
        registry.preActivateLineAnchor(key)
        assertEquals(true, registry.isActiveLineKey(key))
        assertEquals(false, registry.isAnchorMounted(key))
        registry.markAnchorMounted(key)
        assertEquals(true, registry.isAnchorMounted(key))
        registry.cancelPreActivatedAnchor(key)
        assertEquals(false, registry.isActiveLineKey(key))
        assertEquals(false, registry.isAnchorMounted(key))

        // 2. 预激活并已落位后触发点击：OnDemandSharedLauncher 同帧同步执行，无需等待下一帧
        var launcher: OnDemandSharedLauncher? = null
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

        registry.preActivateLineAnchor(key)
        registry.markAnchorMounted(key)
        val executed = mutableListOf<String>()
        launcher!!.invoke(
            hasAnchor = true,
            activate = { registry.recordLineOpen(key) },
            canProceed = { true },
            release = { registry.releaseActiveAnchor(key) },
            action = { executed += "open_331" },
            isAlreadyMounted = { registry.isAnchorMounted(key) },
        )
        // 未推进时钟即可同步完成导航，且已登记的导航锚点不会被迟到的取消手势误清
        assertEquals(listOf("open_331"), executed)
        registry.cancelPreActivatedAnchor(key)
        assertEquals(true, registry.isActiveLineKey(key))
        assertEquals(key, registry.resolveLineKey("putian", "331", "s1"))
    }
}
