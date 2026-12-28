@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.trackr.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.dashboard.DashChip
import com.trackr.core.designsystem.component.dashboard.DashIcon
import com.trackr.core.designsystem.component.dashboard.DashRow
import com.trackr.core.designsystem.component.dashboard.DashTile
import com.trackr.core.designsystem.component.dashboard.DashTitle
import com.trackr.core.designsystem.component.dashboard.InstrumentLabel
import com.trackr.core.designsystem.component.dashboard.PresetTiles
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_check
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.resources.ic_reset
import com.trackr.core.designsystem.theme.ThemePack
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.ComponentStyle
import com.trackr.core.model.VisualStyle
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/**
 * 通用设置分组容器（A 类通用交互壳）。
 * 内部按 `TrackrTheme.kit.settingsRows` 渲染 Classic 分组卡片或 Bento 磁贴组。
 */
@Composable
fun TrackrSettingsGroup(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    when (TrackrTheme.kit.settingsRows.style) {
        ComponentStyle.Bento -> Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            InstrumentLabel(title, size = 11)
            DashTile(padding = 0, gap = 0, content = content)
        }

        ComponentStyle.Classic -> Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ),
                content = content,
            )
        }
    }
}

/**
 * 通用表单/信息容器卡片（A 类通用交互壳）。
 */
@Composable
fun TrackrSettingsCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surfaceContainer,
    classicPadding: Dp = 16.dp,
    bentoPadding: Dp = 18.dp,
    gap: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    when (TrackrTheme.kit.settingsRows.style) {
        ComponentStyle.Bento -> DashTile(
            modifier = modifier,
            padding = bentoPadding.value.toInt(),
            gap = gap.value.toInt(),
            color = color,
            content = content,
        )

        ComponentStyle.Classic -> Card(
            modifier = modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = color),
        ) {
            Column(
                modifier = Modifier.padding(classicPadding),
                verticalArrangement = Arrangement.spacedBy(gap),
                content = content,
            )
        }
    }
}

/** 设置分组行间分隔线。 */
@Composable
fun TrackrSettingsDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )
}

