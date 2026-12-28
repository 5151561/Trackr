package com.trackr.feature.me

import com.trackr.ui.screens.me.ThemeComponentsScreen
import com.trackr.ui.screens.me.ColorTokenEditorScreen
import com.trackr.ui.screens.me.CustomColorThemesEvent
import com.trackr.ui.screens.me.CustomColorThemesScreen
import com.trackr.ui.screens.me.CustomColorThemesViewModel
import com.trackr.ui.screens.me.ThemeJsonIoEvent
import com.trackr.ui.screens.me.ThemeJsonIoScreen
import com.trackr.ui.screens.me.ThemeJsonIoViewModel
import com.trackr.ui.screens.me.ThemeSettingsScreen
import com.trackr.ui.screens.me.ThemeSettingsEvent
import com.trackr.ui.screens.me.ThemeSettingsViewModel
import com.trackr.ui.screens.me.JsonFileExportResult
import com.trackr.ui.screens.me.rememberJsonFileExporter
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import com.trackr.ui.platform.plainTextClipEntry
import kotlinx.coroutines.launch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.trackr.core.navigation.TrackrNavigator
import com.trackr.core.navigation.ScreenKey
import com.trackr.core.data.backup.TrackrBackupCodec
import com.trackr.ui.screens.me.BackupEvent
import com.trackr.ui.screens.me.BackupScreen
import com.trackr.ui.screens.me.BackupViewModel
import com.trackr.ui.screens.me.AboutEvent
import com.trackr.ui.screens.me.AboutScreen
import com.trackr.ui.screens.me.AboutViewModel
import com.trackr.ui.screens.me.AmapKeyEvent
import com.trackr.ui.screens.me.AmapKeyScreen
import com.trackr.ui.screens.me.AmapKeyViewModel
import com.trackr.ui.screens.me.DataSourceDetailScreen
import com.trackr.ui.screens.me.DataSourceEvent
import com.trackr.ui.screens.me.DataSourceScreen
import com.trackr.ui.screens.me.DataSourceViewModel
import com.trackr.ui.screens.me.JsonFilePickResult
import com.trackr.ui.screens.me.RuleImportEvent
import com.trackr.ui.screens.me.RuleImportScreen
import com.trackr.ui.screens.me.RuleImportViewModel
import com.trackr.ui.screens.me.rememberJsonFilePicker
import com.trackr.ui.screens.me.MeEvent
import com.trackr.ui.screens.me.MeScreen
import com.trackr.ui.screens.me.MeViewModel
import com.trackr.ui.screens.me.rememberBackgroundLocationRequester
import com.trackr.ui.screens.me.ReminderEditEvent
import com.trackr.ui.screens.me.ReminderEditScreen
import com.trackr.ui.screens.me.ReminderEditViewModel
import com.trackr.ui.screens.me.RemindersEvent
import com.trackr.ui.screens.me.RemindersScreen
import com.trackr.ui.screens.me.RemindersViewModel
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * 「我的」与「定时」页签的导航 entry（页面都在 commonMain，Android 和 iOS 同一份）：
 * 我的、定时提醒列表与编辑、高德 Key、数据来源（列表 / 详情 / 导入规则）、主题设置（组件样式 / 自定义配色 / Token 编辑 / JSON 导入导出）、数据备份与恢复、关于。
 */
