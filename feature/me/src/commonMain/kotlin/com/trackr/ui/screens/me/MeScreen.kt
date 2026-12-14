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
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_cancel
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.resources.transit_code
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.RailMode
import com.trackr.core.model.ThemeMode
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
 * 「我的」页（v3）：分组「显示」（长辈版开关）「出行」「通知」「地图」「关于」。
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
    // 状态栏胶囊「去开启」的说明弹窗：只有用户自己点进来时才出现，开始追踪时不弹（issue #29）
    var showLiveUpdateGuide by rememberSaveable { mutableStateOf(false) }


    val dashboard = isDashboard
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val layoutDirection = LocalLayoutDirection.current
    val themeModeLabels = mapOf(
        ThemeMode.System to stringResource(MeRes.string.me_theme_system),
        ThemeMode.Light to stringResource(MeRes.string.me_theme_light),
        ThemeMode.Dark to stringResource(MeRes.string.me_theme_dark)
    )

    Scaffold(
        modifier = if (dashboard) modifier else modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { MeMessageHost(state.userMessages, Modifier.padding(bottom = LocalBottomBarHeight.current)) { onEvent(MeEvent.MessageShown(it)) } },
        topBar = {
            if (dashboard) DashTop("我的", badge = state.versionName?.let { "V$it" }.orEmpty())
            else LargeTopAppBar(
                title = { Text(text = stringResource(MeRes.string.me_title), fontWeight = FontWeight.Bold) },
                scrollBehavior = scrollBehavior,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .consumeWindowInsets(innerPadding),
            contentPadding = PaddingValues(
                start = innerPadding.calculateStartPadding(layoutDirection) + 16.dp,
                top = innerPadding.calculateTopPadding() + if (dashboard) 0.dp else 8.dp,
                end = innerPadding.calculateEndPadding(layoutDirection) + 16.dp,
                bottom = innerPadding.calculateBottomPadding() + LocalBottomBarHeight.current + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (dashboard) 16.dp else 20.dp)
        ) {
            // 长辈版开关（SettingsRepository.uiMode）
            if (dashboard) {
                item("group_display") {
                    DisplayTiles(state, onEvent)
                }
                item("group_trip") {
                    SettingsGroup("TRANSIT & TRACKING") {
                        SettingRow("数据源", { onEvent(MeEvent.OpenDataSource) }, Modifier.testTag("row_data_source"),
                            value = customSourceLabel(state.customSource))
                        GroupDivider()
                        SwitchRow("乘车码快捷入口", checked = state.showTransitCodeButton,
                            onCheckedChange = { onEvent(MeEvent.SetShowTransitCodeButton(it)) })
                        GroupDivider()
                        SettingRow("到站提前提醒", { showAlertThresholdDialog = true },
                            value = alertThresholdLabel(state.alertThresholdStops))
                        GroupDivider()
                        SwitchRow("上车后自动结束追踪", checked = state.autoStopAfterBoarding,
                            onCheckedChange = { onEvent(MeEvent.SetAutoStopAfterBoarding(it)) })
                    }
                }
                item("group_map") {
                    SettingsGroup("NOTIFICATIONS & MAP") {
                        SwitchRow("语音播报提醒", checked = state.voiceAlerts, onCheckedChange = { onEvent(MeEvent.SetVoiceAlerts(it)) })
                        GroupDivider()
                        SettingRow("高德地图 KEY", { onEvent(MeEvent.OpenAmapKey) }, Modifier.testTag("row_amap_key"),
                            value = state.amapKeyStatus, valueModifier = Modifier.testTag("text_amap_key_status"))
                        GroupDivider()
                        SettingRow("关于 TRACKR", { onEvent(MeEvent.OpenAbout) }, value = state.versionName)
                    }
                }
                item("group_more") {
                    SettingsGroup("MORE · 更多设置") {
                        SettingRow("乘车码", { showTransitCodeDialog = true }, value = transitCodeLabel(state.preferredTransitCode))
                        state.backgroundLocationGranted?.let { granted ->
                            GroupDivider()
                            SettingRow(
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
                            GroupDivider()
                            SettingRow(
                                title = stringResource(MeRes.string.me_export_boarding_trace),
                                subtitle = stringResource(MeRes.string.me_export_boarding_trace_desc),
                                onClick = { onEvent(MeEvent.ExportBoardingTrace) }
                            )
                        }
                    }
                }
            } else {
                item(key = "group_display", contentType = "settings_group") {
                    SettingsGroup(title = stringResource(MeRes.string.me_group_display)) {
                        SwitchRow(
                            title = stringResource(MeRes.string.me_elder_mode),
                            checked = state.elderMode,
                            onCheckedChange = { onEvent(MeEvent.SetElderMode(it)) }
                        )
                        GroupDivider()
                        SettingRow(
                            title = stringResource(MeRes.string.me_rail_mode),
                            value = railModeLabel(state.railMode),
                            onClick = { showRailModeDialog = true }
                        )
                        GroupDivider()
                        SettingRow(
                            title = stringResource(MeRes.string.theme_title),
                            value = themeModeLabels.getValue(state.themeMode),
                            onClick = { onEvent(MeEvent.OpenThemeSettings) }
                        )
                    }
                }

                item(key = "group_trip", contentType = "settings_group") {
                    SettingsGroup(title = stringResource(MeRes.string.me_group_travel)) {
                        SettingRow(
                            title = stringResource(MeRes.string.me_data_source),
                            value = customSourceLabel(state.customSource),
                            valueColor = if (state.customSource.isConfigured) null else TrackrTheme.colors.warn,
                            onClick = { onEvent(MeEvent.OpenDataSource) },
                            modifier = Modifier.testTag("row_data_source")
                        )
                        GroupDivider()
                        SwitchRow(
                            title = stringResource(MeRes.string.me_transit_code_button),
                            checked = state.showTransitCodeButton,
                            onCheckedChange = { onEvent(MeEvent.SetShowTransitCodeButton(it)) }
                        )
                        GroupDivider()
                        SettingRow(
                            title = stringResource(Res.string.transit_code),
                            value = transitCodeLabel(state.preferredTransitCode),
                            onClick = { showTransitCodeDialog = true }
                        )
                        GroupDivider()
                        SettingRow(
                            title = stringResource(MeRes.string.me_arrival_alert),
                            value = alertThresholdLabel(state.alertThresholdStops),
                            onClick = { showAlertThresholdDialog = true }
                        )
                        GroupDivider()
                        SwitchRow(
                            title = stringResource(MeRes.string.me_auto_stop_after_boarding),
                            subtitle = stringResource(MeRes.string.me_auto_stop_after_boarding_desc),
                            checked = state.autoStopAfterBoarding,
                            onCheckedChange = { onEvent(MeEvent.SetAutoStopAfterBoarding(it)) }
                        )
                        state.backgroundLocationGranted?.let { granted ->
                            GroupDivider()
                            SettingRow(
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
                            GroupDivider()
                            SettingRow(
                                title = stringResource(MeRes.string.me_export_boarding_trace),
                                subtitle = stringResource(MeRes.string.me_export_boarding_trace_desc),
                                onClick = { onEvent(MeEvent.ExportBoardingTrace) }
                            )
                        }
                        GroupDivider()
                        SwitchRow(
                            title = stringResource(MeRes.string.me_voice_alerts),
                            checked = state.voiceAlerts,
                            onCheckedChange = { onEvent(MeEvent.SetVoiceAlerts(it)) }
                        )
                    }
                }
            }

            item(key = "group_notification", contentType = "settings_group") {
                SettingsGroup(title = stringResource(MeRes.string.me_group_notify)) {
                    SwitchRow(
                        title = stringResource(MeRes.string.me_live_notify),
                        checked = state.isLiveNotificationEnabled,
                        onCheckedChange = { onEvent(MeEvent.SetLiveNotificationEnabled(it)) }
                    )
                    GroupDivider()
                    SwitchRow(
                        title = stringResource(MeRes.string.me_lockscreen),
                        checked = state.showOnLockScreen,
                        onCheckedChange = { onEvent(MeEvent.SetShowOnLockScreen(it)) }
                    )
                    // 系统那边把提醒关了 / 降级了：说清楚是哪一项，点一下直达对应设置页
                    state.notificationHealth?.let { health ->
                        GroupDivider()
                        SettingRow(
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
                        GroupDivider()
                        SettingRow(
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

            if (!dashboard) item(key = "group_map", contentType = "settings_group") {
                SettingsGroup(title = stringResource(MeRes.string.me_group_map)) {
                    SettingRow(
                        title = stringResource(MeRes.string.me_amap_title),
                        value = state.amapKeyStatus,
                        onClick = { onEvent(MeEvent.OpenAmapKey) },
                        modifier = Modifier.testTag("row_amap_key"),
                        valueModifier = Modifier.testTag("text_amap_key_status")
                    )
                }
            }

            if (!dashboard) item(key = "group_about", contentType = "settings_group") {
                SettingsGroup(title = stringResource(MeRes.string.me_about_title)) {
                    SettingRow(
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

private fun transitCodeLabel(provider: TransitCodeProvider): String = when (provider) {
    TransitCodeProvider.ASK_ALWAYS -> "每次询问"
    TransitCodeProvider.ALIPAY -> "支付宝"
    TransitCodeProvider.UNIONPAY -> "云闪付"
}

private fun alertThresholdLabel(stops: Int): String = "提前 $stops 站"

private fun railModeLabel(mode: RailMode): String = when (mode) {
    RailMode.Horizontal -> "横排"
    RailMode.Vertical -> "竖排"
}


/** 一组设置：小号主色组标题 + 圆角卡片；行之间由调用方放 [GroupDivider] */
@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    if (isDashboard) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InstrumentLabel(title, size = 11)
            DashTile(padding = 0, gap = 0, content = content)
        }
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 4.dp)
        )
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            content = content
        )
    }
}

@Composable
private fun GroupDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )
}

/** 行的左边：标题 + 可选副标题 */
@Composable
private fun RowTexts(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = title,
            style = if (isDashboard) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

/** 可点的行：标题、副标题，右边值 + 箭头 */
@Composable
private fun SettingRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    valueColor: Color? = null,
    valueModifier: Modifier = Modifier
) {
    if (isDashboard) {
        DashRow(modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 6.dp)) {
            RowTexts(title, subtitle, Modifier.weight(1f))
            if (value != null) DashChip("$value ›", valueModifier.widthIn(max = 148.dp),
                ink = valueColor ?: MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowTexts(
            title = title,
            subtitle = subtitle,
            modifier = Modifier.weight(1f)
        )
        if (value != null) {
            Spacer(Modifier.width(12.dp))
            Text(
                text = value,
                modifier = valueModifier,
                style = MaterialTheme.typography.bodyMedium,
                color = valueColor ?: MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(4.dp))
        Icon(
            imageVector = vectorResource(Res.drawable.ic_chevron_right),
            contentDescription = null,
            tint = valueColor ?: MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

/** 开关行：整行可点 */
@Composable
private fun SwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = if (isDashboard) 4.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RowTexts(title = title, subtitle = subtitle, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(12.dp))
        TrackrSwitch(checked = checked, onCheckedChange = null)
    }
}

/** 单选对话框：点选项即选中并关闭；只有「取消」按钮 */
@Composable
private fun <T> ChoiceDialog(
    title: String,
    options: List<T>,
    selected: T,
    label: (T) -> String,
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
