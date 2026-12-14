package com.trackr.core.navigation

import androidx.compose.runtime.mutableStateOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.trackr.core.navigation.deeplink.DeepLink
import kotlin.test.Test
import kotlin.test.assertEquals

class TrackrTransitionsTest {

    @Test
    fun classify_selectTabAlwaysUsesFadeThroughEvenOnPopCallback() {
        assertEquals(
            NavTransitionKind.FadeThrough,
            classifyNavTransition(NavigationAction.SelectTab, isPopCallback = false, style = NavTransitionStyle.SharedAxis),
        )
        // More -> Home shrinks stacksInUse from [Home, More] to [Home], triggering pop callback
        assertEquals(
            NavTransitionKind.FadeThrough,
            classifyNavTransition(NavigationAction.SelectTab, isPopCallback = true, style = NavTransitionStyle.SharedAxis),
        )
    }

    @Test
    fun classify_backFromOtherTabToHomeUsesBackwardNotFadeThrough() {
        assertEquals(
            NavTransitionKind.Backward,
            classifyNavTransition(NavigationAction.Back, isPopCallback = true, style = NavTransitionStyle.SharedAxis),
        )
        assertEquals(
            NavTransitionKind.Backward,
            classifyNavTransition(NavigationAction.ReselectTab, isPopCallback = true, style = NavTransitionStyle.SnappySlide),
        )
    }

    @Test
    fun classify_coldDeepLinkRestoreAndTabsChangedUseInstant() {
        for (action in listOf(NavigationAction.DeepLinkCold, NavigationAction.TabsChanged, NavigationAction.None)) {
            assertEquals(
                NavTransitionKind.Instant,
                classifyNavTransition(action, isPopCallback = false, style = NavTransitionStyle.SharedAxis),
            )
            assertEquals(
                NavTransitionKind.Instant,
                classifyNavTransition(action, isPopCallback = true, style = NavTransitionStyle.SnappySlide),
            )
        }
    }

    @Test
    fun classify_instantStyleOverridesAllActions() {
        for (action in NavigationAction.entries) {
            assertEquals(
                NavTransitionKind.Instant,
                classifyNavTransition(action, isPopCallback = false, style = NavTransitionStyle.Instant),
            )
            assertEquals(
                NavTransitionKind.Instant,
                classifyNavTransition(action, isPopCallback = true, style = NavTransitionStyle.Instant),
            )
        }
    }

    @Test
    fun classify_openAndWarmDeepLinkUseForward() {
        assertEquals(
            NavTransitionKind.Forward,
            classifyNavTransition(NavigationAction.Open, isPopCallback = false, style = NavTransitionStyle.SharedAxis),
        )
        assertEquals(
            NavTransitionKind.Forward,
            classifyNavTransition(NavigationAction.DeepLinkWarm, isPopCallback = false, style = NavTransitionStyle.FadeOnly),
        )
    }

    @Test
    fun navigator_recordsDistinctLastActionForSameRouteChange() {
        val state = NavigationState(
            start = ScreenKey.Home,
            current = mutableStateOf(ScreenKey.Home),
            stacks = mapOf(
                ScreenKey.Home to NavBackStack<NavKey>(ScreenKey.Home),
                ScreenKey.More to NavBackStack<NavKey>(ScreenKey.More),
            ),
        )
        val navigator = Navigator(state)
        assertEquals(NavigationAction.None, navigator.lastAction)

        // 1. Click More tab -> SelectTab
        navigator.selectTab(ScreenKey.More)
        assertEquals(NavigationAction.SelectTab, navigator.lastAction)

        // 2. Click Home tab -> SelectTab (FadeThrough)
        navigator.selectTab(ScreenKey.Home)
        assertEquals(NavigationAction.SelectTab, navigator.lastAction)

        // 3. Switch to More then press system Back -> Back (Backward)
        navigator.selectTab(ScreenKey.More)
        navigator.back()
        assertEquals(NavigationAction.Back, navigator.lastAction)

        // 4. Switch to More then drop More tab via config -> TabsChanged (Instant)
        navigator.selectTab(ScreenKey.More)
        navigator.onTabsChanged(setOf(ScreenKey.Home))
        assertEquals(NavigationAction.TabsChanged, navigator.lastAction)

        // 5. Cold vs warm deep link
        navigator.applyDeepLink(DeepLink.Stack(ScreenKey.Home, listOf(ScreenKey.Search)), coldStart = true)
        assertEquals(NavigationAction.DeepLinkCold, navigator.lastAction)
        navigator.applyDeepLink(DeepLink.Stack(ScreenKey.Home, listOf(ScreenKey.Search)), coldStart = false)
        assertEquals(NavigationAction.DeepLinkWarm, navigator.lastAction)
    }
}
