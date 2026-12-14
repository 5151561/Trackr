@file:OptIn(ExperimentalMaterial3Api::class)

package com.trackr.ui.screens.me

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.trackr.core.data.theme.CustomColorThemeCodec
import com.trackr.core.data.theme.ThemeJsonImportResult
import com.trackr.core.designsystem.component.TrackrSurfaceCard
import com.trackr.core.designsystem.resources.Res as DsRes
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.defaultTrackrColors
import com.trackr.core.designsystem.theme.rememberThemeColorScheme
import com.trackr.core.designsystem.theme.rgbIntToColor
import com.trackr.core.designsystem.theme.toTokenMap
import com.trackr.core.model.SavedColorTheme
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

private enum class ThemeImportMethod { Url, File, Paste }

/**
 * 主题 JSON 导入 / 导出页：
 * - 「导入新配色」：复用与「添加数据源」一致的「链接 URL / 本地文件 / 粘贴 JSON」三段方式，
 *   自动识别 Trackr JSON v1 与 Google Material Theme Builder `material-theme.json`。
 * - 「导出主题 JSON」：支持选择任意已保存配色，导出为 Trackr JSON v1（仅修改项 / 全量）或 MTB 兼容格式，
 *   提供「复制 JSON」与「保存 / 分享 .json 文件」。
 */
