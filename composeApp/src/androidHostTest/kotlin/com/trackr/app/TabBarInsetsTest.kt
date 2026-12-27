package com.trackr.app

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.trackr.app.navigation.FloatingCapsuleTabBar
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.UxProfile
import com.trackr.core.navigation.ScreenKey
import com.trackr.ui.bottombar.LocalBottomBarCollapseOffset
import com.trackr.ui.bottombar.LocalBottomBarHeight
import com.trackr.ui.components.transitcode.TRANSIT_CODE_FAB_TAG
import com.trackr.ui.components.transitcode.TransitCodeFab
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * 验证悬浮胶囊底栏与系统导航栏安全区、12dp 悬空间距、底栏收起以及「乘车码」悬浮按钮的联动约定。
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-notnight")
class TabBarInsetsTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun computeHelpers_stripSystemNavBarInsetAndHandleHiddenBar() {
        val density = Density(density = 2f)
        // 80dp capsule+margin + 24dp system nav bar = 208px; system inset = 48px -> net = 80dp
        assertEquals(
            80.dp,
            computeBottomBarContentHeight(
                showTabBar = true,
                navBarHeightPx = 208,
                systemNavBarInsetPx = 48,
                initialContentHeight = 80.dp,
                density = density,
            ),
        )
        // 未测量完成时回退到 initialContentHeight
        assertEquals(
            80.dp,
            computeBottomBarContentHeight(
                showTabBar = true,
                navBarHeightPx = 0,
                systemNavBarInsetPx = 48,
                initialContentHeight = 80.dp,
                density = density,
            ),
        )
        // 子页面隐藏底栏时净占位为 0dp
        assertEquals(
            0.dp,
            computeBottomBarContentHeight(
                showTabBar = false,
                navBarHeightPx = 208,
                systemNavBarInsetPx = 48,
                initialContentHeight = 80.dp,
                density = density,
            ),
        )
        // 收起位移只按净高度（不含系统导航栏）下移，确保乘车码按钮停在系统栏上方
        assertEquals(0f, computeBottomBarCollapseOffsetPx(0f, 208, 48), 0.01f)
        assertEquals(80f, computeBottomBarCollapseOffsetPx(0.5f, 208, 48), 0.01f)
        assertEquals(160f, computeBottomBarCollapseOffsetPx(1f, 208, 48), 0.01f)
    }

    @Test
    fun floatingCapsule_respects16dpBottomMargin_systemInsets_collapse_andFabClearance() {
        var showTabBar by mutableStateOf(true)
        var translationFraction by mutableFloatStateOf(0f)
        var measuredBarHeightPx by mutableIntStateOf(0)
        var capturedBottomBarHeight: Dp = 0.dp
        var hostView: View? = null
        val tabBar = FloatingCapsuleTabBar(instrumentTabs = true)

        rule.setContent {
            hostView = LocalView.current
            val density = LocalDensity.current
            val systemInsetPx = WindowInsets.navigationBars.getBottom(density)
            val barContentHeight = computeBottomBarContentHeight(
                showTabBar = showTabBar,
                navBarHeightPx = measuredBarHeightPx,
                systemNavBarInsetPx = systemInsetPx,
                initialContentHeight = tabBar.initialContentHeight,
                density = density,
            )
            capturedBottomBarHeight = barContentHeight
            val collapseOffset: () -> Float = {
                computeBottomBarCollapseOffsetPx(
                    translationFraction = translationFraction,
                    navBarHeightPx = measuredBarHeightPx,
                    systemNavBarInsetPx = systemInsetPx,
                )
            }

            TrackrTheme(uxProfile = UxProfile.NothingOs) {
                CompositionLocalProvider(
                    LocalBottomBarHeight provides barContentHeight,
                    LocalBottomBarCollapseOffset provides collapseOffset,
                ) {
                    Scaffold(
                        contentWindowInsets = WindowInsets(0.dp),
                        bottomBar = {
                            if (showTabBar) {
                                Box(
                                    modifier = Modifier.graphicsLayer {
                                        translationY = translationFraction * size.height
                                    },
                                ) {
                                    tabBar.Content(
                                        tabs = listOf(
                                            ScreenKey.Home,
                                            ScreenKey.Reminders,
                                            ScreenKey.More,
                                        ),
                                        selected = ScreenKey.Home,
                                        onSelect = {},
                                        modifier = Modifier.onSizeChanged { measuredBarHeightPx = it.height },
                                    )
                                }
                            }
                        },
                        floatingActionButton = {
                            val fabCollapseOffset = LocalBottomBarCollapseOffset.current
                            TransitCodeFab(
                                expanded = true,
                                onClick = {},
                                modifier = Modifier
                                    .padding(bottom = LocalBottomBarHeight.current)
                                    .offset { IntOffset(0, fabCollapseOffset().roundToInt()) },
                            )
                        },
                    ) { padding ->
                        Box(Modifier.fillMaxSize().padding(padding))
                    }
                }
            }
        }
        rule.waitForIdle()

        // 1. 校验 54dp 胶囊高度与 16dp 底部悬空间距，以及净占位 70dp
        val containerBounds = rule.onNodeWithTag("floating_capsule_tab_bar").getUnclippedBoundsInRoot()
        val capsuleBounds = rule.onNodeWithTag("floating_capsule_surface").getUnclippedBoundsInRoot()
        assertEquals(54f, (capsuleBounds.bottom - capsuleBounds.top).value, 1f)
        assertEquals(16f, (containerBounds.bottom - capsuleBounds.bottom).value, 1f)
        assertEquals(70f, capturedBottomBarHeight.value, 1f)

        // 2. 展开态下「乘车码」按钮在胶囊上方，零遮挡
        val fabExpandedBounds = rule.onNodeWithTag(TRANSIT_CODE_FAB_TAG).getUnclippedBoundsInRoot()
        assertTrue(
            "展开底栏时乘车码 FAB 应在胶囊上方（fab.bottom=${fabExpandedBounds.bottom}, capsule.top=${capsuleBounds.top}）",
            fabExpandedBounds.bottom <= capsuleBounds.top,
        )

        // 3. 模拟系统导航栏安全区（24dp）：胶囊随系统安全区上抬，底部总留白 = 16dp + 24dp = 40dp
        val insetPx = with(rule.density) { 24.dp.roundToPx() }
        rule.runOnUiThread {
            val windowInsets = WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, insetPx))
                .build()
            ViewCompat.dispatchApplyWindowInsets(requireNotNull(hostView), windowInsets)
        }
        rule.waitForIdle()
        val containerWithInset = rule.onNodeWithTag("floating_capsule_tab_bar").getUnclippedBoundsInRoot()
        val capsuleWithInset = rule.onNodeWithTag("floating_capsule_surface").getUnclippedBoundsInRoot()
        assertEquals(40f, (containerWithInset.bottom - capsuleWithInset.bottom).value, 1.5f)
        assertEquals(70f, capturedBottomBarHeight.value, 1.5f)

        // 4. 底栏完全收起（translationFraction = 1f）：乘车码按钮同步向下平移 70dp（不含系统栏安全区）
        val fabBeforeCollapse = rule.onNodeWithTag(TRANSIT_CODE_FAB_TAG).getUnclippedBoundsInRoot()
        rule.runOnUiThread { translationFraction = 1f }
        rule.waitForIdle()
        val fabAfterCollapse = rule.onNodeWithTag(TRANSIT_CODE_FAB_TAG).getUnclippedBoundsInRoot()
        assertEquals(70f, (fabAfterCollapse.top - fabBeforeCollapse.top).value, 1.5f)

        // 5. 进入子页面（showTabBar = false）：底栏消失且净占位归零
        rule.runOnUiThread {
            translationFraction = 0f
            showTabBar = false
        }
        rule.waitForIdle()
        rule.onNodeWithTag("floating_capsule_tab_bar").assertDoesNotExist()
        assertEquals(0.dp, capturedBottomBarHeight)
        rule.onNodeWithTag(TRANSIT_CODE_FAB_TAG).assertIsDisplayed()
    }
}
