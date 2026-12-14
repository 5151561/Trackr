package com.trackr.ui.screens.me

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.dashboard.*
import com.trackr.core.designsystem.resources.*
import com.trackr.core.model.*
import org.jetbrains.compose.resources.vectorResource
import androidx.compose.ui.draw.alpha
import com.trackr.core.designsystem.component.TrackrSwitch
import kotlin.time.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.coroutines.delay

private fun countdown(minutes: Int) = if (minutes < 60) "IN ${minutes}M" else "IN ${minutes / 60}H ${minutes % 60}M"

@Composable
private fun AlarmTarget(alarm: ScheduledReminder, inverse: Boolean = false) {
    val route = alarm.isRouteReminder
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DashRow {
            DashChip(if (route) "路线" else alarm.lineName, selected = !route && !inverse)
            DashTitle(if (route) alarm.lineName else alarm.targetStopName, Modifier.weight(1f), 14)
        }
        val detail = if (route) listOf(alarm.targetStopName, alarm.endStopName).filter { it.isNotBlank() }
            .joinToString(" · ") else alarm.endStopName.takeIf { it.isNotBlank() }?.let { "开往 $it" }.orEmpty()
        if (detail.isNotEmpty()) InstrumentLabel(detail, color = LocalContentColor.current.copy(alpha = .7f), size = 12)
    }
}

@Composable
internal fun NextAlarm(info: NextTriggerInfo, supportsAutoStart: Boolean, click: () -> Unit) {
    val alarm = info.reminder
    DashTile(Modifier.testTag(RemindersTags.HERO_CARD), inverse = true, padding = 20, gap = 12, onClick = click) {
        val ink = LocalContentColor.current
        val muted = ink.copy(alpha = .72f)
        DashRow {
            SignalDot()
            InstrumentLabel("NEXT ALERT", Modifier.weight(1f), ink, 11)
            InstrumentLabel(countdown(info.minutesUntil), color = muted, size = 11)
        }
        MatrixMetric(alarm.formatTime(), 42)
        AlarmTarget(alarm, inverse = true)
        HorizontalDivider(color = ink.copy(alpha = .12f))
        DashRow {
            val mode = when {
                !supportsAutoStart || !alarm.autoStartLiveTracking -> "NOTIFY ONLY"
                alarm.hasEndTime -> "AUTO-TRACK · END ${alarm.formatEndTime()}"
                else -> "AUTO-TRACK"
            }
            InstrumentLabel(mode, Modifier.weight(1f), muted, 11)
            DashChip(if (alarm.daysOfWeek == (1..5).toSet()) "MON–FRI" else shortRepeatText(alarm.daysOfWeek),
                background = ink.copy(alpha = .09f), ink = ink)
        }
    }
}

@Composable
internal fun AlarmTile(alarm: ScheduledReminder, auto: Boolean, toggle: (Boolean) -> Unit, click: () -> Unit) {
    DashTile(Modifier.testTag(RemindersTags.card(alarm.id)).alpha(if (alarm.enabled) 1f else .55f),
        onClick = click, padding = 14, gap = 5) {
        DashRow {
            MatrixMetric(alarm.formatTime(), 29, Modifier.weight(1f))
            TrackrSwitch(alarm.enabled, toggle)
        }
        AlarmTarget(alarm)
        DashRow(Modifier.horizontalScroll(rememberScrollState())) {
            DashChip(shortRepeatText(alarm.daysOfWeek), size = 10)
            val track = auto && alarm.autoStartLiveTracking
            DashChip(if (track) "自动追踪" else "仅通知", size = 10)
            if (track && alarm.hasEndTime) DashChip("${alarm.formatEndTime()} 停", size = 10)
        }
    }
}

