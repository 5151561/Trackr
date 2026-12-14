package com.trackr.ui.screens.linedetail

import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import com.trackr.core.designsystem.component.TrackrPanelTransition
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.LiveBus
import com.trackr.core.model.UiMode
import com.trackr.core.model.UxProfile
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LinePanelTransitionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun exitingBusFollow_retainsExitSnapshotWhenFollowedBusIdClearedImmediately() {
        val bus = LiveBus(busId = "bus-42", plateOrFleetNo = "粤B12345", order = 3, etaSeconds = 180)
        var mode by mutableStateOf(PanelMode.BUS_FOLLOW)
        var followedBusId by mutableStateOf<String?>(bus.busId)
        var followedBus by mutableStateOf<LiveBus?>(bus)

        composeTestRule.setContent {
            TrackrTheme(uiMode = UiMode.Standard, uxProfile = UxProfile.NothingOs, reducedMotion = false) {
                val transitionState = rememberFollowedBusTransitionState(
                    activeMode = mode,
                    activeFollowedBusId = followedBusId,
                    activeFollowedBus = followedBus,
                )
                TrackrPanelTransition(
                    targetState = LinePanelKey(
                        mode = mode,
                        followedBusId = if (mode == PanelMode.BUS_FOLLOW) followedBusId else null,
                    ),
                    depthOf = { linePanelDepth(it.mode) },
                ) { key ->
                    transitionState.ReleaseExitSnapshotOnDispose(key)
                    when (key.mode) {
                        PanelMode.BUS_FOLLOW -> {
                            val rendered = transitionState.busFor(key)
                            Text(rendered?.plateOrFleetNo ?: "BUS_GONE")
                        }
                        PanelMode.BUS_LIST -> Text("BUS_LIST_VIEW")
                        PanelMode.STATION_CARD -> Text("STATION_CARD_VIEW")
                    }
                }
            }
        }

        composeTestRule.onNodeWithText("粤B12345").assertIsDisplayed()

        // 模拟 ViewModel 退出单车跟随时立即清空 followedBusId = null
        composeTestRule.mainClock.autoAdvance = false
        mode = PanelMode.BUS_LIST
        followedBusId = null
        followedBus = null
        Snapshot.sendApplyNotifications()

        // 过渡中途：退出中的 BUS_FOLLOW 仍显示快照车牌，不会闪出 BUS_GONE
        composeTestRule.mainClock.advanceTimeBy(60)
        composeTestRule.onNodeWithText("BUS_GONE").assertDoesNotExist()
        composeTestRule.onNodeWithText("粤B12345").assertExists()

        // 过渡结束后：稳定停留在 BUS_LIST
        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("BUS_LIST_VIEW").assertIsDisplayed()
        composeTestRule.onNodeWithText("粤B12345").assertDoesNotExist()
        composeTestRule.onNodeWithText("BUS_GONE").assertDoesNotExist()
    }

    @Test
    fun rapidSwitchBusAToBackToBusB_isolatesSnapshotsPerBusId() {
        val busA = LiveBus(busId = "bus-A", plateOrFleetNo = "粤A11111", order = 2, etaSeconds = 120)
        val busB = LiveBus(busId = "bus-B", plateOrFleetNo = "粤B22222", order = 4, etaSeconds = 240)
        var mode by mutableStateOf(PanelMode.BUS_FOLLOW)
        var followedBusId by mutableStateOf<String?>(busA.busId)
        var followedBus by mutableStateOf<LiveBus?>(busA)

        composeTestRule.setContent {
            TrackrTheme(uiMode = UiMode.Standard, uxProfile = UxProfile.NothingOs, reducedMotion = false) {
                val transitionState = rememberFollowedBusTransitionState(
                    activeMode = mode,
                    activeFollowedBusId = followedBusId,
                    activeFollowedBus = followedBus,
                )
                TrackrPanelTransition(
                    targetState = LinePanelKey(
                        mode = mode,
                        followedBusId = if (mode == PanelMode.BUS_FOLLOW) followedBusId else null,
                    ),
                    depthOf = { linePanelDepth(it.mode) },
                ) { key ->
                    transitionState.ReleaseExitSnapshotOnDispose(key)
                    when (key.mode) {
                        PanelMode.BUS_FOLLOW -> {
                            val rendered = transitionState.busFor(key)
                            Text("${key.followedBusId}:${rendered?.plateOrFleetNo ?: "GONE"}")
                        }
                        PanelMode.BUS_LIST -> Text("BUS_LIST_VIEW")
                        PanelMode.STATION_CARD -> Text("STATION_CARD_VIEW")
                    }
                }
            }
        }

        composeTestRule.onNodeWithText("bus-A:粤A11111").assertIsDisplayed()

        // A 退场中途立刻切入 B
        composeTestRule.mainClock.autoAdvance = false
        mode = PanelMode.BUS_LIST
        followedBusId = null
        followedBus = null
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(40)

        mode = PanelMode.BUS_FOLLOW
        followedBusId = busB.busId
        followedBus = busB
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(40)

        // 绝不出现串味（bus-A 渲染出 bus-B 的车牌）
        composeTestRule.onNodeWithText("bus-A:粤B22222").assertDoesNotExist()
        composeTestRule.onNodeWithText("bus-B:粤A11111").assertDoesNotExist()

        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("bus-B:粤B22222").assertIsDisplayed()
        composeTestRule.onNodeWithText("bus-A:粤A11111").assertDoesNotExist()
    }

    @Test
    fun busDisappearsBeforeBack_doesNotResurrectStaleSnapshotOnExit() {
        val busA = LiveBus(busId = "bus-A", plateOrFleetNo = "粤A11111", order = 2, etaSeconds = 120)
        var mode by mutableStateOf(PanelMode.BUS_FOLLOW)
        var followedBusId by mutableStateOf<String?>(busA.busId)
        var followedBus by mutableStateOf<LiveBus?>(busA)

        composeTestRule.setContent {
            TrackrTheme(uiMode = UiMode.Standard, uxProfile = UxProfile.NothingOs, reducedMotion = false) {
                val transitionState = rememberFollowedBusTransitionState(
                    activeMode = mode,
                    activeFollowedBusId = followedBusId,
                    activeFollowedBus = followedBus,
                )
                TrackrPanelTransition(
                    targetState = LinePanelKey(
                        mode = mode,
                        followedBusId = if (mode == PanelMode.BUS_FOLLOW) followedBusId else null,
                    ),
                    depthOf = { linePanelDepth(it.mode) },
                ) { key ->
                    transitionState.ReleaseExitSnapshotOnDispose(key)
                    when (key.mode) {
                        PanelMode.BUS_FOLLOW -> {
                            val rendered = transitionState.busFor(key)
                            Text(rendered?.plateOrFleetNo ?: "BUS_GONE")
                        }
                        PanelMode.BUS_LIST -> Text("BUS_LIST_VIEW")
                        PanelMode.STATION_CARD -> Text("STATION_CARD_VIEW")
                    }
                }
            }
        }

        // 车辆在活跃期真实消失
        followedBus = null
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("BUS_GONE").assertIsDisplayed()

        // 此时再按返回，不应复活之前缓存的粤A11111
        composeTestRule.mainClock.autoAdvance = false
        mode = PanelMode.BUS_LIST
        followedBusId = null
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(50)
        composeTestRule.onNodeWithText("粤A11111").assertDoesNotExist()

        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("BUS_LIST_VIEW").assertIsDisplayed()
    }

    @Test
    fun dashboardBusListToFollow_keepsBusListInExitingLayerWithoutFlashingStationCard() {
        var panelMode by mutableStateOf(PanelMode.BUS_LIST)
        var followBackTo by mutableStateOf(PanelMode.BUS_LIST)

        composeTestRule.setContent {
            TrackrTheme(uiMode = UiMode.Standard, uxProfile = UxProfile.NothingOs, reducedMotion = false) {
                val outerKey = LinePanelKey(
                    mode = if (panelMode == PanelMode.BUS_FOLLOW) PanelMode.BUS_FOLLOW else PanelMode.STATION_CARD,
                    followedBusId = if (panelMode == PanelMode.BUS_FOLLOW) "bus-1" else null,
                )
                TrackrPanelTransition(
                    targetState = outerKey,
                    depthOf = { linePanelDepth(it.mode) },
                    animateSize = false,
                ) { renderedOuter ->
                    if (renderedOuter.mode == PanelMode.BUS_FOLLOW) {
                        Text("FOLLOW_LAYER")
                    } else {
                        val dashCardMode = when (panelMode) {
                            PanelMode.BUS_FOLLOW -> followBackTo
                            else -> panelMode
                        }
                        TrackrPanelTransition(
                            targetState = dashCardMode,
                            depthOf = ::linePanelDepth,
                        ) { renderedCard ->
                            when (renderedCard) {
                                PanelMode.BUS_LIST -> Text("BUS_LIST_CARD")
                                else -> Text("STATION_CARD")
                            }
                        }
                    }
                }
            }
        }

        composeTestRule.onNodeWithText("BUS_LIST_CARD").assertIsDisplayed()

        // 从全部车辆进入单车跟随：过渡中途绝不能混入 STATION_CARD
        composeTestRule.mainClock.autoAdvance = false
        followBackTo = PanelMode.BUS_LIST
        panelMode = PanelMode.BUS_FOLLOW
        Snapshot.sendApplyNotifications()
        composeTestRule.mainClock.advanceTimeBy(60)
        composeTestRule.onNodeWithText("BUS_LIST_CARD").assertExists()
        composeTestRule.onNodeWithText("FOLLOW_LAYER").assertExists()
        composeTestRule.onNodeWithText("STATION_CARD").assertDoesNotExist()

        composeTestRule.mainClock.advanceTimeBy(500)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("FOLLOW_LAYER").assertIsDisplayed()
        composeTestRule.onNodeWithText("STATION_CARD").assertDoesNotExist()
    }
}
