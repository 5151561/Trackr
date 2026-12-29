@file:OptIn(ExperimentalMaterial3Api::class)

package com.trackr.ui.screens.me

import com.trackr.core.designsystem.component.dashboard.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.TrackrActionBar
import com.trackr.core.designsystem.component.TrackrActionButton
import com.trackr.core.designsystem.component.TrackrSurfaceCard
import com.trackr.core.designsystem.component.TrackrSwitch
import com.trackr.core.designsystem.component.TrackrTopBar
import com.trackr.core.designsystem.component.TrackrTopBarAction
import com.trackr.core.designsystem.component.TrackrTopBarNavigation
import com.trackr.feature.reminders.resources.me_reminder_save_short
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.eta
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.action_cancel
import com.trackr.core.designsystem.resources.action_confirm
import com.trackr.core.designsystem.resources.action_delete
import com.trackr.core.designsystem.resources.action_save
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.resources.ic_delete
import com.trackr.core.designsystem.resources.ic_warning
import com.trackr.core.model.ScheduledReminder
import com.trackr.feature.reminders.resources.Res as MeRes
import com.trackr.feature.reminders.resources.me_reminder_auto_end
import com.trackr.feature.reminders.resources.me_reminder_auto_end_desc
import com.trackr.feature.reminders.resources.me_reminder_auto_start
import com.trackr.feature.reminders.resources.me_reminder_board_tag
import com.trackr.feature.reminders.resources.me_reminder_delete
import com.trackr.feature.reminders.resources.me_reminder_delete_body
import com.trackr.feature.reminders.resources.me_reminder_delete_title
import com.trackr.feature.reminders.resources.me_reminder_edit_title
import com.trackr.feature.reminders.resources.me_reminder_end_time
import com.trackr.feature.reminders.resources.me_reminder_end_time_same_hint
import com.trackr.feature.reminders.resources.me_reminder_go_settings
import com.trackr.feature.reminders.resources.me_reminder_gone
import com.trackr.feature.reminders.resources.me_reminder_gone_hint
import com.trackr.feature.reminders.resources.me_reminder_loading
import com.trackr.feature.reminders.resources.me_reminder_no_alarm_permission
import com.trackr.feature.reminders.resources.me_reminder_set_end_time
import com.trackr.feature.reminders.resources.me_reminder_set_time
import com.trackr.feature.reminders.resources.me_reminder_towards
import com.trackr.feature.reminders.resources.me_reminder_watch_tag
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import com.trackr.feature.reminders.resources.reminders_am_label
import com.trackr.feature.reminders.resources.reminders_auto_start_desc
import com.trackr.feature.reminders.resources.reminders_disabled_hint
import com.trackr.feature.reminders.resources.reminders_open_detail
import com.trackr.feature.reminders.resources.reminders_pm_label
import com.trackr.feature.reminders.resources.reminders_repeat_daily
import com.trackr.feature.reminders.resources.reminders_repeat_once
import com.trackr.feature.reminders.resources.reminders_repeat_weekend
import com.trackr.feature.reminders.resources.reminders_repeat_workdays
import com.trackr.feature.reminders.resources.reminders_tap_to_change
import com.trackr.feature.reminders.resources.reminders_target_watch_badge
import com.trackr.feature.reminders.resources.reminders_weekday_short
import com.trackr.feature.reminders.resources.me_reminder_repeat
import kotlin.time.Clock
import kotlinx.coroutines.delay
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/**
 * 定时提醒编辑页：改时间、改重复日、开关「到点自动追踪」、删除。
 * 线路和上车站不在这里改，顶部那一行可以跳回线路页。
 *
 * 开了「到点自动开始追踪」但系统没给精确闹钟权限时，页面里提示一句并给「去设置」（[ReminderEditUiState.showExactAlarmHint]）。
 */
