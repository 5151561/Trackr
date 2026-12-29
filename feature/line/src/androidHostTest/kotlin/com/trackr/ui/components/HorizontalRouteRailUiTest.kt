package com.trackr.ui.components

import androidx.compose.foundation.rememberScrollState
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.BusStop
import com.trackr.core.model.LiveBus
import com.trackr.core.model.UxProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 横排走向条：站名竖排但无障碍读完整站名；点站换候车、点车标跟随。
 */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h800dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class HorizontalRouteRailUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val stops = listOf(
        BusStop(stopId = "1", name = "汉口路", order = 1),
        BusStop(stopId = "2", name = "人民广场", order = 2),
        BusStop(stopId = "3", name = "上海体育馆", order = 3)
    )

    @Test
    fun rendersAllStops_clickSelectsStation() {
        var selected: BusStop? = null

        composeTestRule.setContent {
            TrackrTheme {
                HorizontalRouteRail(
                    stops = stops,
                    buses = emptyList(),
                    selectedStop = stops[1],
                    selectedBusId = null,
                    scrollState = rememberScrollState(),
                    onSelectStop = { selected = it },
                    onSelectBus = {}
                )
            }
        }

        composeTestRule.onNodeWithContentDescription("汉口路").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("人民广场").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("上海体育馆").assertIsDisplayed()

        composeTestRule.onNodeWithContentDescription("上海体育馆").performClick()

        assertEquals("上海体育馆", selected?.name)
        assertEquals(3, selected?.order)
    }

    @Test
    fun clickBusChip_followsBus() {
        var followed: LiveBus? = null
        val bus = LiveBus(
            busId = "bus_101",
            plateOrFleetNo = "沪A1234",
            order = 2,
            segmentProgress = 0.5f,
            wgsLat = 31.0,
            wgsLng = 121.0
        )

        composeTestRule.setContent {
            TrackrTheme {
                HorizontalRouteRail(
                    stops = stops,
                    buses = listOf(bus),
                    selectedStop = stops[1],
                    selectedBusId = null,
                    scrollState = rememberScrollState(),
                    onSelectStop = {},
                    onSelectBus = { followed = it }
                )
            }
        }

        // 车牌在窄车标里缩成 4 位
        composeTestRule.onNodeWithText("1234").performClick()

        assertEquals("bus_101", followed?.busId)
    }

    @Test
    fun longStopName_getsFullHeightWithoutEllipsis() {
        val longName = "浦东国际机场T2航站楼"
        composeTestRule.setContent {
            TrackrTheme {
                HorizontalRouteRail(
                    stops = listOf(BusStop(stopId = "1", name = longName, order = 1)),
                    buses = emptyList(),
                    selectedStop = null,
                    selectedBusId = null,
                    scrollState = rememberScrollState(),
                    onSelectStop = {},
                    onSelectBus = {}
                )
            }
        }

        // 站名一个字一行，逐行读：字数全部渲染出来，最后一行没有省略号
        val vertical = longName.map { it.toString() }.joinToString("\n")
        val results = mutableListOf<TextLayoutResult>()
        composeTestRule.onNodeWithText(vertical, useUnmergedTree = true)
            .fetchSemanticsNode()
            .config.getOrNull(SemanticsActions.GetTextLayoutResult)
            ?.action
            ?.invoke(results)

        val layout = results.single()
        assertEquals(longName.length, layout.lineCount)
        assertFalse("站名高度被裁", layout.didOverflowHeight)
        assertFalse("站名被省略号截断", layout.isLineEllipsized(layout.lineCount - 1))
    }

    @Test
    fun longLine_virtualizesOffscreenStopsAndRendersOnScroll() {
        val sixtyStops = (1..60).map { i ->
            BusStop(stopId = "s$i", name = "站点$i", order = i)
        }
        lateinit var scrollState: androidx.compose.foundation.ScrollState

        composeTestRule.setContent {
            scrollState = rememberScrollState()
            TrackrTheme {
                HorizontalRouteRail(
                    stops = sixtyStops,
                    buses = emptyList(),
                    selectedStop = sixtyStops[0],
                    selectedBusId = null,
                    scrollState = scrollState,
                    onSelectStop = {},
                    onSelectBus = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        // 起始视口（360dp ≈ 6 列 + 缓冲）渲染前段站点，末段站不参与组合
        composeTestRule.onNodeWithContentDescription("站点1").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("站点60").assertDoesNotExist()

        // 滚到末尾后，末段站按需组合并可见，首站退出组合
        composeTestRule.runOnIdle {
            kotlinx.coroutines.runBlocking { scrollState.scrollTo(scrollState.maxValue) }
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithContentDescription("站点60").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("站点1").assertDoesNotExist()
    }

    @Test
    fun dashboardLongLine_keepsHeightStableWhenSelectedAndConditionStopsScrollOffscreen() {
        val sixtyStops = (1..60).map { i ->
            BusStop(
                stopId = "s$i",
                name = if (i == 1) "首站长名示范站" else "站点$i",
                order = i,
                statusNote = if (i == 2) "响应式停靠" else null,
            )
        }
        lateinit var scrollState: androidx.compose.foundation.ScrollState

        composeTestRule.setContent {
            scrollState = rememberScrollState()
            TrackrTheme(uxProfile = UxProfile.NothingOs) {
                HorizontalRouteRail(
                    stops = sixtyStops,
                    buses = emptyList(),
                    selectedStop = sixtyStops[0],
                    selectedBusId = null,
                    scrollState = scrollState,
                    onSelectStop = {},
                    onSelectBus = {},
                )
            }
        }
        composeTestRule.waitForIdle()
        val initialBounds = composeTestRule.onNodeWithTag(HorizontalRailTags.ROOT).getUnclippedBoundsInRoot()
        val initialHeight = (initialBounds.bottom - initialBounds.top).value

        // 滚到末尾：选中站（「候车」胶囊）与条件站（「响应」标签）均滚出视口，整体高度保持稳定无跳动
        composeTestRule.runOnIdle {
            kotlinx.coroutines.runBlocking { scrollState.scrollTo(scrollState.maxValue) }
        }
        composeTestRule.waitForIdle()
        val scrolledBounds = composeTestRule.onNodeWithTag(HorizontalRailTags.ROOT).getUnclippedBoundsInRoot()
        val scrolledHeight = (scrolledBounds.bottom - scrolledBounds.top).value

        assertEquals(initialHeight, scrolledHeight, 1.0f)
    }

    @Test
    fun dashboardLongLine_largeFontScaleWithCombinedSelectedAndConditionStop_keepsHeightStable() {
        val sixtyStops = (1..60).map { i ->
            BusStop(
                stopId = "s$i",
                name = if (i == 1) "首站长名示范站" else "站点$i",
                order = i,
                statusNote = if (i == 1) "响应式停靠" else null,
            )
        }
        lateinit var scrollState: androidx.compose.foundation.ScrollState

        composeTestRule.setContent {
            scrollState = rememberScrollState()
            val baseDensity = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                    density = baseDensity.density,
                    fontScale = 1.5f,
                )
            ) {
                TrackrTheme(uxProfile = UxProfile.NothingOs) {
                    HorizontalRouteRail(
                        stops = sixtyStops,
                        buses = emptyList(),
                        selectedStop = sixtyStops[0],
                        selectedBusId = null,
                        scrollState = scrollState,
                        onSelectStop = {},
                        onSelectBus = {},
                    )
                }
            }
        }
        composeTestRule.waitForIdle()
        val initialBounds = composeTestRule.onNodeWithTag(HorizontalRailTags.ROOT).getUnclippedBoundsInRoot()
        val initialHeight = (initialBounds.bottom - initialBounds.top).value

        composeTestRule.runOnIdle {
            kotlinx.coroutines.runBlocking { scrollState.scrollTo(scrollState.maxValue) }
        }
        composeTestRule.waitForIdle()
        val scrolledBounds = composeTestRule.onNodeWithTag(HorizontalRailTags.ROOT).getUnclippedBoundsInRoot()
        val scrolledHeight = (scrolledBounds.bottom - scrolledBounds.top).value

        assertEquals(initialHeight, scrolledHeight, 1.0f)
    }
}
