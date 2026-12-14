package com.trackr.ui.screens.routedetail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.BusStop
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.GroupCategory
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg
import com.trackr.core.model.UxProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** v3 路线详情页（第 22 步）：喂手写状态，记下发出的事件 */
@RunWith(RobolectricTestRunner::class)
class RouteDetailScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val events = mutableListOf<RouteDetailEvent>()

    private val line325 = CandidateLine(
        cityId = "034",
        cityName = "上海",
        lineId = "L325",
        lineName = "325",
        source = DataSourceType.CUSTOM,
        fromStopOrder = 3,
        toStopOrder = 8,
        startStopName = "深大北门",
        endStopName = "高新园"
    )
    private val lineM194 = line325.copy(lineId = "LM194", lineName = "M194", fromStopOrder = 4, toStopOrder = 9)

    private val leg1 = TransitLeg(
        legIndex = 0,
        fromStopName = "深大北门",
        toStopName = "高新园",
        candidateLines = listOf(line325, lineM194),
        walkingDistanceMeters = 0
    )
    private val leg2 = TransitLeg(
        legIndex = 1,
        fromStopName = "高新园",
        toStopName = "腾讯大厦",
        candidateLines = listOf(line325.copy(lineId = "L19", lineName = "19", fromStopOrder = 1, toStopOrder = 4)),
        walkingDistanceMeters = 120
    )
    private val group = TransitGroup(
        id = "g1",
        name = "家 → 公司",
        category = GroupCategory.COMMUTE,
        legs = listOf(leg1, leg2)
    )

    private fun setContent(
        target: TransitGroup = group,
        selected: Map<String, String> = emptyMap(),
        alightStopPicker: AlightStopPickerState? = null,
        addLinePicker: AddLinePickerState? = null
    ) {
        composeTestRule.setContent {
            TrackrTheme {
                RouteDetailScreen(
                    group = target,
                    activeSession = null,
                    realtimeSummaries = emptyMap(),
                    candidateRealtimeMap = emptyMap(),
                    selectedLineKeys = selected,
                    favoriteGroups = emptyList(),
                    message = null,
                    onMessageShown = {},
                    onEvent = { events += it },
                    alightStopPicker = alightStopPicker,
                    addLinePicker = addLinePicker
                )
            }
        }
    }

    @Test
    fun showsBothLegsAndCandidateLines() {
        setContent()

        composeTestRule.onNodeWithText("家 → 公司").assertIsDisplayed()
        composeTestRule.onNodeWithText("深大北门 上车").assertIsDisplayed()
        composeTestRule.onNodeWithText("高新园 上车").assertIsDisplayed()
        composeTestRule.onNodeWithText("325").assertIsDisplayed()
        composeTestRule.onNodeWithText("19").assertExists()
    }

    @Test
    fun tappingCandidateLine_selectsIt() {
        setContent()

        composeTestRule.onNodeWithText("M194").performClick()
        assertTrue(events.contains(RouteDetailEvent.SelectLine(legIndex = 0, lineId = "LM194")))
    }

    @Test
    fun startTracking_sendsEvent() {
        setContent()

        composeTestRule.onNodeWithText("开始追踪").performClick()
        assertTrue(events.contains(RouteDetailEvent.StartTracking))
    }

    @Test
    fun temporaryGroup_canBeSavedWithName() {
        setContent(target = group.copy(isTemporary = true))

        composeTestRule.onNodeWithText("收藏").performClick()
        composeTestRule.onNodeWithText("收藏路线").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_confirm_save_route").performClick()

        val saved = events.filterIsInstance<RouteDetailEvent.SaveTemporary>().single()
        assertEquals("家 → 公司", saved.name)
    }

    @Test
    fun tappingMoreLines_sendsOpenAddLinePickerEvent() {
        setContent()

        composeTestRule.onAllNodesWithText("还可以坐别的线")[0].performClick()
        assertTrue(events.contains(RouteDetailEvent.OpenAddLinePicker(legIndex = 0)))
    }

    @Test
    fun addLinePicker_showsDetectedSuggestionsAndAllowsManualFallback() {
        val suggested71 = line325.copy(lineId = "L71", lineName = "71路", fromStopOrder = 2, toStopOrder = 6)
        setContent(
            addLinePicker = AddLinePickerState(
                groupId = group.id,
                legIndex = 0,
                fromStopName = "深大北门",
                toStopName = "高新园",
                isLoading = false,
                suggestions = listOf(
                    SuggestedCandidateLine(
                        candidate = suggested71,
                        directionEndStop = "科技园",
                        rideStops = 4
                    )
                ),
                selectedLineIds = setOf("L71")
            )
        )

        composeTestRule.onNodeWithText("第 1 程还能坐哪条线").assertIsDisplayed()
        composeTestRule.onNodeWithText("71路").assertIsDisplayed()
        composeTestRule.onNodeWithTag("suggested_line_L71").performClick()
        assertTrue(events.contains(RouteDetailEvent.ToggleSuggestedLine("L71")))

        composeTestRule.onNodeWithTag("input_add_line").performTextInput("88")
        composeTestRule.onNodeWithTag("btn_confirm_add_line").performClick()

        assertTrue(events.contains(RouteDetailEvent.AddSuggestedLines(legIndex = 0, candidates = listOf(suggested71))))
        assertTrue(events.contains(RouteDetailEvent.AddLine(legIndex = 0, lineName = "88")))
        assertTrue(events.contains(RouteDetailEvent.DismissAddLinePicker))
    }

    @Test
    fun addLinePicker_emptySuggestions_allowsManualTypedName() {
        setContent(
            addLinePicker = AddLinePickerState(
                groupId = group.id,
                legIndex = 0,
                fromStopName = "深大北门",
                toStopName = "高新园",
                isLoading = false,
                suggestions = emptyList()
            )
        )

        composeTestRule.onNodeWithText("第 1 程还能坐哪条线").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_line_empty_hint").assertIsDisplayed()
        composeTestRule.onNodeWithTag("input_add_line").performTextInput("71")
        composeTestRule.onNodeWithTag("btn_confirm_add_line").performClick()

        assertTrue(events.contains(RouteDetailEvent.AddLine(legIndex = 0, lineName = "71")))
        assertTrue(events.contains(RouteDetailEvent.DismissAddLinePicker))
    }

    @Test
    fun changeAlightStop_opensPickerAndEmitsSelectedStop() {
        val stopA = BusStop(stopId = "s6", name = "科技园", order = 6)
        val stopB = BusStop(stopId = "s8", name = "高新园", order = 8)
        setContent(
            alightStopPicker = AlightStopPickerState(
                groupId = group.id,
                legIndex = 0,
                lineName = "325",
                currentStopName = "高新园",
                currentStopOrder = 8,
                isLoading = false,
                stops = listOf(stopA, stopB)
            )
        )

        composeTestRule.onNodeWithText("第 1 程下车站").assertIsDisplayed()
        composeTestRule.onNodeWithTag("alight_stop_6").performClick()
        assertTrue(events.contains(RouteDetailEvent.SelectAlightStop(legIndex = 0, stop = stopA)))
    }

    @Test
    fun tappingChangeAlightButton_sendsOpenPickerEvent() {
        setContent()

        composeTestRule.onNodeWithTag("btn_change_alight_0").performClick()
        assertTrue(events.contains(RouteDetailEvent.OpenAlightStopPicker(legIndex = 0)))
    }

    @Test
    fun savedWatchRoute_showsReminderButton_andSavesReminder() {
        val watchGroup = TransitGroup(
            id = "watch_034_st_x_L8-L15-L22",
            name = "收藏y",
            category = GroupCategory.CUSTOM,
            legs = listOf(
                TransitLeg(
                    legIndex = 0,
                    fromStopName = "站点x",
                    fromStopId = "st_x",
                    toStopName = "",
                    toStopId = "",
                    candidateLines = listOf(
                        line325.copy(lineId = "L8", lineName = "8路", fromStopOrder = 4, toStopOrder = 0),
                        line325.copy(lineId = "L15", lineName = "15路", fromStopOrder = 6, toStopOrder = 0),
                        line325.copy(lineId = "L22", lineName = "22路", fromStopOrder = 3, toStopOrder = 0)
                    )
                )
            )
        )
        setContent(target = watchGroup)

        composeTestRule.onNodeWithText("一起等 · 3 条线").assertIsDisplayed()
        composeTestRule.onNodeWithTag("btn_route_reminder").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithText("新建定时提醒").assertIsDisplayed()
        composeTestRule.onNodeWithText("保存提醒").performClick()

        val saved = events.filterIsInstance<RouteDetailEvent.SaveReminder>().single()
        assertEquals(setOf(1, 2, 3, 4, 5), saved.daysOfWeek)
    }

    @Test
    fun dashboardStyle_showsLegBadgesAndHandlesActions() {
        composeTestRule.setContent {
            TrackrTheme(uxProfile = UxProfile.NothingOs) {
                RouteDetailScreen(
                    group = group,
                    activeSession = null,
                    realtimeSummaries = emptyMap(),
                    candidateRealtimeMap = emptyMap(),
                    selectedLineKeys = emptyMap(),
                    favoriteGroups = emptyList(),
                    message = null,
                    onMessageShown = {},
                    onEvent = { events += it }
                )
            }
        }

        composeTestRule.onNodeWithText("家 → 公司").assertIsDisplayed()
        composeTestRule.onNodeWithText("LEG 01").assertIsDisplayed()
        composeTestRule.onNodeWithText("325").assertIsDisplayed()
        composeTestRule.onNodeWithText("M194").performClick()
        assertTrue(events.contains(RouteDetailEvent.SelectLine(legIndex = 0, lineId = "LM194")))

        composeTestRule.onNodeWithText("START TRACKING · 开始追踪").performClick()
        assertTrue(events.contains(RouteDetailEvent.StartTracking))
    }
}