@Composable
fun ReminderEditScreen(
    state: ReminderEditUiState,
    onEvent: (ReminderEditEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var showEndTimePicker by rememberSaveable { mutableStateOf(false) }
    val draft = state.draft

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { MeMessageHost(state.userMessages) { onEvent(ReminderEditEvent.MessageShown(it)) } },
        topBar = {
            val deleteLabel = stringResource(MeRes.string.me_reminder_delete)
            val topActions = if (draft != null) {
                listOf(
                    TrackrTopBarAction(
                        icon = Res.drawable.ic_delete,
                        contentDescription = deleteLabel,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("btn_delete_reminder"),
                        onClick = { onEvent(ReminderEditEvent.AskDelete) },
                    )
                )
            } else emptyList()
            TrackrTopBar(
                title = stringResource(MeRes.string.me_reminder_edit_title),
                bentoSubtitle = "SCHEDULE EDITOR",
                navigation = TrackrTopBarNavigation(
                    contentDescription = stringResource(Res.string.action_back),
                    onClick = { onEvent(ReminderEditEvent.Back) },
                ),
                actions = topActions,
                containerColor = MaterialTheme.colorScheme.surface,
            )
        },
        bottomBar = {
            if (draft != null) {
                TrackrActionBar(
                    buttons = listOf(
                        TrackrActionButton(
                            label = stringResource(Res.string.action_save),
                            bentoLabel = stringResource(MeRes.string.me_reminder_save_short),
                            enabled = state.changed && !state.saving,
                            fillWidth = true,
                            modifier = Modifier.testTag("btn_save_reminder"),
                            onClick = { onEvent(ReminderEditEvent.Save) },
                        )
                    ),
                )
            }
        }
    ) { innerPadding ->
        if (draft == null) {
            MissingReminder(
                loading = !state.missing,
                onBack = { onEvent(ReminderEditEvent.Back) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
            return@Scaffold
        }

        val now by produceState(Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())) {
            while (true) {
                delay(30_000)
                value = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
            }
        }
        val next = remember(now, draft) { findNextTrigger(listOf(draft), now) }
        val targetStopTag = if (draft.isRouteReminder) {
            stringResource(MeRes.string.me_reminder_watch_tag)
        } else {
            stringResource(MeRes.string.me_reminder_board_tag, draft.targetOrder)
        }
        val nextDayLabel = when (next?.dayOffset) {
            null -> stringResource(MeRes.string.reminders_disabled_hint)
            0 -> "TODAY"
            1 -> "TOMORROW"
            else -> stringResource(MeRes.string.reminders_weekday_short, DAY_NAMES.getValue(next.triggerDayOfWeek))
        }
        val formattedTime = draft.formatTime()
        val presets = listOf(
            stringResource(MeRes.string.reminders_repeat_once) to emptySet(),
            stringResource(MeRes.string.reminders_repeat_workdays) to setOf(1, 2, 3, 4, 5),
            stringResource(MeRes.string.reminders_repeat_daily) to (1..7).toSet(),
            stringResource(MeRes.string.reminders_repeat_weekend) to setOf(6, 7),
        ).map { (label, days) -> RepeatPresetUi(label, days, draft.daysOfWeek == days) }
        val endTimeOn = draft.endHour != null && draft.endMinute != null
        val formUi = ReminderFormUi(
            target = buildAlarmTargetUi(draft, inverse = false, classicStopTag = targetStopTag),
            targetBadgeLabel = stringResource(MeRes.string.reminders_target_watch_badge),
            openDetailLabel = stringResource(MeRes.string.reminders_open_detail),
            timeText = formattedTime,
            meridiemLabel = stringResource(
                if (draft.hour < 12) MeRes.string.reminders_am_label else MeRes.string.reminders_pm_label
            ),
            tapToChangeLabel = stringResource(MeRes.string.reminders_tap_to_change),
            nextTriggerLabel = "NEXT · $nextDayLabel $formattedTime",
            nextTriggerCountdown = next?.let { formatBentoCountdown(it.minutesUntil) },
            days = draft.daysOfWeek,
            dayLabels = (1..7).map { DAY_NAMES.getValue(it) },
            repeatLabel = stringResource(MeRes.string.me_reminder_repeat),
            presets = presets,
            supportsAutoStart = state.supportsAutoStart,
            autoStartEnabled = draft.autoStartLiveTracking,
            autoStartTitle = stringResource(MeRes.string.me_reminder_auto_start),
            autoStartDesc = stringResource(MeRes.string.reminders_auto_start_desc),
            endTimeToggleEnabled = endTimeOn,
            autoEndTitle = stringResource(MeRes.string.me_reminder_auto_end),
            autoEndDesc = stringResource(MeRes.string.me_reminder_auto_end_desc),
            endTimeLabel = stringResource(MeRes.string.me_reminder_end_time),
            endTimeText = draft.formatEndTime().orEmpty(),
            endTimeSameInvalid = endTimeOn && !draft.hasEndTime,
            endTimeSameError = stringResource(MeRes.string.me_reminder_end_time_same_hint),
            setEndTimeContentDesc = stringResource(MeRes.string.me_reminder_set_end_time),
            showExactAlarmHint = state.showExactAlarmHint,
        )
        val callbacks = ReminderFormCallbacks(
            onOpenLine = { onEvent(ReminderEditEvent.OpenLine) },
            onPickTime = { showTimePicker = true },
            onSelectDays = { onEvent(ReminderEditEvent.SetDays(it)) },
            onToggleDay = { onEvent(ReminderEditEvent.ToggleDay(it)) },
            onSetAutoStart = { onEvent(ReminderEditEvent.SetAutoStart(it)) },
            onSetEndTimeEnabled = { onEvent(ReminderEditEvent.SetEndTimeEnabled(it)) },
            onPickEndTime = { showEndTimePicker = true },
            onOpenExactAlarmSettings = { onEvent(ReminderEditEvent.OpenExactAlarmSettings) },
        )

        when (TrackrTheme.componentStyle) {
            com.trackr.core.model.ComponentStyle.Bento -> AlarmEditor(formUi, innerPadding, callbacks)
            com.trackr.core.model.ComponentStyle.Classic -> ClassicAlarmEditor(formUi, innerPadding, callbacks)
        }
    }

    if (showTimePicker && draft != null) {
        TimePickerDialog(
            title = stringResource(MeRes.string.me_reminder_set_time),
            initialHour = draft.hour,
            initialMinute = draft.minute,
            onConfirm = { hour, minute ->
                onEvent(ReminderEditEvent.SetTime(hour, minute))
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false }
        )
    }

    if (showEndTimePicker && draft != null) {
        TimePickerDialog(
            title = stringResource(MeRes.string.me_reminder_set_end_time),
            initialHour = draft.endHour ?: ((draft.hour + 1) % 24),
            initialMinute = draft.endMinute ?: draft.minute,
            onConfirm = { hour, minute ->
                onEvent(ReminderEditEvent.SetEndTime(hour, minute))
                showEndTimePicker = false
            },
            onDismiss = { showEndTimePicker = false }
        )
    }

    if (state.confirmingDelete) {
        AlertDialog(
            onDismissRequest = { onEvent(ReminderEditEvent.CancelDelete) },
            title = { Text(stringResource(MeRes.string.me_reminder_delete_title)) },
            text = { Text(if (draft != null) stringResource(MeRes.string.me_reminder_delete_body, reminderSummary(draft)) else "") },
            confirmButton = {
                TextButton(onClick = { onEvent(ReminderEditEvent.ConfirmDelete) }) {
                    Text(stringResource(Res.string.action_delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { onEvent(ReminderEditEvent.CancelDelete) }) {
                    Text(stringResource(Res.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun ClassicAlarmEditor(
    ui: ReminderFormUi,
    innerPadding: PaddingValues,
    callbacks: ReminderFormCallbacks,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = innerPadding.calculateTopPadding() + 8.dp,
            end = 16.dp,
            bottom = innerPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "time") {
            TimeCard(timeText = ui.timeText, onClick = callbacks.onPickTime)
        }
        item(key = "line") {
            ReminderTargetCard(target = ui.target, onClick = callbacks.onOpenLine)
        }
        item(key = "options") {
            TrackrSurfaceCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentPadding = PaddingValues(0.dp),
            ) {
                RepeatPresetRow(
                    days = ui.days,
                    dayLabels = ui.dayLabels,
                    presets = ui.presets,
                    onSelect = callbacks.onSelectDays,
                    onToggleDay = callbacks.onToggleDay,
                )

                if (ui.supportsAutoStart) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = ui.autoStartTitle,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        TrackrSwitch(
                            checked = ui.autoStartEnabled,
                            onCheckedChange = callbacks.onSetAutoStart,
                        )
                    }

                    if (ui.autoStartEnabled) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 56.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ui.autoEndTitle,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = ui.autoEndDesc,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            TrackrSwitch(
                                checked = ui.endTimeToggleEnabled,
                                onCheckedChange = callbacks.onSetEndTimeEnabled,
                                modifier = Modifier.testTag("switch_reminder_end_time"),
                            )
                        }

                        if (ui.endTimeToggleEnabled) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = callbacks.onPickEndTime)
                                    .heightIn(min = 52.dp)
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                                    .testTag("row_reminder_end_time"),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = ui.endTimeLabel,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    if (ui.endTimeSameInvalid) {
                                        Text(
                                            text = ui.endTimeSameError,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error,
                                        )
                                    }
                                }
                                Text(
                                    text = ui.endTimeText,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(
                                    imageVector = vectorResource(Res.drawable.ic_chevron_right),
                                    contentDescription = ui.setEndTimeContentDesc,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }

                    if (ui.showExactAlarmHint) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                        ExactAlarmHint(onOpenSettings = callbacks.onOpenExactAlarmSettings)
                    }
                }
            }
        }
    }
}

/** 提醒已经被删掉（比如在别处删了）时的兜底 */
@Composable
private fun MissingReminder(
    loading: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = if (loading) stringResource(MeRes.string.me_reminder_loading) else stringResource(MeRes.string.me_reminder_gone),
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = if (loading) "" else stringResource(MeRes.string.me_reminder_gone_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!loading) {
            Spacer(modifier = Modifier.height(16.dp))
            TextButton(onClick = onBack) { Text(stringResource(Res.string.action_back)) }
        }
    }
}

/** 居中大号时间，点按打开时间选择器 */
@Composable
private fun TimeCard(
    timeText: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(TrackrTheme.specs.surface.cardCornerRadius),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.testTag("card_reminder_time")
        ) {
            Text(
                text = timeText,
                style = MaterialTheme.typography.eta.copy(fontSize = 48.sp, lineHeight = 56.sp),
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 14.dp)
            )
        }
    }
}

