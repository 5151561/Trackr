@file:OptIn(ExperimentalMaterial3Api::class)

package com.trackr.ui.screens.me

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.ColorPickerDialog
import com.trackr.core.designsystem.component.rgbHex
import com.trackr.core.designsystem.resources.Res as DsRes
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_reset
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.applyTokenOverrides
import com.trackr.core.designsystem.theme.defaultTrackrColors
import com.trackr.core.designsystem.theme.rememberThemeColorScheme
import com.trackr.core.designsystem.theme.rgbIntToColor
import com.trackr.core.designsystem.theme.toTokenMap
import com.trackr.core.designsystem.theme.wcagContrastRatio
import com.trackr.core.model.SavedColorTheme
import com.trackr.core.model.ThemeMode
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import kotlin.math.roundToInt

private data class TokenItemSpec(
    val key: String,
    val labelCn: String,
    val isTrackr: Boolean = false,
    val pairWith: String? = null,
)

private data class TokenGroupSpec(
    val id: String,
    val title: String,
    val description: String,
    val defaultExpanded: Boolean,
    val items: List<TokenItemSpec>,
)

private val AllTokenGroups: List<TokenGroupSpec> = listOf(
    TokenGroupSpec(
        id = "primary",
        title = "核心品牌色 (Primary)",
        description = "主按钮、强调文字、选中态与核心交互入口",
        defaultExpanded = true,
        items = listOf(
            TokenItemSpec("primary", "主品牌色", pairWith = "onPrimary"),
            TokenItemSpec("onPrimary", "主色文字 / 图标", pairWith = "primary"),
            TokenItemSpec("primaryContainer", "主色容器背景", pairWith = "onPrimaryContainer"),
            TokenItemSpec("onPrimaryContainer", "主色容器文字", pairWith = "primaryContainer"),
            TokenItemSpec("inversePrimary", "反色主强调", pairWith = "inverseSurface"),
        ),
    ),
    TokenGroupSpec(
        id = "secondary",
        title = "辅助与点缀色 (Secondary / Tertiary)",
        description = "标签 Chip、底栏选中指示、乘车码按钮等次级强调",
        defaultExpanded = false,
        items = listOf(
            TokenItemSpec("secondary", "辅助色", pairWith = "onSecondary"),
            TokenItemSpec("onSecondary", "辅助色文字", pairWith = "secondary"),
            TokenItemSpec("secondaryContainer", "次级容器（Chip / 胶囊）", pairWith = "onSecondaryContainer"),
            TokenItemSpec("onSecondaryContainer", "次级容器文字", pairWith = "secondaryContainer"),
            TokenItemSpec("tertiary", "第三点缀色", pairWith = "onTertiary"),
            TokenItemSpec("onTertiary", "第三色文字", pairWith = "tertiary"),
            TokenItemSpec("tertiaryContainer", "第三容器（乘车码钮）", pairWith = "onTertiaryContainer"),
            TokenItemSpec("onTertiaryContainer", "第三容器文字", pairWith = "tertiaryContainer"),
        ),
    ),
    TokenGroupSpec(
        id = "surface",
        title = "背景与表面层级 (Surface & Outline)",
        description = "页面底色、卡片层级、正文文字与分割线（OLED 纯黑在这里调）",
        defaultExpanded = true,
        items = listOf(
            TokenItemSpec("background", "页面总背景", pairWith = "onBackground"),
            TokenItemSpec("onBackground", "背景上的文字", pairWith = "background"),
            TokenItemSpec("surface", "基础表面", pairWith = "onSurface"),
            TokenItemSpec("onSurface", "主要正文文字", pairWith = "surface"),
            TokenItemSpec("surfaceVariant", "次级表面变体", pairWith = "onSurfaceVariant"),
            TokenItemSpec("onSurfaceVariant", "次要说明文字", pairWith = "surfaceContainerLow"),
            TokenItemSpec("surfaceTint", "表面色调叠加"),
            TokenItemSpec("surfaceBright", "高亮表面"),
            TokenItemSpec("surfaceDim", "暗调表面"),
            TokenItemSpec("surfaceContainerLowest", "最底层容器", pairWith = "onSurface"),
            TokenItemSpec("surfaceContainerLow", "卡片 / 底栏背景", pairWith = "onSurface"),
            TokenItemSpec("surfaceContainer", "标准容器背景", pairWith = "onSurface"),
            TokenItemSpec("surfaceContainerHigh", "浮层 / 弹层背景", pairWith = "onSurface"),
            TokenItemSpec("surfaceContainerHighest", "最高层级容器", pairWith = "onSurface"),
            TokenItemSpec("outline", "控件描边"),
            TokenItemSpec("outlineVariant", "分割线 / 弱边框"),
            TokenItemSpec("inverseSurface", "反色表面", pairWith = "inverseOnSurface"),
            TokenItemSpec("inverseOnSurface", "反色表面文字", pairWith = "inverseSurface"),
        ),
    ),
    TokenGroupSpec(
        id = "error",
        title = "错误与危险操作 (Error)",
        description = "结束追踪、删除确认与校验错误提示",
        defaultExpanded = false,
        items = listOf(
            TokenItemSpec("error", "错误强调色", pairWith = "onError"),
            TokenItemSpec("onError", "错误色文字", pairWith = "error"),
            TokenItemSpec("errorContainer", "错误容器背景", pairWith = "onErrorContainer"),
            TokenItemSpec("onErrorContainer", "错误容器文字", pairWith = "errorContainer"),
        ),
    ),
    TokenGroupSpec(
        id = "trackr",
        title = "公交语义色 (Trackr 专属)",
        description = "即将到站、末班已过 / 停运、步行段与反色卡片强调色",
        defaultExpanded = true,
        items = listOf(
            TokenItemSpec("go", "即将到站（绿）", isTrackr = true, pairWith = "goContainer"),
            TokenItemSpec("goContainer", "即将到站徽章底色", isTrackr = true, pairWith = "go"),
            TokenItemSpec("warn", "末班已过 / 停运（橙）", isTrackr = true, pairWith = "warnContainer"),
            TokenItemSpec("warnContainer", "告警徽章底色", isTrackr = true, pairWith = "warn"),
            TokenItemSpec("walk", "已过站 / 步行段（灰）", isTrackr = true, pairWith = "surfaceContainerLow"),
            TokenItemSpec("inverseAccent", "反色主卡强调色", isTrackr = true, pairWith = "inverseSurface"),
            TokenItemSpec("inverseWarn", "反色主卡警告色", isTrackr = true, pairWith = "inverseSurface"),
        ),
    ),
)