fun EntryProviderScope<NavKey>.meEntries(navigator: TrackrNavigator) {
    entry<ScreenKey.Reminders> {
        RemindersRoute(viewModel = koinViewModel(), navigator = navigator)
    }

    entry<ScreenKey.More> {
        MeRoute(viewModel = koinViewModel(), navigator = navigator)
    }

    entry<ScreenKey.ReminderEdit> { key ->
        val viewModel: ReminderEditViewModel = koinViewModel(key = "reminder_edit_${key.reminderId}") {
            parametersOf(key)
        }
        ReminderEditRoute(viewModel = viewModel, navigator = navigator)
    }

    entry<ScreenKey.AmapKey> {
        AmapKeyRoute(viewModel = koinViewModel(), navigator = navigator)
    }

    entry<ScreenKey.DataSource> {
        DataSourceRoute(viewModel = koinViewModel(), navigator = navigator)
    }

    entry<ScreenKey.DataSourceImport> {
        RuleImportRoute(viewModel = koinViewModel(), navigator = navigator)
    }
    entry<ScreenKey.DataSourceDetail> { key ->
        DataSourceDetailRoute(
            ruleDigest = key.ruleDigest,
            viewModel = koinViewModel(),
            navigator = navigator
        )
    }

    entry<ScreenKey.ThemeSettings> {
        val viewModel: ThemeSettingsViewModel = koinViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val back = dropUnlessResumed { navigator.popChildPage() }
        val openComponents = dropUnlessResumed { navigator.open(ScreenKey.ThemeComponents) }
        val openLibrary = dropUnlessResumed { navigator.open(ScreenKey.CustomColorThemes) }
        val openImport = dropUnlessResumed { navigator.open(ScreenKey.ThemeJsonIo(initialTab = "import")) }
        ThemeSettingsScreen(state = state, onEvent = { event ->
            when (event) {
                ThemeSettingsEvent.Back -> back()
                ThemeSettingsEvent.OpenComponents -> openComponents()
                ThemeSettingsEvent.OpenCustomColorThemes -> openLibrary()
                ThemeSettingsEvent.OpenImportCustomTheme -> openImport()
                else -> viewModel.onEvent(event)
            }
        })
    }

    entry<ScreenKey.ThemeComponents> {
        val viewModel: ThemeSettingsViewModel = koinViewModel()
        val state by viewModel.uiState.collectAsStateWithLifecycle()
        val back = dropUnlessResumed { navigator.popChildPage() }
        ThemeComponentsScreen(state, onEvent = { event ->
            if (event == ThemeSettingsEvent.Back) back() else viewModel.onEvent(event)
        })
    }

    entry<ScreenKey.CustomColorThemes> {
        CustomColorThemesRoute(viewModel = koinViewModel(), navigator = navigator)
    }

    entry<ScreenKey.ColorTokenEditor> { key ->
        ColorTokenEditorRoute(
            themeId = key.themeId,
            viewModel = koinViewModel(),
            navigator = navigator,
        )
    }

    entry<ScreenKey.ThemeJsonIo> { key ->
        val viewModel: ThemeJsonIoViewModel = koinViewModel(key = "theme_io_${key.initialTab}_${key.themeId}") {
            parametersOf(key)
        }
        ThemeJsonIoRoute(viewModel = viewModel, navigator = navigator)
    }

    entry<ScreenKey.About> {
        AboutRoute(viewModel = koinViewModel(), navigator = navigator)
    }

    entry<ScreenKey.Backup> {
        BackupRoute(viewModel = koinViewModel(), navigator = navigator)
    }
}

@Composable
private fun MeRoute(viewModel: MeViewModel, navigator: TrackrNavigator) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // 从系统设置回来时重查实时活动通知、通知体检与后台定位权限
    LifecycleResumeEffect(viewModel) {
        viewModel.onScreenResumed()
        onPauseOrDispose { }
    }

    val bgLocationRequester = rememberBackgroundLocationRequester { viewModel.onScreenResumed() }

    // 跳转只在 RESUMED 时做（防连点压两层）
    val lifecycleOwner = LocalLifecycleOwner.current
    val whenResumed: (() -> Unit) -> Unit = { block ->
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) block()
    }

    MeScreen(
        state = if (bgLocationRequester == null) state.copy(backgroundLocationGranted = null) else state,
        onEvent = { event ->
            when (event) {
                MeEvent.OpenAmapKey -> whenResumed { navigator.open(ScreenKey.AmapKey) }
                MeEvent.OpenDataSource -> whenResumed { navigator.open(ScreenKey.DataSource) }
                MeEvent.OpenBackup -> whenResumed { navigator.open(ScreenKey.Backup) }
                MeEvent.OpenAbout -> whenResumed { navigator.open(ScreenKey.About) }
                MeEvent.OpenThemeSettings -> whenResumed { navigator.open(ScreenKey.ThemeSettings) }
                MeEvent.RequestBackgroundLocation -> bgLocationRequester?.request()
                else -> viewModel.onEvent(event)
            }
        }
    )
}

@Composable
private fun RemindersRoute(viewModel: RemindersViewModel, navigator: TrackrNavigator) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, viewModel) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            viewModel.runVisibleClock()
        }
    }
    val whenResumed: (() -> Unit) -> Unit = { block ->
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) block()
    }

    RemindersScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                is RemindersEvent.OpenReminder -> whenResumed { navigator.open(ScreenKey.ReminderEdit(event.id)) }
                else -> viewModel.onEvent(event)
            }
        }
    )
}

@Composable
private fun ReminderEditRoute(viewModel: ReminderEditViewModel, navigator: TrackrNavigator) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    // 从系统「闹钟和提醒」设置页回来时重查权限
    LifecycleResumeEffect(viewModel) {
        viewModel.onScreenResumed()
        onPauseOrDispose { }
    }

    val back = dropUnlessResumed { navigator.popChildPage() }
    // 编辑页顶部卡片跳往对应线路详情或路线详情
    val openLine = dropUnlessResumed {
        // 线路、站这几项编辑页不改，用草稿里的就行
        val reminder = state.draft ?: return@dropUnlessResumed
        val routeId = reminder.routeGroupId?.takeIf { it.isNotBlank() }
        if (routeId != null) {
            navigator.open(ScreenKey.RouteDetail(groupId = routeId))
        } else {
            navigator.open(
                ScreenKey.LineDetail(
                    cityId = reminder.cityId,
                    lineId = reminder.lineId,
                    targetOrder = reminder.targetOrder,
                    stopId = reminder.targetStopId,
                    source = reminder.dataSourceType,
                    lineName = reminder.lineName
                )
            )
        }
    }

    // 保存 / 删除完返回上一页（提示通过 MeNotices 在调用页显示）
    LaunchedEffect(state.closed) {
        if (state.closed) navigator.popChildPage()
    }

    ReminderEditScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                ReminderEditEvent.Back -> back()
                ReminderEditEvent.OpenLine -> openLine()
                else -> viewModel.onEvent(event)
            }
        }
    )
}

