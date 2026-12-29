@file:OptIn(ExperimentalMaterial3Api::class)

package com.trackr.ui.screens.me

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.trackr.core.data.backup.BackupParseResult
import com.trackr.core.data.backup.BackupRestoreMode
import com.trackr.core.data.backup.BackupRestorePreview
import com.trackr.core.data.backup.BackupSummary
import com.trackr.core.designsystem.component.TrackrSurfaceCard
import com.trackr.core.designsystem.resources.Res as DsRes
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.action_cancel
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.feature.me.resources.Res as MeRes
import com.trackr.feature.me.resources.me_backup_title
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

private enum class BackupImportMethod { File, Paste }

/**
 * 数据备份与恢复页：
 * - 「导出备份」：勾选数据源、收藏与分组、定时提醒、偏好与主题，导出 `.json` 文件或复制 JSON。
 * - 「恢复备份」：从本地 `.json` 文件或粘贴 JSON 导入，预览备份内容与域名后选择覆盖或合并恢复。
 */
@Composable
fun BackupScreen(
    state: BackupUiState,
    canPickFile: Boolean,
    canExportFile: Boolean,
    onEvent: (BackupEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = TrackrTheme.dimens
    val scheme = MaterialTheme.colorScheme
    var importMethod by rememberSaveable(canPickFile) {
        mutableStateOf(if (canPickFile) BackupImportMethod.File else BackupImportMethod.Paste)
    }
    if (!canPickFile && importMethod == BackupImportMethod.File) {
        importMethod = BackupImportMethod.Paste
    }
    var showReplaceConfirm by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = scheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            MeMessageHost(state.userMessages) { onEvent(BackupEvent.MessageShown(it)) }
        },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(MeRes.string.me_backup_title), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { onEvent(BackupEvent.Back) }) {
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
                    selected = state.tab == BackupTab.Export,
                    onClick = { onEvent(BackupEvent.SelectTab(BackupTab.Export)) },
                    modifier = Modifier.testTag("backup_tab_export"),
                    text = { Text("导出备份") },
                )
                Tab(
                    selected = state.tab == BackupTab.Restore,
                    onClick = { onEvent(BackupEvent.SelectTab(BackupTab.Restore)) },
                    modifier = Modifier.testTag("backup_tab_restore"),
                    text = { Text("恢复备份") },
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize().testTag("backup_content"),
                contentPadding = PaddingValues(dimens.cardPadding),
                verticalArrangement = Arrangement.spacedBy(dimens.spaceM),
            ) {
                if (state.tab == BackupTab.Export) {
                    item("export_options") {
                        ExportOptionsCard(
                            summary = state.localSummary,
                            options = state.exportOptions,
                            showRouteReminderWarning = state.showRouteReminderExportWarning,
                            onEvent = onEvent,
                        )
                    }

                    item("export_notice") {
                        Text(
                            text = buildString {
                                append("高德 Key 绑定应用签名，不包含在备份中，换机后请单独配置。")
                                if (state.exportOptions.includeDataSource && state.exportOptions.includeTokens && state.localSummary.hasTokens) {
                                    append("当前备份包含数据源访问令牌，请妥善保管文件。")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }

                    item("export_actions") {
                        Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceS)) {
                            if (canExportFile) {
                                Button(
                                    onClick = { onEvent(BackupEvent.ExportToFile) },
                                    enabled = state.canExport,
                                    modifier = Modifier.fillMaxWidth().testTag("backup_export_file"),
                                ) {
                                    Text("保存 / 分享备份文件")
                                }
                            }
                            FilledTonalButton(
                                onClick = { onEvent(BackupEvent.CopyExportJson) },
                                enabled = state.canExport,
                                modifier = Modifier.fillMaxWidth().testTag("backup_export_copy"),
                            ) {
                                Text("复制备份 JSON")
                            }
                        }
                    }
                } else {
                    if (canPickFile) {
                        item("import_methods") {
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                SegmentedButton(
                                    selected = importMethod == BackupImportMethod.File,
                                    onClick = { importMethod = BackupImportMethod.File },
                                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                                    modifier = Modifier.testTag("backup_import_method_file"),
                                ) { Text("本地文件") }
                                SegmentedButton(
                                    selected = importMethod == BackupImportMethod.Paste,
                                    onClick = { importMethod = BackupImportMethod.Paste },
                                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                                    modifier = Modifier.testTag("backup_import_method_paste"),
                                ) { Text("粘贴 JSON") }
                            }
                        }
                    }

                    when (importMethod) {
                        BackupImportMethod.File -> item("import_file") {
                            TrackrSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(dimens.spaceS),
                                ) {
                                    Text("选择 Trackr 备份文件（.json）", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "支持由本应用导出的全量备份文件，导入前可预览内容并选择覆盖或合并。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                    )
                                    if (state.importFileName != null) {
                                        Text(
                                            text = "已选择：${state.importFileName}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = scheme.primary,
                                        )
                                    }
                                    if (state.importFileError != null) {
                                        Text(
                                            text = state.importFileError,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = scheme.error,
                                        )
                                    }
                                    Button(
                                        onClick = { onEvent(BackupEvent.PickFile) },
                                        modifier = Modifier.testTag("backup_pick_file"),
                                    ) {
                                        Text("选择备份文件")
                                    }
                                }
                            }
                        }

                        BackupImportMethod.Paste -> item("import_paste") {
                            Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceS)) {
                                Text(
                                    text = "粘贴 Trackr 导出的备份 JSON：",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                )
                                OutlinedTextField(
                                    value = state.importJson,
                                    onValueChange = { onEvent(BackupEvent.EditImportJson(it)) },
                                    label = { Text("备份 JSON 内容") },
                                    minLines = 6,
                                    maxLines = 12,
                                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    modifier = Modifier.fillMaxWidth().testTag("backup_import_json_input"),
                                )
                            }
                        }
                    }

                    when (val parsed = state.parsedBackup) {
                        is BackupParseResult.Error -> item("import_error") {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = scheme.errorContainer,
                                contentColor = scheme.onErrorContainer,
                                modifier = Modifier.fillMaxWidth().testTag("backup_import_error"),
                            ) {
                                Text(
                                    text = parsed.message,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(dimens.spaceM),
                                )
                            }
                        }

                        is BackupParseResult.Success -> item("import_preview") {
                            RestorePreviewCard(
                                summary = parsed.summary,
                                state = state,
                                onEvent = onEvent,
                                onRequestRestore = {
                                    if (!state.canRestore) return@RestorePreviewCard
                                    if (state.restoreOptions.mode == BackupRestoreMode.Replace) {
                                        showReplaceConfirm = true
                                    } else {
                                        onEvent(BackupEvent.ConfirmRestore)
                                    }
                                },
                            )
                        }

                        null -> Unit
                    }
                }
            }
        }
    }

    if (showReplaceConfirm && !state.canRestore) {
        showReplaceConfirm = false
    }

    if (showReplaceConfirm) {
        val preview = state.restorePreview
        AlertDialog(
            onDismissRequest = { showReplaceConfirm = false },
            title = { Text("确认覆盖当前数据？") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceS)) {
                    Text("已勾选的项目将用备份文件中的数据替换本机现有内容，未勾选的项目不受影响。")
                    if (preview != null && preview.hasCollectionPreview) {
                        Text(
                            text = formatPreviewCountsLine(preview),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = if (preview.removedCount > 0) scheme.error else scheme.onSurface,
                            modifier = Modifier.testTag("backup_confirm_replace_preview"),
                        )
                        if (preview.skippedOrphanedRemindersCount > 0) {
                            Text(
                                text = "将忽略 ${preview.skippedOrphanedRemindersCount} 条失效路线提醒（对应路线在恢复后不存在）。",
                                style = MaterialTheme.typography.bodySmall,
                                color = TrackrTheme.colors.warn,
                                modifier = Modifier.testTag("backup_confirm_replace_orphaned"),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showReplaceConfirm = false
                        onEvent(BackupEvent.ConfirmRestore)
                    },
                    enabled = state.canRestore,
                    modifier = Modifier.testTag("backup_confirm_replace"),
                ) { Text("确认覆盖") }
            },
            dismissButton = {
                TextButton(onClick = { showReplaceConfirm = false }) {
                    Text(stringResource(DsRes.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun ExportOptionsCard(
    summary: LocalDataSnapshotSummary,
    options: com.trackr.core.data.backup.BackupExportOptions,
    showRouteReminderWarning: Boolean,
    onEvent: (BackupEvent) -> Unit,
) {
    val dimens = TrackrTheme.dimens
    val scheme = MaterialTheme.colorScheme
    TrackrSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = "选择要备份的内容",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            BackupCheckRow(
                title = "数据源与规则",
                subtitle = buildString {
                    if (summary.activeSourceLabel != null) {
                        append("当前：${summary.activeSourceLabel}")
                        if (summary.savedRulesCount > 0) append(" · 共 ${summary.savedRulesCount} 份规则")
                    } else if (summary.savedRulesCount > 0) {
                        append("已保存 ${summary.savedRulesCount} 份本地规则")
                    } else {
                        append("当前未配置数据源")
                    }
                },
                checked = options.includeDataSource,
                onCheckedChange = { onEvent(BackupEvent.SetExportDataSource(it)) },
                modifier = Modifier.testTag("export_opt_source"),
            )
            if (options.includeDataSource) {
                BackupCheckRow(
                    title = "包含数据源令牌（Token）",
                    subtitle = if (summary.hasTokens) "换机后无需重填令牌，请勿公开分享文件" else "当前数据源未填写令牌",
                    checked = options.includeTokens,
                    onCheckedChange = { onEvent(BackupEvent.SetExportTokens(it)) },
                    modifier = Modifier.padding(start = 24.dp).testTag("export_opt_tokens"),
                )
            }
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            BackupCheckRow(
                title = "收藏与分组",
                subtitle = "${summary.groupsCount} 个分组 · ${summary.stopsCount} 条线路 · ${summary.stationsCount} 个站点 · ${summary.routesCount} 条路线",
                checked = options.includeFavorites,
                onCheckedChange = { onEvent(BackupEvent.SetExportFavorites(it)) },
                modifier = Modifier.testTag("export_opt_favorites"),
            )
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            BackupCheckRow(
                title = "定时提醒",
                subtitle = when {
                    summary.remindersCount == 0 -> "暂无定时提醒"
                    summary.routeRemindersCount > 0 ->
                        "共 ${summary.remindersCount} 个定时提醒（含 ${summary.routeRemindersCount} 条路线提醒）"
                    else -> "共 ${summary.remindersCount} 个定时提醒"
                },
                checked = options.includeReminders,
                onCheckedChange = { onEvent(BackupEvent.SetExportReminders(it)) },
                modifier = Modifier.testTag("export_opt_reminders"),
            )
            if (showRouteReminderWarning) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = TrackrTheme.colors.warnContainer,
                    contentColor = TrackrTheme.colors.warn,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .testTag("export_route_reminder_warning"),
                ) {
                    Text(
                        text = "当前有 ${summary.routeRemindersCount} 条路线定时提醒依赖对应的收藏路线。未同时备份「收藏与分组」时，恢复到不含这些路线的设备将被拦截或跳过。",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = dimens.spaceM, vertical = dimens.spaceS),
                    )
                }
            }
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.5f))
            BackupCheckRow(
                title = "城市与偏好设置",
                subtitle = buildString {
                    if (summary.cityName != null) append("当前城市：${summary.cityName} · ")
                    append("主题配色、走向条与提醒偏好")
                },
                checked = options.includePreferences,
                onCheckedChange = { onEvent(BackupEvent.SetExportPreferences(it)) },
                modifier = Modifier.testTag("export_opt_preferences"),
            )
        }
    }
}

