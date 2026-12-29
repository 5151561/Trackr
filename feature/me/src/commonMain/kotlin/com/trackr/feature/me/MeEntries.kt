package com.trackr.feature.me

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.trackr.core.data.backup.TrackrBackupCodec
import com.trackr.core.domain.coroutines.suspendRunCatching
import com.trackr.core.navigation.ScreenKey
import com.trackr.core.navigation.TrackrNavigator
import com.trackr.ui.platform.plainTextClipEntry
import com.trackr.ui.screens.me.AboutEvent
import com.trackr.ui.screens.me.AboutScreen
import com.trackr.ui.screens.me.AboutViewModel
import com.trackr.ui.screens.me.AmapKeyEvent
import com.trackr.ui.screens.me.AmapKeyScreen
import com.trackr.ui.screens.me.AmapKeyViewModel
import com.trackr.ui.screens.me.BackupEvent
import com.trackr.ui.screens.me.BackupScreen
import com.trackr.ui.screens.me.BackupViewModel
import com.trackr.ui.screens.me.JsonFileExportResult
import com.trackr.ui.screens.me.JsonFilePickResult
import com.trackr.ui.screens.me.MeEvent
import com.trackr.ui.screens.me.MeScreen
import com.trackr.ui.screens.me.MeViewModel
import com.trackr.ui.screens.me.rememberBackgroundLocationRequester
import com.trackr.ui.screens.me.rememberJsonFileExporter
import com.trackr.ui.screens.me.rememberJsonFilePicker
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

/** 「我的」页签的导航 entry：我的首页、高德 Key、数据备份与恢复、关于。 */
fun EntryProviderScope<NavKey>.meEntries(navigator: TrackrNavigator) {
    entry<ScreenKey.More> {
        MeRoute(viewModel = koinViewModel(), navigator = navigator)
    }

    entry<ScreenKey.AmapKey> {
        AmapKeyRoute(viewModel = koinViewModel(), navigator = navigator)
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
                BackupEvent.ExportToFile, BackupEvent.CopyExportJson -> scope.launch {
                    suspendRunCatching {
                        val json = viewModel.buildExportJson()
                        if (event == BackupEvent.ExportToFile) {
                            fileExporter?.invoke(viewModel.suggestedExportFileName(), json)
                        } else {
                            clipboard.setClipEntry(plainTextClipEntry(json))
                            viewModel.onEvent(BackupEvent.ExportCopied)
                        }
                    }.onFailure { error ->
                        val message = if (event == BackupEvent.CopyExportJson) "复制失败，请尝试导出文件" else "备份导出失败"
                        viewModel.onEvent(BackupEvent.ExportFailed(error.message ?: message))
                    }
                }
                else -> viewModel.onEvent(event)
            }
        },
    )
}
