package com.trackr.ui.components

import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.BusStop
import com.trackr.core.model.LiveBus
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ExpressiveRouteRailUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun testRouteRailItems_insideLazyColumn_rendersAndHandlesClick() {
        val stops = listOf(
            BusStop(stopId = "1", name = "汉口路", order = 1),
            BusStop(stopId = "2", name = "人民广场", order = 2),
            BusStop(stopId = "3", name = "上海体育馆", order = 3)
        )
        val buses = listOf(
            LiveBus(busId = "bus_101", plateOrFleetNo = "沪A1234", order = 2, etaSeconds = 60)
        )

        var selectedStop: BusStop? = null

        composeTestRule.setContent {
            TrackrTheme {
                LazyColumn {
                    routeRailItems(
                        stops = stops,
                        busesByOrder = buses.groupBy { it.order },
                        selectedOrder = 1,
                        selectedBusId = null,
                        onSelectStop = { selectedStop = it },
                        onSelectBus = {}
                    )
                }
            }
        }

        composeTestRule.onNodeWithText("汉口路").assertIsDisplayed()
        composeTestRule.onNodeWithText("1234").assertIsDisplayed()

        composeTestRule.onNodeWithText("上海体育馆").performClick()
        assertEquals(3, selectedStop?.order)
        assertEquals(2, routeRailItemIndex(stops, 3))
    }

    @Test
    fun testVerticalRouteRail_rendersBusChipWithoutEnteringText() {
        val stops = listOf(
            BusStop(stopId = "1", name = "汉口路", order = 1),
            BusStop(stopId = "2", name = "人民广场", order = 2)
        )
        val buses = listOf(
            LiveBus(busId = "bus_101", plateOrFleetNo = "沪A1234", order = 2, isArrived = false),
            LiveBus(busId = "bus_102", plateOrFleetNo = "沪A5678", order = 1, isArrived = true)
        )

        composeTestRule.setContent {
            TrackrTheme {
                ExpressiveRouteRail(
                    stops = stops,
                    buses = buses,
                    selectedStop = stops[0],
                    onSelectStop = {},
                    onSelectBus = {}
                )
            }
        }

        // 未到站的车辆只展示简短车牌号，不再包含“进站中”后缀
        composeTestRule.onNodeWithText("1234").assertIsDisplayed()
        // 已到站的车辆保持展示“已到站”
        composeTestRule.onNodeWithText("已到站").assertIsDisplayed()
    }
}