/**
 * 全量颜色 Token 编辑器：
 * - 支持编辑主题名称、浅色 / 深色双套独立编辑；
 * - 顶部用本地 [TrackrTheme] 渲染所编模式下的实时 [ThemePreview]；
 * - 5 个语义分组覆盖全部 35 个 M3 Token + 7 个 Trackr 公交语义色；
 * - 点击色块复用 [ColorPickerDialog]，同时支持实时 WCAG AA 对比度提示与单项重置。
 */
@Composable
fun ColorTokenEditorScreen(
    themeId: String,
    state: CustomColorThemesUiState,
    onEvent: (CustomColorThemesEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = TrackrTheme.dimens
    val scheme = MaterialTheme.colorScheme
    val appDark = TrackrTheme.isDark
    val theme = state.library.themes.firstOrNull { it.id == themeId }

    var editingDark by rememberSaveable(themeId) { mutableStateOf(appDark) }
    var nameDraft by rememberSaveable(themeId) { mutableStateOf(theme?.name ?: "") }
    LaunchedEffect(theme?.name) {
        if (theme != null && theme.name != nameDraft && nameDraft.isBlank()) {
            nameDraft = theme.name
        }
    }

    val expandedGroups = remember(themeId) {
        mutableStateMapOf<String, Boolean>().apply {
            AllTokenGroups.forEach { put(it.id, it.defaultExpanded) }
        }
    }

    var pickerTarget by remember { mutableStateOf<TokenItemSpec?>(null) }

    val baseScheme = rememberThemeColorScheme(state.themeColors, editingDark)
    val baseTrackr = remember(editingDark) { defaultTrackrColors(editingDark) }
    val baseM3Map = remember(baseScheme) { baseScheme.toTokenMap() }
    val baseTrackrMap = remember(baseTrackr) { baseTrackr.toTokenMap() }

    val m3Overrides = theme?.let { if (editingDark) it.dark else it.light }.orEmpty()
    val trackrOverrides = theme?.let { if (editingDark) it.trackrDark else it.trackrLight }.orEmpty()
    val effectiveM3 = remember(baseM3Map, m3Overrides) { baseM3Map + m3Overrides }
    val effectiveTrackr = remember(baseTrackrMap, trackrOverrides) { baseTrackrMap + trackrOverrides }
    val allEffective = remember(effectiveM3, effectiveTrackr) { effectiveM3 + effectiveTrackr }

    val lowContrastPairs = remember(allEffective) { countLowContrastPairs(allEffective) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = scheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            MeMessageHost(state.userMessages) { onEvent(CustomColorThemesEvent.MessageShown(it)) }
        },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = theme?.name ?: "颜色 Token 编辑器",
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (theme != null) {
                            val modeCount = if (editingDark) theme.darkCount else theme.lightCount
                            Text(
                                text = "${if (editingDark) "深色方案" else "浅色方案"} · 已改 $modeCount 项",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { onEvent(CustomColorThemesEvent.Back) }) {
                        Icon(vectorResource(DsRes.drawable.ic_back), stringResource(DsRes.string.action_back))
                    }
                },
                actions = {
                    if (theme != null) {
                        TextButton(onClick = { onEvent(CustomColorThemesEvent.OpenExport(theme.id)) }) {
                            Text("导出")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = scheme.background),
            )
        },
        bottomBar = {
            if (theme != null) {
                val isActive = state.library.activeId == theme.id
                Surface(color = scheme.background, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                            )
                            .padding(horizontal = dimens.cardPadding, vertical = dimens.spaceM),
                        horizontalArrangement = Arrangement.spacedBy(dimens.spaceS),
                    ) {
                        if (!isActive) {
                            Button(
                                onClick = { onEvent(CustomColorThemesEvent.Activate(theme.id)) },
                                modifier = Modifier.weight(1f).testTag("token_editor_activate"),
                            ) {
                                Text("启用这套配色")
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onEvent(CustomColorThemesEvent.Back) },
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("完成返回")
                            }
                        }
                    }
                }
            }
        },
    ) { padding ->
        if (theme == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center,
            ) {
                Text("未找到该配色方案", color = scheme.onSurfaceVariant)
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = padding.calculateBottomPadding())
                .testTag("color_token_editor"),
            contentPadding = PaddingValues(
                start = dimens.cardPadding,
                top = padding.calculateTopPadding() + dimens.spaceS,
                end = dimens.cardPadding,
                bottom = dimens.spaceXl,
            ),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceM),
        ) {
            item("live_preview") {
                // 用本地 TrackrTheme 实时渲染正在编辑的浅/深色方案，改完立即所见即所得
                TrackrTheme(
                    themeMode = if (editingDark) ThemeMode.Dark else ThemeMode.Light,
                    themeColors = state.themeColors,
                    customColorTheme = theme,
                ) {
                    ThemePreview()
                }
            }

            item("theme_name") {
                OutlinedTextField(
                    value = nameDraft,
                    onValueChange = { value ->
                        nameDraft = value
                        if (value.isNotBlank()) {
                            onEvent(CustomColorThemesEvent.Rename(theme.id, value))
                        }
                    },
                    label = { Text("配色名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("token_editor_name"),
                )
            }

            item("mode_switch") {
                val currentModeCount = if (editingDark) theme.darkCount else theme.lightCount
                val modeLabel = if (editingDark) "深色" else "浅色"
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(dimens.spaceXs),
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !editingDark,
                            onClick = { editingDark = false },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                            modifier = Modifier.testTag("token_mode_light"),
                        ) { Text("浅色 (${theme.lightCount})", maxLines = 1, softWrap = false) }
                        SegmentedButton(
                            selected = editingDark,
                            onClick = { editingDark = true },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                            modifier = Modifier.testTag("token_mode_dark"),
                        ) { Text("深色 (${theme.darkCount})", maxLines = 1, softWrap = false) }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 32.dp)
                            .padding(horizontal = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(dimens.spaceS),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (currentModeCount > 0) {
                                "${modeLabel}方案已自定义 $currentModeCount 项，点击任意项可继续微调"
                            } else {
                                "点击任意色块或色值，可微调${modeLabel}方案配色"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (currentModeCount > 0) {
                            TextButton(
                                onClick = { onEvent(CustomColorThemesEvent.ClearMode(theme.id, editingDark)) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                                modifier = Modifier.height(32.dp).testTag("token_clear_mode"),
                            ) {
                                Text(
                                    text = "清空$modeLabel",
                                    color = scheme.error,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }

            if (lowContrastPairs > 0) {
                item("contrast_warning") {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = TrackrTheme.colors.warnContainer,
                        contentColor = TrackrTheme.colors.warn,
                        modifier = Modifier.fillMaxWidth().testTag("token_contrast_warning"),
                    ) {
                        Text(
                            text = "检测到 $lowContrastPairs 组配对色对比度低于 WCAG AA (4.5:1)，文字可能不易辨认",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = dimens.spaceM, vertical = dimens.spaceS),
                        )
                    }
                }
            }

            AllTokenGroups.forEach { group ->
                item("group_${group.id}") {
                    val expanded = expandedGroups[group.id] == true
                    val groupModCount = group.items.count { item ->
                        if (item.isTrackr) item.key in trackrOverrides else item.key in m3Overrides
                    }
                    TokenGroupCard(
                        group = group,
                        expanded = expanded,
                        modifiedCount = groupModCount,
                        onToggle = { expandedGroups[group.id] = !expanded },
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceS)) {
                            group.items.forEach { item ->
                                val baseRgb = (if (item.isTrackr) baseTrackrMap[item.key] else baseM3Map[item.key]) ?: 0
                                val currentRgb = allEffective[item.key] ?: baseRgb
                                val isOverridden = if (item.isTrackr) item.key in trackrOverrides else item.key in m3Overrides
                                val pairRgb = item.pairWith?.let { allEffective[it] }
                                TokenRow(
                                    spec = item,
                                    rgb = currentRgb,
                                    isOverridden = isOverridden,
                                    pairRgb = pairRgb,
                                    onPickColor = { pickerTarget = item },
                                    onReset = {
                                        onEvent(
                                            CustomColorThemesEvent.ResetToken(
                                                id = theme.id,
                                                dark = editingDark,
                                                isTrackr = item.isTrackr,
                                                key = item.key,
                                            )
                                        )
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val target = pickerTarget
    if (target != null && theme != null) {
        val baseRgb = (if (target.isTrackr) baseTrackrMap[target.key] else baseM3Map[target.key]) ?: 0
        val currentRgb = allEffective[target.key] ?: baseRgb
        ColorPickerDialog(
            rgb = currentRgb,
            onDismiss = { pickerTarget = null },
            onColor = { picked ->
                onEvent(
                    CustomColorThemesEvent.SetToken(
                        id = theme.id,
                        dark = editingDark,
                        isTrackr = target.isTrackr,
                        key = target.key,
                        rgb = picked,
                        baseRgb = baseRgb,
                    )
                )
                pickerTarget = null
            },
        )
    }
}

@Composable
private fun TokenGroupCard(
    group: TokenGroupSpec,
    expanded: Boolean,
    modifiedCount: Int,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    val dimens = TrackrTheme.dimens
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(dimens.cardPadding),
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceM),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dimens.spaceS),
                    ) {
                        Text(
                            text = group.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (modifiedCount > 0) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = scheme.primaryContainer,
                                contentColor = scheme.onPrimaryContainer,
                            ) {
                                Text(
                                    text = "$modifiedCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = group.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = if (expanded) "收起" else "展开",
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.primary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
            if (expanded) {
                HorizontalDivider(color = scheme.outlineVariant)
                Box(modifier = Modifier.padding(dimens.spaceM)) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun TokenRow(
    spec: TokenItemSpec,
    rgb: Int,
    isOverridden: Boolean,
    pairRgb: Int?,
    onPickColor: () -> Unit,
    onReset: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val color = remember(rgb) { rgbIntToColor(rgb) }
    val hexFormatted = remember(rgb) { rgbHex(rgb) }

    val ratio = remember(rgb, pairRgb) {
        pairRgb?.let { wcagContrastRatio(rgbIntToColor(rgb), rgbIntToColor(it)) }
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = scheme.surface,
        border = BorderStroke(1.dp, if (isOverridden) scheme.primary else scheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onPickColor)
            .testTag("token_row_${spec.key}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(color)
                    .border(1.dp, scheme.outline, RoundedCornerShape(10.dp))
                    .testTag("token_swatch_${spec.key}")
            )

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = spec.labelCn,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (isOverridden) {
                        Box(Modifier.size(6.dp).clip(CircleShape).background(scheme.primary))
                    }
                }
                Text(
                    text = spec.key,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = scheme.surfaceContainerHighest.copy(alpha = 0.65f),
                        contentColor = scheme.onSurface,
                    ) {
                        Text(
                            text = hexFormatted,
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                        )
                    }
                    if (isOverridden) {
                        IconButton(
                            onClick = onReset,
                            modifier = Modifier.size(28.dp).testTag("token_reset_${spec.key}"),
                        ) {
                            Icon(
                                imageVector = vectorResource(DsRes.drawable.ic_reset),
                                contentDescription = "重置 ${spec.labelCn}",
                                tint = scheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                if (ratio != null) {
                    val ok = ratio >= 4.5f
                    val rounded = (ratio * 10f).roundToInt() / 10f
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = if (ok) TrackrTheme.colors.goContainer else TrackrTheme.colors.warnContainer,
                        contentColor = if (ok) TrackrTheme.colors.go else TrackrTheme.colors.warn,
                    ) {
                        Text(
                            text = "$rounded:1",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun countLowContrastPairs(effective: Map<String, Int>): Int {
    val seen = hashSetOf<String>()
    var low = 0
    for (group in AllTokenGroups) {
        for (item in group.items) {
            val partner = item.pairWith ?: continue
            val pairKey = if (item.key < partner) "${item.key}:$partner" else "$partner:${item.key}"
            if (!seen.add(pairKey)) continue
            val a = effective[item.key] ?: continue
            val b = effective[partner] ?: continue
            if (wcagContrastRatio(rgbIntToColor(a), rgbIntToColor(b)) < 4.5f) {
                low++
            }
        }
    }
    return low
}