@Composable
private fun AmapKeyRoute(viewModel: AmapKeyViewModel, navigator: TrackrNavigator) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val back = dropUnlessResumed { navigator.popChildPage() }

    LaunchedEffect(state.closed) {
        if (state.closed) navigator.popChildPage()
    }

    AmapKeyScreen(
        state = state,
        onEvent = { event ->
            if (event == AmapKeyEvent.Back) back() else viewModel.onEvent(event)
        }
    )
}

@Composable
private fun DataSourceRoute(viewModel: DataSourceViewModel, navigator: TrackrNavigator) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val back = dropUnlessResumed { navigator.popChildPage() }
    val addRule = dropUnlessResumed { navigator.open(ScreenKey.DataSourceImport) }

    DataSourceScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                DataSourceEvent.Back -> back()
                DataSourceEvent.AddRule -> addRule()
                is DataSourceEvent.OpenRuleDetail -> navigator.open(ScreenKey.DataSourceDetail(ruleDigest = event.digest))
                DataSourceEvent.OpenProtocolDetail -> navigator.open(ScreenKey.DataSourceDetail(ruleDigest = null))
                else -> viewModel.onEvent(event)
            }
        }
    )
}

@Composable
private fun DataSourceDetailRoute(
    ruleDigest: String?,
    viewModel: DataSourceViewModel,
    navigator: TrackrNavigator
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val back = dropUnlessResumed { navigator.popChildPage() }

    DataSourceDetailScreen(
        ruleDigest = ruleDigest,
        state = state,
        onEvent = { event ->
            when (event) {
                DataSourceEvent.Back -> back()
                is DataSourceEvent.DeleteRule -> {
                    viewModel.onEvent(event)
                    back()
                }
                DataSourceEvent.DeleteProtocol -> {
                    viewModel.onEvent(event)
                    back()
                }
                else -> viewModel.onEvent(event)
            }
        }
    )
}

@Composable
private fun RuleImportRoute(viewModel: RuleImportViewModel, navigator: TrackrNavigator) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val back = dropUnlessResumed { navigator.popChildPage() }
    val filePicker = rememberJsonFilePicker { result ->
        viewModel.onEvent(
            when (result) {
                is JsonFilePickResult.Content -> RuleImportEvent.FileLoaded(result.text, result.displayName)
                is JsonFilePickResult.Error -> RuleImportEvent.FileFailed(result.message)
            }
        )
    }

    // 导入完回「数据源」页（提示在那边显示）
    LaunchedEffect(state.closed) {
        if (state.closed) navigator.popChildPage()
    }

    RuleImportScreen(
        state = state,
        canPickFile = filePicker != null,
        onEvent = { event ->
            when (event) {
                RuleImportEvent.Back -> back()
                RuleImportEvent.PickFile -> filePicker?.invoke()
                else -> viewModel.onEvent(event)
            }
        }
    )
}

@Composable
private fun AboutRoute(viewModel: AboutViewModel, navigator: TrackrNavigator) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val back = dropUnlessResumed { navigator.popChildPage() }

    // 从「安装未知应用」设置页回来：权限给了就接着装已经下好的包，不用重新下载
    LifecycleResumeEffect(viewModel) {
        viewModel.onEvent(AboutEvent.ResumeInstall)
        onPauseOrDispose { }
    }

    AboutScreen(
        state = state,
        onEvent = { event ->
            if (event == AboutEvent.Back) back() else viewModel.onEvent(event)
        }
    )
}

