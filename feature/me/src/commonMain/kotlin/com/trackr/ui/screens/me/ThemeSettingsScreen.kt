@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package com.trackr.ui.screens.me

import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.disabled
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.component.dashboard.*
import com.trackr.core.designsystem.resources.color_picker_pick_color
import com.trackr.core.designsystem.component.ColorPickerDialog
import com.trackr.core.designsystem.component.TrackrSurfaceCard
import com.trackr.core.designsystem.component.TrackrSwitch
import com.trackr.core.designsystem.component.parseRgbHex
import com.trackr.core.designsystem.component.rgbHex
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.resources.ic_reset
import com.trackr.core.designsystem.resources.Res as DsRes
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_check
import com.trackr.core.designsystem.resources.transit_code
import com.trackr.core.designsystem.theme.*
import com.trackr.core.model.*
import com.trackr.feature.me.resources.*
import com.trackr.ui.components.arrival.ArrivalTrailing
import com.trackr.ui.components.arrival.ArrivalUi
import com.trackr.ui.components.arrival.LineBadge
import com.trackr.core.domain.arrival.ArrivalTone
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/** Only input drafts live here; every applied preference comes from the repository. */
@Composable
fun ThemeSettingsScreen(
    state: ThemeSettingsUiState,
    onEvent: (ThemeSettingsEvent) -> Unit,
    modifier: Modifier = Modifier,
    systemColors: SystemThemeColors? = rememberSystemThemeColors(),
) {
    val dimens = TrackrTheme.dimens
    val colors = state.colors
    val reducedMotion = TrackrTheme.motion.reducedMotion
    val resolved = remember(state.elderMode, state.uxProfile, reducedMotion) {
        ThemeResolver.resolve(if (state.elderMode) UiMode.Elder else UiMode.Standard, state.uxProfile, reducedMotion)
    }
    val listState = rememberLazyListState()
    val nativeSystem = colors.source == ThemeColorSource.System && colors.followSystem && systemColors != null
    val seed = themeSeedColor(colors, systemColors)
    val enabled = !state.elderMode
    val dynamicColorEnabled = enabled && resolved.supportsDynamicColor
    val styleName = stringResource(styleLabel(colors.style))
    val seedName = when (colors.source) {
        ThemeColorSource.System -> stringResource(if (nativeSystem) Res.string.theme_follow else systemSeedLabel(colors.systemSeed))
        ThemeColorSource.Preset -> stringResource(seedLabel(colors.preset))
        ThemeColorSource.Custom -> stringResource(Res.string.theme_custom)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            ThemeEditorBar(stringResource(Res.string.theme_title), "THEME & COLOR", onEvent)
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).testTag("theme_settings"),
            contentPadding = PaddingValues(dimens.cardPadding),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceXl),
        ) {
            item("preview") {
                val activeCustom = state.customThemes.activeTheme
                val previewSubtitle = if (resolved.supportsDynamicColor) {
                    when {
                        activeCustom != null -> "自定义配色 · ${activeCustom.name}"
                        nativeSystem -> seedName
                        else -> "$seedName · $styleName"
                    }
                } else {
                    val packName = stringResource(ThemePackRegistry.get(state.uxProfile.paletteOverride ?: resolved.baseStyle).displayName)
                    "$packName · ${stringResource(tabBarStyleLabel(resolved.tabBar))}"
                }
                resolved.kit.hero.Render(bento = {
                    DashboardPreview(resolved)
                }, classic = {
                    Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceM)) {
                        Text(
                            text = previewSubtitle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("theme_preview_subtitle"),
                        )
                        ThemePreview()
                    }
                })
            }
            item("mode") {
                ThemeSection(stringResource(Res.string.theme_mode)) {
                    ThemeOptions(ThemeMode.entries, state.mode, true, "theme_mode",
                        { stringResource(modeLabel(it)) }, { onEvent(ThemeSettingsEvent.SetMode(it)) })
                }
            }
            item("visual_style") {
                val packs = ThemePackRegistry.all
                val selected = state.uxProfile.baseStyle
                val applyPreset: (VisualStyle) -> Unit = { onEvent(ThemeSettingsEvent.SetVisualStyle(it)) }
                val canReset = state.uxProfile.hasOverrides && enabled
                val reset = { onEvent(ThemeSettingsEvent.ResetProfileOverrides) }
                val resetButton: (@Composable () -> Unit)? = if (canReset) {
                    {
                        TextButton(
                            onClick = reset,
                            modifier = Modifier.testTag("theme_reset_overrides"),
                        ) { Text(stringResource(Res.string.theme_reset_overrides)) }
                    }
                } else null
                TrackrTheme.kit.settingsRows.Render(classic = {
                    ThemeSection(stringResource(Res.string.theme_pack), trailing = resetButton) {
                        SegmentedOptions(packs.map { it.style }, selected, enabled, "theme_visual",
                            { stringResource(ThemePackRegistry.get(it).displayName) }, applyPreset)
                    }
                }, bento = {
                    ThemeSection(stringResource(Res.string.theme_profiles), trailing = {
                        if (canReset) DashIcon(
                            DsRes.drawable.ic_reset, stringResource(Res.string.theme_reset_overrides),
                            Modifier.testTag("theme_reset_overrides"), size = 48, onClick = reset,
                        )
                    }) {
                        PresetTiles(packs, selected, enabled, applyPreset)
                    }
                })
            }
            item("palette") {
                ComponentChoiceGroup(
                    label = stringResource(Res.string.theme_palette_only),
                    options = VisualStyle.entries,
                    selected = state.uxProfile.paletteOverride ?: resolved.baseStyle,
                    enabled = enabled,
                    tagPrefix = "theme_palette",
                    optionLabel = { stringResource(ThemePackRegistry.get(it).displayName) },
                    onSelect = { onEvent(ThemeSettingsEvent.SetPalette(it)) },
                )
            }
            item("appearance") {
                ComponentChoiceGroup(
                    label = stringResource(Res.string.theme_appearance_only),
                    options = VisualStyle.entries,
                    selected = state.uxProfile.appearanceOverride ?: resolved.baseStyle,
                    enabled = enabled,
                    tagPrefix = "theme_appearance",
                    optionLabel = { stringResource(ThemePackRegistry.get(it).displayName) },
                    onSelect = { onEvent(ThemeSettingsEvent.SetAppearance(it)) },
                )
            }
            item("components") {
                ComponentEntry(state.uxProfile, enabled) { onEvent(ThemeSettingsEvent.OpenComponents) }
            }
            item("motion") {
                val motionEnabled = enabled && !reducedMotion
                ThemeSection(stringResource(Res.string.theme_motion)) {
                    val toggles: @Composable ColumnScope.() -> Unit = {
                        MotionToggleRow(
                            title = stringResource(Res.string.theme_shared_elements),
                            checked = resolved.specs.motion.sharedElementsEnabled,
                            enabled = motionEnabled,
                            tag = "theme_shared_elements_switch",
                            onCheckedChange = { onEvent(ThemeSettingsEvent.SetSharedElementsEnabled(it)) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        MotionToggleRow(
                            title = stringResource(Res.string.theme_micro_motion),
                            checked = resolved.specs.motion.microMotionEnabled,
                            enabled = motionEnabled,
                            tag = "theme_micro_motion_switch",
                            onCheckedChange = { onEvent(ThemeSettingsEvent.SetMicroMotionEnabled(it)) },
                        )
                    }
                    TrackrTheme.kit.settingsRows.Render(
                        classic = { toggles() },
                        bento = { DashTile(gap = 12, content = toggles) },
                    )
                }
            }
            if (state.elderMode) item("elder_notice") {
                Text(stringResource(Res.string.theme_elder), style = MaterialTheme.typography.bodyMedium)
            }
            if (!state.elderMode && !resolved.supportsDynamicColor) {
                item("fixed_palette_notice") {
                    TrackrSurfaceCard(modifier = Modifier.fillMaxWidth().testTag("theme_fixed_palette_notice")) {
                        Text(
                            text = stringResource(Res.string.theme_fixed_palette_notice),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            } else {
                item("colors") {
                    ThemeSection(stringResource(Res.string.theme_colors), if (nativeSystem) null else rgbHex(seed.toArgb() and 0xFFFFFF)) {
                        PrimaryTabRow(selectedTabIndex = colors.source.ordinal) {
                            ThemeColorSource.entries.forEach { source ->
                                Tab(
                                    selected = colors.source == source,
                                    onClick = { onEvent(ThemeSettingsEvent.SetSource(source)) },
                                    enabled = dynamicColorEnabled,
                                    modifier = Modifier.testTag("theme_source_${source.name}"),
                                    text = { Text(stringResource(sourceLabel(source))) },
                                )
                            }
                        }
                        when (colors.source) {
                            ThemeColorSource.Preset -> SeedChoices(
                                choices = ThemeSeed.entries.toList(),
                                color = { Color(0xFF000000L or it.rgb.toLong()) },
                                label = { stringResource(seedLabel(it)) },
                                isSelected = { it == colors.preset },
                                enabled = dynamicColorEnabled,
                                onSelect = { onEvent(ThemeSettingsEvent.SetPreset(it)) },
                            )
                            ThemeColorSource.System -> if (systemColors == null) {
                                Text(stringResource(Res.string.theme_system_unavailable), style = MaterialTheme.typography.bodyMedium)
                            } else {
                                OutlinedCard(
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    ListItem(
                                        selected = colors.followSystem,
                                        onClick = { onEvent(ThemeSettingsEvent.FollowSystem) },
                                        enabled = dynamicColorEnabled,
                                        modifier = Modifier.semantics { role = Role.RadioButton },
                                        leadingContent = { RadioButton(selected = colors.followSystem, onClick = null, enabled = dynamicColorEnabled) },
                                        colors = ListItemDefaults.colors(containerColor = if (colors.followSystem) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface),
                                    ) { Text(stringResource(Res.string.theme_follow)) }
                                }
                                SeedChoices(
                                    choices = SystemThemeSeed.entries.toList(),
                                    color = systemColors::seed,
                                    label = { stringResource(systemSeedLabel(it)) },
                                    isSelected = { !colors.followSystem && it == colors.systemSeed },
                                    enabled = dynamicColorEnabled,
                                    onSelect = { onEvent(ThemeSettingsEvent.SetSystemSeed(it)) },
                                )
                            }
                            ThemeColorSource.Custom -> CustomColorField(colors.customRgb, dynamicColorEnabled) {
                                onEvent(ThemeSettingsEvent.SetCustomColor(it))
                            }
                        }
                    }
                }
                if (nativeSystem) item("system_style") {
                    Card(
                        modifier = Modifier.testTag("theme_system_managed"),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(dimens.cardPadding), verticalArrangement = Arrangement.spacedBy(dimens.spaceXs)) {
                            Text(stringResource(Res.string.theme_style_managed), style = MaterialTheme.typography.titleSmall)
                        }
                    }
                } else item("style") {
                    ThemeSection(stringResource(Res.string.theme_style), styleName) {
                        BoxWithConstraints {
                            val columns = if (maxWidth >= 300.dp && !state.elderMode) 3 else 2
                            val styles = ThemeColorStyle.entries.toList()
                            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(dimens.spaceS)) {
                                styles.chunked(columns).forEach { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceS)) {
                                        row.forEach { style ->
                                            StyleChoice(style, seed, style == colors.style, dynamicColorEnabled, Modifier.weight(1f)) {
                                                onEvent(ThemeSettingsEvent.SetStyle(style))
                                            }
                                        }
                                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                    }
                }
                if (dynamicColorEnabled) item("custom_color_library") {
                    val activeCustom = state.customThemes.activeTheme
                    val dark = TrackrTheme.isDark
                    val baseScheme = rememberThemeColorScheme(colors, dark, systemColors)
                    val baseTrackr = remember(dark) { defaultTrackrColors(dark) }
                    val swatches = remember(activeCustom, baseScheme, baseTrackr, dark) {
                        previewSwatchesFor(activeCustom, baseScheme, baseTrackr, dark)
                    }
                    ThemeSection(
                        title = "自定义配色库",
                        value = if (state.customThemes.themes.isEmpty()) "未添加" else "共 ${state.customThemes.themes.size} 套",
                    ) {
                        TrackrSurfaceCard(
                            modifier = Modifier.fillMaxWidth().testTag("theme_custom_library_card"),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceM)) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (activeCustom != null) "使用中：${activeCustom.name}" else "自定义颜色 Token 与导入导出",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        text = "支持多套配色管理、自由调整全部 M3 与公交语义色，以及 JSON 导入导出。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                ThemeSwatchStrip(swatches = swatches)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(dimens.spaceS),
                                ) {
                                    Button(
                                        onClick = { onEvent(ThemeSettingsEvent.OpenCustomColorThemes) },
                                        modifier = Modifier.weight(1f).testTag("theme_open_custom_library"),
                                    ) {
                                        Text("管理配色库")
                                    }
                                    OutlinedButton(
                                        onClick = { onEvent(ThemeSettingsEvent.OpenImportCustomTheme) },
                                        modifier = Modifier.testTag("theme_open_import_json"),
                                    ) {
                                        Text("导入 JSON")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MotionToggleRow(
    title: String,
    checked: Boolean,
    enabled: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(TrackrTheme.dimens.spaceM),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        TrackrSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(tag),
        )
    }
}

@Composable
internal fun <T : Enum<T>> ComponentChoiceGroup(
    label: String,
    options: List<T>,
    selected: T,
    enabled: Boolean,
    tagPrefix: String,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TrackrTheme.dimens.spaceS)) {
        ThemeHeading(label)
        ThemeOptions(options, selected, enabled, tagPrefix, optionLabel, onSelect)
    }
}

@Composable
private fun ThemeHeading(label: String) {
    TrackrTheme.kit.settingsRows.Render(
        classic = { Text(label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) },
        bento = { InstrumentLabel(label.uppercase(), size = 12) },
    )
}

@Composable
private fun <T : Enum<T>> SegmentedOptions(
    options: List<T>,
    selected: T,
    enabled: Boolean,
    tagPrefix: String,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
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

@Composable
private fun <T : Enum<T>> ThemeOptions(
    options: List<T>,
    selected: T,
    enabled: Boolean,
    tagPrefix: String,
    optionLabel: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    TrackrTheme.kit.settingsRows.Render(classic = {
        SegmentedOptions(options, selected, enabled, tagPrefix, optionLabel, onSelect)
    }, bento = {
        DashRow(Modifier.fillMaxWidth().selectableGroup()) {
            options.forEach { option ->
                val active = selected == option
                DashTile(
                    modifier = Modifier.weight(1f).testTag("${tagPrefix}_${option.name}")
                        .semantics { this.selected = active; role = Role.RadioButton; if (!enabled) disabled() },
                    inverse = active, padding = 12, gap = 6,
                    onClick = if (enabled) ({ onSelect(option) }) else null,
                ) {
                    if (active) Icon(vectorResource(DsRes.drawable.ic_check), null, Modifier.size(16.dp))
                    else Spacer(Modifier.size(16.dp))
                    Text(optionLabel(option), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    })
}

@Composable
private fun ThemeSection(
    title: String,
    value: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(TrackrTheme.dimens.spaceM)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            ThemeHeading(title)
            when {
                trailing != null -> trailing()
                value != null -> Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        content()
    }
}

@Composable
private fun <T> SeedChoices(
    choices: List<T>, color: (T) -> Color, label: @Composable (T) -> String,
    isSelected: (T) -> Boolean, enabled: Boolean, onSelect: (T) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = (maxWidth / TrackrTheme.dimens.minTouchTarget).toInt().coerceIn(1, choices.size)
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(TrackrTheme.dimens.spaceS)) {
            choices.chunked(columns).forEach { row ->
                Row {
                    row.forEach { choice ->
                        val selected = isSelected(choice)
                        val swatch = color(choice)
                        val name = label(choice)
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            FilledIconButton(
                                onClick = { onSelect(choice) }, enabled = enabled,
                                modifier = Modifier.testTag("theme_seed_$choice").semantics { this.selected = selected; role = Role.RadioButton; contentDescription = name },
                                colors = IconButtonDefaults.filledIconButtonColors(containerColor = swatch, contentColor = if (swatch.luminance() > 0.4f) Color.Black else Color.White),
                            ) {
                                if (selected) Icon(vectorResource(DsRes.drawable.ic_check), null) else Spacer(Modifier.size(24.dp).semantics { })
                            }
                            Text(name, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun StyleChoice(style: ThemeColorStyle, seed: Color, selected: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val dark = TrackrTheme.isDark
    val scheme = remember(seed, style, dark) { generatedThemeColorScheme(seed, style, dark) }
    OutlinedCard(
        onClick = onClick, enabled = enabled,
        modifier = modifier.testTag("theme_style_${style.name}").semantics { this.selected = selected; role = Role.RadioButton },
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
        colors = CardDefaults.outlinedCardColors(containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(TrackrTheme.dimens.spaceS), verticalArrangement = Arrangement.spacedBy(TrackrTheme.dimens.spaceS)) {
            // Decorative palette specimen. No stock component represents a miniature generated color scheme.
            Surface(color = scheme.surface, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.height(52.dp).padding(6.dp)) {
                    Surface(color = scheme.secondaryContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxSize()) {
                        Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.fillMaxWidth(0.5f).height(4.dp).background(scheme.onSecondaryContainer, MaterialTheme.shapes.small))
                            Box(Modifier.width(24.dp).height(10.dp).background(scheme.primary, MaterialTheme.shapes.small))
                        }
                    }
                    Box(Modifier.align(Alignment.BottomEnd).padding(4.dp).size(16.dp).background(scheme.tertiary, MaterialTheme.shapes.small))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(styleLabel(style)), style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                if (selected) Icon(vectorResource(DsRes.drawable.ic_check), null, Modifier.size(16.dp))
            }
        }
    }
}

@Composable
internal fun ThemePreview() {
    val dims = TrackrTheme.dimens
    val scheme = MaterialTheme.colorScheme
    OutlinedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(dims.cardPadding), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(Res.string.theme_preview_stop), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(Res.string.theme_preview), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        }
        Card(Modifier.padding(horizontal = dims.spaceS), colors = CardDefaults.cardColors(containerColor = scheme.surfaceContainerLow)) {
            Column(Modifier.padding(dims.spaceM), verticalArrangement = Arrangement.spacedBy(dims.spaceS)) {
                SuggestionChip(onClick = {}, enabled = false, label = { Text(stringResource(Res.string.theme_preview_favorites)) }, colors = SuggestionChipDefaults.suggestionChipColors(disabledContainerColor = scheme.secondaryContainer, disabledLabelColor = scheme.onSecondaryContainer))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        LineBadge("M204")
                        Text(stringResource(Res.string.theme_preview_towards), style = MaterialTheme.typography.bodySmall)
                    }
                    ArrivalTrailing(ArrivalUi(stringResource(Res.string.theme_preview_arriving), stringResource(Res.string.theme_preview_distance), ArrivalTone.Go))
                }
                HorizontalDivider(color = scheme.outlineVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(stringResource(Res.string.theme_preview_other), style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    Text(stringResource(Res.string.theme_preview_last), style = MaterialTheme.typography.bodySmall, color = TrackrTheme.colors.warn)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(dims.spaceS)) {
                    Button(onClick = {}, enabled = false, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(disabledContainerColor = scheme.primary, disabledContentColor = scheme.onPrimary)) {
                        Text(stringResource(Res.string.theme_preview_track))
                    }
                    FilledTonalButton(onClick = {}, enabled = false, colors = ButtonDefaults.filledTonalButtonColors(disabledContainerColor = scheme.tertiaryContainer, disabledContentColor = scheme.onTertiaryContainer)) {
                        TrackrTheme.icons.Qr(contentDescription = null, size = 16.dp)
                        Spacer(Modifier.width(dims.spaceXs))
                        Text(stringResource(DsRes.string.transit_code))
                    }
                }
            }
        }
        if (TrackrTheme.tabBar == TabBarStyle.FloatingCapsule) {
            val icons = TrackrTheme.icons
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = dims.spaceM, vertical = dims.spaceM)
                    .testTag("theme_preview_floating_tab_bar"),
                contentAlignment = Alignment.Center,
            ) {
                Surface(
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
                    color = scheme.inverseSurface,
                    contentColor = scheme.inverseOnSurface,
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = dims.spaceS),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val tabs = listOf(
                            Res.string.theme_preview_bus to 0,
                            Res.string.theme_preview_route to 1,
                            Res.string.theme_preview_me to 2,
                        )
                        tabs.forEach { (label, idx) ->
                            val selected = idx == 0
                            val tint = if (selected) scheme.inverseOnSurface else scheme.inverseOnSurface.copy(alpha = 0.56f)
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                when (idx) {
                                    0 -> icons.Bus(contentDescription = null, tint = tint, size = 18.dp)
                                    1 -> icons.Route(contentDescription = null, tint = tint, size = 18.dp)
                                    else -> icons.Me(contentDescription = null, tint = tint, size = 18.dp)
                                }
                                Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = tint)
                                if (selected) {
                                    Box(
                                        Modifier
                                            .size(4.dp)
                                            .background(scheme.secondary, androidx.compose.foundation.shape.CircleShape),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val icons = TrackrTheme.icons
            NavigationBar(containerColor = scheme.surfaceContainerLow, windowInsets = WindowInsets(0.dp)) {
                listOf(Res.string.theme_preview_bus, Res.string.theme_preview_route, Res.string.theme_preview_me).forEachIndexed { i, label ->
                    NavigationBarItem(
                        selected = i == 0,
                        enabled = false,
                        onClick = {},
                        icon = {
                            when (i) {
                                0 -> icons.Bus(contentDescription = null, size = 22.dp)
                                1 -> icons.Route(contentDescription = null, size = 22.dp)
                                else -> icons.Me(contentDescription = null, size = 22.dp)
                            }
                        },
                        label = { Text(stringResource(label)) },
                        colors = NavigationBarItemDefaults.colors(disabledIconColor = scheme.onSurfaceVariant, disabledTextColor = scheme.onSurfaceVariant),
                    )
                }
            }
        }
    }
}


@Composable
private fun CustomColorField(rgb: Int, enabled: Boolean, onColor: (Int) -> Unit) {
    var text by rememberSaveable { mutableStateOf(rgbHex(rgb)) }
    var picker by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(rgb) { if (parseRgbHex(text) != rgb) text = rgbHex(rgb) }
    val pickColorLabel = stringResource(DsRes.string.color_picker_pick_color)
    Row(horizontalArrangement = Arrangement.spacedBy(TrackrTheme.dimens.spaceM), verticalAlignment = Alignment.Bottom) {
        OutlinedButton(
            onClick = { picker = true }, enabled = enabled,
            shape = MaterialTheme.shapes.small,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(maxOf(56.dp, TrackrTheme.dimens.minTouchTarget))
                .testTag("theme_pick_color").semantics { contentDescription = pickColorLabel },
        ) {
            Surface(color = Color(0xFF000000L or rgb.toLong()), shape = MaterialTheme.shapes.extraSmall, modifier = Modifier.size(28.dp)) {}
        }
        OutlinedTextField(
            value = text,
            onValueChange = { value -> text = value; parseRgbHex(value)?.let(onColor) },
            enabled = enabled, singleLine = true,
            modifier = Modifier.weight(1f).testTag("theme_hex"),
            label = { Text(stringResource(Res.string.theme_hex)) },
            shape = MaterialTheme.shapes.small,
            isError = parseRgbHex(text) == null,
        )
    }
    if (parseRgbHex(text) == null) Text(stringResource(Res.string.theme_hex_error), modifier = Modifier.testTag("theme_hex_error"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    if (picker) ColorPickerDialog(rgb, onDismiss = { picker = false }, onColor = { onColor(it); picker = false })
}

private fun modeLabel(mode: ThemeMode): StringResource = when (mode) {
    ThemeMode.System -> Res.string.me_theme_system
    ThemeMode.Light -> Res.string.me_theme_light
    ThemeMode.Dark -> Res.string.me_theme_dark
}
private fun sourceLabel(source: ThemeColorSource): StringResource = when (source) {
    ThemeColorSource.System -> Res.string.theme_system
    ThemeColorSource.Preset -> Res.string.theme_preset
    ThemeColorSource.Custom -> Res.string.theme_custom
}
private fun seedLabel(seed: ThemeSeed): StringResource = when (seed) {
    ThemeSeed.Blue -> Res.string.theme_blue
    ThemeSeed.Teal -> Res.string.theme_teal
    ThemeSeed.Purple -> Res.string.theme_purple
    ThemeSeed.Rose -> Res.string.theme_rose
    ThemeSeed.Orange -> Res.string.theme_orange
    ThemeSeed.Gray -> Res.string.theme_gray
}
private fun systemSeedLabel(seed: SystemThemeSeed): StringResource = when (seed) {
    SystemThemeSeed.Primary -> Res.string.theme_primary
    SystemThemeSeed.Secondary -> Res.string.theme_secondary
    SystemThemeSeed.Tertiary -> Res.string.theme_tertiary
}
private fun styleLabel(style: ThemeColorStyle): StringResource = when (style) {
    ThemeColorStyle.TonalSpot -> Res.string.theme_tonal
    ThemeColorStyle.Neutral -> Res.string.theme_neutral
    ThemeColorStyle.Vibrant -> Res.string.theme_vibrant
    ThemeColorStyle.Expressive -> Res.string.theme_expressive
    ThemeColorStyle.Fidelity -> Res.string.theme_fidelity
    ThemeColorStyle.Content -> Res.string.theme_content
    ThemeColorStyle.Monochrome -> Res.string.theme_monochrome
    ThemeColorStyle.Rainbow -> Res.string.theme_rainbow
    ThemeColorStyle.FruitSalad -> Res.string.theme_fruit
}
private fun tabBarStyleLabel(style: TabBarStyle): StringResource = when (style) {
    TabBarStyle.ClassicDocked -> Res.string.theme_tab_bar_classic
    TabBarStyle.FloatingCapsule -> Res.string.theme_tab_bar_capsule
}
private fun iconPackStyleLabel(style: IconPackStyle): StringResource = when (style) {
    IconPackStyle.LineVector -> Res.string.theme_icon_pack_line
    IconPackStyle.PixelDotMatrix -> Res.string.theme_icon_pack_pixel
}
private fun routeRailStyleLabel(style: RouteRailStyle): StringResource = when (style) {
    RouteRailStyle.ContinuousLine -> Res.string.theme_route_rail_continuous
    RouteRailStyle.DottedMatrix -> Res.string.theme_route_rail_dotted
}


@Composable
private fun ThemeEditorBar(title: String, subtitle: String, onEvent: (ThemeSettingsEvent) -> Unit) {
    val back = { onEvent(ThemeSettingsEvent.Back) }
    TrackrTheme.kit.topBar.Render(
        bento = { DashTop(title, subtitle, back) },
        classic = {
            TopAppBar(title = { Text(title) }, navigationIcon = {
                IconButton(onClick = back) {
                    Icon(vectorResource(DsRes.drawable.ic_back), stringResource(DsRes.string.action_back))
                }
            })
        },
    )
}

private val UxProfile.componentCount: Int
    get() = components.size + listOfNotNull(tabBarOverride, iconPackOverride, routeRailOverride).size

@Composable
private fun ComponentEntry(profile: UxProfile, enabled: Boolean, open: () -> Unit) {
    val title = stringResource(Res.string.theme_components)
    val summary = if (profile.componentCount == 0) stringResource(Res.string.theme_mix_hint)
        else stringResource(Res.string.theme_mix_count, profile.componentCount)
    val entry = Modifier.fillMaxWidth().testTag("theme_open_components")
    val arrow: @Composable () -> Unit = { Icon(vectorResource(DsRes.drawable.ic_chevron_right), null) }
    TrackrTheme.kit.settingsRows.Render(
        classic = {
            ListItem(onClick = open, enabled = enabled, modifier = entry.clip(MaterialTheme.shapes.large),
                supportingContent = { Text(summary) }, trailingContent = arrow) { Text(title) }
        },
        bento = {
            DashTile(entry, onClick = if (enabled) open else null) {
                DashRow {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        InstrumentLabel("MIX & MATCH")
                        DashTitle(title)
                        Text(summary, style = MaterialTheme.typography.bodySmall)
                    }
                    arrow()
                }
            }
        },
    )
}

internal enum class ComponentGroup(val title: StringResource) {
    Home(Res.string.theme_group_home),
    Common(Res.string.theme_group_common),
    Transit(Res.string.theme_group_transit),
    More(Res.string.theme_group_more),
}

@Composable
internal fun ThemeComponentsScreen(state: ThemeSettingsUiState, onEvent: (ThemeSettingsEvent) -> Unit) {
    val enabled = !state.elderMode
    val resolved = ThemeResolver.resolve(if (enabled) UiMode.Standard else UiMode.Elder,
        state.uxProfile, TrackrTheme.motion.reducedMotion)
    var group by rememberSaveable { mutableStateOf(ComponentGroup.Home) }
    Scaffold(topBar = {
        Column {
            ThemeEditorBar(stringResource(Res.string.theme_components), "MIX & MATCH", onEvent)
            PrimaryTabRow(selectedTabIndex = group.ordinal) {
                ComponentGroup.entries.forEach { category ->
                    Tab(selected = group == category, onClick = { group = category },
                        modifier = Modifier.testTag("theme_group_${category.name}"),
                        text = { Text(stringResource(category.title)) })
                }
            }
        }
    }) { padding ->
        key(group) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)
                    .testTag("theme_components_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (group == ComponentGroup.Common) item("navigation") {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        ComponentChoiceGroup(
                            label = stringResource(Res.string.theme_tab_bar),
                            options = TabBarStyle.entries,
                            selected = resolved.tabBar,
                            enabled = enabled,
                            tagPrefix = "theme_tab_bar",
                            optionLabel = { stringResource(tabBarStyleLabel(it)) },
                            onSelect = { onEvent(ThemeSettingsEvent.SetTabBarStyle(it)) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ComponentChoiceGroup(
                            label = stringResource(Res.string.theme_icon_pack),
                            options = IconPackStyle.entries,
                            selected = resolved.iconPack,
                            enabled = enabled,
                            tagPrefix = "theme_icon_pack",
                            optionLabel = { stringResource(iconPackStyleLabel(it)) },
                            onSelect = { onEvent(ThemeSettingsEvent.SetIconPackStyle(it)) },
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        ComponentChoiceGroup(
                            label = stringResource(Res.string.theme_route_rail),
                            options = RouteRailStyle.entries,
                            selected = resolved.specs.layout.routeRail,
                            enabled = enabled,
                            tagPrefix = "theme_route_rail",
                            optionLabel = { stringResource(routeRailStyleLabel(it)) },
                            onSelect = { onEvent(ThemeSettingsEvent.SetRouteRailStyle(it)) },
                        )
                    }
                }
                ComponentPicker(group, state.uxProfile, resolved.kit, enabled, onEvent)
                if (enabled && state.uxProfile.componentCount > 0) item("reset_components") {
                    TextButton(
                        onClick = { onEvent(ThemeSettingsEvent.ResetComponents) },
                        modifier = Modifier.fillMaxWidth().testTag("theme_reset_components"),
                    ) { Text(stringResource(Res.string.theme_reset_components)) }
                }
            }
        }
    }
}
