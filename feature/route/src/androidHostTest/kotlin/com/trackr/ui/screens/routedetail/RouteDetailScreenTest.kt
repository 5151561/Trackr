package com.trackr.ui.screens.routedetail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.trackr.core.data.repository.DefaultTrackingRepository
import com.trackr.core.data.repository.InMemoryTrackingSessionStore
import com.trackr.core.data.route.RouteAlignmentService
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.BusStop
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.GroupCategory
import com.trackr.core.model.TransitCity
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg
import com.trackr.core.navigation.ScreenKey
import com.trackr.core.navigation.TrackrNavigator
import com.trackr.core.testing.FakeRealtimeRepository
import com.trackr.core.testing.FakeSettingsRepository
import com.trackr.core.testing.FakeTrackingController
import com.trackr.core.testing.InMemoryRouteGroupRepository
import com.trackr.data.repository.IRouteGroupRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 路线详情页测试：喂手写状态，记下发出的事件 */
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
    fun tappingCandidateLine_selectsIt() {
        setContent()

        composeTestRule.onNodeWithText("M194").performClick()
        assertTrue(events.contains(RouteDetailEvent.SelectLine(legIndex = 0, lineId = "LM194")))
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

    private class RecordingNavigator : TrackrNavigator {
        var popCount = 0
        override fun open(key: ScreenKey) = Unit
        override fun popChildPage() {
            popCount++
        }
        override fun dismiss(key: ScreenKey) = Unit
        override fun showInTab(tab: ScreenKey, key: ScreenKey) = Unit
    }

    private fun createRouteViewModel(repo: IRouteGroupRepository): RouteDetailViewModel {
        val settings = FakeSettingsRepository(TransitCity(cityId = "034", cityName = "上海"))
        val realtime = FakeRealtimeRepository(currentCity = { settings.selectedCity.value })
        val alignment = RouteAlignmentService(settings, realtime, coordinator = null, ioDispatcher = Dispatchers.Main.immediate)
        val trackingRepository = DefaultTrackingRepository(
            InMemoryTrackingSessionStore(),
            CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        )
        return RouteDetailViewModel(
            groupRepository = repo,
            settings = settings,
            realtime = realtime,
            alignment = alignment,
            trackingRepository = trackingRepository,
            trackingController = FakeTrackingController(trackingRepository),
            ioDispatcher = Dispatchers.Main.immediate,
            enableAutoRefresh = false
        )
    }

    private fun triggerDeleteFromMenu() {
        composeTestRule.onNodeWithContentDescription("更多操作").performClick()
        composeTestRule.onNodeWithText("删除这条路线").performClick()
        composeTestRule.onNodeWithText("删除").performClick()
    }

    @Test
    fun routeDetailRoute_deleteFailure_doesNotPopAndShowsErrorMessage() {
        val baseRepo = InMemoryRouteGroupRepository(Dispatchers.Main.immediate)
        runBlocking { baseRepo.addGroup(group) }
        val failingRepo = object : IRouteGroupRepository by baseRepo {
            override suspend fun deleteGroup(groupId: String) = error("delete failed")
        }
        val viewModel = createRouteViewModel(failingRepo)
        val navigator = RecordingNavigator()

        composeTestRule.setContent {
            TrackrTheme {
                RouteDetailRoute(
                    groupId = group.id,
                    viewModel = viewModel,
                    navigator = navigator
                )
            }
        }

        triggerDeleteFromMenu()
        composeTestRule.waitForIdle()

        assertEquals(0, navigator.popCount)
        composeTestRule.onNodeWithText("删除失败，请重试").assertIsDisplayed()
        composeTestRule.onNodeWithText("这条路线已经不在了").assertDoesNotExist()
    }

    @Test
    fun routeDetailRoute_deleteSuccess_waitsForCompletionThenPopsOnceWithoutGoneFlash() {
        val baseRepo = InMemoryRouteGroupRepository(Dispatchers.Main.immediate)
        runBlocking { baseRepo.addGroup(group) }
        val gate = CompletableDeferred<Unit>()
        val gatedRepo = object : IRouteGroupRepository by baseRepo {
            override suspend fun deleteGroup(groupId: String) {
                gate.await()
                baseRepo.deleteGroup(groupId)
            }
        }
        val viewModel = createRouteViewModel(gatedRepo)
        val navigator = RecordingNavigator()

        composeTestRule.setContent {
            TrackrTheme {
                RouteDetailRoute(
                    groupId = group.id,
                    viewModel = viewModel,
                    navigator = navigator
                )
            }
        }

        triggerDeleteFromMenu()
        composeTestRule.waitForIdle()

        // 删除尚未完成前不提前返回
        assertEquals(0, navigator.popCount)

        // 删除完成后返回一次，且不闪现「这条路线已经不在了」
        gate.complete(Unit)
        composeTestRule.waitForIdle()

        assertEquals(1, navigator.popCount)
        assertNull(viewModel.trackingMessage.value)
        composeTestRule.onNodeWithText("这条路线已经不在了").assertDoesNotExist()
    }

    @Test
    fun routeDetailRoute_deleteRetryAfterFailure_popsOnceAndClearsError() {
        val baseRepo = InMemoryRouteGroupRepository(Dispatchers.Main.immediate)
        runBlocking { baseRepo.addGroup(group) }
        var shouldFail = true
        val flakyRepo = object : IRouteGroupRepository by baseRepo {
            override suspend fun deleteGroup(groupId: String) {
                if (shouldFail) error("transient error")
                baseRepo.deleteGroup(groupId)
            }
        }
        val viewModel = createRouteViewModel(flakyRepo)
        val navigator = RecordingNavigator()

        composeTestRule.setContent {
            TrackrTheme {
                RouteDetailRoute(
                    groupId = group.id,
                    viewModel = viewModel,
                    navigator = navigator
                )
            }
        }

        triggerDeleteFromMenu()
        composeTestRule.waitForIdle()
        assertEquals(0, navigator.popCount)
        composeTestRule.onNodeWithText("删除失败，请重试").assertIsDisplayed()

        shouldFail = false
        triggerDeleteFromMenu()
        composeTestRule.waitForIdle()
        assertEquals(1, navigator.popCount)
        assertNull(viewModel.trackingMessage.value)
    }

    @Test
    fun routeDetailRoute_afterDeletingOneRoute_openingNextRouteDoesNotPopOrShowStaleError() {
        val groupB = group.copy(id = "g2", name = "公司 → 家")
        val baseRepo = InMemoryRouteGroupRepository(Dispatchers.Main.immediate)
        runBlocking {
            baseRepo.addGroup(group)
            baseRepo.addGroup(groupB)
        }
        var shouldFail = true
        val flakyRepo = object : IRouteGroupRepository by baseRepo {
            override suspend fun deleteGroup(groupId: String) {
                if (shouldFail) error("transient error")
                baseRepo.deleteGroup(groupId)
            }
        }
        val viewModel = createRouteViewModel(flakyRepo)
        val navigator = RecordingNavigator()
        var currentGroupId by mutableStateOf(group.id)

        composeTestRule.setContent {
            TrackrTheme {
                RouteDetailRoute(
                    groupId = currentGroupId,
                    viewModel = viewModel,
                    navigator = navigator
                )
            }
        }

        // 先失败一次，再重试成功删除第一条路线
        triggerDeleteFromMenu()
        composeTestRule.waitForIdle()
        assertEquals(0, navigator.popCount)

        shouldFail = false
        triggerDeleteFromMenu()
        composeTestRule.waitForIdle()
        assertEquals(1, navigator.popCount)

        // 用同一个共享 ViewModel 打开另一条路线：不误触发返回，也不串出旧错误提示
        currentGroupId = groupB.id
        composeTestRule.waitForIdle()

        assertEquals(1, navigator.popCount)
        composeTestRule.onNodeWithText("公司 → 家").assertIsDisplayed()
        composeTestRule.onNodeWithText("删除失败，请重试").assertDoesNotExist()
    }
}
