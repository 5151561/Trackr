package com.trackr.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.dashboard.DashButton
import com.trackr.core.designsystem.component.dashboard.DashFooter
import com.trackr.core.designsystem.component.dashboard.DashIcon
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.ComponentStyle
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.vectorResource

/** 底部操作按钮的语义样式。 */
enum class TrackrActionVariant {
    Primary,
    Secondary,
    Text,
    DestructiveText,
    DestructiveOutlined,
}

/**
 * 底部操作栏按钮展示模型。业务状态、启用条件与本地化文案由业务页计算一次后传入。
 *
 * [bentoPrefix] 仅用于 Bento 胶囊的等宽英文视觉前缀（例如 `"START TRACKING"`）；
 * [bentoLabel] 仅在紧凑胶囊需要更短的已本地化文案时传入（必须来自 `stringResource`）。
 */
@Immutable
data class TrackrActionButton(
    val label: String,
    val onClick: () -> Unit,
    val modifier: Modifier = Modifier,
    val variant: TrackrActionVariant = TrackrActionVariant.Primary,
    val enabled: Boolean = true,
    val fillWidth: Boolean = false,
    val leadingIcon: DrawableResource? = null,
    val leadingIconContent: (@Composable () -> Unit)? = null,
    val bentoPrefix: String? = null,
    val bentoLabel: String? = null,
    val showBentoDot: Boolean = variant == TrackrActionVariant.Primary ||
        variant == TrackrActionVariant.DestructiveOutlined,
    val minWidthDp: Int = 0,
)

/** 底部操作栏图标按钮（如换向、乘车码）。 */
@Immutable
data class TrackrActionIcon(
    val contentDescription: String,
    val onClick: () -> Unit,
    val modifier: Modifier = Modifier,
    val icon: DrawableResource? = null,
    val iconContent: (@Composable (size: Dp) -> Unit)? = null,
    val enabled: Boolean = true,
    val loading: Boolean = false,
    val stateDescription: String? = null,
)

/**
 * 通用语义底部操作栏（A 类通用交互壳）。
 * 内部按 `TrackrTheme.kit.actionBar` 选择 Classic [TrackrBottomActionBar] 或 Bento [DashFooter]，
 * 业务页禁止再调用 `actionBar.Render(classic, bento)`。
 */
@Composable
fun TrackrActionBar(
    buttons: List<TrackrActionButton>,
    modifier: Modifier = Modifier,
    trailingIcons: List<TrackrActionIcon> = emptyList(),
    classicColor: Color = MaterialTheme.colorScheme.surface,
    classicElevated: Boolean = false,
    classicUseNavigationBarsOnly: Boolean = false,
    classicButtonHeight: Dp = 48.dp,
    classicButtonBold: Boolean = false,
    classicHorizontalSpacing: Dp = 10.dp,
    classicContentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
) {
    when (TrackrTheme.kit.actionBar.style) {
        ComponentStyle.Bento -> {
            DashFooter {
                buttons.forEach { button ->
                    val baseText = button.bentoLabel ?: button.label
                    val text = if (button.bentoPrefix != null) "${button.bentoPrefix} · $baseText" else baseText
                    val isPrimary = button.variant == TrackrActionVariant.Primary ||
                        button.variant == TrackrActionVariant.DestructiveOutlined
                    val buttonModifier = button.modifier
                        .let { if (button.fillWidth) it.weight(1f) else it }
                        .let { if (button.minWidthDp > 0) it.widthIn(min = button.minWidthDp.dp) else it }
                    DashButton(
                        text = text,
                        modifier = buttonModifier,
                        primary = isPrimary,
                        enabled = button.enabled,
                        dot = button.showBentoDot && isPrimary,
                        onClick = button.onClick,
                    )
                }
                trailingIcons.forEach { iconAction ->
                    BentoActionIconButton(iconAction)
                }
            }
        }

        ComponentStyle.Classic -> {
            val rowContent: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                buttons.forEach { button ->
                    val buttonModifier = button.modifier
                        .let { if (button.fillWidth) it.weight(1f) else it }
                        .heightIn(min = classicButtonHeight)
                        .let { if (classicButtonBold) it.height(classicButtonHeight) else it }
                    ClassicActionButton(
                        button = button,
                        modifier = buttonModifier,
                        bold = classicButtonBold,
                    )
                }
                trailingIcons.forEach { iconAction ->
                    ClassicActionIconButton(iconAction, size = classicButtonHeight)
                }
            }
            if (classicElevated || classicUseNavigationBarsOnly) {
                Surface(
                    modifier = modifier,
                    color = classicColor,
                    tonalElevation = 3.dp,
                    shadowElevation = if (classicElevated) 6.dp else 0.dp,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(classicContentPadding),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(classicHorizontalSpacing),
                        content = rowContent,
                    )
                }
            } else {
                TrackrBottomActionBar(
                    modifier = modifier,
                    color = classicColor,
                    contentPadding = classicContentPadding,
                    horizontalArrangement = Arrangement.spacedBy(classicHorizontalSpacing),
                    content = rowContent,
                )
            }
        }
    }
}

