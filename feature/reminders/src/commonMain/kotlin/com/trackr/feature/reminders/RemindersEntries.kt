package com.trackr.feature.reminders

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import com.trackr.core.navigation.ScreenKey
import com.trackr.core.navigation.TrackrNavigator
import com.trackr.ui.screens.me.ReminderEditEvent
import com.trackr.ui.screens.me.ReminderEditScreen
import com.trackr.ui.screens.me.ReminderEditViewModel
import com.trackr.ui.screens.me.RemindersEvent
import com.trackr.ui.screens.me.RemindersScreen
import com.trackr.ui.screens.me.RemindersViewModel
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** 「定时」页签的导航 entry：定时提醒列表与编辑。 */
fun EntryProviderScope<NavKey>.remindersEntries(navigator: TrackrNavigator) {
    entry<ScreenKey.Reminders> {
        RemindersRoute(viewModel = koinViewModel(), navigator = navigator)
    }

    entry<ScreenKey.ReminderEdit> { key ->
        val viewModel: ReminderEditViewModel = koinViewModel(key = "reminder_edit_${key.reminderId}") {
            parametersOf(key)
        }
        ReminderEditRoute(viewModel = viewModel, navigator = navigator)
    }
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
