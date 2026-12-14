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
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.TrackrSurfaceCard
import com.trackr.core.designsystem.component.TrackrSwitch
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.resources.ic_plus
import com.trackr.core.designsystem.resources.ic_warning
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.eta
import com.trackr.core.model.ScheduledReminder
import com.trackr.feature.me.resources.Res as MeRes
import com.trackr.feature.me.resources.me_reminder_go_settings
import com.trackr.feature.me.resources.reminders_active_count
import com.trackr.feature.me.resources.reminders_auto_track_chip
import com.trackr.feature.me.resources.reminders_auto_track_end_chip
import com.trackr.feature.me.resources.reminders_countdown_days
import com.trackr.feature.me.resources.reminders_countdown_hours_mins
import com.trackr.feature.me.resources.reminders_countdown_mins
import com.trackr.feature.me.resources.reminders_countdown_soon
import com.trackr.feature.me.resources.reminders_empty_body
import com.trackr.feature.me.resources.reminders_empty_from_favorites
import com.trackr.feature.me.resources.reminders_empty_title
import com.trackr.feature.me.resources.reminders_exact_alarm_body
import com.trackr.feature.me.resources.reminders_exact_alarm_title
import com.trackr.feature.me.resources.reminders_fab_add
import com.trackr.feature.me.resources.reminders_ios_notify_hint
import com.trackr.feature.me.resources.reminders_next_label
import com.trackr.feature.me.resources.reminders_next_today
import com.trackr.feature.me.resources.reminders_next_tomorrow
import com.trackr.feature.me.resources.reminders_next_weekday
import com.trackr.feature.me.resources.reminders_none_active
import com.trackr.feature.me.resources.reminders_notify_only_chip
import com.trackr.feature.me.resources.reminders_picker_empty
import com.trackr.feature.me.resources.reminders_picker_title
import com.trackr.feature.me.resources.reminders_section_all
import com.trackr.feature.me.resources.reminders_title
import com.trackr.ui.bottombar.LocalBottomBarCollapseOffset
import com.trackr.ui.bottombar.LocalBottomBarHeight
import com.trackr.ui.components.ReminderDialogTarget
import com.trackr.ui.components.ScheduledReminderDialog
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

internal object RemindersTags {
    const val LIST = "reminders_list"
    const val HERO_CARD = "reminders_hero"
    const val EXACT_ALARM_BANNER = "reminders_exact_alarm_banner"
    const val FAB_ADD = "reminders_fab_add"
    const val EMPTY = "reminders_empty"
    fun card(id: String) = "reminder_card_$id"
}

/**
 * 「定时」一级页签（类似系统闹钟，服务于日常通勤定时提醒 / 自动追踪）。
 */
