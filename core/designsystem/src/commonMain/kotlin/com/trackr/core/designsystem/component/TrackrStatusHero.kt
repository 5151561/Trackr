package com.trackr.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.dashboard.DashChip
import com.trackr.core.designsystem.component.dashboard.DashRow
import com.trackr.core.designsystem.component.dashboard.DashTile
import com.trackr.core.designsystem.component.dashboard.InstrumentLabel
import com.trackr.core.designsystem.component.dashboard.SignalDot
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_check
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.ComponentSlot
import com.trackr.core.model.ComponentStyle
import org.jetbrains.compose.resources.vectorResource

/**
 * 通用激活态主卡（A 类通用交互壳）：显示状态角标、标题、副标题与主次动作。
 * 内部按 `TrackrTheme.kit[ComponentSlot.Hero]` 切换 Classic 卡片或 Bento 反色磁贴。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TrackrStatusHeroCard(
    title: String,
    subtitle: String,
    typeBadge: String,
    classicStatusLabel: String,
    bentoStatusLabel: String,
    primaryActionLabel: String,
    secondaryActionLabel: String,
    onPrimaryAction: () -> Unit,
    onSecondaryAction: () -> Unit,
    modifier: Modifier = Modifier,
    secondaryActionTestTag: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    when (TrackrTheme.kit[ComponentSlot.Hero]) {
        ComponentStyle.Classic -> Card(
            modifier = modifier
                .fillMaxWidth()
                .selectable(selected = true, role = Role.RadioButton, onClick = onPrimaryAction),
            shape = MaterialTheme.shapes.extraLarge,
            colors = CardDefaults.cardColors(containerColor = colors.surfaceContainer),
        ) {
            Column(
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Row(
                    modifier = Modifier
                        .background(colors.primaryContainer, CircleShape)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        vectorResource(Res.drawable.ic_check),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = colors.onPrimaryContainer,
                    )
                    Text(
                        text = classicStatusLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onPrimaryContainer,
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onSecondaryAction,
                        modifier = if (secondaryActionTestTag != null) Modifier.testTag(secondaryActionTestTag) else Modifier,
                    ) {
                        Text(secondaryActionLabel, color = colors.onSurfaceVariant)
                    }
                    FilledTonalButton(onClick = onPrimaryAction) {
                        Text(primaryActionLabel)
                        Icon(vectorResource(Res.drawable.ic_chevron_right), null, Modifier.size(18.dp))
                    }
                }
            }
        }

        ComponentStyle.Bento -> {
            val ink = colors.inverseOnSurface
            val muted = ink.copy(alpha = 0.68f)
            val chipBg = ink.copy(alpha = 0.12f)
            val divider = ink.copy(alpha = 0.12f)
            DashTile(
                modifier = modifier.selectable(selected = true, role = Role.RadioButton, onClick = onPrimaryAction),
                inverse = true,
                padding = 18,
                gap = 12,
            ) {
                DashRow {
                    SignalDot()
                    InstrumentLabel(bentoStatusLabel, Modifier.weight(1f), color = ink.copy(alpha = 0.85f), size = 10)
                    DashChip(label = typeBadge, background = chipBg, ink = ink, size = 10)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = title,
                        fontSize = 19.sp,
                        lineHeight = 25.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        fontFamily = FontFamily.Monospace,
                        color = muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                HorizontalDivider(color = divider)
                DashRow {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(chipBg)
                            .clickable(onClick = onSecondaryAction)
                            .then(if (secondaryActionTestTag != null) Modifier.testTag(secondaryActionTestTag) else Modifier)
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                    ) {
                        InstrumentLabel(secondaryActionLabel, color = ink, size = 11)
                    }
                    Spacer(Modifier.weight(1f))
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onPrimaryAction)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        InstrumentLabel(primaryActionLabel, color = ink, size = 11)
                        Icon(
                            imageVector = vectorResource(Res.drawable.ic_chevron_right),
                            contentDescription = null,
                            tint = ink,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * 通用单行状态切换卡（A 类通用交互壳）：展示当前启用/停用状态并提供一键切换动作。
 * 内部按 `TrackrTheme.kit[ComponentSlot.Hero]` 切换样式。
 */
@Composable
fun TrackrStatusBannerCard(
    active: Boolean,
    classicStatusLabel: String,
    bentoStatusLabel: String,
    bentoDescription: String,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    actionTestTag: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val actionTagMod = if (actionTestTag != null) Modifier.testTag(actionTestTag) else Modifier
    when (TrackrTheme.kit[ComponentSlot.Hero]) {
        ComponentStyle.Classic -> ListItem(
            modifier = modifier,
            headlineContent = { Text(classicStatusLabel) },
            trailingContent = {
                TextButton(
                    onClick = onAction,
                    modifier = actionTagMod,
                ) { Text(actionLabel) }
            },
        )

        ComponentStyle.Bento -> if (active) {
            val ink = colors.inverseOnSurface
            DashTile(modifier = modifier, inverse = true, padding = 18, gap = 0) {
                DashRow {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SignalDot()
                            InstrumentLabel(bentoStatusLabel, color = ink, size = 11)
                        }
                        InstrumentLabel(
                            text = bentoDescription,
                            color = ink.copy(alpha = 0.68f),
                            size = 10,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(ink.copy(alpha = 0.14f))
                            .clickable(onClick = onAction)
                            .then(actionTagMod)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        InstrumentLabel(actionLabel, color = ink, size = 11)
                    }
                }
            }
        } else {
            DashTile(modifier = modifier, padding = 18, gap = 0) {
                DashRow {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SignalDot(colors.outline)
                            InstrumentLabel(bentoStatusLabel, color = colors.onSurface, size = 11)
                        }
                        InstrumentLabel(bentoDescription, size = 10)
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(colors.inverseSurface)
                            .clickable(onClick = onAction)
                            .then(actionTagMod)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    ) {
                        InstrumentLabel(actionLabel, color = colors.inverseOnSurface, size = 11)
                    }
                }
            }
        }
    }
}
