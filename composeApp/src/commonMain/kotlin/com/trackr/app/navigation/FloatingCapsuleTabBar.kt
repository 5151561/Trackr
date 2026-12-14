package com.trackr.app.navigation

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.dropUnlessResumed
import com.trackr.app.bottomTabLabel
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.navigation.ScreenKey

/**
 * 跨平台悬浮胶囊底栏（主题无关命名，供 Nothing 及未来多套主题复用）。
 *
 * 透明背景 + `68.dp` 悬浮胶囊 + `12.dp` 底部悬空边距 + 系统导航栏安全区；
 * 图标消费 [TrackrTheme.icons]，完整实现 [Role.Tab] 无障碍语义。
 */
internal class FloatingCapsuleTabBar : AppTabBar {
    override val collapsesOnScroll: Boolean = true
    override val initialContentHeight = 80.dp // 68dp capsule + 12dp bottom float margin

    @Composable
    override fun Content(
        tabs: List<ScreenKey>,
        selected: ScreenKey,
        onSelect: (ScreenKey) -> Unit,
        modifier: Modifier,
    ) {
        val icons = TrackrTheme.icons
        Box(
            modifier = modifier
                .testTag("floating_capsule_tab_bar")
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(34.dp),
                color = MaterialTheme.colorScheme.inverseSurface,
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                shadowElevation = 6.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(68.dp)
                    .testTag("floating_capsule_surface"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .selectableGroup(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    tabs.forEach { key ->
                        val isSelected = selected == key
                        val label = bottomTabLabel(key)
                        val tint = if (isSelected) {
                            MaterialTheme.colorScheme.inverseOnSurface
                        } else {
                            MaterialTheme.colorScheme.inverseOnSurface.copy(alpha = 0.56f)
                        }
                        val onTabClick = dropUnlessResumed { onSelect(key) }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .height(56.dp)
                                .clip(RoundedCornerShape(28.dp))
                                .selectable(
                                    selected = isSelected,
                                    onClick = onTabClick,
                                    role = Role.Tab,
                                )
                                .testTag("floating_tab_${key::class.simpleName}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            when (key) {
                                ScreenKey.Home -> icons.Bus(contentDescription = null, tint = tint, size = 20.dp)
                                ScreenKey.RoutePlan -> icons.Route(contentDescription = null, tint = tint, size = 20.dp)
                                ScreenKey.Reminders -> icons.Timer(contentDescription = null, tint = tint, size = 20.dp)
                                ScreenKey.More -> icons.Me(contentDescription = null, tint = tint, size = 20.dp)
                                else -> icons.Bus(contentDescription = null, tint = tint, size = 20.dp)
                            }
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = tint,
                                maxLines = 1,
                            )
                            Spacer(Modifier.height(3.dp))
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(4.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondary),
                                )
                            } else {
                                Spacer(Modifier.size(4.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