@Composable
private fun RestorePreviewCard(
    summary: BackupSummary,
    state: BackupUiState,
    onEvent: (BackupEvent) -> Unit,
    onRequestRestore: () -> Unit,
) {
    val dimens = TrackrTheme.dimens
    val scheme = MaterialTheme.colorScheme
    val opts = state.restoreOptions

    Surface(
        shape = MaterialTheme.shapes.large,
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.5.dp, TrackrTheme.colors.go),
        modifier = Modifier.fillMaxWidth().testTag("backup_import_preview"),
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
                    text = "已识别 Trackr 备份",
                    style = MaterialTheme.typography.titleSmall,
                    color = TrackrTheme.colors.go,
                    fontWeight = FontWeight.SemiBold,
                )
                if (!summary.appVersion.isNullOrBlank()) {
                    Text(
                        text = "来自 v${summary.appVersion}",
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (summary.hasDataSource) {
                    BackupCheckRow(
                        title = "数据源与规则",
                        subtitle = buildString {
                            summary.activeSourceLabel?.let { append("当前：$it") }
                            if (summary.savedRulesCount > 0) {
                                if (isNotEmpty()) append(" · ")
                                append("共 ${summary.savedRulesCount} 份规则")
                            }
                            if (summary.hasTokens) append("（含令牌）")
                        },
                        checked = opts.restoreDataSource,
                        onCheckedChange = { onEvent(BackupEvent.SetRestoreDataSource(it)) },
                        modifier = Modifier.testTag("restore_opt_source"),
                    )
                    if (opts.restoreDataSource && summary.sourceHosts.isNotEmpty()) {
                        Text(
                            text = "访问域名：${summary.sourceHosts.joinToString("、")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 36.dp, bottom = 4.dp),
                        )
                    }
                }
                if (summary.hasFavorites) {
                    BackupCheckRow(
                        title = "收藏与分组",
                        subtitle = "${summary.groupsCount} 个分组 · ${summary.stopsCount} 条线路 · ${summary.stationsCount} 个站点 · ${summary.routesCount} 条路线",
                        checked = opts.restoreFavorites,
                        onCheckedChange = { onEvent(BackupEvent.SetRestoreFavorites(it)) },
                        modifier = Modifier.testTag("restore_opt_favorites"),
                    )
                }
                if (summary.hasReminders) {
                    BackupCheckRow(
                        title = "定时提醒",
                        subtitle = "共 ${summary.remindersCount} 个定时提醒",
                        checked = opts.restoreReminders,
                        onCheckedChange = { onEvent(BackupEvent.SetRestoreReminders(it)) },
                        modifier = Modifier.testTag("restore_opt_reminders"),
                    )
                }
                if (summary.hasPreferences) {
                    BackupCheckRow(
                        title = "城市与偏好设置",
                        subtitle = buildString {
                            summary.selectedCityName?.let { append("城市：$it · ") }
                            append("主题配色与出行偏好")
                        },
                        checked = opts.restorePreferences,
                        onCheckedChange = { onEvent(BackupEvent.SetRestorePreferences(it)) },
                        modifier = Modifier.testTag("restore_opt_preferences"),
                    )
                }
            }

            HorizontalDivider(color = scheme.outlineVariant)

            Column(verticalArrangement = Arrangement.spacedBy(dimens.spaceS)) {
                Text("恢复方式", style = MaterialTheme.typography.titleSmall)
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = opts.mode == BackupRestoreMode.Replace,
                        onClick = { onEvent(BackupEvent.SetRestoreMode(BackupRestoreMode.Replace)) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        modifier = Modifier.testTag("restore_mode_replace"),
                    ) { Text("覆盖当前数据") }
                    SegmentedButton(
                        selected = opts.mode == BackupRestoreMode.Merge,
                        onClick = { onEvent(BackupEvent.SetRestoreMode(BackupRestoreMode.Merge)) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        modifier = Modifier.testTag("restore_mode_merge"),
                    ) { Text("合并到现有数据") }
                }
                Text(
                    text = if (opts.mode == BackupRestoreMode.Replace) {
                        "替换已勾选项目的现有内容，适合换机还原。"
                    } else {
                        "保留本机已有收藏、分组、规则与提醒，按 ID 补入备份中的新增项。"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }

            val preview = state.restorePreview
            if (preview != null) {
                val blockingError = preview.blockingError
                if (blockingError != null) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = scheme.errorContainer,
                        contentColor = scheme.onErrorContainer,
                        modifier = Modifier.fillMaxWidth().testTag("backup_restore_blocking_error"),
                    ) {
                        Text(
                            text = blockingError,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(dimens.spaceM),
                        )
                    }
                } else if (preview.hasCollectionPreview) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = scheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth().testTag("backup_restore_preview_counts"),
                    ) {
                        Column(
                            modifier = Modifier.padding(dimens.spaceM),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "恢复预览",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = scheme.onSurface,
                            )
                            Text(
                                text = formatPreviewCountsLine(preview),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (preview.removedCount > 0) scheme.error else scheme.onSurfaceVariant,
                            )
                            if (preview.skippedOrphanedRemindersCount > 0) {
                                Text(
                                    text = "将忽略 ${preview.skippedOrphanedRemindersCount} 条失效路线提醒（对应路线在恢复后不存在）",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TrackrTheme.colors.warn,
                                    modifier = Modifier.testTag("backup_restore_preview_orphaned"),
                                )
                            }
                        }
                    }
                }
            }

            Button(
                onClick = onRequestRestore,
                enabled = state.canRestore,
                modifier = Modifier.fillMaxWidth().testTag("backup_restore_submit"),
            ) {
                if (state.restoring) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = scheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("正在恢复…")
                } else {
                    Text(if (opts.mode == BackupRestoreMode.Replace) "覆盖恢复所选数据" else "合并恢复所选数据")
                }
            }
        }
    }
}

@Composable
private fun BackupCheckRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .heightIn(min = 48.dp)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun formatPreviewCountsLine(preview: BackupRestorePreview): String =
    "预计新增 ${preview.addedCount} 项 · 覆盖 ${preview.overwrittenCount} 项 · 跳过 ${preview.skippedCount} 项 · 删除 ${preview.removedCount} 项"
