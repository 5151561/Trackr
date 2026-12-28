package com.trackr.feature.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalClipboard
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.trackr.core.navigation.ScreenKey
import com.trackr.core.navigation.TrackrNavigator
import com.trackr.ui.platform.plainTextClipEntry
import com.trackr.ui.screens.me.ColorTokenEditorScreen
import com.trackr.ui.screens.me.CustomColorThemesEvent
import com.trackr.ui.screens.me.CustomColorThemesScreen
import com.trackr.ui.screens.me.CustomColorThemesViewModel
import com.trackr.ui.screens.me.JsonFileExportResult
import com.trackr.ui.screens.me.JsonFilePickResult
import com.trackr.ui.screens.me.ThemeComponentsScreen
import com.trackr.ui.screens.me.ThemeJsonIoEvent
import com.trackr.ui.screens.me.ThemeJsonIoScreen
import com.trackr.ui.screens.me.ThemeJsonIoViewModel
import com.trackr.ui.screens.me.ThemeSettingsEvent
import com.trackr.ui.screens.me.ThemeSettingsScreen
import com.trackr.ui.screens.me.ThemeSettingsViewModel
import com.trackr.ui.screens.me.rememberJsonFileExporter
import com.trackr.ui.screens.me.rememberJsonFilePicker
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** 主题设置、组件样式、自定义配色库、Token 编辑器与 JSON 导入导出的导航 entry。 */
fun EntryProviderScope<NavKey>.themeEntries(navigator: TrackrNavigator) {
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
