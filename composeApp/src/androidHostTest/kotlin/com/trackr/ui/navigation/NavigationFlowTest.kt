package com.trackr.ui.navigation

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.trackr.core.model.DataSourceType
import com.trackr.core.navigation.NavigationState
import com.trackr.core.navigation.Navigator
import com.trackr.core.navigation.ScreenKey
import com.trackr.core.navigation.TopLevel
import com.trackr.core.testing.FakeAmapKeyRepository
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Key 的组合规则由 AmapKeyRepositoryTest 覆盖，这里只检查页签变化和返回栈。 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class NavigationFlowTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val line = ScreenKey.LineDetail(
        cityId = "021",
        lineId = "line_49",
        targetOrder = 4,
        stopId = "stop_004",
        source = DataSourceType.CUSTOM,
        lineName = "49路",
    )

    private fun newState() = NavigationState(
        start = TopLevel.start,
        current = mutableStateOf(TopLevel.start),
        stacks = TopLevel.tabs.associateWith { NavBackStack<NavKey>(it) },
    )

    /** 最近一次组合时 [rememberVisibleTabs] 返回的页签 */
    private var visibleTabs: List<ScreenKey> = emptyList()

    private fun render(amapKeys: FakeAmapKeyRepository, state: NavigationState = newState()): NavigationState {
        composeTestRule.setContent {
            val navigator = remember { Navigator(state) }
            visibleTabs = rememberVisibleTabs(amapKeys, navigator)
        }
        composeTestRule.waitForIdle()
        return state
    }

    private fun assertRouteTabShown(shown: Boolean) {
        val expected = if (shown) {
            listOf(ScreenKey.Home, ScreenKey.RoutePlan, ScreenKey.Reminders, ScreenKey.More)
        } else {
            listOf(ScreenKey.Home, ScreenKey.Reminders, ScreenKey.More)
        }
        composeTestRule.runOnIdle { assertEquals(expected, visibleTabs) }
    }

    @Test
    fun keyClearedWhileOnRoutePlan_tabDisappears_andReturnsHomeWithRouteStackCleared() {
        val keys = FakeAmapKeyRepository(webKey = "web")
        val state = newState()
        Navigator(state).run {
            open(ScreenKey.Search)
            selectTab(ScreenKey.RoutePlan)
            open(line)
        }
        render(keys, state)
        assertRouteTabShown(true)
        assertEquals(ScreenKey.RoutePlan, state.topLevel)

        composeTestRule.runOnIdle { keys.setWebKey(null) }
        composeTestRule.waitForIdle()

        assertRouteTabShown(false)
        assertEquals(ScreenKey.Home, state.topLevel)
        assertEquals(listOf<NavKey>(ScreenKey.RoutePlan), state.stacks.getValue(ScreenKey.RoutePlan).toList())
        assertEquals("首页的栈保留", ScreenKey.Search, state.currentKey)
    }

    @Test
    fun savedOnRoutePlanButNoKeyAtStart_opensHome() {
        // 进程重建时恢复到「路线规划」，但 Key 已经没了：第一次组合就回首页
        val state = newState()
        Navigator(state).selectTab(ScreenKey.RoutePlan)
        render(FakeAmapKeyRepository(), state)
        assertEquals(ScreenKey.Home, state.topLevel)
    }

    @Test
    fun keyAddedLater_showsTabWithoutSwitching() {
        val keys = FakeAmapKeyRepository()
        val state = render(keys)
        assertRouteTabShown(false)

        composeTestRule.runOnIdle { keys.setAndroidKey("and") }
        composeTestRule.waitForIdle()

        assertRouteTabShown(true)
        assertEquals(ScreenKey.Home, state.topLevel)
    }
}
