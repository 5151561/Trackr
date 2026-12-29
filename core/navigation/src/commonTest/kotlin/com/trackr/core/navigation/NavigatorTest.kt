package com.trackr.core.navigation

import androidx.compose.runtime.mutableStateOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.trackr.core.model.DataSourceType
import com.trackr.core.navigation.deeplink.DeepLink
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NavigatorTest {

    private val line49 = ScreenKey.LineDetail(
        cityId = "021",
        lineId = "line_49",
        targetOrder = 4,
        stopId = "stop_004",
        source = DataSourceType.CUSTOM,
        lineName = "49路",
    )
    private val stop = ScreenKey.StopDetail(cityId = "021", stopId = "stop_555", stopName = "陕西南路")

    private fun newState(): NavigationState = NavigationState(
        start = TopLevel.start,
        current = mutableStateOf(TopLevel.start),
        stacks = TopLevel.tabs.associateWith { NavBackStack<NavKey>(it) },
    )

    @Test
    fun open_pushesOnCurrentTab_andDedupsTop() {
        val state = newState()
        val navigator = Navigator(state)

        navigator.open(ScreenKey.Search)
        navigator.open(line49)
        navigator.open(line49) // 连点 / 重放：栈顶已是它，不再压栈

        assertEquals(listOf(ScreenKey.Home, ScreenKey.Search, line49), state.currentStack.toList())
        assertFalse(state.isAtTabRoot)
        // 别的页签的栈不受影响
        assertEquals(listOf<NavKey>(ScreenKey.More), state.stacks.getValue(ScreenKey.More).toList())
    }

    @Test
    fun back_popsChildPagesOneByOne_thenReturnsFalseAtStartRoot() {
        val state = newState()
        val navigator = Navigator(state)
        navigator.open(ScreenKey.Search)
        navigator.open(line49)

        assertTrue(navigator.back())
        assertEquals(ScreenKey.Search, state.currentKey)
        assertTrue(navigator.back())
        assertEquals(ScreenKey.Home, state.currentKey)
        assertFalse(navigator.back(), "首页根页按返回交给系统退出")
        assertEquals(ScreenKey.Home, state.topLevel)
        assertEquals(listOf<NavKey>(ScreenKey.Home), state.currentStack.toList())
    }

    @Test
    fun back_atNonStartTabRoot_returnsToStartTab_keepingItsStack() {
        val state = newState()
        val navigator = Navigator(state)
        navigator.open(line49)
        navigator.selectTab(ScreenKey.More)
        navigator.open(ScreenKey.About)

        assertTrue(navigator.back())
        assertEquals(ScreenKey.More, state.topLevel)
        assertEquals(ScreenKey.More, state.currentKey)

        assertTrue(navigator.back())
        assertEquals(ScreenKey.Home, state.topLevel)
        assertEquals(line49, state.currentKey, "回到首页页签时它的子页还在")
    }

    @Test
    fun selectTab_switchingPreservesEachTabsHistory() {
        val state = newState()
        val navigator = Navigator(state)

        navigator.open(ScreenKey.Search)
        navigator.selectTab(ScreenKey.More)
        navigator.open(ScreenKey.About)
        navigator.selectTab(ScreenKey.RoutePlan)
        navigator.open(line49)

        navigator.selectTab(ScreenKey.Home)
        assertEquals(ScreenKey.Search, state.currentKey)
        navigator.selectTab(ScreenKey.More)
        assertEquals(ScreenKey.About, state.currentKey)
        navigator.selectTab(ScreenKey.RoutePlan)
        assertEquals(listOf(ScreenKey.RoutePlan, line49), state.currentStack.toList())
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun selectTab_reselectingCurrentTab_popsToRoot_andEmitsReselect() = runTest {
        val state = newState()
        val navigator = Navigator(state)
        val reselected = mutableListOf<ScreenKey>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) { navigator.reselect.toList(reselected) }

        navigator.open(ScreenKey.Search)
        navigator.open(line49)
        navigator.selectTab(ScreenKey.Home)

        assertEquals(listOf<NavKey>(ScreenKey.Home), state.currentStack.toList())
        assertEquals(listOf<ScreenKey>(ScreenKey.Home), reselected)

        // 切到别的页签不算再点
        navigator.selectTab(ScreenKey.More)
        assertEquals(listOf<ScreenKey>(ScreenKey.Home), reselected)
        job.cancel()
    }

    @Test
    fun showInTab_neverStacksDuplicatesOrOnTopOfOtherChildPages() {
        val state = newState()
        val navigator = Navigator(state)
        val homeStack = state.stacks.getValue(ScreenKey.Home)

        // 首页栈停在线路详情：去收藏先回根，不叠成 [Home, LineDetail, FavoritesGroup]
        navigator.open(line49)
        navigator.selectTab(ScreenKey.RoutePlan)
        navigator.showInTab(ScreenKey.Home, ScreenKey.FavoritesGroup)
        assertEquals(listOf<NavKey>(ScreenKey.Home, ScreenKey.FavoritesGroup), homeStack.toList())

        // 收藏页上又开了线路详情：再去收藏退回已有的收藏页，不压第二个
        navigator.open(line49)
        navigator.selectTab(ScreenKey.RoutePlan)
        navigator.showInTab(ScreenKey.Home, ScreenKey.FavoritesGroup)
        assertEquals(ScreenKey.Home, state.topLevel)
        assertEquals(listOf<NavKey>(ScreenKey.Home, ScreenKey.FavoritesGroup), homeStack.toList())

        // 已在栈顶：不变
        navigator.showInTab(ScreenKey.Home, ScreenKey.FavoritesGroup)
        assertEquals(listOf<NavKey>(ScreenKey.Home, ScreenKey.FavoritesGroup), homeStack.toList())
        assertFailsWith<IllegalArgumentException> { navigator.showInTab(ScreenKey.Search, line49) }
    }

    @Test
    fun applyDeepLink_coldStart_buildsSyntheticStack_andBackReturnsToTabRootThenExits() {
        val state = newState()
        val navigator = Navigator(state)

        navigator.applyDeepLink(DeepLink.Stack(ScreenKey.Home, listOf(line49)))

        assertEquals(ScreenKey.Home, state.topLevel)
        assertEquals(listOf(ScreenKey.Home, line49), state.currentStack.toList())
        assertFalse(state.isAtTabRoot, "子页不显示底栏")
        assertTrue(navigator.back())
        assertEquals(listOf<NavKey>(ScreenKey.Home), state.currentStack.toList(), "按返回回到首页根页，不退出")
        assertFalse(navigator.back(), "首页根页再按返回才交给系统")
    }

    @Test
    fun applyDeepLink_warmStart_resetsTargetTabStack_leavesOtherTabsAlone() {
        val state = newState()
        val navigator = Navigator(state)
        navigator.open(ScreenKey.Search)
        navigator.open(stop)
        navigator.selectTab(ScreenKey.More)
        navigator.open(ScreenKey.About)

        navigator.applyDeepLink(DeepLink.Stack(ScreenKey.Home, listOf(line49)))

        assertEquals(ScreenKey.Home, state.topLevel)
        assertEquals(listOf(ScreenKey.Home, line49), state.currentStack.toList(), "首页栈重置为 [首页, 线路]，原来的子页不留")
        assertEquals(listOf(ScreenKey.More, ScreenKey.About), state.stacks.getValue(ScreenKey.More).toList(), "别的页签的栈不动")
        assertTrue(navigator.back())
        assertEquals(ScreenKey.Home, state.currentKey)
    }

    @Test
    fun applyDeepLink_multiLevelStack_skipsTabRootAndAdjacentDuplicates() {
        val state = newState()
        val navigator = Navigator(state)

        navigator.applyDeepLink(DeepLink.Stack(ScreenKey.Home, listOf(ScreenKey.Home, stop, stop, line49)))

        assertEquals(listOf(ScreenKey.Home, stop, line49), state.currentStack.toList())
    }

    @Test
    fun onTabsChanged_currentTabHidden_clearsItAndReturnsToStart() {
        val state = newState()
        val navigator = Navigator(state)
        navigator.open(ScreenKey.Search)
        navigator.selectTab(ScreenKey.RoutePlan)
        navigator.open(line49)

        navigator.onTabsChanged(setOf(ScreenKey.Home, ScreenKey.More))

        assertEquals(ScreenKey.Home, state.topLevel)
        assertEquals(ScreenKey.Search, state.currentKey, "起始页签的栈保留")
        assertEquals(listOf<NavKey>(ScreenKey.RoutePlan), state.stacks.getValue(ScreenKey.RoutePlan).toList())
    }

    @Test
    fun isShowingRootOf_matchesOldShouldPollHomeTabCondition() {
        // 旧算法：selectedTab == "home" && homeBackStack.last() is Home（再加 Activity ≥ STARTED，由页面层判断）
        val state = newState()
        val navigator = Navigator(state)
        assertTrue(state.isShowingRootOf(ScreenKey.Home))

        navigator.open(line49)
        assertFalse(state.isShowingRootOf(ScreenKey.Home), "进详情停轮询")

        navigator.back()
        assertTrue(state.isShowingRootOf(ScreenKey.Home))

        navigator.selectTab(ScreenKey.More)
        assertFalse(state.isShowingRootOf(ScreenKey.Home), "切页签停轮询")
        assertTrue(state.isShowingRootOf(ScreenKey.More))
    }

    // ---- 「上了哪辆？」弹层（OverlayKey） ----

    @Test
    fun overlayOnTabRoot_stillCountsAsTabRoot_andBackClosesIt() {
        val state = newState()
        val navigator = Navigator(state)
        val sheet = ScreenKey.ChooseBoardedBus("s-1")

        navigator.open(sheet)
        navigator.open(sheet) // 通知重放：不叠第二个

        assertEquals(listOf<NavKey>(ScreenKey.Home, sheet), state.currentStack.toList())
        assertTrue(state.isAtTabRoot, "根页上叠弹层：底栏照常显示")
        assertTrue(navigator.back())
        assertEquals(listOf<NavKey>(ScreenKey.Home), state.currentStack.toList())
    }

    @Test
    fun overlayOnChildPage_isNotTabRoot() {
        val state = newState()
        val navigator = Navigator(state)
        navigator.open(stop)
        navigator.open(ScreenKey.ChooseBoardedBus("s-1"))

        assertFalse(state.isAtTabRoot)
    }

    @Test
    fun dismiss_removesOnlyThatOverlay_evenIfNotOnTop() {
        val state = newState()
        val navigator = Navigator(state)
        val sheet = ScreenKey.ChooseBoardedBus("s-1")
        navigator.open(stop)
        navigator.open(sheet)

        navigator.dismiss(sheet)
        assertEquals(listOf<NavKey>(ScreenKey.Home, stop), state.currentStack.toList())

        // 已经被返回关掉了再 dismiss：什么都不做，不会把站点页也退掉
        navigator.dismiss(sheet)
        assertEquals(listOf<NavKey>(ScreenKey.Home, stop), state.currentStack.toList())
        // 页签根页不会被拿掉
        navigator.dismiss(ScreenKey.Home)
        assertEquals(listOf<NavKey>(ScreenKey.Home, stop), state.currentStack.toList())
    }
}