@Composable
private fun ClassicActionButton(
    button: TrackrActionButton,
    modifier: Modifier,
    bold: Boolean,
) {
    val labelContent: @Composable () -> Unit = {
        when {
            button.leadingIconContent != null -> {
                button.leadingIconContent.invoke()
                Spacer(Modifier.width(6.dp))
            }
            button.leadingIcon != null -> {
                Icon(
                    imageVector = vectorResource(button.leadingIcon),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
        }
        Text(
            text = button.label,
            fontSize = if (bold) 15.sp else androidx.compose.ui.unit.TextUnit.Unspecified,
            fontWeight = if (bold) FontWeight.Bold else null,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }

    when (button.variant) {
        TrackrActionVariant.Primary -> Button(
            onClick = button.onClick,
            enabled = button.enabled,
            shape = if (bold) MaterialTheme.shapes.medium else ButtonDefaults.shape,
            contentPadding = if (bold) PaddingValues(horizontal = 12.dp) else ButtonDefaults.ContentPadding,
            modifier = modifier,
        ) { labelContent() }

        TrackrActionVariant.Secondary -> OutlinedButton(
            onClick = button.onClick,
            enabled = button.enabled,
            modifier = modifier,
        ) { labelContent() }

        TrackrActionVariant.Text -> TextButton(
            onClick = button.onClick,
            enabled = button.enabled,
            modifier = modifier,
        ) { labelContent() }

        TrackrActionVariant.DestructiveText -> TextButton(
            onClick = button.onClick,
            enabled = button.enabled,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            modifier = modifier,
        ) { labelContent() }

        TrackrActionVariant.DestructiveOutlined -> OutlinedButton(
            onClick = button.onClick,
            enabled = button.enabled,
            shape = if (bold) MaterialTheme.shapes.medium else ButtonDefaults.outlinedShape,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            contentPadding = if (bold) PaddingValues(horizontal = 12.dp) else ButtonDefaults.ContentPadding,
            modifier = modifier,
        ) { labelContent() }
    }
}

@Composable
private fun BentoActionIconButton(action: TrackrActionIcon) {
    val semModifier = action.modifier.semantics {
        contentDescription = action.contentDescription
        role = Role.Button
        if (action.stateDescription != null) stateDescription = action.stateDescription
    }
    if (action.loading) {
        Box(
            modifier = semModifier
                .semantics { disabled() }
                .size(56.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                modifier = Modifier
                    .size(36.dp)
                    .clearAndSetSemantics { },
            )
        }
    } else if (action.iconContent != null) {
        Surface(
            onClick = action.onClick,
            enabled = action.enabled,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            modifier = semModifier,
        ) {
            Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                action.iconContent.invoke(22.dp)
            }
        }
    } else if (action.icon != null) {
        DashIcon(
            icon = action.icon,
            label = action.contentDescription,
            modifier = action.modifier.semantics {
                if (action.stateDescription != null) stateDescription = action.stateDescription
            },
            size = 56,
            enabled = action.enabled,
            onClick = action.onClick,
        )
    }
}

@Composable
private fun ClassicActionIconButton(action: TrackrActionIcon, size: Dp) {
    FilledTonalIconButton(
        onClick = action.onClick,
        enabled = action.enabled && !action.loading,
        shape = CircleShape,
        modifier = action.modifier
            .size(size)
            .semantics {
                contentDescription = action.contentDescription
                if (action.stateDescription != null) stateDescription = action.stateDescription
            },
    ) {
        when {
            action.loading -> CircularProgressIndicator(
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .size(18.dp)
                    .clearAndSetSemantics { },
            )
            action.iconContent != null -> action.iconContent.invoke(24.dp)
            action.icon != null -> Icon(
                imageVector = vectorResource(action.icon),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}
