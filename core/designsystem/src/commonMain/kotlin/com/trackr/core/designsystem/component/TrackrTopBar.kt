package com.trackr.core.designsystem.component

import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.dashboard.DashIcon
import com.trackr.core.designsystem.component.dashboard.DashTitle
import com.trackr.core.designsystem.component.dashboard.DashTop
import com.trackr.core.designsystem.component.dashboard.InstrumentLabel
import com.trackr.core.designsystem.component.dashboard.MatrixTitle
import com.trackr.core.designsystem.component.dashboard.dashTopBarChrome
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.ComponentStyle
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.vectorResource

/** 顶栏左侧导航动作（返回 / 关闭等）。 */
@Immutable
data class TrackrTopBarNavigation(
    val icon: DrawableResource = Res.drawable.ic_back,
    val contentDescription: String,
    val onClick: () -> Unit,
)

/** 顶栏下拉菜单项（挂载在操作按钮上）。 */
@Immutable
data class TrackrTopBarMenuItem(
    val label: String,
    val isDestructive: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * 顶栏右侧语义操作项。业务页只构造一份数据与回调，由 [TrackrTopBar] 按当前主题槽位渲染。
 */
@Immutable
data class TrackrTopBarAction(
    val icon: DrawableResource? = null,
    val contentDescription: String,
    val label: String? = null,
    val enabled: Boolean = true,
    val inverse: Boolean = false,
    val tint: Color? = null,
    val modifier: Modifier = Modifier,
    val iconContent: (@Composable (size: Dp) -> Unit)? = null,
    val menuItems: List<TrackrTopBarMenuItem> = emptyList(),
    val onClick: () -> Unit = {},
)

/**
 * 通用语义顶栏（A 类通用交互壳）。
 * 内部按 `TrackrTheme.kit.topBar` 选择 Classic M3 TopAppBar 或 Bento [DashTop]，
 * 业务页禁止再调用 `topBar.Render(classic, bento)`。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackrTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    bentoSubtitle: String = subtitle,
    badge: String = "",
    bentoBadge: String = badge,
    navigation: TrackrTopBarNavigation? = null,
    actions: List<TrackrTopBarAction> = emptyList(),
    reserveBentoActionSlots: Int = 0,
    matrixTitle: Boolean = false,
    titleModifier: Modifier = Modifier,
    large: Boolean = false,
    scrollBehavior: TopAppBarScrollBehavior? = null,
    containerColor: Color? = null,
    scrolledContainerColor: Color? = null,
    classicTitleWeight: FontWeight = FontWeight.Bold,
    classicTitleFontSize: TextUnit = TextUnit.Unspecified,
    classicBadgeActive: Boolean = false,
    showClassicSubtitle: Boolean = false,
    subtitleMarquee: Boolean = false,
) {
    when (TrackrTheme.kit.topBar.style) {
        ComponentStyle.Bento -> {
            val bentoNavAction = navigation
            if (bentoNavAction != null && bentoNavAction.icon != Res.drawable.ic_back) {
                BentoCustomNavTopBar(
                    title = title,
                    subtitle = bentoSubtitle,
                    navigation = bentoNavAction,
                    actions = actions,
                    reserveActionSlots = reserveBentoActionSlots,
                    matrixTitle = matrixTitle,
                    titleModifier = titleModifier,
                    subtitleMarquee = subtitleMarquee,
                    modifier = modifier,
                )
            } else {
                DashTop(
                    title = title,
                    subtitle = bentoSubtitle,
                    back = bentoNavAction?.onClick,
                    matrix = matrixTitle,
                    badge = bentoBadge,
                    titleModifier = titleModifier,
                    subtitleMarquee = subtitleMarquee,
                ) {
                    if (actions.isEmpty()) {
                        repeat(reserveBentoActionSlots) { Spacer(Modifier.size(44.dp)) }
                    } else {
                        actions.forEach { action -> BentoTopBarActionButton(action) }
                    }
                }
            }
        }

        ComponentStyle.Classic -> {
            val effectiveContainer = containerColor ?: MaterialTheme.colorScheme.surface
            val colors = if (large) {
                TopAppBarDefaults.topAppBarColors(
                    containerColor = effectiveContainer,
                    scrolledContainerColor = scrolledContainerColor ?: MaterialTheme.colorScheme.surfaceContainer,
                )
            } else {
                TopAppBarDefaults.topAppBarColors(containerColor = effectiveContainer)
            }
            val titleContent: @Composable () -> Unit = {
                ClassicTopBarTitle(
                    title = title,
                    subtitle = subtitle,
                    badge = badge,
                    badgeActive = classicBadgeActive,
                    showSubtitle = showClassicSubtitle,
                    subtitleMarquee = subtitleMarquee,
                    titleModifier = titleModifier,
                    titleWeight = classicTitleWeight,
                    titleFontSize = classicTitleFontSize,
                )
            }
            val navContent: @Composable () -> Unit = {
                if (navigation != null) {
                    IconButton(onClick = navigation.onClick) {
                        Icon(
                            imageVector = vectorResource(navigation.icon),
                            contentDescription = navigation.contentDescription,
                        )
                    }
                }
            }
            val actionsContent: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                actions.forEach { action -> ClassicTopBarActionButton(action) }
            }
            if (large) {
                LargeTopAppBar(
                    title = titleContent,
                    modifier = modifier,
                    navigationIcon = navContent,
                    actions = actionsContent,
                    scrollBehavior = scrollBehavior,
                    colors = colors,
                )
            } else {
                TopAppBar(
                    title = titleContent,
                    modifier = modifier,
                    navigationIcon = navContent,
                    actions = actionsContent,
                    scrollBehavior = scrollBehavior,
                    colors = colors,
                )
            }
        }
    }
}

@Composable
private fun BentoCustomNavTopBar(
    title: String,
    subtitle: String,
    navigation: TrackrTopBarNavigation,
    actions: List<TrackrTopBarAction>,
    reserveActionSlots: Int,
    matrixTitle: Boolean,
    titleModifier: Modifier,
    subtitleMarquee: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .background(colors.background)
            .dashTopBarChrome(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DashIcon(icon = navigation.icon, label = navigation.contentDescription, onClick = navigation.onClick)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            if (matrixTitle) {
                MatrixTitle(title, 24, titleModifier)
            } else {
                DashTitle(title, titleModifier, size = 18)
            }
            if (subtitle.isNotBlank()) {
                InstrumentLabel(
                    subtitle,
                    Modifier.padding(top = 3.dp),
                    size = 11,
                    marquee = subtitleMarquee,
                )
            }
        }
        if (actions.isEmpty()) {
            repeat(reserveActionSlots) { Spacer(Modifier.size(44.dp)) }
        } else {
            actions.forEach { action -> BentoTopBarActionButton(action) }
        }
    }
}

@Composable
private fun ClassicTopBarTitle(
    title: String,
    subtitle: String,
    badge: String,
    badgeActive: Boolean,
    showSubtitle: Boolean,
    subtitleMarquee: Boolean,
    titleModifier: Modifier,
    titleWeight: FontWeight,
    titleFontSize: TextUnit,
) {
    when {
        showSubtitle -> Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = titleWeight),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = titleModifier,
            )
            if (subtitle.isNotBlank()) {
                val subtitleModifier = if (subtitleMarquee) {
                    Modifier.basicMarquee(
                        initialDelayMillis = 900,
                        repeatDelayMillis = 1400,
                        velocity = 36.dp,
                        spacing = MarqueeSpacing(24.dp),
                    )
                } else {
                    Modifier
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = !subtitleMarquee,
                    overflow = if (subtitleMarquee) TextOverflow.Clip else TextOverflow.Ellipsis,
                    modifier = subtitleModifier,
                )
            }
        }

        badge.isNotBlank() -> Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = title,
                fontWeight = titleWeight,
                fontSize = titleFontSize,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = titleModifier,
            )
            Surface(
                shape = CircleShape,
                color = if (badgeActive) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest
                },
            ) {
                Text(
                    text = badge,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (badgeActive) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }

        else -> Text(
            text = title,
            fontWeight = titleWeight,
            fontSize = titleFontSize,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = titleModifier,
        )
    }
}

@Composable
private fun BentoTopBarActionButton(action: TrackrTopBarAction) {
    var menuExpanded by remember { mutableStateOf(false) }
    val hasMenu = action.menuItems.isNotEmpty()
    val onClick = if (hasMenu) ({ menuExpanded = true }) else action.onClick
    val colors = MaterialTheme.colorScheme
    val bg = if (action.inverse) colors.inverseSurface else colors.surface
    val fg = action.tint ?: if (action.inverse) colors.inverseOnSurface else colors.onSurface

    val buttonContent: @Composable () -> Unit = {
        if (action.iconContent != null) {
            Box(
                modifier = action.modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .clickable(enabled = action.enabled, role = Role.Button, onClick = onClick),
                contentAlignment = Alignment.Center,
            ) {
                action.iconContent.invoke(20.dp)
            }
        } else if (action.icon != null) {
            DashIcon(
                icon = action.icon,
                label = action.contentDescription,
                modifier = action.modifier,
                inverse = action.inverse,
                enabled = action.enabled,
                tint = fg,
                onClick = onClick,
            )
        }
    }

    if (hasMenu) {
        Box {
            buttonContent()
            TopBarDropdownMenu(
                expanded = menuExpanded,
                items = action.menuItems,
                onDismiss = { menuExpanded = false },
            )
        }
    } else {
        buttonContent()
    }
}

@Composable
private fun ClassicTopBarActionButton(action: TrackrTopBarAction) {
    var menuExpanded by remember { mutableStateOf(false) }
    val hasMenu = action.menuItems.isNotEmpty()
    val onClick = if (hasMenu) ({ menuExpanded = true }) else action.onClick

    val buttonContent: @Composable () -> Unit = {
        when {
            action.label != null && action.iconContent == null -> TextButton(
                onClick = onClick,
                enabled = action.enabled,
                modifier = action.modifier,
            ) {
                Text(action.label)
            }

            else -> IconButton(
                onClick = onClick,
                enabled = action.enabled,
                modifier = action.modifier,
            ) {
                when {
                    action.iconContent != null -> action.iconContent.invoke(24.dp)
                    action.icon != null -> Icon(
                        imageVector = vectorResource(action.icon),
                        contentDescription = action.contentDescription,
                        tint = action.tint ?: androidx.compose.material3.LocalContentColor.current,
                    )
                }
            }
        }
    }

    if (hasMenu) {
        Box {
            buttonContent()
            TopBarDropdownMenu(
                expanded = menuExpanded,
                items = action.menuItems,
                onDismiss = { menuExpanded = false },
            )
        }
    } else {
        buttonContent()
    }
}

@Composable
private fun TopBarDropdownMenu(
    expanded: Boolean,
    items: List<TrackrTopBarMenuItem>,
    onDismiss: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        items.forEach { item ->
            DropdownMenuItem(
                text = {
                    Text(
                        text = item.label,
                        color = if (item.isDestructive) MaterialTheme.colorScheme.error else Color.Unspecified,
                    )
                },
                onClick = {
                    onDismiss()
                    item.onClick()
                },
            )
        }
    }
}