@Composable
internal fun AlarmEditor(
    state: ReminderEditUiState, alarm: ScheduledReminder, padding: PaddingValues,
    pickTime: () -> Unit, pickEnd: () -> Unit, send: (ReminderEditEvent) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val now by produceState(Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())) {
        while (true) {
            delay(30_000)
            value = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault())
        }
    }
    val next = remember(now, alarm) { findNextTrigger(listOf(alarm), now) }
    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding(),
            bottom = padding.calculateBottomPadding() + 12.dp,
        ),
    ) {
        item {
            DashTile(padding = 20, onClick = { send(ReminderEditEvent.OpenLine) }) {
                DashRow {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (alarm.isRouteReminder) {
                            AlarmTarget(alarm)
                        } else {
                            DashRow {
                                DashChip(alarm.lineName, selected = true)
                                DashChip("候车提醒", ink = colors.onSurfaceVariant)
                            }
                            DashTitle(alarm.targetStopName)
                            if (alarm.endStopName.isNotBlank()) InstrumentLabel("开往 ${alarm.endStopName}", size = 12)
                        }
                    }
                    DashIcon(Res.drawable.ic_chevron_right, "查看详情", size = 36, color = colors.background) {
                        send(ReminderEditEvent.OpenLine)
                    }
                }
            }
        }
        item {
            DashTile(inverse = true, padding = 20, gap = 18, onClick = pickTime) {
                val ink = LocalContentColor.current
                val muted = ink.copy(alpha = .7f)
                DashRow {
                    SignalDot()
                    InstrumentLabel("TRIGGER TIME", Modifier.weight(1f), ink, 12)
                    DashChip("点击修改", background = ink.copy(alpha = .09f), ink = muted)
                }
                DashRow {
                    MatrixMetric(alarm.formatTime(), 48, Modifier.weight(1f))
                    InstrumentLabel(if (alarm.hour < 12) "AM · 上午" else "PM · 下午", color = muted, size = 12)
                }
                HorizontalDivider(color = ink.copy(alpha = .14f))
                DashRow {
                    val day = when (next?.dayOffset) {
                        null -> "提醒已关闭"
                        0 -> "TODAY"
                        1 -> "TOMORROW"
                        else -> "周${"一二三四五六日"[next.triggerDayOfWeek - 1]}"
                    }
                    InstrumentLabel("NEXT · $day ${alarm.formatTime()}", Modifier.weight(1f), muted, 11)
                    if (next != null) InstrumentLabel(countdown(next.minutesUntil), color = ink, size = 11)
                }
            }
        }
        item {
            DashTile(gap = 14) {
                DashRow(gap = 4) {
                    InstrumentLabel("REPEAT · 重复周期", Modifier.weight(1f))
                    listOf("工作日" to (1..5).toSet(), "每天" to (1..7).toSet(), "仅一次" to emptySet()).forEach { (title, days) ->
                        DashChip(title, selected = days == alarm.daysOfWeek, size = 10) { send(ReminderEditEvent.SetDays(days)) }
                    }
                }
                DashRow(gap = 6) {
                    (1..7).forEach { day ->
                        val chosen = day in alarm.daysOfWeek
                        Box(Modifier.weight(1f).aspectRatio(1f).clip(CircleShape)
                            .background(if (chosen) colors.inverseSurface else colors.background)
                            .semantics { selected = chosen }.clickable { send(ReminderEditEvent.ToggleDay(day)) }, Alignment.Center) {
                            Text("一二三四五六日"[day - 1].toString(), color = if (chosen) colors.inverseOnSurface else colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        if (state.supportsAutoStart) item {
            DashTile(gap = 6) {
                DashRow {
                    Column(Modifier.weight(1f)) {
                        DashTitle("到点自动开始追踪", size = 14)
                        InstrumentLabel("自动拉起实时追踪与到站通知", size = 11)
                    }
                    TrackrSwitch(alarm.autoStartLiveTracking, { send(ReminderEditEvent.SetAutoStart(it)) })
                }
                if (alarm.autoStartLiveTracking) {
                    val hasEnd = alarm.endHour != null && alarm.endMinute != null
                    HorizontalDivider(color = colors.background)
                    DashRow {
                        Column(Modifier.weight(1f)) {
                            DashTitle("超时自动结束追踪", size = 14)
                            InstrumentLabel("若到结束时间未上车则自动停止", size = 11)
                        }
                        TrackrSwitch(hasEnd, { send(ReminderEditEvent.SetEndTimeEnabled(it)) },
                            Modifier.testTag("switch_reminder_end_time"))
                    }
                    if (hasEnd) {
                        HorizontalDivider(color = colors.background)
                        DashRow(Modifier.clickable(onClick = pickEnd).heightIn(min = 44.dp)) {
                            InstrumentLabel("自动结束时间", Modifier.weight(1f), size = 13)
                            MatrixMetric(alarm.formatEndTime().orEmpty(), 18)
                            Icon(vectorResource(Res.drawable.ic_chevron_right), null, Modifier.size(16.dp))
                        }
                        if (!alarm.hasEndTime) Text("结束时间不能与开始时间相同", color = colors.error)
                    }
                }
                if (state.showExactAlarmHint) ExactAlarmHint { send(ReminderEditEvent.OpenExactAlarmSettings) }
            }
        }
    }
}
