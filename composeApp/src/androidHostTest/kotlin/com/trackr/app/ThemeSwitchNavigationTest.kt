package com.trackr.app

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.ui.NavDisplay
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.trackr.app.navigation.FloatingCapsuleTabBar
import com.trackr.app.navigation.MaterialAppTabBar
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.IconPackStyle
import com.trackr.core.model.TabBarStyle
import com.trackr.core.model.UxProfile
import com.trackr.core.navigation.NavigationState
import com.trackr.core.navigation.Navigator
import com.trackr.core.navigation.ScreenKey
import com.trackr.core.navigation.rememberNavigationState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-notnight")
class ThemeSwitchNavigationTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun classicTabBar_changesIconsWhenOnlyIconPackIsOverridden() {
        var profile by mutableStateOf(UxProfile.MaterialDefault)
        val tabs = listOf(ScreenKey.Home, ScreenKey.RoutePlan, ScreenKey.Reminders, ScreenKey.More)
        val bar = MaterialAppTabBar()
        rule.setContent {
            TrackrTheme(uxProfile = profile) {
                bar.Content(tabs, ScreenKey.Home, {}, Modifier)
            }
        }
        fun captureIcons() = tabs.map { key ->
            rule.onNodeWithContentDescription(bottomTabLabel(key), useUnmergedTree = true)
                .assertIsDisplayed().captureToImage().asAndroidBitmap()
        }
        val original = captureIcons()
        rule.runOnIdle { profile = profile.copy(iconPackOverride = IconPackStyle.PixelDotMatrix) }
        val pixel = captureIcons()
        rule.runOnIdle { profile = UxProfile.MaterialDefault }
        val restored = captureIcons()
        tabs.indices.forEach { index ->
            assertFalse("点阵覆写应改变 ${tabs[index]} 图标", original[index].sameAs(pixel[index]))
            assertTrue("取消覆写应恢复 ${tabs[index]} 图标", original[index].sameAs(restored[index]))
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun dashboard_accentsOnlySelectedIconAndLeavesLabelAreaClear() {
        val tabs = listOf(ScreenKey.Home, ScreenKey.RoutePlan, ScreenKey.Reminders, ScreenKey.More)
        val bar = FloatingCapsuleTabBar(instrumentTabs = true)
        var selected: ScreenKey by mutableStateOf(ScreenKey.Home)
        var profile by mutableStateOf(UxProfile.NothingOs)
        rule.setContent {
            TrackrTheme(uxProfile = profile, darkTheme = false) {
                bar.Content(tabs, selected, { selected = it }, Modifier)
            }
        }

        for (pack in IconPackStyle.entries) {
            rule.runOnIdle { profile = UxProfile.NothingOs.copy(iconPackOverride = pack) }
            for (tab in tabs) {
                rule.runOnIdle { selected = tab }
                for (key in tabs) {
                    val image = rule.onNodeWithTag("floating_tab_${key::class.simpleName}")
                        .captureToImage().asAndroidBitmap()
                    val redRows = (0 until image.height).filter { y ->
                        (0 until image.width).any { x ->
                            val pixel = image.getPixel(x, y)
                            Color.red(pixel) - Color.green(pixel) > 50
                        }
                    }
                    assertEquals("$pack / $key", key == tab, redRows.isNotEmpty())
                    assertTrue("红色只应出现在图标内", redRows.all { it < image.height * .6f })
                }
            }
        }
    }

    @Test
    fun floatingCapsuleTabBar_exposesTabRoleAndSwitchesTabs() {
        var selected: ScreenKey by mutableStateOf(ScreenKey.Home)
        val tabs = listOf(ScreenKey.Home, ScreenKey.Reminders, ScreenKey.More)
        val tabBar = FloatingCapsuleTabBar(instrumentTabs = true)

        rule.setContent {
            TrackrTheme(uxProfile = UxProfile.NothingOs) {
                tabBar.Content(
                    tabs = tabs,
                    selected = selected,
                    onSelect = { selected = it },
                    modifier = Modifier,
                )
            }
        }

        rule.onNodeWithTag("floating_capsule_tab_bar").assertIsDisplayed()
        rule.onNodeWithTag("floating_tab_Home")
            .assert(hasText("BUS"))
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertIsSelected()

        rule.onNodeWithTag("floating_tab_More").performClick()
        rule.waitForIdle()
        assertEquals(ScreenKey.More, selected)
        rule.onNodeWithTag("floating_tab_More").assertIsSelected()
    }

    @Test
    fun switchingThemeAndTabBarStyle_withNavDisplay_preservesMultiTabStacksScrollAndInput() {
        var profile by mutableStateOf(UxProfile.MaterialDefault)
        var capturedNavState: NavigationState? = null
        var capturedNavigator: Navigator? = null
        var capturedHomeListState: LazyListState? = null

        rule.setContent {
            // 与真实 TrackrRoot 同构：TrackrTheme 在外层，内部只切换 AppTabBar 实例，不重建 NavDisplay
            TrackrTheme(uxProfile = profile) {
                val navState = rememberNavigationState()
                val navigator = remember(navState) { Navigator(navState) }
                capturedNavState = navState
                capturedNavigator = navigator

                val platformBar = remember { MaterialAppTabBar() }
                val floatingBar = remember { FloatingCapsuleTabBar() }
                val bar = when (TrackrTheme.tabBar) {
                    TabBarStyle.ClassicDocked -> platformBar
                    TabBarStyle.FloatingCapsule -> floatingBar
                }

                val entries = remember(navigator) {
                    entryProvider<NavKey> {
                        entry<ScreenKey.Home> {
                            val listState = rememberLazyListState()
                            capturedHomeListState = listState
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize().testTag("home_list"),
                            ) {
                                items(40) { index ->
                                    Text(
                                        text = "Home item $index",
                                        modifier = Modifier.fillMaxWidth().height(56.dp),
                                    )
                                }
                            }
                        }
                        entry<ScreenKey.Search> {
                            var query by rememberSaveable { mutableStateOf("") }
                            Column(Modifier.fillMaxSize()) {
                                OutlinedTextField(
                                    value = query,
                                    onValueChange = { query = it },
                                    modifier = Modifier.testTag("search_input"),
                                )
                            }
                        }
                        entry<ScreenKey.RoutePlan> {
                            Text("RoutePlan root")
                        }
                        entry<ScreenKey.Reminders> {
                            Text("Reminders root")
                        }
                        entry<ScreenKey.More> {
                            Text("More root", modifier = Modifier.testTag("more_root"))
                        }
                        entry<ScreenKey.ThemeSettings> {
                            var draft by rememberSaveable { mutableStateOf("") }
                            Column(Modifier.fillMaxSize()) {
                                OutlinedTextField(
                                    value = draft,
                                    onValueChange = { draft = it },
                                    modifier = Modifier.testTag("theme_draft_input"),
                                )
                            }
                        }
                    }
                }

                Scaffold(
                    contentWindowInsets = WindowInsets(0.dp),
                    bottomBar = {
                        if (navState.isAtTabRoot) {
                            bar.Content(
                                tabs = listOf(ScreenKey.Home, ScreenKey.Reminders, ScreenKey.More),
                                selected = navState.topLevel,
                                onSelect = navigator::selectTab,
                                modifier = Modifier,
                            )
                        }
                    },
                ) { padding ->
                    NavDisplay(
                        entries = navState.toDecoratedEntries(startUnderneath = true, entryProvider = entries),
                        onBack = { navigator.back() },
                        modifier = Modifier.fillMaxSize().consumeWindowInsets(padding),
                    )
                }
            }
        }
        rule.waitForIdle()

        val navState = requireNotNull(capturedNavState)
        val navigator = requireNotNull(capturedNavigator)
        val homeListState = requireNotNull(capturedHomeListState)

        // 1. 首页滚动到第 12 项，再压入搜索页并输入文本（留在非当前页签的返回栈里）
        rule.runOnUiThread {
            homeListState.requestScrollToItem(12)
        }
        rule.waitForIdle()
        assertEquals(12, homeListState.firstVisibleItemIndex)

        rule.runOnUiThread { navigator.open(ScreenKey.Search) }
        rule.waitForIdle()
        rule.onNodeWithTag("search_input").performTextInput("325路")
        rule.waitForIdle()

        // 2. 切到「我的」页签，打开「主题设置」并输入草稿
        rule.runOnUiThread {
            navigator.selectTab(ScreenKey.More)
            navigator.open(ScreenKey.ThemeSettings)
        }
        rule.waitForIdle()
        rule.onNodeWithTag("theme_draft_input").performTextInput("D71921")
        rule.waitForIdle()

        // 3. 切到 Nothing（含悬浮胶囊底栏）：当前页签、栈顶草稿与非当前页签返回栈全部保留
        rule.runOnUiThread { profile = UxProfile.NothingOs }
        rule.waitForIdle()
        assertEquals(ScreenKey.More, navState.topLevel)
        assertEquals(listOf<NavKey>(ScreenKey.More, ScreenKey.ThemeSettings), navState.stacks[ScreenKey.More]?.toList())
        assertEquals(listOf<NavKey>(ScreenKey.Home, ScreenKey.Search), navState.stacks[ScreenKey.Home]?.toList())
        rule.onNodeWithTag("theme_draft_input").assert(hasText("D71921"))

        // 4. 返回「我的」根页，验证悬浮胶囊底栏显示；再切回「公交」页签，搜索页和输入仍在
        rule.runOnUiThread { navigator.back() }
        rule.waitForIdle()
        rule.onNodeWithTag("floating_capsule_tab_bar").assertIsDisplayed()

        rule.onNodeWithTag("floating_tab_Home").performClick()
        rule.waitForIdle()
        assertEquals(ScreenKey.Home, navState.topLevel)
        rule.onNodeWithTag("search_input").assert(hasText("325路"))

        // 5. 切回 Material 底栏样式，再返回首页根页：首页列表滚动位置仍停在第 12 项
        rule.runOnUiThread { profile = UxProfile.MaterialDefault }
        rule.waitForIdle()
        rule.onNodeWithTag("search_input").assert(hasText("325路"))

        rule.runOnUiThread { navigator.back() }
        rule.waitForIdle()
        rule.onNodeWithTag("floating_capsule_tab_bar").assertDoesNotExist()
        assertEquals(12, requireNotNull(capturedHomeListState).firstVisibleItemIndex)
        rule.onNodeWithText("Home item 12").assertIsDisplayed()
    }
}
