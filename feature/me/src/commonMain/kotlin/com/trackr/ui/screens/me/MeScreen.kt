@file:OptIn(ExperimentalMaterial3Api::class)

package com.trackr.ui.screens.me

import com.trackr.core.designsystem.component.dashboard.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import com.trackr.core.designsystem.component.TrackrSwitch
import com.trackr.ui.bottombar.LocalBottomBarHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.TrackrSettingsDivider
import com.trackr.core.designsystem.component.TrackrSettingsGroup
import com.trackr.core.designsystem.component.TrackrSettingsRow
import com.trackr.core.designsystem.component.TrackrSwitchRow
import com.trackr.core.designsystem.component.TrackrTopBar
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_cancel
import com.trackr.core.designsystem.resources.transit_code
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.RailMode
import com.trackr.core.model.ThemeMode
import com.trackr.feature.me.resources.me_alert_threshold_value
import com.trackr.feature.me.resources.me_rail_horizontal
import com.trackr.feature.me.resources.me_rail_summary_horizontal
import com.trackr.feature.me.resources.me_rail_summary_vertical
import com.trackr.feature.me.resources.me_rail_vertical
import com.trackr.feature.me.resources.me_rail_vertical_toggle
import com.trackr.feature.me.resources.me_transit_code_alipay
import com.trackr.feature.me.resources.me_transit_code_ask
import com.trackr.feature.me.resources.me_transit_code_unionpay
import com.trackr.feature.me.resources.theme_title
import com.trackr.feature.me.resources.me_theme_system
import com.trackr.feature.me.resources.me_theme_light
import com.trackr.feature.me.resources.me_theme_dark
import com.trackr.core.model.TransitCodeProvider
import com.trackr.feature.me.resources.Res as MeRes
import com.trackr.feature.me.resources.me_about_app
import com.trackr.feature.me.resources.me_about_title
import com.trackr.feature.me.resources.me_amap_title
import com.trackr.feature.me.resources.me_arrival_alert
import com.trackr.feature.me.resources.me_auto_stop_after_boarding
import com.trackr.feature.me.resources.me_auto_stop_after_boarding_desc
import com.trackr.feature.me.resources.me_background_location
import com.trackr.feature.me.resources.me_background_location_desc_off
import com.trackr.feature.me.resources.me_export_boarding_trace
import com.trackr.feature.me.resources.me_export_boarding_trace_desc
import com.trackr.feature.me.resources.me_voice_alerts
import com.trackr.feature.me.resources.me_backup_desc
import com.trackr.feature.me.resources.me_backup_title
import com.trackr.feature.me.resources.me_data_source
import com.trackr.feature.me.resources.me_elder_mode
import com.trackr.feature.me.resources.me_group_display
import com.trackr.feature.me.resources.me_rail_mode
import com.trackr.feature.me.resources.me_group_map
import com.trackr.feature.me.resources.me_group_notify
import com.trackr.feature.me.resources.me_group_travel
import com.trackr.feature.me.resources.me_live_notify
import com.trackr.feature.me.resources.me_lockscreen
import com.trackr.feature.me.resources.me_notify_broken
import com.trackr.feature.me.resources.me_notify_broken_channel
import com.trackr.feature.me.resources.me_notify_broken_live
import com.trackr.feature.me.resources.me_notify_broken_permission
import com.trackr.feature.me.resources.me_notify_fix
import com.trackr.feature.me.resources.me_live_update_name
import com.trackr.feature.me.resources.me_status_chip_off
import com.trackr.feature.me.resources.me_status_chip_on
import com.trackr.feature.me.resources.me_status_chip_settings
import com.trackr.feature.me.resources.me_status_chip_unsupported
import com.trackr.feature.me.resources.me_title
import com.trackr.feature.me.resources.me_transit_code_button
import com.trackr.feature.me.resources.me_version
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/**
 * 「我的」页：分组「显示」「出行」「通知」「地图」「关于」。
 * 无状态，只有哪个对话框 / Sheet 开着是本地状态。
 */
