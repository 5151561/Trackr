package com.trackr.ui.screens.linedetail

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.BusStop
import com.trackr.core.model.LiveBus
import com.trackr.core.model.RailMode
import com.trackr.core.model.UxProfile
import com.trackr.core.model.VisualStyle
import com.trackr.ui.components.HorizontalRailTags
import com.trackr.ui.screens.linedetail.components.BusListContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LineLayoutIsolationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun sampleStops(count: Int = 12): List<BusStop> =
        (1..count).map { order ->
            BusStop(
                stopId = "s$order",
                name = "测试站$order",
                order = order,
            )
        }

    private fun sampleBuses(count: Int = 24): List<LiveBus> =
        (1..count).map { i ->
            LiveBus(
                busId = "bus_$i",
                plateOrFleetNo = "闽B${10000 + i}",
                order = if (i <= 16) (i % 6) + 1 else 8 + (i % 4),
                etaSeconds = if (i <= 16) i * 90 else -1,
                distanceToTargetMeters = if (i <= 16) i * 250 else null,
                isArrived = i == 1,
                speedKmh = 28.0,
            )
        }

    private fun sampleDetail(busCount: Int = 24): BusLineDetail {
        val stops = sampleStops()
        return BusLineDetail(
            line = BusLineDirection(
                lineId = "line_331",
                name = "331夜班",
                direction = 0,
                startStop = stops.first().name,
                endStop = stops.last().name,
                firstTime = "06:00",
                lastTime = "23:00",
                price = "2元",
            ),
            stops = stops,
            buses = sampleBuses(busCount),
        )
    }

    @Test
    fun standardHorizontalRail_heroCollapse_keepsRailHeightInvariantAndMovesSmoothly() {
        val detail = sampleDetail(busCount = 3)
        val static = LineStatic(line = detail.line, reverseDirection = null, stops = detail.stops)
        val live = LineLive(buses = detail.buses, updatedAtMillis = 1_700_000_000_000L)
        val uiState = LineDetailUiState(
            static = static,
            live = live,
            selectedStop = detail.stops[5],
            railMode = RailMode.Horizontal,
        )

        composeTestRule.setContent {
            TrackrTheme(uxProfile = UxProfile(baseStyle = VisualStyle.Material)) {
                LineDetailScreen(state = uiState, onEvent = {})
            }
        }
        composeTestRule.waitForIdle()

        val expandedBounds = composeTestRule.onNodeWithTag(HorizontalRailTags.ROOT).getUnclippedBoundsInRoot()
        val expandedHeight = expandedBounds.bottom - expandedBounds.top

        // 收起主卡并按动画进度采样（0% / 50% / 100%）：走向条自身高度严格保持不变，仅 Y 坐标平滑上移
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.onNodeWithContentDescription("收起卡片").performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        val midBounds = composeTestRule.onNodeWithTag(HorizontalRailTags.ROOT).getUnclippedBoundsInRoot()
        composeTestRule.mainClock.advanceTimeBy(600L)
        val collapsedBounds = composeTestRule.onNodeWithTag(HorizontalRailTags.ROOT).getUnclippedBoundsInRoot()

        assertEquals(expandedHeight.value, (midBounds.bottom - midBounds.top).value, 0.5f)
        assertEquals(expandedHeight.value, (collapsedBounds.bottom - collapsedBounds.top).value, 0.5f)
        assertTrue(collapsedBounds.top <= expandedBounds.top)
    }

    @Test
    fun busListDashboard_lazyModeWith24Buses_rendersInBoundedHeightAndSelectsBus() {
        val detail = sampleDetail(busCount = 24)
        var selectedBusId: String? = null

        composeTestRule.setContent {
            TrackrTheme(uxProfile = UxProfile(baseStyle = VisualStyle.Nothing)) {
                Box(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    BusListDashboard(
                        lineDetail = detail,
                        selectedStop = detail.stops[6],
                        onBack = {},
                        onSelectBus = { selectedBusId = it.busId },
                        modifier = Modifier.heightIn(max = 360.dp),
                        useLazyList = true,
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("闽B10001").assertIsDisplayed().performClick()
        assertEquals("bus_1", selectedBusId)
    }

    @Test
    fun busListContent_lazyModeWith24Buses_rendersInBoundedHeightAndSelectsBus() {
        val detail = sampleDetail(busCount = 24)
        var selectedBusId: String? = null

        composeTestRule.setContent {
            TrackrTheme(uxProfile = UxProfile(baseStyle = VisualStyle.Material)) {
                Box(Modifier.fillMaxWidth().heightIn(max = 360.dp)) {
                    BusListContent(
                        lineDetail = detail,
                        selectedStop = detail.stops[6],
                        onBack = {},
                        onSelectBus = { selectedBusId = it.busId },
                        modifier = Modifier.heightIn(max = 360.dp),
                        useLazyList = true,
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("闽B10001").assertIsDisplayed().performClick()
        assertEquals("bus_1", selectedBusId)
    }
}
