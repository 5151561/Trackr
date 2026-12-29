package com.trackr.ui.screens.linedetail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.BusStop
import com.trackr.core.model.ComponentSlot
import com.trackr.core.model.ComponentStyle
import com.trackr.core.model.LineOperatingState
import com.trackr.core.model.LiveBus
import com.trackr.core.model.RailMode
import com.trackr.core.model.TrackingSessionState
import com.trackr.core.model.UxProfile
import com.trackr.core.model.VisualStyle
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 线路详情跨主题一致性契约测试：
 * 覆盖 Material/Classic、Nothing/Bento 以及正反组件混搭（Material + Bento linePanel、Nothing + Classic linePanel），
 * 证明同一份 [LineDetailUiState] 在四套组合下给出一致的到站业务结论与交互事件。
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "zh-rCN-w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LineDetailThemeParityTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private data class ProfileCase(
        val name: String,
        val profile: UxProfile,
        val usesDashboardPanel: Boolean,
        val usesBentoActionBar: Boolean,
    )

    private val profiles = listOf(
        ProfileCase(
            name = "Material/Classic",
            profile = UxProfile.MaterialDefault,
            usesDashboardPanel = false,
            usesBentoActionBar = false,
        ),
        ProfileCase(
            name = "Nothing/Bento",
            profile = UxProfile.NothingOs,
            usesDashboardPanel = true,
            usesBentoActionBar = true,
        ),
        ProfileCase(
            name = "Material+DashboardLinePanel",
            profile = UxProfile(
                baseStyle = VisualStyle.Material,
                components = mapOf(ComponentSlot.LinePanel to ComponentStyle.Bento),
            ),
            usesDashboardPanel = true,
            usesBentoActionBar = false,
        ),
        ProfileCase(
            name = "Nothing+CardLinePanel",
            profile = UxProfile(
                baseStyle = VisualStyle.Nothing,
                components = mapOf(ComponentSlot.LinePanel to ComponentStyle.Classic),
            ),
            usesDashboardPanel = false,
            usesBentoActionBar = true,
        ),
    )

    private val eveningLine = BusLineDirection(
        lineId = "line_23",
        name = "23夜班",
        direction = 0,
        startStop = "起点",
        endStop = "终点",
        firstTime = "19:10",
        lastTime = "22:45",
        price = "2元",
    )

    private val reverseLine = eveningLine.copy(
        lineId = "line_23_rev",
        direction = 1,
        startStop = "终点",
        endStop = "起点",
    )

    private val crossMidnightLine = eveningLine.copy(
        lineId = "line_night",
        name = "夜班1路",
        firstTime = "19:10",
        lastTime = "01:15",
    )

    private val stops = listOf(
        BusStop(stopId = "s1", name = "起点", order = 1),
        BusStop(stopId = "s2", name = "人民广场", order = 2),
        BusStop(stopId = "s3", name = "市民中心", order = 3),
        BusStop(stopId = "s4", name = "会展中心", order = 4),
        BusStop(stopId = "s5", name = "科技园", order = 5),
        BusStop(stopId = "s6", name = "南山书城", order = 6),
        BusStop(stopId = "s7", name = "终点", order = 7),
    )

    private val followUpRoutes = listOf(
        FollowUpRouteOption(
            id = "route_home",
            name = "回家换乘",
            subtitle = "M194 · 科技园 → 海岸城",
            isWatchTogether = false,
        )
    )

    private fun localTimeMillis(hour: Int, minute: Int, second: Int = 0): Long =
        LocalDateTime(2026, 6, 15, hour, minute, second)
            .toInstant(TimeZone.currentSystemDefault())
            .toEpochMilliseconds()

    private fun baseState(
        line: BusLineDirection = eveningLine,
        live: LineLive? = LineLive(emptyList(), updatedAtMillis = localTimeMillis(20, 30)),
        panelMode: PanelMode = PanelMode.STATION_CARD,
        followedBusId: String? = null,
        trackingSession: TrackingSessionState = TrackingSessionState(),
        followUp: List<FollowUpRouteOption> = emptyList(),
    ) = LineDetailUiState(
        lineNameHint = line.name,
        isLoading = false,
        static = LineStatic(line = line, reverseDirection = reverseLine, stops = stops),
        live = live,
        selectedStop = stops[4], // 科技园 (order = 5)
        panelMode = panelMode,
        followedBusId = followedBusId,
        railMode = RailMode.Horizontal,
        trackingSession = trackingSession,
        followUpRoutes = followUp,
    )

    @Test
    fun arrivalStates_matchAcrossPresetsAndMixedLinePanelOverrides() {
        var activeProfile by mutableStateOf(profiles.first().profile)
        var activeState by mutableStateOf(baseState())

        composeTestRule.setContent {
            TrackrTheme(uxProfile = activeProfile, reducedMotion = true) {
                LineDetailScreen(state = activeState, onEvent = {})
            }
        }

        val verifiedProfiles = mutableListOf<String>()
        for (entry in profiles) {
            composeTestRule.runOnIdle { activeProfile = entry.profile }

            // 1. 晚班 19:10–22:45 空车 RUNNING：16:23（首班前）-> NotStarted
            composeTestRule.runOnIdle {
                activeState = baseState(
                    line = eveningLine,
                    live = LineLive(emptyList(), operatingState = LineOperatingState.RUNNING, updatedAtMillis = localTimeMillis(16, 23)),
                )
            }
            composeTestRule.onNodeWithText("首班 19:10").assertIsDisplayed()
            composeTestRule.onNodeWithText("从 起点 发车").assertIsDisplayed()

            // 2. 晚班 19:10–22:45 空车 RUNNING：20:30（运营中）-> NoService
            composeTestRule.runOnIdle {
                activeState = baseState(
                    line = eveningLine,
                    live = LineLive(emptyList(), operatingState = LineOperatingState.RUNNING, updatedAtMillis = localTimeMillis(20, 30)),
                )
            }
            composeTestRule.onNodeWithText("暂无在途车辆").assertIsDisplayed()
            composeTestRule.onNodeWithText("运营 19:10–22:45").assertIsDisplayed()

            // 3. 晚班 19:10–22:45 空车 RUNNING：22:46（末班后）-> Ended
            composeTestRule.runOnIdle {
                activeState = baseState(
                    line = eveningLine,
                    live = LineLive(emptyList(), operatingState = LineOperatingState.RUNNING, updatedAtMillis = localTimeMillis(22, 46)),
                )
            }
            composeTestRule.onNodeWithText("今天没车了").assertIsDisplayed()
            composeTestRule.onNodeWithText("明天首班 19:10").assertIsDisplayed()

            // 4. updatedAtMillis == 0L 不误当 08:00，保留运营中 NoService
            composeTestRule.runOnIdle {
                activeState = baseState(
                    line = eveningLine,
                    live = LineLive(emptyList(), operatingState = LineOperatingState.RUNNING, updatedAtMillis = 0L),
                )
            }
            composeTestRule.onNodeWithText("暂无在途车辆").assertIsDisplayed()
            composeTestRule.onNodeWithText("运营 19:10–22:45").assertIsDisplayed()

            // 5. 跨午夜 19:10–01:15：01:15:59 仍在运营内，01:16 空车为未发车，01:16 在途末班保留 ETA
            composeTestRule.runOnIdle {
                activeState = baseState(
                    line = crossMidnightLine,
                    live = LineLive(emptyList(), operatingState = LineOperatingState.RUNNING, updatedAtMillis = localTimeMillis(1, 15, 59)),
                )
            }
            composeTestRule.onNodeWithText("暂无在途车辆").assertIsDisplayed()
            composeTestRule.onNodeWithText("运营 19:10–01:15").assertIsDisplayed()

            composeTestRule.runOnIdle {
                activeState = baseState(
                    line = crossMidnightLine,
                    live = LineLive(emptyList(), operatingState = LineOperatingState.RUNNING, updatedAtMillis = localTimeMillis(1, 16)),
                )
            }
            composeTestRule.onNodeWithText("首班 19:10").assertIsDisplayed()
            composeTestRule.onNodeWithText("从 起点 发车").assertIsDisplayed()

            val lateBus = LiveBus(busId = "b_late", plateOrFleetNo = "粤B88888", order = 1, etaSeconds = 480)
            composeTestRule.runOnIdle {
                activeState = baseState(
                    line = crossMidnightLine,
                    live = LineLive(listOf(lateBus), operatingState = LineOperatingState.RUNNING, updatedAtMillis = localTimeMillis(1, 16)),
                )
            }
            if (entry.usesDashboardPanel) {
                composeTestRule.onNodeWithText("8 MIN").assertIsDisplayed()
                composeTestRule.onNodeWithText("4 STOPS AWAY").assertIsDisplayed()
            } else {
                composeTestRule.onNodeWithText("8").assertIsDisplayed()
                composeTestRule.onNodeWithText("分钟").assertIsDisplayed()
                composeTestRule.onNodeWithText("还有 4 站").assertIsDisplayed()
            }

            // 6. 运营中在途车辆（9 分钟，避免与 1..7 站序数字重合）
            val enRouteBus = LiveBus(busId = "b_enroute", plateOrFleetNo = "粤B10001", order = 3, etaSeconds = 540)
            composeTestRule.runOnIdle {
                activeState = baseState(
                    line = eveningLine,
                    live = LineLive(listOf(enRouteBus), operatingState = LineOperatingState.RUNNING, updatedAtMillis = localTimeMillis(20, 30)),
                )
            }
            if (entry.usesDashboardPanel) {
                composeTestRule.onNodeWithText("9 MIN").assertIsDisplayed()
                composeTestRule.onNodeWithText("2 STOPS AWAY").assertIsDisplayed()
            } else {
                composeTestRule.onNodeWithText("9").assertIsDisplayed()
                composeTestRule.onNodeWithText("分钟").assertIsDisplayed()
                composeTestRule.onNodeWithText("还有 2 站").assertIsDisplayed()
            }

            // 7. 已到站车辆
            val arrivingBus = LiveBus(busId = "b_arr", plateOrFleetNo = "粤B10002", order = 5, isArrived = true)
            composeTestRule.runOnIdle {
                activeState = baseState(
                    line = eveningLine,
                    live = LineLive(listOf(arrivingBus), operatingState = LineOperatingState.RUNNING, updatedAtMillis = localTimeMillis(20, 30)),
                )
            }
            if (entry.usesDashboardPanel) {
                composeTestRule.onNodeWithText("NOW").assertIsDisplayed()
            } else {
                composeTestRule.onNodeWithText("到站了").assertIsDisplayed()
            }
            composeTestRule.onNodeWithText("快去上车").assertIsDisplayed()

            // 8. 车都过了（有下一班 & 无下一班）
            val passedBus = LiveBus(busId = "b_pass", plateOrFleetNo = "粤B10003", order = 6)
            composeTestRule.runOnIdle {
                activeState = baseState(
                    line = eveningLine,
                    live = LineLive(
                        buses = listOf(passedBus),
                        operatingState = LineOperatingState.RUNNING,
                        nextDepartureFromStart = "21:05",
                        updatedAtMillis = localTimeMillis(20, 30),
                    ),
                )
            }
            composeTestRule.onNodeWithText("下一班 21:05").assertIsDisplayed()
            composeTestRule.onNodeWithText("从 起点 发车").assertIsDisplayed()

            composeTestRule.runOnIdle {
                activeState = baseState(
                    line = eveningLine,
                    live = LineLive(
                        buses = listOf(passedBus),
                        operatingState = LineOperatingState.RUNNING,
                        nextDepartureFromStart = null,
                        updatedAtMillis = localTimeMillis(20, 30),
                    ),
                )
            }
            composeTestRule.onNodeWithText("车都过了").assertIsDisplayed()
            composeTestRule.onNodeWithText("暂无下一班发车时间 · 末班 22:45").assertIsDisplayed()

            // 9. ENDED / WAITING / SUSPENDED / NO_REALTIME / live == null
            composeTestRule.runOnIdle {
                activeState = baseState(
                    line = eveningLine,
                    live = LineLive(emptyList(), operatingState = LineOperatingState.ENDED, updatedAtMillis = localTimeMillis(20, 30)),
                )
            }
            composeTestRule.onNodeWithText("今天没车了").assertIsDisplayed()
            composeTestRule.onNodeWithText("明天首班 19:10").assertIsDisplayed()

            composeTestRule.runOnIdle {
                activeState = baseState(
                    line = eveningLine,
                    live = LineLive(emptyList(), operatingState = LineOperatingState.WAITING, updatedAtMillis = localTimeMillis(20, 30)),
                )
            }
            composeTestRule.onNodeWithText("首班 19:10").assertIsDisplayed()
            composeTestRule.onNodeWithText("从 起点 发车").assertIsDisplayed()

            composeTestRule.runOnIdle {
                activeState = baseState(
                    line = eveningLine,
                    live = LineLive(
                        emptyList(),
                        operatingState = LineOperatingState.SUSPENDED,
                        statusDescription = "道路施工",
                        updatedAtMillis = localTimeMillis(20, 30),
                    ),
                )
            }
            composeTestRule.onNodeWithText("暂停运营").assertIsDisplayed()
            composeTestRule.onNodeWithText("道路施工").assertIsDisplayed()

            composeTestRule.runOnIdle {
                activeState = baseState(
                    line = eveningLine,
                    live = LineLive(emptyList(), operatingState = LineOperatingState.NO_REALTIME, updatedAtMillis = localTimeMillis(20, 30)),
                )
            }
            composeTestRule.onNodeWithText("未开通实时").assertIsDisplayed()
            composeTestRule.onNodeWithText("运营 19:10–22:45").assertIsDisplayed()

            composeTestRule.runOnIdle {
                activeState = baseState(line = eveningLine, live = null)
            }
            composeTestRule.onAllNodesWithText("正在查车…").onFirst().assertIsDisplayed()

            verifiedProfiles += entry.name
        }

        assertEquals(profiles.map { it.name }, verifiedProfiles)
    }

    @Test
    fun busFollowPanel_actionsAndTrackStatesMatchAcrossPresetsAndMixedOverrides() {
        val busBefore = LiveBus(busId = "bus_follow_1", plateOrFleetNo = "粤B20001", order = 2, etaSeconds = 360)
        val busPassed = LiveBus(busId = "bus_follow_2", plateOrFleetNo = "粤B20002", order = 6, etaSeconds = -1)

        var activeProfile by mutableStateOf(profiles.first().profile)
        var activeState by mutableStateOf(baseState())
        val currentEvents = mutableListOf<LineDetailEvent>()

        composeTestRule.setContent {
            TrackrTheme(uxProfile = activeProfile, reducedMotion = true) {
                LineDetailScreen(state = activeState, onEvent = { currentEvents += it })
            }
        }

        val expectedEvents = listOf(
            LineDetailEvent.BackFromPanel,
            LineDetailEvent.ToggleTrackFollowedBus,
            LineDetailEvent.OpenFollowUpPicker,
            LineDetailEvent.ToggleTrackFollowedBus,
            LineDetailEvent.OpenFollowUpPicker,
        )

        for (entry in profiles) {
            currentEvents.clear()
            composeTestRule.runOnIdle {
                activeProfile = entry.profile
                // 1. Available 状态：面板返回 + 可追这辆车 + 下车后自动追踪入口
                activeState = baseState(
                    live = LineLive(listOf(busBefore), updatedAtMillis = localTimeMillis(20, 30)),
                    panelMode = PanelMode.BUS_FOLLOW,
                    followedBusId = busBefore.busId,
                    followUp = followUpRoutes,
                )
            }

            // Scaffold 内容区在顶栏之前组合，首个「返回」节点是单车跟随面板内返回按钮
            composeTestRule.onAllNodesWithContentDescription("返回").onFirst().performScrollTo().performClick()
            composeTestRule.onNodeWithText("追这辆车 · 到「科技园」提醒").performScrollTo().assertIsDisplayed().performClick()
            composeTestRule.onNodeWithTag("row_follow_up_route").performScrollTo().assertIsDisplayed().performClick()

            // 2. Tracking 状态：正在只追这辆车
            composeTestRule.runOnIdle {
                activeState = activeState.copy(
                    trackingSession = TrackingSessionState(
                        isActive = true,
                        lineId = eveningLine.lineId,
                        targetOrder = stops[4].order,
                        pinnedBusId = busBefore.busId,
                    )
                )
            }
            composeTestRule.onNodeWithText("正在追这辆车 · 结束").performScrollTo().assertIsDisplayed().performClick()
            composeTestRule.onNodeWithTag("row_follow_up_route").performScrollTo().assertIsDisplayed().performClick()

            // 3. Passed 状态：车已过站，不显示追车按钮与下车衔接行，只显示提示文案
            composeTestRule.runOnIdle {
                activeState = baseState(
                    live = LineLive(listOf(busPassed), updatedAtMillis = localTimeMillis(20, 30)),
                    panelMode = PanelMode.BUS_FOLLOW,
                    followedBusId = busPassed.busId,
                    followUp = followUpRoutes,
                )
            }
            composeTestRule.onNodeWithText("追这辆车 · 到「科技园」提醒").assertDoesNotExist()
            composeTestRule.onNodeWithText("正在追这辆车 · 结束").assertDoesNotExist()
            composeTestRule.onNodeWithTag("row_follow_up_route").assertDoesNotExist()
            composeTestRule.onNodeWithText("这辆车已开过「科技园」，换一站或换一辆再追").performScrollTo().assertIsDisplayed()

            assertEquals("Mismatch in ${entry.name}", expectedEvents, currentEvents.toList())
        }
        assertTrue(profiles.size == 4)
    }

    @Test
    fun busListAndChromeActions_matchAcrossPresetsAndMixedOverrides() {
        val bus1 = LiveBus(busId = "bus_list_1", plateOrFleetNo = "粤B30001", order = 3, etaSeconds = 240)
        val bus2 = LiveBus(busId = "bus_list_2", plateOrFleetNo = "粤B30002", order = 1, etaSeconds = 600)
        val liveWithTwoBuses = LineLive(listOf(bus1, bus2), updatedAtMillis = localTimeMillis(20, 30))

        var activeProfile by mutableStateOf(profiles.first().profile)
        var activeState by mutableStateOf(baseState(live = liveWithTwoBuses))
        val currentEvents = mutableListOf<LineDetailEvent>()

        composeTestRule.setContent {
            TrackrTheme(uxProfile = activeProfile, reducedMotion = true) {
                LineDetailScreen(state = activeState, onEvent = { currentEvents += it })
            }
        }

        val expectedEvents = listOf(
            LineDetailEvent.OpenBusList,
            LineDetailEvent.OpenReminder,
            LineDetailEvent.ToggleFavorite,
            LineDetailEvent.Back,
            LineDetailEvent.ToggleTracking,
            LineDetailEvent.SwitchDirection,
            LineDetailEvent.OpenTransitCode,
            LineDetailEvent.FollowBus(bus1),
            LineDetailEvent.BackFromPanel,
        )

        for (entry in profiles) {
            currentEvents.clear()
            composeTestRule.runOnIdle {
                activeProfile = entry.profile
                activeState = baseState(live = liveWithTwoBuses, panelMode = PanelMode.STATION_CARD)
            }

            // 1. 主卡打开全部车辆
            if (entry.usesDashboardPanel) {
                composeTestRule.onNodeWithText("ALL 2 BUSES →").assertIsDisplayed().performClick()
            } else {
                composeTestRule.onNodeWithText("全线 2 辆车在途 · 查看").assertIsDisplayed().performClick()
            }

            // 2. 顶栏动作
            composeTestRule.onNodeWithContentDescription("定时提醒").assertIsDisplayed().performClick()
            composeTestRule.onNodeWithContentDescription("收藏").assertIsDisplayed().performClick()
            composeTestRule.onAllNodesWithContentDescription("返回").onFirst().performClick()

            // 3. 底栏动作
            val trackLabel = if (entry.usesBentoActionBar) "追踪" else "追踪这班车"
            composeTestRule.onNodeWithText(trackLabel).assertIsDisplayed().performClick()
            composeTestRule.onNodeWithContentDescription("换向").assertIsDisplayed().performClick()
            composeTestRule.onNodeWithContentDescription("乘车码").assertIsDisplayed().performClick()

            // 4. 全部车辆列表：选车跟随 + 返回站点
            composeTestRule.runOnIdle {
                activeState = baseState(live = liveWithTwoBuses, panelMode = PanelMode.BUS_LIST)
            }
            composeTestRule.onNodeWithText("粤B30001").assertIsDisplayed().performClick()
            composeTestRule.onNodeWithContentDescription("返回站点卡").performClick()

            assertEquals("Mismatch in ${entry.name}", expectedEvents, currentEvents.toList())
        }
        assertTrue(profiles.size == 4)
    }

    @Test
    fun topBarAndLinePanelMix_keepsSingleTimetableEntryAndLineMetadata() {
        data class TopBarLinePanelCombo(
            val name: String,
            val profile: UxProfile,
            val linePanelStyle: ComponentStyle,
        )

        val combos = listOf(
            TopBarLinePanelCombo(
                name = "ClassicTopBar+ClassicLinePanel",
                profile = UxProfile(
                    baseStyle = VisualStyle.Material,
                    components = mapOf(
                        ComponentSlot.TopBar to ComponentStyle.Classic,
                        ComponentSlot.LinePanel to ComponentStyle.Classic,
                    ),
                ),
                linePanelStyle = ComponentStyle.Classic,
            ),
            TopBarLinePanelCombo(
                name = "ClassicTopBar+BentoLinePanel",
                profile = UxProfile(
                    baseStyle = VisualStyle.Material,
                    components = mapOf(
                        ComponentSlot.TopBar to ComponentStyle.Classic,
                        ComponentSlot.LinePanel to ComponentStyle.Bento,
                    ),
                ),
                linePanelStyle = ComponentStyle.Bento,
            ),
            TopBarLinePanelCombo(
                name = "BentoTopBar+ClassicLinePanel",
                profile = UxProfile(
                    baseStyle = VisualStyle.Nothing,
                    components = mapOf(
                        ComponentSlot.TopBar to ComponentStyle.Bento,
                        ComponentSlot.LinePanel to ComponentStyle.Classic,
                    ),
                ),
                linePanelStyle = ComponentStyle.Classic,
            ),
            TopBarLinePanelCombo(
                name = "BentoTopBar+BentoLinePanel",
                profile = UxProfile(
                    baseStyle = VisualStyle.Nothing,
                    components = mapOf(
                        ComponentSlot.TopBar to ComponentStyle.Bento,
                        ComponentSlot.LinePanel to ComponentStyle.Bento,
                    ),
                ),
                linePanelStyle = ComponentStyle.Bento,
            ),
        )

        val bus = LiveBus(busId = "bus_meta_1", plateOrFleetNo = "粤B40001", order = 3, etaSeconds = 300)
        val state = baseState(live = LineLive(listOf(bus), updatedAtMillis = localTimeMillis(20, 30)))
        var activeProfile by mutableStateOf(combos.first().profile)
        val events = mutableListOf<LineDetailEvent>()

        composeTestRule.setContent {
            TrackrTheme(uxProfile = activeProfile, reducedMotion = true) {
                LineDetailScreen(state = state, onEvent = { events += it })
            }
        }

        for (combo in combos) {
            events.clear()
            composeTestRule.runOnIdle { activeProfile = combo.profile }

            val timetableNodes = composeTestRule.onAllNodesWithText("时刻表", substring = true)
            assertEquals("Expected exact 1 timetable entry in ${combo.name}", 1, timetableNodes.fetchSemanticsNodes().size)

            if (combo.linePanelStyle == ComponentStyle.Bento) {
                composeTestRule.onNodeWithTag("line_meta_pill").assertIsDisplayed()
                composeTestRule.onNodeWithText("19:10–22:45").assertIsDisplayed()
                composeTestRule.onNodeWithText("¥2").assertIsDisplayed()
                composeTestRule.onNodeWithText("7 站").assertIsDisplayed()
                composeTestRule.onNodeWithText("时刻表 →").assertIsDisplayed()
            } else {
                composeTestRule.onNodeWithTag("line_meta_pill").assertDoesNotExist()
                composeTestRule.onNodeWithText("运营 19:10–22:45 · 票价 2元 · 共 7 站").assertIsDisplayed()
                composeTestRule.onNodeWithText("时刻表 ›").assertIsDisplayed()
            }

            timetableNodes.onFirst().performClick()
            assertEquals("Expected exact 1 OpenTimetable in ${combo.name}", listOf(LineDetailEvent.OpenTimetable), events.toList())
        }
        assertEquals(4, combos.size)
    }

    @Test
    fun emptyAndNonEmptyBusList_matchActionCapabilityAcrossLinePanels() {
        val bus1 = LiveBus(busId = "bus_cap_1", plateOrFleetNo = "粤B50001", order = 3, etaSeconds = 240)
        val bus2 = LiveBus(busId = "bus_cap_2", plateOrFleetNo = "粤B50002", order = 1, etaSeconds = 600)
        val emptyLive = LineLive(emptyList(), updatedAtMillis = localTimeMillis(20, 30))
        val populatedLive = LineLive(listOf(bus1, bus2), updatedAtMillis = localTimeMillis(20, 30))

        var activeProfile by mutableStateOf(profiles.first().profile)
        var activeState by mutableStateOf(baseState(live = emptyLive))
        val events = mutableListOf<LineDetailEvent>()

        composeTestRule.setContent {
            TrackrTheme(uxProfile = activeProfile, reducedMotion = true) {
                LineDetailScreen(state = activeState, onEvent = { events += it })
            }
        }

        for (entry in profiles) {
            events.clear()
            composeTestRule.runOnIdle {
                activeProfile = entry.profile
                activeState = baseState(live = emptyLive)
            }

            if (entry.usesDashboardPanel) {
                composeTestRule.onNodeWithText("ALL 0 BUSES →").assertDoesNotExist()
                assertEquals(
                    "Bento should hide bus list button when empty in ${entry.name}",
                    0,
                    composeTestRule.onAllNodesWithText("BUSES", substring = true).fetchSemanticsNodes().size,
                )
            } else {
                composeTestRule.onNodeWithText("全线暂无在途车辆")
                    .assertIsDisplayed()
                    .assertHasNoClickAction()
                    .performClick()
            }
            assertEquals("Empty bus list must not dispatch OpenBusList in ${entry.name}", emptyList<LineDetailEvent>(), events.toList())

            events.clear()
            composeTestRule.runOnIdle {
                activeState = baseState(live = populatedLive)
            }
            if (entry.usesDashboardPanel) {
                composeTestRule.onNodeWithText("ALL 2 BUSES →").assertIsDisplayed().performClick()
            } else {
                composeTestRule.onNodeWithText("全线 2 辆车在途 · 查看").assertIsDisplayed().performClick()
            }
            assertEquals("Non-empty bus list must dispatch OpenBusList once in ${entry.name}", listOf(LineDetailEvent.OpenBusList), events.toList())
        }
        assertEquals(4, profiles.size)
    }

    @Test
    fun independentThreeSlotMix_keepsAllActionsOnceWithIdenticalEvents() {
        data class ThreeSlotCombo(
            val name: String,
            val profile: UxProfile,
            val linePanel: ComponentStyle,
            val actionBar: ComponentStyle,
        )

        val styles = listOf(ComponentStyle.Classic, ComponentStyle.Bento)
        val combos = buildList {
            for (topBar in styles) {
                for (linePanel in styles) {
                    for (actionBar in styles) {
                        val base = if (topBar == ComponentStyle.Bento) VisualStyle.Nothing else VisualStyle.Material
                        add(
                            ThreeSlotCombo(
                                name = "TopBar=$topBar/LinePanel=$linePanel/ActionBar=$actionBar",
                                profile = UxProfile(
                                    baseStyle = base,
                                    components = mapOf(
                                        ComponentSlot.TopBar to topBar,
                                        ComponentSlot.LinePanel to linePanel,
                                        ComponentSlot.ActionBar to actionBar,
                                    ),
                                ),
                                linePanel = linePanel,
                                actionBar = actionBar,
                            )
                        )
                    }
                }
            }
        }

        val bus1 = LiveBus(busId = "bus_3slot_1", plateOrFleetNo = "粤B60001", order = 3, etaSeconds = 240)
        val bus2 = LiveBus(busId = "bus_3slot_2", plateOrFleetNo = "粤B60002", order = 1, etaSeconds = 600)
        val populatedLive = LineLive(listOf(bus1, bus2), updatedAtMillis = localTimeMillis(20, 30))

        var activeProfile by mutableStateOf(combos.first().profile)
        var activeState by mutableStateOf(baseState(live = populatedLive))
        val events = mutableListOf<LineDetailEvent>()

        composeTestRule.setContent {
            TrackrTheme(uxProfile = activeProfile, reducedMotion = true) {
                LineDetailScreen(state = activeState, onEvent = { events += it })
            }
        }

        val expectedIdleEvents = listOf(
            LineDetailEvent.Back,
            LineDetailEvent.OpenReminder,
            LineDetailEvent.ToggleFavorite,
            LineDetailEvent.OpenTimetable,
            LineDetailEvent.ToggleTracking,
            LineDetailEvent.SwitchDirection,
            LineDetailEvent.OpenTransitCode,
            LineDetailEvent.OpenBusList,
        )

        for (combo in combos) {
            events.clear()
            composeTestRule.runOnIdle {
                activeProfile = combo.profile
                activeState = baseState(live = populatedLive)
            }

            val backNodes = composeTestRule.onAllNodesWithContentDescription("返回")
            assertEquals("Back count in ${combo.name}", 1, backNodes.fetchSemanticsNodes().size)
            backNodes.onFirst().performClick()

            val reminderNodes = composeTestRule.onAllNodesWithContentDescription("定时提醒")
            assertEquals("Reminder count in ${combo.name}", 1, reminderNodes.fetchSemanticsNodes().size)
            reminderNodes.onFirst().performClick()

            val favoriteNodes = composeTestRule.onAllNodesWithContentDescription("收藏")
            assertEquals("Favorite count in ${combo.name}", 1, favoriteNodes.fetchSemanticsNodes().size)
            favoriteNodes.onFirst().performClick()

            val timetableNodes = composeTestRule.onAllNodesWithText("时刻表", substring = true)
            assertEquals("Timetable count in ${combo.name}", 1, timetableNodes.fetchSemanticsNodes().size)
            timetableNodes.onFirst().performClick()

            val trackLabel = if (combo.actionBar == ComponentStyle.Bento) "追踪" else "追踪这班车"
            val trackNodes = composeTestRule.onAllNodesWithText(trackLabel)
            assertEquals("Track button count in ${combo.name}", 1, trackNodes.fetchSemanticsNodes().size)
            trackNodes.onFirst().performClick()

            val switchNodes = composeTestRule.onAllNodesWithContentDescription("换向")
            assertEquals("Switch direction count in ${combo.name}", 1, switchNodes.fetchSemanticsNodes().size)
            switchNodes.onFirst().performClick()

            val transitCodeNodes = composeTestRule.onAllNodesWithContentDescription("乘车码")
            assertEquals("Transit code count in ${combo.name}", 1, transitCodeNodes.fetchSemanticsNodes().size)
            transitCodeNodes.onFirst().performClick()

            val busListLabel = if (combo.linePanel == ComponentStyle.Bento) "ALL 2 BUSES →" else "全线 2 辆车在途 · 查看"
            val busListNodes = composeTestRule.onAllNodesWithText(busListLabel)
            assertEquals("Bus list count in ${combo.name}", 1, busListNodes.fetchSemanticsNodes().size)
            busListNodes.onFirst().performClick()

            assertEquals("Idle action events mismatch in ${combo.name}", expectedIdleEvents, events.toList())

            events.clear()
            composeTestRule.runOnIdle {
                activeState = baseState(
                    live = populatedLive,
                    trackingSession = TrackingSessionState(
                        isActive = true,
                        lineId = eveningLine.lineId,
                        targetOrder = stops[4].order,
                    ),
                )
            }
            val stopTrackingNodes = composeTestRule.onAllNodesWithText("结束追踪")
            assertEquals("Stop tracking count in ${combo.name}", 1, stopTrackingNodes.fetchSemanticsNodes().size)
            stopTrackingNodes.onFirst().performClick()
            assertEquals("Stop tracking event mismatch in ${combo.name}", listOf(LineDetailEvent.ToggleTracking), events.toList())
        }
        assertEquals(8, combos.size)
    }

    @Test
    fun topBarAndLinePanelMix_keepsExactlyOneDirectionIndicator() {
        val uniqueEndStop = "独特终点枢纽"
        val uniqueLine = eveningLine.copy(startStop = "独特起点站", endStop = uniqueEndStop)
        val bus = LiveBus(busId = "bus_dir_1", plateOrFleetNo = "粤B70001", order = 3, etaSeconds = 300)
        val state = baseState(line = uniqueLine, live = LineLive(listOf(bus), updatedAtMillis = localTimeMillis(20, 30)))

        val combos = listOf(
            "ClassicTopBar+ClassicLinePanel" to UxProfile(
                baseStyle = VisualStyle.Material,
                components = mapOf(
                    ComponentSlot.TopBar to ComponentStyle.Classic,
                    ComponentSlot.LinePanel to ComponentStyle.Classic,
                ),
            ),
            "ClassicTopBar+BentoLinePanel" to UxProfile(
                baseStyle = VisualStyle.Material,
                components = mapOf(
                    ComponentSlot.TopBar to ComponentStyle.Classic,
                    ComponentSlot.LinePanel to ComponentStyle.Bento,
                ),
            ),
            "BentoTopBar+ClassicLinePanel" to UxProfile(
                baseStyle = VisualStyle.Nothing,
                components = mapOf(
                    ComponentSlot.TopBar to ComponentStyle.Bento,
                    ComponentSlot.LinePanel to ComponentStyle.Classic,
                ),
            ),
            "BentoTopBar+BentoLinePanel" to UxProfile(
                baseStyle = VisualStyle.Nothing,
                components = mapOf(
                    ComponentSlot.TopBar to ComponentStyle.Bento,
                    ComponentSlot.LinePanel to ComponentStyle.Bento,
                ),
            ),
        )

        var activeProfile by mutableStateOf(combos.first().second)
        composeTestRule.setContent {
            TrackrTheme(uxProfile = activeProfile, reducedMotion = true) {
                LineDetailScreen(state = state, onEvent = {})
            }
        }

        for ((name, profile) in combos) {
            composeTestRule.runOnIdle { activeProfile = profile }
            val nodes = composeTestRule.onAllNodesWithText(uniqueEndStop, substring = true, useUnmergedTree = true)
            assertEquals("Expected exact 1 direction indicator in $name", 1, nodes.fetchSemanticsNodes().size)
        }
        assertEquals(4, combos.size)
    }

    @Test
    fun clearingBusesDuringExitAnimation_disablesBusListImmediatelyAndMatchesReducedMotion() {
        val singleBus = LiveBus(busId = "bus_exit_1", plateOrFleetNo = "粤B80001", order = 3, etaSeconds = 240)
        val populatedLive = LineLive(listOf(singleBus), updatedAtMillis = localTimeMillis(20, 30))
        val emptyLive = LineLive(emptyList(), updatedAtMillis = localTimeMillis(20, 31))

        val panelCases = listOf(
            "Classic" to UxProfile.MaterialDefault,
            "Bento" to UxProfile.NothingOs,
        )

        var activeProfile by mutableStateOf(UxProfile.MaterialDefault)
        var activeReducedMotion by mutableStateOf(false)
        var activeState by mutableStateOf(baseState(live = populatedLive))
        val events = mutableListOf<LineDetailEvent>()

        composeTestRule.setContent {
            TrackrTheme(uxProfile = activeProfile, reducedMotion = activeReducedMotion) {
                LineDetailScreen(state = activeState, onEvent = { events += it })
            }
        }

        val recordedByMotion = mutableMapOf<String, List<LineDetailEvent>>()
        for ((panelName, profile) in panelCases) {
            val isBento = panelName == "Bento"
            for (reducedMotion in listOf(false, true)) {
                composeTestRule.mainClock.autoAdvance = true
                composeTestRule.runOnIdle {
                    activeProfile = profile
                    activeReducedMotion = reducedMotion
                    activeState = baseState(live = populatedLive)
                    events.clear()
                }
                composeTestRule.waitForIdle()

                if (isBento) {
                    composeTestRule.onNodeWithText("ALL 1 BUSES →").assertIsDisplayed()
                } else {
                    composeTestRule.onNodeWithText("全线 1 辆车在途 · 查看").assertIsDisplayed()
                }

                composeTestRule.mainClock.autoAdvance = false
                activeState = baseState(live = emptyLive)
                Snapshot.sendApplyNotifications()
                composeTestRule.mainClock.advanceTimeBy(48L)

                composeTestRule.onNodeWithText("ALL 0 BUSES →").assertDoesNotExist()
                if (isBento) {
                    val exitingNodes = composeTestRule.onAllNodesWithText("ALL 1 BUSES →")
                    if (exitingNodes.fetchSemanticsNodes().isNotEmpty()) {
                        exitingNodes.onFirst().assertIsNotEnabled().performClick()
                    }
                } else {
                    composeTestRule.onNodeWithText("全线暂无在途车辆")
                        .assertIsDisplayed()
                        .assertHasNoClickAction()
                        .performClick()
                }

                composeTestRule.mainClock.advanceTimeBy(500L)
                composeTestRule.waitForIdle()
                if (isBento) {
                    composeTestRule.onNodeWithText("ALL 1 BUSES →").assertDoesNotExist()
                    composeTestRule.onNodeWithText("ALL 0 BUSES →").assertDoesNotExist()
                }
                assertEquals(
                    "Clearing buses must emit no OpenBusList in $panelName (reducedMotion=$reducedMotion)",
                    emptyList<LineDetailEvent>(),
                    events.toList(),
                )
                recordedByMotion["$panelName:$reducedMotion"] = events.toList()
            }
            assertEquals(recordedByMotion["$panelName:false"], recordedByMotion["$panelName:true"])
        }
        composeTestRule.mainClock.autoAdvance = true
    }

    @Test
    fun dashboardMetadata_wrapsWithoutClippingAndKeepsTimetableClickable() {
        var profile by mutableStateOf(UxProfile.NothingOs)
        var scale by mutableStateOf(1f)
        var fare by mutableStateOf("2元")
        val events = mutableListOf<LineDetailEvent>()
        composeTestRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = scale)) {
                TrackrTheme(uxProfile = profile, reducedMotion = true) {
                    LineDetailScreen(
                        state = baseState(line = eveningLine.copy(price = fare)),
                        onEvent = { events += it },
                    )
                }
            }
        }

        for (entry in profiles.filter { it.usesDashboardPanel }) {
            for (fontScale in listOf(2f, 1.5f, 1f)) {
                for (price in listOf("2元", "2~10元", "按里程分段计价，最高票价十元")) {
                    composeTestRule.runOnIdle {
                        profile = entry.profile
                        scale = fontScale
                        fare = price
                        events.clear()
                    }
                    val expectedFare = when (price) {
                        "2元" -> "¥2"
                        "2~10元" -> "¥2~10"
                        else -> price
                    }
                    val labels = listOf("19:10–22:45", expectedFare, "7 站", "时刻表 →")
                    val bounds = labels.map { label ->
                        val context = "${entry.name} / $fontScale / $price / $label"
                        val node = composeTestRule.onNodeWithText(label, useUnmergedTree = true)
                            .assertIsDisplayed().fetchSemanticsNode()
                        val results = mutableListOf<TextLayoutResult>()
                        node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
                        val layout = results.single()
                        assertTrue(context, !layout.didOverflowHeight)
                        for (line in 0 until layout.lineCount) {
                            assertTrue(context, layout.getLineRight(line) - layout.getLineLeft(line) <= node.size.width + 1f)
                        }
                        assertTrue(context, !layout.isLineEllipsized(layout.lineCount - 1))
                        assertTrue(context, node.boundsInRoot.height >= node.size.height - 1f)
                        node.boundsInRoot
                    }
                    if (fontScale == 1f && price == "2元") {
                        assertTrue(bounds.all { it.top < bounds.first().bottom && it.bottom > bounds.first().top })
                    }
                    composeTestRule.onNodeWithTag("line_meta_pill").performClick()
                    assertEquals(listOf(LineDetailEvent.OpenTimetable), events.toList())
                }
            }
        }
    }

    @Test
    fun lineInfoRemainsVisible_acrossDarkLightAndLargeFontScale() {
        data class VisualCase(val name: String, val darkTheme: Boolean, val fontScale: Float)

        val visualCases = listOf(
            VisualCase("light-1.0x", darkTheme = false, fontScale = 1.0f),
            VisualCase("dark-1.0x", darkTheme = true, fontScale = 1.0f),
            VisualCase("light-1.5x", darkTheme = false, fontScale = 1.5f),
        )
        val panelCases = listOf(
            "Classic" to UxProfile.MaterialDefault,
            "Bento" to UxProfile.NothingOs,
        )
        val bus = LiveBus(busId = "bus_vis_1", plateOrFleetNo = "粤B90001", order = 3, etaSeconds = 240)
        val state = baseState(live = LineLive(listOf(bus), updatedAtMillis = localTimeMillis(20, 30)))

        var activeProfile by mutableStateOf(UxProfile.MaterialDefault)
        var activeDark by mutableStateOf(false)
        var activeFontScale by mutableStateOf(1.0f)
        val events = mutableListOf<LineDetailEvent>()

        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = activeFontScale)) {
                TrackrTheme(uxProfile = activeProfile, darkTheme = activeDark, reducedMotion = true) {
                    LineDetailScreen(state = state, onEvent = { events += it })
                }
            }
        }

        for ((panelName, profile) in panelCases) {
            val isBento = panelName == "Bento"
            for (visual in visualCases) {
                events.clear()
                composeTestRule.runOnIdle {
                    activeProfile = profile
                    activeDark = visual.darkTheme
                    activeFontScale = visual.fontScale
                }
                val ctx = "$panelName/${visual.name}"
                val directionExpected = if (isBento) "开往  终点" else "起点 → 终点"
                assertTrue("Direction missing in $ctx", composeTestRule.onAllNodesWithText(directionExpected, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
                composeTestRule.onNodeWithText(if (isBento) "4 MIN" else "4").assertIsDisplayed()
                composeTestRule.onNodeWithText("19:10–22:45", substring = true).assertIsDisplayed()
                composeTestRule.onNodeWithText("时刻表", substring = true).assertIsDisplayed().performClick()
                assertEquals("Expected single OpenTimetable in $ctx", listOf(LineDetailEvent.OpenTimetable), events.toList())
            }
        }
    }
}