/** 线路与站点卡片：线路徽章 + 方向 + 上车/候车站，点按跳回线路/路线详情 */
@Composable
private fun ReminderTargetCard(
    target: AlarmTargetUi,
    onClick: () -> Unit
) {
    TrackrSurfaceCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = target.classicLineName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    if (target.classicDirection != null) {
                        Text(
                            text = target.classicDirection,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }

                if (target.classicStopName.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = target.classicStopName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = target.classicStopTag,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = vectorResource(Res.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/** 重复日：七个星期几等距铺满 + 常用预设 */
@Composable
private fun RepeatPresetRow(
    days: Set<Int>,
    dayLabels: List<String>,
    presets: List<RepeatPresetUi>,
    onSelect: (Set<Int>) -> Unit,
    onToggleDay: (Int) -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            dayLabels.forEachIndexed { index, label ->
                val day = index + 1
                DayToggle(
                    label = label,
                    selected = day in days,
                    onClick = { onToggleDay(day) }
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { preset ->
                Pill(
                    label = preset.label,
                    selected = preset.selected,
                    onClick = { onSelect(preset.days) }
                )
            }
        }
    }
}

private val DAY_NAMES = mapOf(1 to "一", 2 to "二", 3 to "三", 4 to "四", 5 to "五", 6 to "六", 7 to "日")

@Composable
private fun Pill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun DayToggle(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        modifier = Modifier.size(38.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) {
                    MaterialTheme.colorScheme.onPrimaryContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
        }
    }
}

@Composable
internal fun ExactAlarmHint(onOpenSettings: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            imageVector = vectorResource(Res.drawable.ic_warning),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(MeRes.string.me_reminder_no_alarm_permission),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(
                onClick = onOpenSettings,
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
                modifier = Modifier.testTag("btn_exact_alarm_settings")
            ) {
                Text(stringResource(MeRes.string.me_reminder_go_settings), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun TimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    onConfirm: (Int, Int) -> Unit,
    onDismiss: () -> Unit
) {
    val pickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { TimePicker(state = pickerState) },
        confirmButton = {
            TextButton(onClick = { onConfirm(pickerState.hour, pickerState.minute) }) {
                Text(stringResource(Res.string.action_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
        }
    )
}
