package com.trackr.ui.screens.me

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.TrackrSwitch
import com.trackr.core.designsystem.component.dashboard.DashChip
import com.trackr.core.designsystem.component.dashboard.DashIcon
import com.trackr.core.designsystem.component.dashboard.DashRow
import com.trackr.core.designsystem.component.dashboard.DashTile
import com.trackr.core.designsystem.component.dashboard.DashTitle
import com.trackr.core.designsystem.component.dashboard.InstrumentLabel
import com.trackr.core.designsystem.component.dashboard.MatrixMetric
import com.trackr.core.designsystem.component.dashboard.SignalDot
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_chevron_right
import org.jetbrains.compose.resources.vectorResource

/** 提醒目标展示模型（线路或路线），由业务层一次算完。 */
@Immutable
internal data class AlarmTargetUi(
    val badge: String,
    val badgeSelected: Boolean,
    val title: String,
    val detail: String,
    val isRoute: Boolean,
    val classicLineName: String,
    val classicDirection: String?,
    val classicStopName: String,
    val classicStopTag: String,
)

/** 下次触发 Hero 卡展示模型，Classic 与 Bento 共用。 */
@Immutable
internal data class NextAlarmUi(
    val label: String,
    val countdown: String,
    val bentoCountdown: String,
    val timeText: String,
    val dayAndTimeText: String,
    val summaryText: String,
    val target: AlarmTargetUi,
    val bentoModeLabel: String,
    val repeatLabel: String,
    val bentoRepeatLabel: String,
)

/** 定时列表单条卡片展示模型，Classic 与 Bento 共用。 */
@Immutable
internal data class AlarmItemUi(
    val id: String,
    val timeText: String,
    val repeatLabel: String,
    val lineTitle: String,
    val stopLabel: String?,
    val modeChipText: String?,
    val bentoEndChipText: String?,
    val isAutoTrack: Boolean,
    val enabled: Boolean,
    val target: AlarmTargetUi,
)

/** 重复预设项展示模型。 */
@Immutable
internal data class RepeatPresetUi(
    val label: String,
    val days: Set<Int>,
    val selected: Boolean,
)

/** 定时编辑表单纯展示模型，Classic 与 Bento 共用。 */
@Immutable
internal data class ReminderFormUi(
    val target: AlarmTargetUi,
    val targetBadgeLabel: String,
    val openDetailLabel: String,
    val timeText: String,
    val meridiemLabel: String,
    val tapToChangeLabel: String,
    val nextTriggerLabel: String,
    val nextTriggerCountdown: String?,
    val days: Set<Int>,
    val dayLabels: List<String>,
    val repeatLabel: String,
    val presets: List<RepeatPresetUi>,
    val supportsAutoStart: Boolean,
    val autoStartEnabled: Boolean,
    val autoStartTitle: String,
    val autoStartDesc: String,
    val endTimeToggleEnabled: Boolean,
    val autoEndTitle: String,
    val autoEndDesc: String,
    val endTimeLabel: String,
    val endTimeText: String,
    val endTimeSameInvalid: Boolean,
    val endTimeSameError: String,
    val setEndTimeContentDesc: String,
    val showExactAlarmHint: Boolean,
)

/** 定时编辑表单回调集合。 */
@Immutable
internal data class ReminderFormCallbacks(
    val onOpenLine: () -> Unit,
    val onPickTime: () -> Unit,
    val onSelectDays: (Set<Int>) -> Unit,
    val onToggleDay: (Int) -> Unit,
    val onSetAutoStart: (Boolean) -> Unit,
    val onSetEndTimeEnabled: (Boolean) -> Unit,
    val onPickEndTime: () -> Unit,
    val onOpenExactAlarmSettings: () -> Unit,
)

internal fun formatBentoCountdown(minutes: Int): String =
    if (minutes < 60) "IN ${minutes}M" else "IN ${minutes / 60}H ${minutes % 60}M"

@Composable
private fun AlarmTarget(target: AlarmTargetUi) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DashRow {
            DashChip(target.badge, selected = target.badgeSelected)
            DashTitle(target.title, Modifier.weight(1f), 14)
        }
        if (target.detail.isNotEmpty()) {
            InstrumentLabel(
                target.detail,
                color = LocalContentColor.current.copy(alpha = .7f),
                size = 12,
            )
        }
    }
}

@Composable
internal fun NextAlarm(ui: NextAlarmUi, onClick: () -> Unit) {
    DashTile(
        Modifier.testTag(RemindersTags.HERO_CARD),
        inverse = true,
        padding = 20,
        gap = 12,
        onClick = onClick,
    ) {
        val ink = LocalContentColor.current
        val muted = ink.copy(alpha = .72f)
        DashRow {
            SignalDot()
            InstrumentLabel("NEXT ALERT", Modifier.weight(1f), ink, 11)
            InstrumentLabel(ui.bentoCountdown, color = muted, size = 11)
        }
        MatrixMetric(ui.timeText, 42)
        AlarmTarget(ui.target)
        HorizontalDivider(color = ink.copy(alpha = .12f))
        DashRow {
            InstrumentLabel(ui.bentoModeLabel, Modifier.weight(1f), muted, 11)
            DashChip(
                ui.bentoRepeatLabel,
                background = ink.copy(alpha = .09f),
                ink = ink,
            )
        }
    }
}