@Composable
fun MeScreen(
    state: MeUiState,
    onEvent: (MeEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    var showTransitCodeDialog by rememberSaveable { mutableStateOf(false) }
    var showAlertThresholdDialog by rememberSaveable { mutableStateOf(false) }
    var showRailModeDialog by rememberSaveable { mutableStateOf(false) }
    // 实时活动通知「去开启」的说明弹窗：只有用户自己点进来时才出现，开始追踪时不弹（issue #29）
    var showLiveUpdateGuide by rememberSaveable { mutableStateOf(false) }


    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val layoutDirection = LocalLayoutDirection.current
    val themeModeLabels = mapOf(
        ThemeMode.System to stringResource(MeRes.string.me_theme_system),
        ThemeMode.Light to stringResource(MeRes.string.me_theme_light),
        ThemeMode.Dark to stringResource(MeRes.string.me_theme_dark)
    )

    val compactTitle = TrackrTheme.kit.topBar.fixed
    val display = TrackrTheme.kit.display
    val denseRows = TrackrTheme.kit.settingsRows.dense
    val isVerticalRail = state.railMode == RailMode.Vertical
    val paletteSummary = stringResource(if (TrackrTheme.isDark) MeRes.string.me_theme_dark else MeRes.string.me_theme_light)
    val railSummary = stringResource(
        if (isVerticalRail) MeRes.string.me_rail_summary_vertical else MeRes.string.me_rail_summary_horizontal
    )
    val displayModel = DisplaySectionModel(
        groupTitle = stringResource(MeRes.string.me_group_display),
        themeTitle = stringResource(MeRes.string.theme_title),
        themeModeLabel = themeModeLabels.getValue(state.themeMode),
        themeSummaryBento = "$paletteSummary · $railSummary",
        railTitle = stringResource(MeRes.string.me_rail_mode),
        railValueLabel = railModeLabel(state.railMode),
        railToggleTitle = stringResource(MeRes.string.me_rail_vertical_toggle),
        railVertical = isVerticalRail,
        elderTitle = stringResource(MeRes.string.me_elder_mode),
        elderMode = state.elderMode,
        onOpenThemeSettings = { onEvent(MeEvent.OpenThemeSettings) },
        onOpenRailDialog = { showRailModeDialog = true },
        onSetRailVertical = { onEvent(MeEvent.SetRailMode(if (it) RailMode.Vertical else RailMode.Horizontal)) },
        onSetElderMode = { onEvent(MeEvent.SetElderMode(it)) },
    )
    Scaffold(
        modifier = if (compactTitle) modifier else modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { MeMessageHost(state.userMessages, Modifier.padding(bottom = LocalBottomBarHeight.current)) { onEvent(MeEvent.MessageShown(it)) } },
        topBar = {
            TrackrTopBar(
                title = stringResource(MeRes.string.me_title),
                bentoBadge = state.versionName?.let { "V$it" }.orEmpty(),
                large = true,
                scrollBehavior = scrollBehavior,
                containerColor = MaterialTheme.colorScheme.surface,
                scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = innerPadding.calculateStartPadding(layoutDirection) + 16.dp,
                top = innerPadding.calculateTopPadding() + if (compactTitle) 0.dp else 8.dp,
                end = innerPadding.calculateEndPadding(layoutDirection) + 16.dp,
                bottom = innerPadding.calculateBottomPadding() + LocalBottomBarHeight.current + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (denseRows) 16.dp else 20.dp)
        ) {
            // 「显示」分组：长辈版、走向条样式、主题外观
            display.appendItems(bento = {
                item("group_display") { DisplayTiles(displayModel) }
            }, classic = {
                item(key = "group_display", contentType = "settings_group") {
                    TrackrSettingsGroup(title = displayModel.groupTitle) {
                        TrackrSwitchRow(
                            title = displayModel.elderTitle,
                            checked = displayModel.elderMode,
                            onCheckedChange = displayModel.onSetElderMode
                        )
                        TrackrSettingsDivider()
                        TrackrSettingsRow(
                            title = displayModel.railTitle,
                            value = displayModel.railValueLabel,
                            onClick = displayModel.onOpenRailDialog
                        )
                        TrackrSettingsDivider()
                        TrackrSettingsRow(
                            title = displayModel.themeTitle,
                            modifier = Modifier.testTag("row_theme_settings"),
                            value = displayModel.themeModeLabel,
                            onClick = displayModel.onOpenThemeSettings
                        )
                    }
                }
            })

            item(key = "group_trip", contentType = "settings_group") {
                TrackrSettingsGroup(title = stringResource(MeRes.string.me_group_travel)) {
                    TrackrSettingsRow(
                        title = stringResource(MeRes.string.me_data_source),
                        value = customSourceLabel(state.customSource),
                        valueColor = if (state.customSource.isConfigured) null else TrackrTheme.colors.warn,
                        onClick = { onEvent(MeEvent.OpenDataSource) },
                        modifier = Modifier.testTag("row_data_source")
                    )
                    TrackrSettingsDivider()
                    TrackrSettingsRow(
                        title = stringResource(MeRes.string.me_backup_title),
                        subtitle = stringResource(MeRes.string.me_backup_desc),
                        onClick = { onEvent(MeEvent.OpenBackup) },
                        modifier = Modifier.testTag("row_backup")
                    )
                    TrackrSettingsDivider()
                    TrackrSwitchRow(
                        title = stringResource(MeRes.string.me_transit_code_button),
                        checked = state.showTransitCodeButton,
                        onCheckedChange = { onEvent(MeEvent.SetShowTransitCodeButton(it)) }
                    )
                    TrackrSettingsDivider()
                    TrackrSettingsRow(
                        title = stringResource(Res.string.transit_code),
                        value = transitCodeLabel(state.preferredTransitCode),
                        onClick = { showTransitCodeDialog = true }
                    )
                    TrackrSettingsDivider()
                    TrackrSettingsRow(
                        title = stringResource(MeRes.string.me_arrival_alert),
                        value = alertThresholdLabel(state.alertThresholdStops),
                        onClick = { showAlertThresholdDialog = true }
                    )
                    TrackrSettingsDivider()
                    TrackrSwitchRow(
                        title = stringResource(MeRes.string.me_auto_stop_after_boarding),
                        subtitle = stringResource(MeRes.string.me_auto_stop_after_boarding_desc),
                        checked = state.autoStopAfterBoarding,
                        onCheckedChange = { onEvent(MeEvent.SetAutoStopAfterBoarding(it)) }
                    )
                    state.backgroundLocationGranted?.let { granted ->
                        TrackrSettingsDivider()
                        TrackrSettingsRow(
                            title = stringResource(MeRes.string.me_background_location),
                            subtitle = if (granted) null else stringResource(MeRes.string.me_background_location_desc_off),
                            value = stringResource(
                                if (granted) MeRes.string.me_status_chip_on else MeRes.string.me_notify_fix
                            ),
                            valueColor = if (granted) null else TrackrTheme.colors.warn,
                            onClick = { if (!granted) onEvent(MeEvent.RequestBackgroundLocation) }
                        )
                    }
                    if (state.canExportBoardingTrace) {
                        TrackrSettingsDivider()
                        TrackrSettingsRow(
                            title = stringResource(MeRes.string.me_export_boarding_trace),
                            subtitle = stringResource(MeRes.string.me_export_boarding_trace_desc),
                            onClick = { onEvent(MeEvent.ExportBoardingTrace) }
                        )
                    }
                    TrackrSettingsDivider()
                    TrackrSwitchRow(
                        title = stringResource(MeRes.string.me_voice_alerts),
                        checked = state.voiceAlerts,
                        onCheckedChange = { onEvent(MeEvent.SetVoiceAlerts(it)) }
                    )
                }
            }

            item(key = "group_notification", contentType = "settings_group") {
                TrackrSettingsGroup(title = stringResource(MeRes.string.me_group_notify)) {
                    TrackrSwitchRow(
                        title = stringResource(MeRes.string.me_live_notify),
                        checked = state.isLiveNotificationEnabled,
                        onCheckedChange = { onEvent(MeEvent.SetLiveNotificationEnabled(it)) }
                    )
                    TrackrSettingsDivider()
                    TrackrSwitchRow(
                        title = stringResource(MeRes.string.me_lockscreen),
                        checked = state.showOnLockScreen,
                        onCheckedChange = { onEvent(MeEvent.SetShowOnLockScreen(it)) }
                    )
                    // 系统那边把提醒关了 / 降级了：说清楚是哪一项，点一下直达对应设置页
                    state.notificationHealth?.let { health ->
                        TrackrSettingsDivider()
                        TrackrSettingsRow(
                            title = stringResource(MeRes.string.me_notify_broken),
                            subtitle = when {
                                !health.notificationsEnabled ->
                                    stringResource(MeRes.string.me_notify_broken_permission)
                                !health.alertChannelAudible ->
                                    stringResource(MeRes.string.me_notify_broken_channel)
                                else -> stringResource(MeRes.string.me_notify_broken_live)
                            },
                            value = stringResource(MeRes.string.me_notify_fix),
                            valueColor = TrackrTheme.colors.warn,
                            onClick = { onEvent(MeEvent.OpenAlertChannelSettings) }
                        )
                    }
                    state.liveUpdate?.let { liveUpdate ->
                        TrackrSettingsDivider()
                        TrackrSettingsRow(
                            title = stringResource(MeRes.string.me_live_update_name),
                            subtitle = if (liveUpdate.supported) null else {
                                stringResource(MeRes.string.me_status_chip_unsupported)
                            },
                            value = when {
                                !liveUpdate.supported -> stringResource(MeRes.string.me_status_chip_settings)
                                liveUpdate.allowed -> stringResource(MeRes.string.me_status_chip_on)
                                else -> stringResource(MeRes.string.me_status_chip_off)
                            },
                            valueColor = if (liveUpdate.supported && !liveUpdate.allowed) {
                                TrackrTheme.colors.warn
                            } else {
                                null
                            },
                            // 支持但没开：先说明开了有什么用，再去系统设置；已开 / 不支持直接跳设置
                            onClick = {
                                if (liveUpdate.supported && !liveUpdate.allowed) {
                                    showLiveUpdateGuide = true
                                } else {
                                    onEvent(MeEvent.OpenLiveUpdateSettings)
                                }
                            }
                        )
                    }
                }
            }

            item(key = "group_map", contentType = "settings_group") {
                TrackrSettingsGroup(title = stringResource(MeRes.string.me_group_map)) {
                    TrackrSettingsRow(
                        title = stringResource(MeRes.string.me_amap_title),
                        value = state.amapKeyStatus,
                        onClick = { onEvent(MeEvent.OpenAmapKey) },
                        modifier = Modifier.testTag("row_amap_key"),
                        valueModifier = Modifier.testTag("text_amap_key_status")
                    )
                }
            }

            item(key = "group_about", contentType = "settings_group") {
                TrackrSettingsGroup(title = stringResource(MeRes.string.me_about_title)) {
                    TrackrSettingsRow(
                        title = stringResource(MeRes.string.me_about_app),
                        value = state.versionName?.let { stringResource(MeRes.string.me_version, it) },
                        onClick = { onEvent(MeEvent.OpenAbout) }
                    )
                }
            }
        }
    }

    val liveUpdateStatus = state.liveUpdate
    if (showLiveUpdateGuide && liveUpdateStatus != null) {
        LiveUpdateGuideDialog(
            onDismissRequest = { showLiveUpdateGuide = false },
            onGoToSettings = {
                showLiveUpdateGuide = false
                onEvent(MeEvent.OpenLiveUpdateSettings)
            }
        )
    }

    if (showTransitCodeDialog) {
        ChoiceDialog(
            title = stringResource(Res.string.transit_code),
            options = TransitCodeProvider.entries,
            selected = state.preferredTransitCode,
            label = ::transitCodeLabel,
            onSelect = {
                onEvent(MeEvent.SetTransitCode(it))
                showTransitCodeDialog = false
            },
            onDismiss = { showTransitCodeDialog = false }
        )
    }

    if (showAlertThresholdDialog) {
        ChoiceDialog(
            title = stringResource(MeRes.string.me_arrival_alert),
            options = ALERT_THRESHOLD_CHOICES,
            selected = state.alertThresholdStops,
            label = ::alertThresholdLabel,
            onSelect = {
                onEvent(MeEvent.SetAlertThresholdStops(it))
                showAlertThresholdDialog = false
            },
            onDismiss = { showAlertThresholdDialog = false }
        )
    }

    if (showRailModeDialog) {
        ChoiceDialog(
            title = stringResource(MeRes.string.me_rail_mode),
            options = RailMode.entries,
            selected = state.railMode,
            label = ::railModeLabel,
            onSelect = {
                onEvent(MeEvent.SetRailMode(it))
                showRailModeDialog = false
            },
            onDismiss = { showRailModeDialog = false }
        )
    }

}

@Composable
private fun transitCodeLabel(provider: TransitCodeProvider): String = when (provider) {
    TransitCodeProvider.ASK_ALWAYS -> stringResource(MeRes.string.me_transit_code_ask)
    TransitCodeProvider.ALIPAY -> stringResource(MeRes.string.me_transit_code_alipay)
    TransitCodeProvider.UNIONPAY -> stringResource(MeRes.string.me_transit_code_unionpay)
}

@Composable
private fun alertThresholdLabel(stops: Int): String =
    stringResource(MeRes.string.me_alert_threshold_value, stops)

@Composable
private fun railModeLabel(mode: RailMode): String = when (mode) {
    RailMode.Horizontal -> stringResource(MeRes.string.me_rail_horizontal)
    RailMode.Vertical -> stringResource(MeRes.string.me_rail_vertical)
}

/** 单选对话框：点选项即选中并关闭；只有「取消」按钮 */
@Composable
private fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.selectableGroup()) {
                options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(
                                selected = option == selected,
                                role = Role.RadioButton,
                                onClick = { onSelect(option) }
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = option == selected, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(text = label(option), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) }
        }
    )
}