@Composable
fun ThemeJsonIoScreen(
    state: ThemeJsonIoUiState,
    canPickFile: Boolean,
    canExportFile: Boolean,
    onEvent: (ThemeJsonIoEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = TrackrTheme.dimens
    val scheme = MaterialTheme.colorScheme

    val availableMethods = remember(state.urlFetchSupported, canPickFile) {
        buildList {
            if (state.urlFetchSupported) add(ThemeImportMethod.Url)
            if (canPickFile) add(ThemeImportMethod.File)
            add(ThemeImportMethod.Paste)
        }
    }
    var importMethod by rememberSaveable(state.urlFetchSupported, canPickFile) {
        mutableStateOf(
            when {
                canPickFile -> ThemeImportMethod.File
                state.urlFetchSupported -> ThemeImportMethod.Url
                else -> ThemeImportMethod.Paste
            }
        )
    }
    if (importMethod !in availableMethods) {
        importMethod = availableMethods.first()
    }

    // 供导出使用的浅/深基准色表
    val baseLightScheme = rememberThemeColorScheme(state.themeColors, dark = false)
    val baseDarkScheme = rememberThemeColorScheme(state.themeColors, dark = true)
    val baseLightMap = remember(baseLightScheme) { baseLightScheme.toTokenMap() }
    val baseDarkMap = remember(baseDarkScheme) { baseDarkScheme.toTokenMap() }
    val baseTrackrLightMap = remember { defaultTrackrColors(dark = false).toTokenMap() }
    val baseTrackrDarkMap = remember { defaultTrackrColors(dark = true).toTokenMap() }

    val exportTheme = state.exportTheme
    val exportedJson = remember(
        exportTheme,
        state.exportFormat,
        state.exportFullTokens,
        baseLightMap,
        baseDarkMap,
    ) {
        val target = exportTheme ?: SavedColorTheme(id = "default", name = "Trackr 默认配色")
        when (state.exportFormat) {
            ThemeExportFormat.TrackrV1 -> CustomColorThemeCodec.exportTrackrJson(
                theme = target,
                baseLight = baseLightMap,
                baseDark = baseDarkMap,
                baseTrackrLight = baseTrackrLightMap,
                baseTrackrDark = baseTrackrDarkMap,
                fullExport = state.exportFullTokens || exportTheme == null,
            )
            ThemeExportFormat.MaterialThemeBuilder -> CustomColorThemeCodec.exportMtbJson(
                theme = target,
                baseLight = baseLightMap,
                baseDark = baseDarkMap,
            )
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = scheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            MeMessageHost(state.userMessages) { onEvent(ThemeJsonIoEvent.MessageShown(it)) }
        },
        topBar = {
            TopAppBar(
                title = { Text("主题 JSON 导入 / 导出", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { onEvent(ThemeJsonIoEvent.Back) }) {
                        Icon(vectorResource(DsRes.drawable.ic_back), stringResource(DsRes.string.action_back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = scheme.background),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
        ) {
            PrimaryTabRow(selectedTabIndex = state.tab.ordinal) {
                Tab(
                    selected = state.tab == ThemeIoTab.Import,
                    onClick = { onEvent(ThemeJsonIoEvent.SelectTab(ThemeIoTab.Import)) },
                    modifier = Modifier.testTag("theme_io_tab_import"),
                    text = { Text("导入新配色") },
                )
                Tab(
                    selected = state.tab == ThemeIoTab.Export,
                    onClick = { onEvent(ThemeJsonIoEvent.SelectTab(ThemeIoTab.Export)) },
                    modifier = Modifier.testTag("theme_io_tab_export"),
                    text = { Text("导出主题 JSON") },
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("theme_io_content"),
                contentPadding = PaddingValues(dimens.cardPadding),
                verticalArrangement = Arrangement.spacedBy(dimens.spaceM),
            ) {
                if (state.tab == ThemeIoTab.Import) {
                    item("import_methods") {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            availableMethods.forEachIndexed { index, method ->
                                val label = when (method) {
                                    ThemeImportMethod.Url -> "链接 URL"
                                    ThemeImportMethod.File -> "本地文件"
                                    ThemeImportMethod.Paste -> "粘贴 JSON"
                                }
                                SegmentedButton(
                                    selected = importMethod == method,
                                    onClick = { importMethod = method },
                                    shape = SegmentedButtonDefaults.itemShape(index, availableMethods.size),
                                    modifier = Modifier.testTag("theme_import_method_${method.name}"),
                                ) { Text(label) }
                            }
                        }
                    }

                    when (importMethod) {
                        ThemeImportMethod.Url -> item("import_url") {
                            TrackrSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceS)) {
                                    Text("从 HTTPS 链接拉取主题 JSON", style = MaterialTheme.typography.titleSmall)
                                    OutlinedTextField(
                                        value = state.urlInput,
                                        onValueChange = { onEvent(ThemeJsonIoEvent.EditUrl(it)) },
                                        label = { Text("主题 JSON 链接") },
                                        singleLine = true,
                                        isError = state.urlError != null,
                                        modifier = Modifier.fillMaxWidth().testTag("theme_import_url_input"),
                                    )
                                    if (state.urlError != null) {
                                        Text(
                                            text = state.urlError,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.error,
                                        )
                                    }
                                    Button(
                                        onClick = { onEvent(ThemeJsonIoEvent.FetchUrl) },
                                        enabled = state.canFetchUrl,
                                        modifier = Modifier.fillMaxWidth().testTag("theme_import_fetch_url"),
                                    ) {
                                        if (state.fetchingUrl) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = scheme.onPrimary,
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text("正在拉取…")
                                        } else {
                                            Text("拉取并校验")
                                        }
                                    }
                                }
                            }
                        }

                        ThemeImportMethod.File -> item("import_file") {
                            TrackrSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(dimens.spaceS),
                                ) {
                                    Text("选择本地 .json 主题文件", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "支持 Google Material Theme Builder 导出的 material-theme.json，以及 Trackr 导出的主题 JSON。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                    if (state.fileName != null) {
                                        Text(
                                            text = "已选择：${state.fileName}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = scheme.primary,
                                        )
                                    }
                                    if (state.fileError != null) {
                                        Text(
                                            text = state.fileError,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.error,
                                        )
                                    }
                                    Button(
                                        onClick = { onEvent(ThemeJsonIoEvent.PickFile) },
                                        modifier = Modifier.testTag("theme_import_pick_file"),
                                    ) {
                                        Text("选择 .json 文件")
                                    }
                                }
                            }
                        }

                        ThemeImportMethod.Paste -> item("import_paste") {
                            Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceS)) {
                                Text(
                                    text = "粘贴 Trackr 主题 JSON 或 Material Theme Builder JSON：",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                                OutlinedTextField(
                                    value = state.importJson,
                                    onValueChange = { onEvent(ThemeJsonIoEvent.EditImportJson(it)) },
                                    label = { Text("JSON 内容") },
                                    minLines = 6,
                                    maxLines = 12,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    modifier = Modifier.fillMaxWidth().testTag("theme_import_json_input"),
                                )
                            }
                        }
                    }

                    // 校验与预览区
                    when (val parsed = state.parsedImport) {
                        is ThemeJsonImportResult.Error -> item("import_error") {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = scheme.errorContainer,
                                contentColor = scheme.onErrorContainer,
                                modifier = Modifier.fillMaxWidth().testTag("theme_import_error"),
                            ) {
                                Text(
                                    text = parsed.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(dimens.spaceM),
                                )
                            }
                        }

                        is ThemeJsonImportResult.Success -> item("import_success") {
                            Surface(
                                shape = MaterialTheme.shapes.large,
                                color = scheme.surfaceContainerLow,
                                border = BorderStroke(1.5.dp, TrackrTheme.colors.go),
                                modifier = Modifier.fillMaxWidth().testTag("theme_import_preview"),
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
                                        Text(
                                            text = "识别为：${parsed.formatLabel}",
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TrackrTheme.colors.go,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                        Text(
                                            text = "共 ${parsed.totalCount} 项",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = scheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = buildString {
                                            append("浅色 ${parsed.light.size + parsed.trackrLight.size} 项 · 深色 ${parsed.dark.size + parsed.trackrDark.size} 项")
                                            if (parsed.hasTrackrTokens) append(" · 含公交语义色")
                                            if (parsed.ignoredInvalidCount > 0) append("（已忽略 ${parsed.ignoredInvalidCount} 项无效色值）")
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )

                                    val previewColors = remember(parsed) {
                                        val picks = (parsed.light.values + parsed.dark.values + parsed.trackrLight.values)
                                            .distinct()
                                            .take(8)
                                        picks.map(::rgbIntToColor)
                                    }
                                    if (previewColors.isNotEmpty()) {
                                        ThemeSwatchStrip(swatches = previewColors)
                                    }

                                    OutlinedTextField(
                                        value = state.customNameOverride,
                                        onValueChange = { onEvent(ThemeJsonIoEvent.EditImportName(it)) },
                                        label = { Text("保存后的配色名称") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("theme_import_name"),
                                    )

                                    Button(
                                        onClick = { onEvent(ThemeJsonIoEvent.SaveImportedTheme) },
                                        enabled = state.canImportSave,
                                        modifier = Modifier.fillMaxWidth().testTag("theme_import_save"),
                                    ) {
                                        Text("存入配色库并立即启用")
                                    }
                                }
                            }
                        }

                        null -> Unit
                    }
                } else {
                    // ==================== 导出 Tab ====================
                    if (state.library.themes.isNotEmpty()) {
                        item("export_theme_picker") {
                            TrackrSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceS)) {
                                    Text("选择要导出的配色", style = MaterialTheme.typography.titleSmall)
                                    state.library.themes.forEach { t ->
                                        val selected = t.id == exportTheme?.id
                                        OutlinedCard(
                                            onClick = { onEvent(ThemeJsonIoEvent.SelectExportTheme(t.id)) },
                                            border = BorderStroke(
                                                if (selected) 2.dp else 1.dp,
                                                if (selected) scheme.primary else scheme.outlineVariant,
                                            ),
                                            modifier = Modifier.fillMaxWidth(),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(dimens.spaceM),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(t.name, style = MaterialTheme.typography.bodyMedium, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal)
                                                Text(
                                                    text = "浅 ${t.lightCount} / 深 ${t.darkCount}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = scheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item("export_options") {
                        TrackrSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceM)) {
                                Text("导出格式", style = MaterialTheme.typography.titleSmall)
                                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                    SegmentedButton(
                                        selected = state.exportFormat == ThemeExportFormat.TrackrV1,
                                        onClick = { onEvent(ThemeJsonIoEvent.SelectExportFormat(ThemeExportFormat.TrackrV1)) },
                                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                                        modifier = Modifier.testTag("export_format_trackr"),
                                    ) { Text("Trackr JSON") }
                                    SegmentedButton(
                                        selected = state.exportFormat == ThemeExportFormat.MaterialThemeBuilder,
                                        onClick = { onEvent(ThemeJsonIoEvent.SelectExportFormat(ThemeExportFormat.MaterialThemeBuilder)) },
                                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                                        modifier = Modifier.testTag("export_format_mtb"),
                                    ) { Text("MTB 兼容格式") }
                                }

                                if (state.exportFormat == ThemeExportFormat.TrackrV1 && exportTheme != null) {
                                    HorizontalDivider(color = scheme.outlineVariant)
                                    Text("导出范围", style = MaterialTheme.typography.titleSmall)
                                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                        SegmentedButton(
                                            selected = !state.exportFullTokens,
                                            onClick = { onEvent(ThemeJsonIoEvent.SetExportFullTokens(false)) },
                                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                                        ) { Text("仅导出修改项") }
                                        SegmentedButton(
                                            selected = state.exportFullTokens,
                                            onClick = { onEvent(ThemeJsonIoEvent.SetExportFullTokens(true)) },
                                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                                        ) { Text("全量 Token") }
                                    }
                                }
                            }
                        }
                    }

                    item("export_preview") {
                        Surface(
                            shape = MaterialTheme.shapes.large,
                            color = scheme.surface,
                            border = BorderStroke(1.dp, scheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp)
                                    .verticalScroll(rememberScrollState())
                                    .horizontalScroll(rememberScrollState())
                                    .padding(dimens.spaceM),
                            ) {
                                Text(
                                    text = exportedJson,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = scheme.onSurface,
                                )
                            }
                        }
                    }

                    item("export_actions") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(dimens.spaceS),
                        ) {
                            Button(
                                onClick = { onEvent(ThemeJsonIoEvent.CopyJson(exportedJson)) },
                                modifier = Modifier.weight(1f).testTag("theme_export_copy"),
                            ) {
                                Text("复制 JSON")
                            }
                            if (canExportFile) {
                                FilledTonalButton(
                                    onClick = {
                                        val suggested = (exportTheme?.name ?: "trackr-theme") + ".json"
                                        onEvent(ThemeJsonIoEvent.SaveJsonFile(suggested, exportedJson))
                                    },
                                    modifier = Modifier.weight(1f).testTag("theme_export_save_file"),
                                ) {
                                    Text("保存 / 分享文件")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