@Composable
internal fun AlarmTile(
    ui: AlarmItemUi,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
) {
    DashTile(
        Modifier
            .testTag(RemindersTags.card(ui.id))
            .alpha(if (ui.enabled) 1f else .55f),
        onClick = onClick,
        padding = 14,
        gap = 5,
    ) {
        DashRow {
            MatrixMetric(ui.timeText, 29, Modifier.weight(1f))
            TrackrSwitch(ui.enabled, onToggle)
        }
        AlarmTarget(ui.target)
        DashRow(Modifier.horizontalScroll(rememberScrollState())) {
            DashChip(ui.repeatLabel, size = 10)
            if (ui.modeChipText != null) DashChip(ui.modeChipText, size = 10)
            if (ui.bentoEndChipText != null) DashChip(ui.bentoEndChipText, size = 10)
        }
    }
}

@Composable
internal fun AlarmEditor(
    ui: ReminderFormUi,
    padding: PaddingValues,
    callbacks: ReminderFormCallbacks,
) {
    val colors = MaterialTheme.colorScheme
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
            DashTile(padding = 20, onClick = callbacks.onOpenLine) {
                DashRow {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (ui.target.isRoute) {
                            AlarmTarget(ui.target)
                        } else {
                            DashRow {
                                DashChip(ui.target.badge, selected = true)
                                DashChip(ui.targetBadgeLabel, ink = colors.onSurfaceVariant)
                            }
                            DashTitle(ui.target.title)
                            if (ui.target.detail.isNotBlank()) InstrumentLabel(ui.target.detail, size = 12)
                        }
                    }
                    DashIcon(
                        Res.drawable.ic_chevron_right,
                        ui.openDetailLabel,
                        size = 36,
                        color = colors.background,
                        onClick = callbacks.onOpenLine,
                    )
                }
            }
        }
        item {
            DashTile(inverse = true, padding = 20, gap = 18, onClick = callbacks.onPickTime) {
                val ink = LocalContentColor.current
                val muted = ink.copy(alpha = .7f)
                DashRow {
                    SignalDot()
                    InstrumentLabel("TRIGGER TIME", Modifier.weight(1f), ink, 12)
                    DashChip(ui.tapToChangeLabel, background = ink.copy(alpha = .09f), ink = muted)
                }
                DashRow {
                    MatrixMetric(ui.timeText, 48, Modifier.weight(1f))
                    InstrumentLabel(ui.meridiemLabel, color = muted, size = 12)
                }
                HorizontalDivider(color = ink.copy(alpha = .14f))
                DashRow {
                    InstrumentLabel(ui.nextTriggerLabel, Modifier.weight(1f), muted, 11)
                    if (ui.nextTriggerCountdown != null) {
                        InstrumentLabel(ui.nextTriggerCountdown, color = ink, size = 11)
                    }
                }
            }
        }
        item {
            DashTile(gap = 14) {
                InstrumentLabel("REPEAT · ${ui.repeatLabel}")
                DashRow(Modifier.horizontalScroll(rememberScrollState()), gap = 6) {
                    ui.presets.forEach { preset ->
                        DashChip(preset.label, selected = preset.selected, size = 10) {
                            callbacks.onSelectDays(preset.days)
                        }
                    }
                }
                DashRow(gap = 6) {
                    ui.dayLabels.forEachIndexed { index, label ->
                        val day = index + 1
                        val chosen = day in ui.days
                        Box(
                            Modifier
                                .weight(1f)
                                .aspectRatio(1f)
                                .clip(CircleShape)
                                .background(if (chosen) colors.inverseSurface else colors.background)
                                .semantics { selected = chosen }
                                .clickable { callbacks.onToggleDay(day) },
                            Alignment.Center,
                        ) {
                            Text(
                                label,
                                color = if (chosen) colors.inverseOnSurface else colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        if (ui.supportsAutoStart) item {
            DashTile(gap = 6) {
                DashRow {
                    Column(Modifier.weight(1f)) {
                        DashTitle(ui.autoStartTitle, size = 14)
                        InstrumentLabel(ui.autoStartDesc, size = 11)
                    }
                    TrackrSwitch(ui.autoStartEnabled, callbacks.onSetAutoStart)
                }
                if (ui.autoStartEnabled) {
                    HorizontalDivider(color = colors.background)
                    DashRow {
                        Column(Modifier.weight(1f)) {
                            DashTitle(ui.autoEndTitle, size = 14)
                            InstrumentLabel(ui.autoEndDesc, size = 11)
                        }
                        TrackrSwitch(
                            ui.endTimeToggleEnabled,
                            callbacks.onSetEndTimeEnabled,
                            Modifier.testTag("switch_reminder_end_time"),
                        )
                    }
                    if (ui.endTimeToggleEnabled) {
                        HorizontalDivider(color = colors.background)
                        DashRow(
                            Modifier
                                .clickable(onClick = callbacks.onPickEndTime)
                                .heightIn(min = 44.dp)
                                .testTag("row_reminder_end_time"),
                        ) {
                            InstrumentLabel(ui.endTimeLabel, Modifier.weight(1f), size = 13)
                            MatrixMetric(ui.endTimeText, 18)
                            Icon(vectorResource(Res.drawable.ic_chevron_right), ui.setEndTimeContentDesc, Modifier.size(16.dp))
                        }
                        if (ui.endTimeSameInvalid) Text(ui.endTimeSameError, color = colors.error)
                    }
                }
                if (ui.showExactAlarmHint) ExactAlarmHint(callbacks.onOpenExactAlarmSettings)
            }
        }
    }
}