@Composable
private fun CustomColorThemesRoute(
    viewModel: CustomColorThemesViewModel,
    navigator: TrackrNavigator,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val back = dropUnlessResumed { navigator.popChildPage() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val whenResumed: (() -> Unit) -> Unit = { block ->
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) block()
    }

    CustomColorThemesScreen(
        state = state,
        onEvent = { event ->
            when (event) {
                CustomColorThemesEvent.Back -> back()
                is CustomColorThemesEvent.OpenEditor -> whenResumed {
                    navigator.open(ScreenKey.ColorTokenEditor(event.id))
                }
                is CustomColorThemesEvent.OpenExport -> whenResumed {
                    navigator.open(ScreenKey.ThemeJsonIo(initialTab = "export", themeId = event.id))
                }
                CustomColorThemesEvent.OpenImport -> whenResumed {
                    navigator.open(ScreenKey.ThemeJsonIo(initialTab = "import"))
                }
                CustomColorThemesEvent.CreateNew -> whenResumed {
                    val createdId = viewModel.createNewAndReturnId()
                    if (createdId != null) {
                        navigator.open(ScreenKey.ColorTokenEditor(createdId))
                    }
                }
                else -> viewModel.onEvent(event)
            }
        },
    )
}

@Composable
private fun ColorTokenEditorRoute(
    themeId: String,
    viewModel: CustomColorThemesViewModel,
    navigator: TrackrNavigator,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val back = dropUnlessResumed { navigator.popChildPage() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val whenResumed: (() -> Unit) -> Unit = { block ->
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) block()
    }

    ColorTokenEditorScreen(
        themeId = themeId,
        state = state,
        onEvent = { event ->
            when (event) {
                CustomColorThemesEvent.Back -> back()
                is CustomColorThemesEvent.OpenExport -> whenResumed {
                    navigator.open(ScreenKey.ThemeJsonIo(initialTab = "export", themeId = event.id))
                }
                else -> viewModel.onEvent(event)
            }
        },
    )
}

@Composable
private fun ThemeJsonIoRoute(
    viewModel: ThemeJsonIoViewModel,
    navigator: TrackrNavigator,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val back = dropUnlessResumed { navigator.popChildPage() }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    val filePicker = rememberJsonFilePicker { result ->
        viewModel.onEvent(
            when (result) {
                is JsonFilePickResult.Content -> ThemeJsonIoEvent.FileLoaded(result.text, result.displayName)
                is JsonFilePickResult.Error -> ThemeJsonIoEvent.FileFailed(result.message)
            }
        )
    }
    val fileExporter = rememberJsonFileExporter { result ->
        viewModel.onEvent(
            when (result) {
                is JsonFileExportResult.Saved -> ThemeJsonIoEvent.ExportSaved(result.displayName)
                is JsonFileExportResult.Error -> ThemeJsonIoEvent.ExportFailed(result.message)
            }
        )
    }

    LaunchedEffect(state.closed) {
        if (state.closed) navigator.popChildPage()
    }

    ThemeJsonIoScreen(
        state = state,
        canPickFile = filePicker != null,
        canExportFile = fileExporter != null,
        onEvent = { event ->
            when (event) {
                ThemeJsonIoEvent.Back -> back()
                ThemeJsonIoEvent.PickFile -> filePicker?.invoke()
                is ThemeJsonIoEvent.CopyJson -> {
                    scope.launch {
                        clipboard.setClipEntry(plainTextClipEntry(event.json))
                    }
                    viewModel.onEvent(event)
                }
                is ThemeJsonIoEvent.SaveJsonFile -> {
                    fileExporter?.invoke(event.suggestedName, event.json)
                }
                else -> viewModel.onEvent(event)
            }
        },
    )
}

@Composable
private fun BackupRoute(
    viewModel: BackupViewModel,
    navigator: TrackrNavigator,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val back = dropUnlessResumed { navigator.popChildPage() }
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()

    val filePicker = rememberJsonFilePicker(maxBytes = TrackrBackupCodec.MAX_BACKUP_BYTES) { result ->
        viewModel.onEvent(
            when (result) {
                is JsonFilePickResult.Content -> BackupEvent.FileLoaded(result.text, result.displayName)
                is JsonFilePickResult.Error -> BackupEvent.FileFailed(result.message)
            }
        )
    }
    val fileExporter = rememberJsonFileExporter { result ->
        viewModel.onEvent(
            when (result) {
                is JsonFileExportResult.Saved -> BackupEvent.ExportSaved(result.displayName)
                is JsonFileExportResult.Error -> BackupEvent.ExportFailed(result.message)
            }
        )
    }

    BackupScreen(
        state = state,
        canPickFile = filePicker != null,
        canExportFile = fileExporter != null,
        onEvent = { event ->
            when (event) {
                BackupEvent.Back -> back()
                BackupEvent.PickFile -> filePicker?.invoke()
                BackupEvent.ExportToFile -> {
                    val json = viewModel.buildExportJson()
                    fileExporter?.invoke(viewModel.suggestedExportFileName(), json)
                }
                BackupEvent.CopyExportJson -> {
                    val json = viewModel.buildExportJson()
                    scope.launch {
                        clipboard.setClipEntry(plainTextClipEntry(json))
                    }
                    viewModel.onEvent(BackupEvent.ExportCopied)
                }
                else -> viewModel.onEvent(event)
            }
        },
    )
}
