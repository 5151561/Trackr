package com.trackr.feature.datasource

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.trackr.core.navigation.ScreenKey
import com.trackr.core.navigation.TrackrNavigator
import com.trackr.core.network.provider.rule.RuleValidator
import com.trackr.ui.screens.me.DataSourceDetailScreen
import com.trackr.ui.screens.me.DataSourceEvent
import com.trackr.ui.screens.me.DataSourceScreen
import com.trackr.ui.screens.me.DataSourceViewModel
import com.trackr.ui.screens.me.JsonFilePickResult
import com.trackr.ui.screens.me.RuleImportEvent
import com.trackr.ui.screens.me.RuleImportScreen
import com.trackr.ui.screens.me.RuleImportViewModel
import com.trackr.ui.screens.me.rememberJsonFilePicker
import org.koin.compose.viewmodel.koinViewModel

/** 数据来源与本地 JSON 规则导入的导航 entry。 */
fun EntryProviderScope<NavKey>.dataSourceEntries(navigator: TrackrNavigator) {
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
    val filePicker = rememberJsonFilePicker(maxBytes = RuleValidator.MAX_RULE_BYTES) { result ->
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