@Composable
private fun SettingsRowTexts(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
) {
    val dense = TrackrTheme.kit.settingsRows.dense
    Column(modifier = modifier) {
        Text(
            text = title,
            style = if (dense) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/**
 * 可点击设置行（A 类通用交互壳）：标题、可选副标题、右侧值与箭头。
 */
@Composable
fun TrackrSettingsRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    valueColor: Color? = null,
    valueModifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    when (TrackrTheme.kit.settingsRows.style) {
        ComponentStyle.Bento -> DashRow(
            modifier = modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, onClick = onClick)
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 6.dp),
        ) {
            SettingsRowTexts(title, subtitle, Modifier.weight(1f))
            if (value != null) {
                DashChip(
                    label = "$value ›",
                    modifier = valueModifier.widthIn(max = 148.dp),
                    ink = valueColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        ComponentStyle.Classic -> Row(
            modifier = modifier
                .fillMaxWidth()
                .clickable(enabled = enabled, onClick = onClick)
                .heightIn(min = 56.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SettingsRowTexts(
                title = title,
                subtitle = subtitle,
                modifier = Modifier.weight(1f),
            )
            if (value != null) {
                Spacer(Modifier.width(12.dp))
                Text(
                    text = value,
                    modifier = valueModifier,
                    style = MaterialTheme.typography.bodyMedium,
                    color = valueColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = vectorResource(Res.drawable.ic_chevron_right),
                contentDescription = null,
                tint = valueColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * 整行可点的开关设置行（A 类通用交互壳）。
 */
@Composable
fun TrackrSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val dense = TrackrTheme.kit.settingsRows.dense
    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = if (dense) 4.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SettingsRowTexts(title = title, subtitle = subtitle, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        TrackrSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** 设置区块小标题（A 类通用交互壳）。 */
@Composable
fun TrackrSettingsHeading(
    text: String,
    modifier: Modifier = Modifier,
) {
    when (TrackrTheme.kit.settingsRows.style) {
        ComponentStyle.Bento -> InstrumentLabel(text.uppercase(), modifier = modifier, size = 12)
        ComponentStyle.Classic -> Text(
            text = text,
            modifier = modifier,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

/**
 * 设置区块容器（A 类通用交互壳）。
 * 当 [cardInBentoOnly] 为 true 时，Classic 直接铺在页面底色上（无卡片缩进），Bento 包裹在 `DashTile` 中。
 */
@Composable
fun TrackrSettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    value: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    cardInBentoOnly: Boolean = false,
    bentoCardGap: Dp = 12.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(TrackrTheme.dimens.spaceM),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TrackrSettingsHeading(title)
            when {
                trailing != null -> trailing()
                value != null -> Text(
                    text = value,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (cardInBentoOnly && TrackrTheme.kit.settingsRows.style == ComponentStyle.Bento) {
            DashTile(gap = bentoCardGap.value.toInt(), content = content)
        } else {
            content()
        }
    }
}

/** 列表区头（例如「已添加」数据源列表头，A 类通用交互壳）。 */
@Composable
fun TrackrSettingsListHeader(
    classicLabel: String,
    bentoLabel: String,
    bentoHint: String,
    modifier: Modifier = Modifier,
) {
    when (TrackrTheme.kit.settingsRows.style) {
        ComponentStyle.Classic -> Text(
            text = classicLabel,
            modifier = modifier.padding(start = 4.dp, top = 8.dp),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        ComponentStyle.Bento -> Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(top = 6.dp, start = 4.dp, end = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InstrumentLabel(text = bentoLabel, size = 11)
            InstrumentLabel(text = bentoHint, size = 10)
        }
    }
}

/**
 * 左侧可单选、右侧点击进详情的列表项（A 类通用交互壳）。
 */
@Composable
fun TrackrSelectableDetailRow(
    title: String,
    subtitle: String,
    badge: String,
    selected: Boolean,
    onSelect: () -> Unit,
    onOpenDetail: () -> Unit,
    detailContentDescription: String,
    modifier: Modifier = Modifier,
    selectModifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    when (TrackrTheme.kit.settingsRows.style) {
        ComponentStyle.Classic -> ListItem(
            onClick = onOpenDetail,
            modifier = modifier.clip(MaterialTheme.shapes.large),
            colors = ListItemDefaults.colors(containerColor = colors.surfaceContainer),
            supportingContent = { Text(subtitle) },
            overlineContent = { Text(badge) },
            leadingContent = {
                RadioButton(selected = selected, onClick = onSelect, modifier = selectModifier)
            },
            trailingContent = {
                Icon(vectorResource(Res.drawable.ic_chevron_right), detailContentDescription)
            },
        ) { Text(title) }

        ComponentStyle.Bento -> DashTile(
            modifier = modifier,
            padding = 0,
            gap = 0,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = selectModifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .border(1.5.dp, colors.outline, CircleShape),
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .clickable(onClick = onOpenDetail)
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = title,
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.Medium,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false),
                            )
                            DashChip(
                                label = badge,
                                background = colors.background,
                                ink = colors.onSurfaceVariant,
                                size = 9,
                            )
                        }
                        Text(
                            text = subtitle,
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            fontFamily = FontFamily.Monospace,
                            color = colors.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        imageVector = vectorResource(Res.drawable.ic_chevron_right),
                        contentDescription = detailContentDescription,
                        tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/** 经典分段单选按钮行。 */
@Composable
fun <T : Enum<T>> TrackrSegmentedChoiceRow(
    options: List<T>,
    selected: T,
    enabled: Boolean,
    tagPrefix: String,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        options.forEachIndexed { index, option ->
            SegmentedButton(
                selected = selected == option,
                onClick = { onSelect(option) },
                enabled = enabled,
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                modifier = Modifier.testTag("${tagPrefix}_${option.name}"),
            ) { Text(optionLabel(option)) }
        }
    }
}

/**
 * 枚举单选行（A 类通用交互壳）：Classic 为分段按钮，Bento 为可选择磁贴行。
 */
@Composable
fun <T : Enum<T>> TrackrSettingsChoiceRow(
    options: List<T>,
    selected: T,
    enabled: Boolean,
    tagPrefix: String,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (TrackrTheme.kit.settingsRows.style) {
        ComponentStyle.Classic -> TrackrSegmentedChoiceRow(
            options = options,
            selected = selected,
            enabled = enabled,
            tagPrefix = tagPrefix,
            optionLabel = optionLabel,
            onSelect = onSelect,
            modifier = modifier,
        )

        ComponentStyle.Bento -> DashRow(modifier.fillMaxWidth().selectableGroup()) {
            options.forEach { option ->
                val active = selected == option
                DashTile(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${tagPrefix}_${option.name}")
                        .semantics {
                            this.selected = active
                            role = Role.RadioButton
                            if (!enabled) disabled()
                        },
                    inverse = active,
                    padding = 12,
                    gap = 6,
                    onClick = if (enabled) ({ onSelect(option) }) else null,
                ) {
                    if (active) Icon(vectorResource(Res.drawable.ic_check), null, Modifier.size(16.dp))
                    else Spacer(Modifier.size(16.dp))
                    Text(optionLabel(option), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/**
 * 预设方案选择器区块（A 类通用交互壳，仅由主题设置页使用）。
 */
@Composable
fun TrackrPresetPicker(
    classicTitle: String,
    bentoTitle: String,
    packs: List<ThemePack>,
    selected: VisualStyle,
    enabled: Boolean,
    canReset: Boolean,
    resetLabel: String,
    onSelect: (VisualStyle) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (TrackrTheme.kit.settingsRows.style) {
        ComponentStyle.Classic -> TrackrSettingsSection(
            title = classicTitle,
            modifier = modifier,
            trailing = if (canReset) {
                {
                    TextButton(
                        onClick = onReset,
                        modifier = Modifier.testTag("theme_reset_overrides"),
                    ) { Text(resetLabel) }
                }
            } else {
                null
            },
        ) {
            TrackrSegmentedChoiceRow(
                options = packs.map { it.style },
                selected = selected,
                enabled = enabled,
                tagPrefix = "theme_visual",
                optionLabel = { style ->
                    val pack = packs.first { it.style == style }
                    stringResource(pack.displayName)
                },
                onSelect = onSelect,
            )
        }

        ComponentStyle.Bento -> TrackrSettingsSection(
            title = bentoTitle,
            modifier = modifier,
            trailing = {
                if (canReset) {
                    DashIcon(
                        icon = Res.drawable.ic_reset,
                        label = resetLabel,
                        modifier = Modifier.testTag("theme_reset_overrides"),
                        size = 48,
                        onClick = onReset,
                    )
                }
            },
        ) {
            PresetTiles(
                packs = packs,
                current = selected,
                enabled = enabled,
                onSelect = onSelect,
            )
        }
    }
}

/**
 * 设置入口卡片（A 类通用交互壳）：如「组件样式」入口。
 */
@Composable
fun TrackrSettingsEntryCard(
    title: String,
    summary: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    eyebrow: String? = null,
) {
    val arrow: @Composable () -> Unit = { Icon(vectorResource(Res.drawable.ic_chevron_right), null) }
    when (TrackrTheme.kit.settingsRows.style) {
        ComponentStyle.Classic -> ListItem(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.fillMaxWidth().clip(MaterialTheme.shapes.large),
            supportingContent = { Text(summary) },
            trailingContent = arrow,
        ) { Text(title) }

        ComponentStyle.Bento -> DashTile(
            modifier = modifier.fillMaxWidth(),
            onClick = if (enabled) onClick else null,
        ) {
            DashRow {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (eyebrow != null) InstrumentLabel(eyebrow)
                    DashTitle(title)
                    Text(summary, style = MaterialTheme.typography.bodySmall)
                }
                arrow()
            }
        }
    }
}

/**
 * 分段 Tab 按钮（A 类通用交互壳）。
 */
@Composable
fun TrackrSettingsSegmentTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 38.dp,
) {
    val colors = MaterialTheme.colorScheme
    when (TrackrTheme.kit.settingsRows.style) {
        ComponentStyle.Classic -> Tab(selected = selected, onClick = onClick, modifier = modifier) {
            Text(label, Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.labelLarge)
        }

        ComponentStyle.Bento -> Box(
            modifier = modifier
                .height(height)
                .clip(CircleShape)
                .background(if (selected) colors.inverseSurface else colors.surfaceVariant.copy(alpha = 0f))
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            InstrumentLabel(
                text = label,
                color = if (selected) colors.inverseOnSurface else colors.onSurfaceVariant,
                size = 11,
            )
        }
    }
}

/**
 * Bento 风格的等宽色调输入框。
 */
@Composable
fun TrackrTonalInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 8,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = if (isPassword) KeyboardType.Password else KeyboardType.Text,
    testTag: String? = null,
    label: String? = null,
    errorMessage: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.background)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
                maxLines = if (singleLine) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            textStyle = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = colors.onSurface,
            ),
            cursorBrush = SolidColor(colors.onSurface),
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier
                .fillMaxWidth()
                .semantics {
                    if (label != null) contentDescription = label
                    if (errorMessage != null) error(errorMessage)
                }
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        )
    }
}

/**
 * 通用设置输入框（A 类通用交互壳）。
 * [wrapBentoInCard] 为 true 时，Bento 模式以带标题和清除按钮的独立磁贴呈现（例如高德 Key 输入槽）。
 */
@Composable
fun TrackrSettingsTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 8,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = if (isPassword) KeyboardType.Password else KeyboardType.Text,
    testTag: String? = null,
    label: String? = null,
    isError: Boolean = false,
    supportingText: String? = null,
    clearLabel: String? = null,
    wrapBentoInCard: Boolean = false,
) {
    val clearButton: (@Composable () -> Unit)? = if (clearLabel != null && value.isNotEmpty()) {
        {
            TextButton(onClick = { onValueChange("") }) {
                Text(clearLabel, style = MaterialTheme.typography.labelSmall)
            }
        }
    } else null

    when (TrackrTheme.kit.settingsRows.style) {
        ComponentStyle.Classic -> OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier
                .fillMaxWidth()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
            label = label?.let { { Text(it) } },
            placeholder = { Text(placeholder) },
            isError = isError,
            supportingText = supportingText?.let { { Text(it) } },
            trailingIcon = clearButton,
            enabled = enabled,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        )

        ComponentStyle.Bento -> if (wrapBentoInCard) {
            DashTile(modifier = modifier) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (label != null) {
                        InstrumentLabel(label, Modifier.weight(1f), size = 12)
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    clearButton?.invoke()
                }
                TrackrTonalInputField(
                    value = value,
                    onValueChange = onValueChange,
                    placeholder = placeholder,
                    enabled = enabled,
                    singleLine = singleLine,
                    minLines = minLines,
                    maxLines = maxLines,
                    isPassword = isPassword,
                    keyboardType = keyboardType,
                    testTag = testTag,
                    label = label,
                    errorMessage = supportingText?.takeIf { isError },
                )
                if (supportingText != null) {
                    Text(
                        text = supportingText,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            TrackrTonalInputField(
                value = value,
                onValueChange = onValueChange,
                placeholder = placeholder,
                modifier = modifier,
                enabled = enabled,
                singleLine = singleLine,
                minLines = minLines,
                maxLines = maxLines,
                isPassword = isPassword,
                keyboardType = keyboardType,
                testTag = testTag,
                label = label,
            )
        }
    }
}
