package com.trackr.app.navigation

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.dropUnlessResumed
import com.trackr.app.bottomTabLabel
import com.trackr.core.designsystem.component.dashboard.DashboardBarHeight
import com.trackr.core.designsystem.component.dashboard.DashboardTab
import com.trackr.core.designsystem.component.dashboard.DashboardTabContent
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.navigation.ScreenKey

/**
 * 跨平台悬浮胶囊底栏（主题无关命名，供 Nothing 及未来多套主题复用）。
 *
 * 透明背景 + 悬浮胶囊 + 主题底部间距 + 系统导航栏安全区；
 * 图标消费 当前主题的图标包，完整实现 [Role.Tab] 无障碍语义。
 */
internal class FloatingCapsuleTabBar(private val instrumentTabs: Boolean = false) : AppTabBar {
    private val bottomGap = if (instrumentTabs) 16.dp else 12.dp
    override val collapsesOnScroll: Boolean = true
    private val barHeight = if (instrumentTabs) DashboardBarHeight else 68.dp
    override val initialContentHeight = barHeight + bottomGap

    @OptIn(ExperimentalMaterial3ExpressiveApi::class)
    @Composable
    override fun Content(
        tabs: List<ScreenKey>,
        selected: ScreenKey,
        onSelect: (ScreenKey) -> Unit,
        modifier: Modifier,
    ) {
        Box(
            modifier = modifier
                .testTag("floating_capsule_tab_bar")
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = if (instrumentTabs) 16.dp else 20.dp)
                .padding(bottom = bottomGap),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(barHeight)
                    .testTag("floating_capsule_surface"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (instrumentTabs) 12.dp else 8.dp)
                        .selectableGroup(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    tabs.forEach { key ->
                        val isSelected = selected == key
                        val label = bottomTabLabel(key)
                        val onTabClick = dropUnlessResumed { onSelect(key) }
                        val tabModifier = Modifier
                            .weight(1f)
                            .height(if (instrumentTabs) barHeight else 56.dp)
                            .clip(CircleShape)
                            .selectable(selected = isSelected, onClick = onTabClick, role = Role.Tab)
                            .testTag("floating_tab_${key::class.simpleName}")
                        if (instrumentTabs) {
                            DashboardTabContent(dashboardTab(key), isSelected, tabModifier, label)
                            return@forEach
                        }
                        FloatingCapsuleTabItem(
                            key = key,
                            label = label,
                            isSelected = isSelected,
                            modifier = tabModifier,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun FloatingCapsuleTabItem(
    key: ScreenKey,
    label: String,
    isSelected: Boolean,
    modifier: Modifier,
) {
    val motion = TrackrTheme.motion
    val animateTab = motion.microMotionEnabled && !motion.reducedMotion
    val tintState = animateColorAsState(
        targetValue = MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = if (isSelected) 1f else .56f),
        animationSpec = if (animateTab) MaterialTheme.motionScheme.fastEffectsSpec() else snap(),
        label = "floating_tab_tint_${key::class.simpleName}",
    )
    val dotScaleState = animateFloatAsState(
        targetValue = if (isSelected) 1f else 0f,
        animationSpec = if (animateTab) MaterialTheme.motionScheme.fastSpatialSpec() else snap(),
        label = "floating_tab_dot_${key::class.simpleName}",
    )
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        FloatingCapsuleTabTintContent(key = key, label = label, tintProvider = { tintState.value })
        Spacer(Modifier.height(3.dp))
        val dotSize = 4.dp
        Box(
            modifier = Modifier
                .size(dotSize)
                .graphicsLayer {
                    val scale = dotScaleState.value
                    scaleX = scale
                    scaleY = scale
                    alpha = scale.coerceIn(0f, 1f)
                }
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.secondary),
        )
    }
}

@Composable
private fun FloatingCapsuleTabTintContent(
    key: ScreenKey,
    label: String,
    tintProvider: () -> androidx.compose.ui.graphics.Color,
) {
    val tint = tintProvider()
    AppTabIcon(key, contentDescription = null, tint = tint, size = 20.dp)
    Spacer(Modifier.height(3.dp))
    Text(label, style = MaterialTheme.typography.labelSmall, color = tint, maxLines = 1)
}

private fun dashboardTab(key: ScreenKey): DashboardTab = when (key) {
    ScreenKey.Home -> DashboardTab.Bus
    ScreenKey.RoutePlan -> DashboardTab.Route
    ScreenKey.Reminders -> DashboardTab.Timer
    ScreenKey.More -> DashboardTab.Me
    else -> error("$key 不是顶层页签")
}