@Composable
fun RemindersScreen(
    state: RemindersUiState,
    onEvent: (RemindersEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    var showTargetPicker by rememberSaveable { mutableStateOf(false) }
    var pendingTarget by remember { mutableStateOf<QuickReminderTarget?>(null) }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val bottomBarCollapseOffset = LocalBottomBarCollapseOffset.current
    val layoutDirection = LocalLayoutDirection.current

    val compactTitle = TrackrTheme.kit.topBar.fixed
    val schedule = TrackrTheme.kit.schedule
    Scaffold(
        modifier = if (compactTitle) modifier else modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            MeMessageHost(
                messages = state.userMessages,
                modifier = Modifier.padding(bottom = LocalBottomBarHeight.current)
            ) { onEvent(RemindersEvent.MessageShown(it)) }
        },
        topBar = {
            TrackrTheme.kit.topBar.Render(bento = {
                DashTop("定时", badge = "${state.enabledCount} ACTIVE") {
                    DashIcon(Res.drawable.ic_plus, "新建定时", Modifier.testTag(RemindersTags.FAB_ADD), inverse = true) {
                        showTargetPicker = true
                    }
                }
            }, classic = {
                LargeTopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = stringResource(MeRes.string.reminders_title),
                                fontWeight = FontWeight.Bold
                            )
                            if (state.reminders.isNotEmpty()) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (state.enabledCount > 0) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerHighest
                                    }
                                ) {
                                    Text(
                                        text = if (state.enabledCount > 0) {
                                            stringResource(MeRes.string.reminders_active_count, state.enabledCount)
                                        } else {
                                            stringResource(MeRes.string.reminders_none_active)
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (state.enabledCount > 0) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }
                    },
                    scrollBehavior = scrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                    )
                )
            })
        },
        floatingActionButton = {
            if (!compactTitle) ExtendedFloatingActionButton(
                onClick = { showTargetPicker = true },
                icon = {
                    Icon(
                        imageVector = vectorResource(Res.drawable.ic_plus),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                text = { Text(stringResource(MeRes.string.reminders_fab_add)) },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .padding(bottom = LocalBottomBarHeight.current)
                    .offset { IntOffset(0, bottomBarCollapseOffset().roundToInt()) }
                    .testTag(RemindersTags.FAB_ADD)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding)
                .testTag(RemindersTags.LIST),
            contentPadding = PaddingValues(
                start = innerPadding.calculateStartPadding(layoutDirection) + 16.dp,
                top = innerPadding.calculateTopPadding() + if (compactTitle) 0.dp else 8.dp,
                end = innerPadding.calculateEndPadding(layoutDirection) + 16.dp,
                bottom = innerPadding.calculateBottomPadding() + LocalBottomBarHeight.current + if (compactTitle) 16.dp else 88.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.showExactAlarmBanner) {
                item(key = "exact_alarm_banner", contentType = "banner") {
                    ExactAlarmBanner(
                        onOpenSettings = { onEvent(RemindersEvent.OpenExactAlarmSettings) }
                    )
                }
            }

            if (state.reminders.isEmpty()) {
                item(key = "empty_state", contentType = "empty") {
                    EmptyRemindersContent(
                        quickTargets = state.quickTargets,
                        onPickTarget = { pendingTarget = it }
                    )
                }
            } else {
                state.nextTrigger?.let { next ->
                    item(key = "hero_next", contentType = "hero") {
                        TrackrTheme.kit.hero.Render(bento = {
                            NextAlarm(next, state.supportsAutoStart) {
                                onEvent(RemindersEvent.OpenReminder(next.reminder.id))
                            }
                        }, classic = {
                            NextTriggerHeroCard(
                                info = next,
                                onClick = { onEvent(RemindersEvent.OpenReminder(next.reminder.id)) }
                            )
                        })
                    }
                }

                item(key = "section_header", contentType = "section_header") {
                    schedule.Render(bento = {
                        InstrumentLabel("ALL SCHEDULES", Modifier.padding(top = 4.dp), size = 11)
                    }, classic = {
                        Text(
                            text = stringResource(MeRes.string.reminders_section_all),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
                        )
                    })
                }

                items(
                    items = state.reminders,
                    key = { it.id },
                    contentType = { "reminder_card" }
                ) { reminder ->
                    ReminderCard(
                        reminder = reminder,
                        supportsAutoStart = state.supportsAutoStart,
                        onToggle = { enabled -> onEvent(RemindersEvent.ToggleReminder(reminder.id, enabled)) },
                        onClick = { onEvent(RemindersEvent.OpenReminder(reminder.id)) }
                    )
                }

                if (!state.supportsAutoStart) {
                    item(key = "ios_hint", contentType = "hint") {
                        Text(
                            text = stringResource(MeRes.string.reminders_ios_notify_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }

    if (showTargetPicker) {
        PickFavoriteForReminderSheet(
            targets = state.quickTargets,
            onDismiss = { showTargetPicker = false },
            onSelectTarget = { target ->
                showTargetPicker = false
                pendingTarget = target
            }
        )
    }

    pendingTarget?.let { target ->
        val dialogTarget = when (target) {
            is QuickReminderTarget.LineStop -> ReminderDialogTarget(
                badge = target.stop.lineName,
                direction = target.stop.endStop.takeIf { it.isNotBlank() }?.let { "开往 $it" }.orEmpty(),
                stopName = target.stop.targetStopName,
                stopAction = "上车"
            )
            is QuickReminderTarget.RouteGroup -> {
                val firstLeg = target.group.legs.firstOrNull()
                val dir = if (target.isWatchTogether) {
                    firstLeg?.candidateLines.orEmpty().joinToString("、") { it.lineName }
                        .takeIf { it.isNotBlank() && !target.group.name.contains(it) }
                        .orEmpty()
                } else {
                    target.group.destinationStopName
                        .takeIf { it.isNotBlank() && !target.group.name.contains(it) }
                        ?.let { "去往 $it" }
                        .orEmpty()
                }
                ReminderDialogTarget(
                    badge = target.group.name,
                    direction = dir,
                    stopName = firstLeg?.fromStopName.orEmpty(),
                    stopAction = "候车"
                )
            }
        }
        ScheduledReminderDialog(
            target = dialogTarget,
            initialReminder = null,
            supportsAutoStart = state.supportsAutoStart,
            onDismissRequest = { pendingTarget = null },
            onConfirm = { hour, minute, daysOfWeek, autoStart, endHour, endMinute ->
                pendingTarget = null
                onEvent(
                    RemindersEvent.CreateFromTarget(
                        target = target,
                        hour = hour,
                        minute = minute,
                        daysOfWeek = daysOfWeek,
                        autoStartTracking = autoStart,
                        endHour = endHour,
                        endMinute = endMinute
                    )
                )
            }
        )
    }
}

@Composable
private fun ExactAlarmBanner(onOpenSettings: () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = TrackrTheme.colors.warnContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(RemindersTags.EXACT_ALARM_BANNER)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = vectorResource(Res.drawable.ic_warning),
                contentDescription = null,
                tint = TrackrTheme.colors.warn,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(MeRes.string.reminders_exact_alarm_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(MeRes.string.reminders_exact_alarm_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = onOpenSettings) {
                Text(
                    text = stringResource(MeRes.string.me_reminder_go_settings),
                    color = TrackrTheme.colors.warn,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun NextTriggerHeroCard(
    info: NextTriggerInfo,
    onClick: () -> Unit
) {
    val reminder = info.reminder
    val inverted = TrackrTheme.specs.surface.useInvertedHeroSurface
    val containerColor = if (inverted) MaterialTheme.colorScheme.inverseSurface else MaterialTheme.colorScheme.primaryContainer
    val contentColor = if (inverted) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onPrimaryContainer

    TrackrSurfaceCard(
        onClick = onClick,
        containerColor = containerColor,
        contentColor = contentColor,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(RemindersTags.HERO_CARD)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TrackrTheme.icons.Timer(
                        contentDescription = null,
                        tint = contentColor,
                        size = 16.dp
                    )
                    Text(
                        text = stringResource(MeRes.string.reminders_next_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = contentColor.copy(alpha = 0.85f)
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = contentColor.copy(alpha = 0.12f)
                ) {
                    Text(
                        text = formatCountdown(info.minutesUntil),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = contentColor,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = formatNextDayAndTime(info),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )

            Text(
                text = buildReminderTargetSummary(reminder),
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor.copy(alpha = 0.85f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ReminderCard(
    reminder: ScheduledReminder,
    supportsAutoStart: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit
) {
    TrackrTheme.kit.schedule.Render(bento = {
        AlarmTile(reminder, supportsAutoStart, onToggle, onClick)
    }, classic = {
        val contentAlpha = if (reminder.enabled) 1f else 0.52f
        TrackrSurfaceCard(
            onClick = onClick,
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(RemindersTags.card(reminder.id))
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .alpha(contentAlpha),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = reminder.formatTime(),
                            style = MaterialTheme.typography.eta.copy(fontSize = 28.sp, lineHeight = 32.sp),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (reminder.enabled) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            }
                        ) {
                            Text(
                                text = shortRepeatText(reminder.daysOfWeek),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = if (reminder.enabled) {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Text(
                        text = buildReminderLineTitle(reminder),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (reminder.targetStopName.isNotBlank()) {
                            Text(
                                text = if (reminder.isRouteReminder) {
                                    "${reminder.targetStopName} 候车"
                                } else {
                                    "${reminder.targetStopName} 上车"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (supportsAutoStart) {
                            val chipText = when {
                                reminder.autoStartLiveTracking && reminder.hasEndTime ->
                                    stringResource(MeRes.string.reminders_auto_track_end_chip, reminder.formatEndTime().orEmpty())
                                reminder.autoStartLiveTracking ->
                                    stringResource(MeRes.string.reminders_auto_track_chip)
                                else ->
                                    stringResource(MeRes.string.reminders_notify_only_chip)
                            }
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (reminder.autoStartLiveTracking) {
                                    TrackrTheme.colors.goContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                }
                            ) {
                                Text(
                                    text = chipText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (reminder.autoStartLiveTracking) {
                                        TrackrTheme.colors.go
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(12.dp))
                TrackrSwitch(
                    checked = reminder.enabled,
                    onCheckedChange = onToggle
                )
            }
        }
    })
}

@Composable
private fun EmptyRemindersContent(
    quickTargets: List<QuickReminderTarget>,
    onPickTarget: (QuickReminderTarget) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 24.dp)
            .testTag(RemindersTags.EMPTY),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f),
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                TrackrTheme.icons.Timer(
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    size = 32.dp
                )
            }
        }

        Text(
            text = stringResource(MeRes.string.reminders_empty_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )

        Text(
            text = stringResource(MeRes.string.reminders_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (quickTargets.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(MeRes.string.reminders_empty_from_favorites),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
                TrackrSurfaceCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentPadding = PaddingValues(0.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    quickTargets.take(4).forEachIndexed { index, target ->
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                        QuickTargetRow(target = target, onClick = { onPickTarget(target) })
                    }
                }
            }
        } else {
            Text(
                text = stringResource(MeRes.string.reminders_picker_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun PickFavoriteForReminderSheet(
    targets: List<QuickReminderTarget>,
    onDismiss: () -> Unit,
    onSelectTarget: (QuickReminderTarget) -> Unit
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
        ) {
            Text(
                text = stringResource(MeRes.string.reminders_picker_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(12.dp))
        }

        if (targets.isEmpty()) {
            Text(
                text = stringResource(MeRes.string.reminders_picker_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(items = targets, key = { it.key }) { target ->
                    TrackrSurfaceCard(
                        onClick = { onSelectTarget(target) },
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        contentPadding = PaddingValues(0.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        QuickTargetRow(target = target)
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickTargetRow(
    target: QuickReminderTarget,
    onClick: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = target.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (target.subtitle.isNotBlank()) {
                Text(
                    text = target.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Icon(
            imageVector = vectorResource(Res.drawable.ic_chevron_right),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun formatNextDayAndTime(info: NextTriggerInfo): String {
    val timeText = info.reminder.formatTime()
    return when (info.dayOffset) {
        0 -> stringResource(MeRes.string.reminders_next_today, timeText)
        1 -> stringResource(MeRes.string.reminders_next_tomorrow, timeText)
        else -> {
            val dayName = when (info.triggerDayOfWeek) {
                1 -> "一"
                2 -> "二"
                3 -> "三"
                4 -> "四"
                5 -> "五"
                6 -> "六"
                7 -> "日"
                else -> ""
            }
            stringResource(MeRes.string.reminders_next_weekday, dayName, timeText)
        }
    }
}

@Composable
private fun formatCountdown(minutesUntil: Int): String = when {
    minutesUntil < 2 -> stringResource(MeRes.string.reminders_countdown_soon)
    minutesUntil < 60 -> stringResource(MeRes.string.reminders_countdown_mins, minutesUntil)
    minutesUntil < 24 * 60 -> stringResource(
        MeRes.string.reminders_countdown_hours_mins,
        minutesUntil / 60,
        minutesUntil % 60
    )
    else -> stringResource(MeRes.string.reminders_countdown_days, minutesUntil / (24 * 60))
}

private fun buildReminderLineTitle(reminder: ScheduledReminder): String =
    if (reminder.isRouteReminder) {
        if (reminder.endStopName.isNotBlank() && !reminder.lineName.contains(reminder.endStopName)) {
            "${reminder.lineName} · ${reminder.endStopName}"
        } else {
            reminder.lineName
        }
    } else if (reminder.endStopName.isNotBlank()) {
        "${reminder.lineName} → ${reminder.endStopName}"
    } else {
        reminder.lineName
    }

private fun buildReminderTargetSummary(reminder: ScheduledReminder): String = buildString {
    append(buildReminderLineTitle(reminder))
    if (reminder.targetStopName.isNotBlank()) {
        append(" · ")
        append(if (reminder.isRouteReminder) "${reminder.targetStopName} 候车" else "${reminder.targetStopName} 上车")
    }
    if (reminder.autoStartLiveTracking) {
        append(" · 到点自动追踪")
    }
}
