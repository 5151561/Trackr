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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.TrackrSurfaceCard
import com.trackr.core.designsystem.resources.Res as DsRes
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.action_cancel
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_plus
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.applyTokenOverrides
import com.trackr.core.designsystem.theme.defaultTrackrColors
import com.trackr.core.designsystem.theme.rememberThemeColorScheme
import com.trackr.core.model.SavedColorTheme
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/**
 * 自定义配色库（多套 Material 颜色 Token 方案管理），交互对齐「数据源」页：
 * - 顶部实时预览；
 * - 当前启用方案置顶高亮，提供「编辑颜色 Token」「导出」「复制」「停用」；
 * - 下方列出其余已保存配色，点选一键切换；
 * - 底部提供「新建配色」与「导入 JSON」。
 */
@Composable
fun CustomColorThemesScreen(
    state: CustomColorThemesUiState,
    onEvent: (CustomColorThemesEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = TrackrTheme.dimens
    val scheme = MaterialTheme.colorScheme
    val isDark = TrackrTheme.isDark
    val baseScheme = rememberThemeColorScheme(state.themeColors, isDark)
    val baseTrackr = remember(isDark) { defaultTrackrColors(isDark) }
    val active = state.activeTheme
    val inactive = remember(state.library) {
        state.library.themes.filterNot { it.id == state.library.activeId }
    }
    var pendingDelete by rememberSaveable { mutableStateOf<String?>(null) }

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
                        Text("自定义配色库", fontWeight = FontWeight.Bold)
                        Text(
                            text = "已保存 ${state.library.themes.size} 套 · 点击即可切换",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { onEvent(CustomColorThemesEvent.Back) }) {
                        Icon(vectorResource(DsRes.drawable.ic_back), stringResource(DsRes.string.action_back))
                    }
                },
                actions = {
                    if (active != null) {
                        TextButton(onClick = { onEvent(CustomColorThemesEvent.OpenExport(active.id)) }) {
                            Text("导出当前")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = scheme.background),
            )
        },
        bottomBar = {
            Surface(
                color = scheme.background,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
                        )
                        .padding(horizontal = dimens.cardPadding, vertical = dimens.spaceM),
                    horizontalArrangement = Arrangement.spacedBy(dimens.spaceS),
                ) {
                    OutlinedButton(
                        onClick = { onEvent(CustomColorThemesEvent.CreateNew) },
                        enabled = !state.isLibraryFull,
                        modifier = Modifier.weight(1f).testTag("custom_theme_create"),
                    ) {
                        Icon(vectorResource(DsRes.drawable.ic_plus), null, Modifier.size(16.dp))
                        Spacer(Modifier.width(dimens.spaceXs))
                        Text("新建配色", maxLines = 1, softWrap = false)
                    }
                    Button(
                        onClick = { onEvent(CustomColorThemesEvent.OpenImport) },
                        modifier = Modifier.weight(1f).testTag("custom_theme_import"),
                    ) {
                        Text("导入 JSON", maxLines = 1, softWrap = false)
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = padding.calculateBottomPadding())
                .testTag("custom_color_themes_list"),
            contentPadding = PaddingValues(
                start = dimens.cardPadding,
                top = padding.calculateTopPadding() + dimens.spaceS,
                end = dimens.cardPadding,
                bottom = dimens.spaceXl,
            ),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceM),
        ) {
            item("preview") {
                ThemePreview()
            }

            if (active != null) {
                item("active_${active.id}") {
                    ActiveCustomThemeCard(
                        theme = active,
                        swatches = previewSwatchesFor(active, baseScheme, baseTrackr, isDark),
                        onEdit = { onEvent(CustomColorThemesEvent.OpenEditor(active.id)) },
                        onExport = { onEvent(CustomColorThemesEvent.OpenExport(active.id)) },
                        onDuplicate = { onEvent(CustomColorThemesEvent.Duplicate(active.id)) },
                        onDeactivate = { onEvent(CustomColorThemesEvent.Deactivate) },
                    )
                }
            } else {
                item("no_active") {
                    TrackrSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceXs)) {
                            Text("当前使用：基础动态配色", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "点击下方任意配色即可启用；也可以新建一套方案微调，或直接导入 Material Theme Builder / Trackr JSON。",
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (inactive.isNotEmpty()) {
                item("inactive_header") {
                    Text(
                        text = "其他已保存的配色（${inactive.size}）",
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = dimens.spaceXs),
                    )
                }
                items(inactive, key = { it.id }) { theme ->
                    InactiveCustomThemeCard(
                        theme = theme,
                        swatches = previewSwatchesFor(theme, baseScheme, baseTrackr, isDark),
                        onActivate = { onEvent(CustomColorThemesEvent.Activate(theme.id)) },
                        onEdit = { onEvent(CustomColorThemesEvent.OpenEditor(theme.id)) },
                        onExport = { onEvent(CustomColorThemesEvent.OpenExport(theme.id)) },
                        onDelete = { pendingDelete = theme.id },
                    )
                }
            } else if (active == null) {
                item("empty_hint") {
                    TrackrSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "还没有保存自定义配色。点击下方「新建配色」从当前色板开始微调，或点「导入 JSON」导入现成主题。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }

    val deleteTarget = pendingDelete?.let { id -> state.library.themes.firstOrNull { it.id == id } }
    if (deleteTarget != null) {
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除配色？") },
            text = { Text("确定删除「${deleteTarget.name}」吗？删除后无法恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    onEvent(CustomColorThemesEvent.Delete(deleteTarget.id))
                    pendingDelete = null
                }) {
                    Text("删除", color = scheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) {
                    Text(stringResource(DsRes.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ActiveCustomThemeCard(
    theme: SavedColorTheme,
    swatches: List<Color>,
    onEdit: () -> Unit,
    onExport: () -> Unit,
    onDuplicate: () -> Unit,
    onDeactivate: () -> Unit,
) {
    val dimens = TrackrTheme.dimens
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerLow,
        border = BorderStroke(2.dp, scheme.primary),
        modifier = Modifier.fillMaxWidth().testTag("active_custom_theme_${theme.id}"),
    ) {
        Column(
            modifier = Modifier.padding(dimens.cardPadding),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceM),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(dimens.spaceS),
                    ) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(TrackrTheme.colors.go)
                        )
                        Text(
                            text = theme.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = scheme.primaryContainer,
                            contentColor = scheme.onPrimaryContainer,
                        ) {
                            Text(
                                text = "使用中",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = buildThemeSubtitle(theme),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(
                    onClick = onDeactivate,
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.testTag("custom_theme_deactivate"),
                ) {
                    Text("停用", maxLines = 1, softWrap = false)
                }
            }

            ThemeSwatchStrip(swatches = swatches)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = onEdit,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier.weight(1f).height(40.dp).testTag("custom_theme_edit_active"),
                ) {
                    Text("编辑颜色", maxLines = 1, softWrap = false)
                }
                FilledTonalButton(
                    onClick = onExport,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier.height(40.dp),
                ) {
                    Text("导出", maxLines = 1, softWrap = false)
                }
                OutlinedButton(
                    onClick = onDuplicate,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    modifier = Modifier.height(40.dp),
                ) {
                    Text("复制", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun InactiveCustomThemeCard(
    theme: SavedColorTheme,
    swatches: List<Color>,
    onActivate: () -> Unit,
    onEdit: () -> Unit,
    onExport: () -> Unit,
    onDelete: () -> Unit,
) {
    val dimens = TrackrTheme.dimens
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = MaterialTheme.shapes.large,
        color = scheme.surface,
        border = BorderStroke(1.dp, scheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onActivate)
            .testTag("saved_custom_theme_${theme.id}"),
    ) {
        Column(
            modifier = Modifier.padding(dimens.spaceM),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceS),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceS),
            ) {
                RadioButton(selected = false, onClick = onActivate)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = theme.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildThemeSubtitle(theme),
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            ThemeSwatchStrip(swatches = swatches)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(dimens.spaceS, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = onEdit,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text("编辑", maxLines = 1, softWrap = false)
                }
                TextButton(
                    onClick = onExport,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text("导出", maxLines = 1, softWrap = false)
                }
                TextButton(
                    onClick = onDelete,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    Text("删除", color = scheme.error, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
internal fun ThemeSwatchStrip(
    swatches: List<Color>,
    modifier: Modifier = Modifier,
) {
    val outline = MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        swatches.forEach { color ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(18.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(color)
                    .border(0.5.dp, outline, RoundedCornerShape(5.dp))
            )
        }
    }
}

internal fun previewSwatchesFor(
    theme: SavedColorTheme?,
    baseScheme: androidx.compose.material3.ColorScheme,
    baseTrackr: com.trackr.core.designsystem.theme.TrackrColors,
    dark: Boolean,
): List<Color> {
    val s = baseScheme.applyTokenOverrides(theme?.let { if (dark) it.dark else it.light }.orEmpty())
    val t = baseTrackr.applyTokenOverrides(theme?.let { if (dark) it.trackrDark else it.trackrLight }.orEmpty())
    return listOf(
        s.primary,
        s.secondaryContainer,
        s.tertiaryContainer,
        s.surfaceContainerLow,
        t.go,
        t.warn,
        s.error,
    )
}

private fun buildThemeSubtitle(theme: SavedColorTheme): String {
    val src = theme.source.ifBlank { "自定义" }
    return "$src · 浅色 ${theme.lightCount} 项 / 深色 ${theme.darkCount} 项"
}
