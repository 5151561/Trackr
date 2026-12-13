package com.trackr.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.trackr.app.navigation.FloatingCapsuleTabBar
import com.trackr.app.navigation.MaterialAppTabBar
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.TabBarStyle
import com.trackr.core.model.UxProfile
import com.trackr.core.navigation.Navigator
import com.trackr.core.navigation.ScreenKey
import com.trackr.core.navigation.rememberNavigationState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-notnight")
class ThemeSwitchNavigationTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun floatingCapsuleTabBar_exposesTabRoleAndSwitchesTabs() {
        var selected: ScreenKey by mutableStateOf(ScreenKey.Home)
        val tabs = listOf(ScreenKey.Home, ScreenKey.Reminders, ScreenKey.More)
        val tabBar = FloatingCapsuleTabBar()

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
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertIsSelected()

        rule.onNodeWithTag("floating_tab_More").performClick()
        rule.waitForIdle()
        assertEquals(ScreenKey.More, selected)
        rule.onNodeWithTag("floating_tab_More").assertIsSelected()
    }

    @Test
    fun switchingThemeAndTabBarStyle_preservesNavigationBackStackAndSelectedTab() {
        var profile by mutableStateOf(UxProfile.MaterialDefault)
        var capturedNavState: com.trackr.core.navigation.NavigationState? = null
        var capturedNavigator: Navigator? = null

        rule.setContent {
            // 与真实 TrackrRoot 结构一致：导航状态在 TrackrTheme 内层创建，确保切换主题不会重建内部导航树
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
                bar.Content(
                    tabs = listOf(ScreenKey.Home, ScreenKey.Reminders, ScreenKey.More),
                    selected = navState.topLevel,
                    onSelect = navigator::selectTab,
                    modifier = Modifier,
                )
            }
        }

        rule.runOnUiThread {
            capturedNavigator!!.selectTab(ScreenKey.More)
            capturedNavigator!!.open(ScreenKey.ThemeSettings)
        }
        rule.waitForIdle()
        assertEquals(ScreenKey.More, capturedNavState!!.topLevel)
        assertEquals(ScreenKey.ThemeSettings, capturedNavState!!.currentStack.last())

        // 切到 Nothing（含悬浮胶囊底栏），不重建导航树，多栈与当前页签完整保留
        rule.runOnUiThread { profile = UxProfile.NothingOs }
        rule.waitForIdle()
        rule.onNodeWithTag("floating_capsule_tab_bar").assertIsDisplayed()
        assertEquals(ScreenKey.More, capturedNavState!!.topLevel)
        assertEquals(ScreenKey.ThemeSettings, capturedNavState!!.currentStack.last())

        // 切回 Material，导航栈依然完整保留
        rule.runOnUiThread { profile = UxProfile.MaterialDefault }
        rule.waitForIdle()
        rule.onNodeWithTag("floating_capsule_tab_bar").assertDoesNotExist()
        assertEquals(ScreenKey.More, capturedNavState!!.topLevel)
        assertEquals(ScreenKey.ThemeSettings, capturedNavState!!.currentStack.last())
    }
}
