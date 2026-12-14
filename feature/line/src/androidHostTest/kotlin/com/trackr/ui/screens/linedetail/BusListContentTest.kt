package com.trackr.ui.screens.linedetail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.BusStop
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.LiveBus
import com.trackr.core.model.UxProfile
import com.trackr.ui.screens.linedetail.components.BusListContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BusListContentTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val lineDirection = BusLineDirection(
        lineId = "line_001",
        name = "71路",
        direction = 0,
        startStop = "延安东路外滩",
        endStop = "申昆路枢纽站",
        source = DataSourceType.CUSTOM
    )

    private val stops = (1..5).map { order ->
        BusStop(stopId = "s$order", name = "第${order}站", order = order)
    }

    private fun setContent(bus: LiveBus) {
        val detail = BusLineDetail(
            line = lineDirection,
            stops = stops,
            buses = listOf(bus),
            targetOrder = 5
        )
        composeTestRule.setContent {
            TrackrTheme {
                BusListContent(
                    lineDetail = detail,
                    selectedStop = stops[4],
                    onBack = {},
                    onSelectBus = {}
                )
            }
        }
    }

    @Test
    fun missingEta_withDistance_showsDistanceInsteadOfNoPrediction() {
        setContent(
            LiveBus(
                busId = "b1",
                plateOrFleetNo = "沪A1234",
                order = 2,
                distanceToTargetMeters = 320
            )
        )

        composeTestRule.onNodeWithText("距本站 320米").assertIsDisplayed()
        composeTestRule.onNodeWithText("无预测").assertDoesNotExist()
    }

    @Test
    fun passedBus_hidesDistance() {
        setContent(
            LiveBus(
                busId = "b1",
                plateOrFleetNo = "沪A1234",
                order = 6,
                distanceToTargetMeters = 320
            )
        )

        composeTestRule.onNodeWithText("距本站", substring = true).assertDoesNotExist()
    }

    @Test
    fun busListDashboard_rendersIncomingHeroAndPassedSection() {
        val incoming = LiveBus(
            busId = "b1",
            plateOrFleetNo = "闽B06919D",
            order = 3,
            etaSeconds = 240,
            expectedArrivalTimeText = "18:31"
        )
        val passed = LiveBus(
            busId = "b2",
            plateOrFleetNo = "闽B03039D",
            order = 6
        )
        val detail = BusLineDetail(
            line = lineDirection,
            stops = stops,
            buses = listOf(passed, incoming),
            targetOrder = 5
        )
        var backClicked = false
        var selectedBusId: String? = null

        composeTestRule.setContent {
            TrackrTheme(uxProfile = UxProfile.NothingOs) {
                BusListDashboard(
                    lineDetail = detail,
                    selectedStop = stops[4],
                    onBack = { backClicked = true },
                    onSelectBus = { selectedBusId = it.busId }
                )
            }
        }

        composeTestRule.onNodeWithText("ALL BUSES · 共 2 辆").assertIsDisplayed()
        composeTestRule.onNodeWithText("闽B06919D").assertIsDisplayed()
        composeTestRule.onNodeWithText("4 MIN").assertIsDisplayed()
        composeTestRule.onNodeWithText("PASSED · 已过本站").assertIsDisplayed()
        composeTestRule.onNodeWithText("闽B03039D").assertIsDisplayed()

        composeTestRule.onNodeWithText("闽B06919D").performClick()
        assertEquals("b1", selectedBusId)
        composeTestRule.onNodeWithText("返回").performClick()
        assertTrue(backClicked)
    }
}
