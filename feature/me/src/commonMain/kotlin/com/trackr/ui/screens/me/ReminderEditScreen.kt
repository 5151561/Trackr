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
import com.trackr.core.designsystem.component.TrackrBottomActionBar
import com.trackr.core.designsystem.component.TrackrSurfaceCard
import com.trackr.core.designsystem.component.TrackrSwitch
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
import com.trackr.feature.me.resources.Res as MeRes
import com.trackr.feature.me.resources.me_reminder_auto_end
import com.trackr.feature.me.resources.me_reminder_auto_end_desc
import com.trackr.feature.me.resources.me_reminder_auto_start
import com.trackr.feature.me.resources.me_reminder_board_tag
import com.trackr.feature.me.resources.me_reminder_delete
import com.trackr.feature.me.resources.me_reminder_delete_body
import com.trackr.feature.me.resources.me_reminder_delete_title
import com.trackr.feature.me.resources.me_reminder_edit_title
import com.trackr.feature.me.resources.me_reminder_end_time
import com.trackr.feature.me.resources.me_reminder_end_time_same_hint
import com.trackr.feature.me.resources.me_reminder_go_settings
import com.trackr.feature.me.resources.me_reminder_gone
import com.trackr.feature.me.resources.me_reminder_gone_hint
import com.trackr.feature.me.resources.me_reminder_loading
import com.trackr.feature.me.resources.me_reminder_no_alarm_permission
import com.trackr.feature.me.resources.me_reminder_set_end_time
import com.trackr.feature.me.resources.me_reminder_set_time
import com.trackr.feature.me.resources.me_reminder_towards
import com.trackr.feature.me.resources.me_reminder_watch_tag
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/**
 * 定时提醒编辑页（第 25 步新增）：改时间、改重复日、开关「到点自动追踪」、删除。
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
            TrackrTheme.kit.topBar.Render(bento = {
                DashTop("编辑定时提醒", "SCHEDULE EDITOR", { onEvent(ReminderEditEvent.Back) }) {
                    if (draft != null) DashIcon(Res.drawable.ic_delete, "删除提醒", Modifier.testTag("btn_delete_reminder"),
                        tint = MaterialTheme.colorScheme.error) { onEvent(ReminderEditEvent.AskDelete) }
                }
            }, classic = {
                TopAppBar(
                    title = { Text(text = stringResource(MeRes.string.me_reminder_edit_title), fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = { onEvent(ReminderEditEvent.Back) }) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.ic_back),
                                contentDescription = stringResource(Res.string.action_back)
                            )
                        }
                    },
                    actions = {
                        if (draft != null) {
                            IconButton(
                                onClick = { onEvent(ReminderEditEvent.AskDelete) },
                                modifier = Modifier.testTag("btn_delete_reminder")
                            ) {
                                Icon(
                                    imageVector = vectorResource(Res.drawable.ic_delete),
                                    contentDescription = stringResource(MeRes.string.me_reminder_delete),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            })
        },
        bottomBar = {
            if (draft != null) {
                TrackrTheme.kit.actionBar.Render(bento = {
                    DashFooter {
                        DashButton("SAVE SCHEDULE · 保存定时", Modifier.weight(1f).testTag("btn_save_reminder"),
                            enabled = state.changed && !state.saving) { onEvent(ReminderEditEvent.Save) }
                    }
                }, classic = {
                    TrackrBottomActionBar {
                        Button(
                            onClick = { onEvent(ReminderEditEvent.Save) },
                            enabled = state.changed && !state.saving,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_save_reminder")
                        ) {
                            Text(stringResource(Res.string.action_save))
                        }
                    }
                })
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

        TrackrTheme.kit.reminderForm.Render(bento = {
            AlarmEditor(state, draft, innerPadding, { showTimePicker = true }, { showEndTimePicker = true }, onEvent)
        }, classic = {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = innerPadding.calculateBottomPadding() + 24.dp
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                item(key = "time") {
                    TimeCard(
                        reminder = draft,
                        onClick = { showTimePicker = true }
                    )
                }

                item(key = "line") {
                    ReminderTargetCard(
                        reminder = draft,
                        onClick = { onEvent(ReminderEditEvent.OpenLine) }
                    )
                }

                item(key = "options") {
                    TrackrSurfaceCard(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        RepeatPresetRow(
                            days = draft.daysOfWeek,
                            onSelect = { onEvent(ReminderEditEvent.SetDays(it)) },
                            onToggleDay = { onEvent(ReminderEditEvent.ToggleDay(it)) }
                        )

                        if (state.supportsAutoStart) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(MeRes.string.me_reminder_auto_start),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                TrackrSwitch(
                                    checked = draft.autoStartLiveTracking,
                                    onCheckedChange = { onEvent(ReminderEditEvent.SetAutoStart(it)) }
                                )
                            }

                                if (draft.autoStartLiveTracking) {
                                    val endTimeOn = draft.endHour != null && draft.endMinute != null
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                    )
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = stringResource(MeRes.string.me_reminder_auto_end),
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = stringResource(MeRes.string.me_reminder_auto_end_desc),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        TrackrSwitch(
                                            checked = endTimeOn,
                                            onCheckedChange = { onEvent(ReminderEditEvent.SetEndTimeEnabled(it)) },
                                            modifier = Modifier.testTag("switch_reminder_end_time")
                                        )
                                    }

                                    if (endTimeOn) {
                                        val formattedEnd = draft.formatEndTime().orEmpty()
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { showEndTimePicker = true }
                                                .heightIn(min = 52.dp)
                                                .padding(horizontal = 16.dp, vertical = 10.dp)
                                                .testTag("row_reminder_end_time"),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = stringResource(MeRes.string.me_reminder_end_time),
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                if (!draft.hasEndTime) {
                                                    Text(
                                                        text = stringResource(MeRes.string.me_reminder_end_time_same_hint),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                }
                                            }
                                            Text(
                                                text = formattedEnd,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Icon(
                                                imageVector = vectorResource(Res.drawable.ic_chevron_right),
                                                contentDescription = stringResource(MeRes.string.me_reminder_set_end_time),
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }

                                if (state.showExactAlarmHint) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                    )
                                    ExactAlarmHint(onOpenSettings = { onEvent(ReminderEditEvent.OpenExactAlarmSettings) })
                                }
                            }
                    }
                }

            }
        })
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
    reminder: ScheduledReminder,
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
                text = reminder.formatTime(),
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
    reminder: ScheduledReminder,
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
                            text = reminder.lineName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    val directionText = if (reminder.isRouteReminder) {
                        reminder.endStopName.takeIf {
                            it.isNotBlank() && !reminder.lineName.contains(it)
                        }
                    } else {
                        reminder.endStopName.takeIf { it.isNotBlank() }?.let {
                            stringResource(MeRes.string.me_reminder_towards, it)
                        }
                    }
                    if (directionText != null) {
                        Text(
                            text = directionText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                }

                if (reminder.targetStopName.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = reminder.targetStopName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Text(
                            text = if (reminder.isRouteReminder) {
                                stringResource(MeRes.string.me_reminder_watch_tag)
                            } else {
                                stringResource(MeRes.string.me_reminder_board_tag, reminder.targetOrder)
                            },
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

/** 重复日：七个星期几等距铺满 + 四个常用预设 */
@Composable
private fun RepeatPresetRow(
    days: Set<Int>,
    onSelect: (Set<Int>) -> Unit,
    onToggleDay: (Int) -> Unit
) {
    val presets = listOf(
        "仅一次" to emptySet(),
        "工作日" to setOf(1, 2, 3, 4, 5),
        "每天" to (1..7).toSet(),
        "周末" to setOf(6, 7)
    )
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            (1..7).forEach { day ->
                DayToggle(
                    label = DAY_NAMES.getValue(day),
                    selected = day in days,
                    onClick = { onToggleDay(day) }
                )
            }
        }
        Spacer(modifier = Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            presets.forEach { (label, value) ->
                Pill(
                    label = label,
                    selected = days == value,
                    onClick = { onSelect(value) }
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
