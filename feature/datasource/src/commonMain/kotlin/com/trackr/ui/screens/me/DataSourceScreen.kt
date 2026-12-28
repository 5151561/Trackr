@file:OptIn(ExperimentalMaterial3Api::class)

package com.trackr.ui.screens.me

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.TrackrSelectableDetailRow
import com.trackr.core.designsystem.component.TrackrSettingsListHeader
import com.trackr.core.designsystem.component.TrackrStatusHeroCard
import com.trackr.core.designsystem.component.TrackrTopBar
import com.trackr.core.designsystem.component.TrackrTopBarNavigation
import com.trackr.feature.datasource.resources.me_ds_active_bento
import com.trackr.feature.datasource.resources.me_ds_active_classic
import com.trackr.feature.datasource.resources.me_ds_detail
import com.trackr.feature.datasource.resources.me_ds_disconnect
import com.trackr.feature.datasource.resources.me_ds_other_bento_hint
import com.trackr.feature.datasource.resources.me_ds_other_bento_none_active
import com.trackr.feature.datasource.resources.me_ds_other_bento_with_active
import com.trackr.feature.datasource.resources.me_ds_other_classic
import com.trackr.feature.datasource.resources.me_ds_self_hosted
import com.trackr.feature.datasource.resources.me_ds_type_protocol
import com.trackr.feature.datasource.resources.me_ds_type_rule
import com.trackr.feature.datasource.resources.me_ds_type_rule_short
import com.trackr.core.designsystem.component.dashboard.DashChip
import com.trackr.core.designsystem.component.dashboard.DashRow
import com.trackr.core.designsystem.component.dashboard.DashTile
import com.trackr.core.designsystem.component.dashboard.InstrumentLabel
import com.trackr.core.designsystem.component.dashboard.SignalDot
import com.trackr.core.designsystem.resources.Res
import com.trackr.feature.datasource.resources.me_data_source_add
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.action_cancel
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_check
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.resources.ic_plus
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.feature.datasource.resources.Res as MeRes
import com.trackr.feature.datasource.resources.me_data_source
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/**
 * 「数据源」统一列表页（08C）：
 * - 本地 JSON 规则与自建服务一视同仁，统一呈现为数据源列表；
 * - 当前在用的数据源置顶为主卡，直接提供「停用」与「查看详情」；
 * - 其余已添加的数据源列于下方，点左侧圆点一键切换，点卡片进入详情页；
 * - 底部悬浮统一主按钮「添加数据源」。
 */
@Composable
fun DataSourceScreen(
    state: DataSourceUiState,
    onEvent: (DataSourceEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    var confirmDisconnect by rememberSaveable { mutableStateOf(false) }

    val totalCount = state.rules.size + if (state.protocolConfigured) 1 else 0
    val activeRule = state.rules.firstOrNull { it.active }
    val inactiveRules = state.rules.filterNot { it.active }
    val showInactiveProtocol = state.protocolConfigured && !state.protocolInUse
    val activeCard = when {
        activeRule != null -> Triple(
            activeRule.name,
            if (activeRule.hostCount > 1) {
                "${activeRule.hosts.substringBefore("、")} · ${activeRule.hostCount} HOSTS"
            } else {
                activeRule.hosts
            },
            Triple(
                stringResource(MeRes.string.me_ds_type_rule),
                "saved_rule_${activeRule.digest}",
                { onEvent(DataSourceEvent.OpenRuleDetail(activeRule.digest)) },
            ),
        )
        state.protocolInUse -> Triple(
            state.protocolHost.ifBlank { stringResource(MeRes.string.me_ds_self_hosted) },
            state.protocolBaseUrl,
            Triple(
                stringResource(MeRes.string.me_ds_type_protocol),
                "saved_protocol",
                { onEvent(DataSourceEvent.OpenProtocolDetail) },
            ),
        )
        else -> null
    }

    Scaffold(
        modifier = modifier,
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { MeMessageHost(state.userMessages) { onEvent(DataSourceEvent.MessageShown(it)) } },
        topBar = {
            TrackrTopBar(
                title = stringResource(MeRes.string.me_data_source),
                bentoSubtitle = if (totalCount > 0) "DATA SOURCES · $totalCount" else "DATA SOURCES",
                navigation = TrackrTopBarNavigation(
                    contentDescription = stringResource(Res.string.action_back),
                    onClick = { onEvent(DataSourceEvent.Back) },
                ),
                reserveBentoActionSlots = 1,
                containerColor = colors.background,
            )
        },
        bottomBar = {
            SettingsActionBar(
                label = stringResource(MeRes.string.me_data_source_add),
                tag = "btn_add_rule",
                leadingIcon = { Icon(vectorResource(Res.drawable.ic_plus), null, Modifier.size(20.dp)) },
            ) { onEvent(DataSourceEvent.AddRule) }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding()),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                end = 16.dp,
                bottom = 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. 当前使用中的数据源
            if (activeCard != null) {
                val (title, subtitle, meta) = activeCard
                val (typeBadge, tag, openDetail) = meta
                item(key = "active_$tag") {
                    ActiveSourceHeroTile(
                        title = title,
                        subtitle = subtitle,
                        typeBadge = typeBadge,
                        testTag = tag,
                        onDisconnect = { confirmDisconnect = true },
                        onOpenDetail = openDetail,
                    )
                }
            } else if (totalCount == 0) {
                item(key = "empty_sources") {
                    SettingsFormGroup(padding = 20, gap = 8) {
                        Text("还没有添加数据源", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "点击下方「添加数据源」，导入本地 JSON 规则或连接自建 Trackr Protocol v1 服务即可查车。",
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }

            // 2. 其他已添加的数据源（未启用规则 + 未启用自建服务）
            if (inactiveRules.isNotEmpty() || showInactiveProtocol) {
                item(key = "other_header") {
                    TrackrSettingsListHeader(
                        classicLabel = stringResource(MeRes.string.me_ds_other_classic),
                        bentoLabel = stringResource(
                            if (state.active != null) MeRes.string.me_ds_other_bento_with_active
                            else MeRes.string.me_ds_other_bento_none_active
                        ),
                        bentoHint = stringResource(MeRes.string.me_ds_other_bento_hint),
                    )
                }

                items(items = inactiveRules, key = { "inactive_rule_${it.digest}" }) { rule ->
                    InactiveSourceTile(
                        title = rule.name,
                        subtitle = rule.hosts,
                        typeBadge = stringResource(MeRes.string.me_ds_type_rule_short),
                        rowTag = "saved_rule_${rule.digest}",
                        switchTag = "switch_rule_${rule.digest}",
                        onSwitch = { onEvent(DataSourceEvent.UseRule(rule.digest)) },
                        onOpenDetail = { onEvent(DataSourceEvent.OpenRuleDetail(rule.digest)) }
                    )
                }

                if (showInactiveProtocol) {
                    item(key = "inactive_protocol") {
                        InactiveSourceTile(
                            title = state.protocolHost.ifBlank { stringResource(MeRes.string.me_ds_self_hosted) },
                            subtitle = state.protocolBaseUrl,
                            typeBadge = stringResource(MeRes.string.me_ds_type_protocol),
                            rowTag = "saved_protocol",
                            switchTag = "switch_protocol",
                            onSwitch = { onEvent(DataSourceEvent.UseProtocol) },
                            onOpenDetail = { onEvent(DataSourceEvent.OpenProtocolDetail) }
                        )
                    }
                }
            }

            // 3. 合规说明
            item(key = "disclaimer") {
                Text(
                    text = "Trackr 不内置公交数据源。\n数据来源与合规性由你自行负责。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }
    }

    val activeToStop = state.active
    if (confirmDisconnect && activeToStop != null) {
        ConfirmDialog(
            title = "停用数据源？",
            text = when {
                activeToStop.isRule -> "规则「${activeToStop.title}」会留在列表里，随时可以再选。停用后查不了实时公交。"
                else -> "会清掉自建服务的地址和令牌。停用后查不了实时公交。"
            },
            confirmLabel = "停用",
            destructive = true,
            onConfirm = {
                onEvent(DataSourceEvent.Disconnect)
                confirmDisconnect = false
            },
            onDismiss = { confirmDisconnect = false }
        )
    }
}

@Composable
private fun ActiveSourceHeroTile(
    title: String,
    subtitle: String,
    typeBadge: String,
    testTag: String,
    onDisconnect: () -> Unit,
    onOpenDetail: () -> Unit
) {
    TrackrStatusHeroCard(
        title = title,
        subtitle = subtitle,
        typeBadge = typeBadge,
        classicStatusLabel = stringResource(MeRes.string.me_ds_active_classic, typeBadge),
        bentoStatusLabel = stringResource(MeRes.string.me_ds_active_bento),
        primaryActionLabel = stringResource(MeRes.string.me_ds_detail),
        secondaryActionLabel = stringResource(MeRes.string.me_ds_disconnect),
        onPrimaryAction = onOpenDetail,
        onSecondaryAction = onDisconnect,
        modifier = Modifier.testTag(testTag),
        secondaryActionTestTag = "btn_disconnect_source",
    )
}

@Composable
private fun InactiveSourceTile(
    title: String,
    subtitle: String,
    typeBadge: String,
    rowTag: String,
    switchTag: String,
    onSwitch: () -> Unit,
    onOpenDetail: () -> Unit
) {
    TrackrSelectableDetailRow(
        title = title,
        subtitle = subtitle,
        badge = typeBadge,
        selected = false,
        onSelect = onSwitch,
        onOpenDetail = onOpenDetail,
        detailContentDescription = stringResource(MeRes.string.me_ds_detail),
        modifier = Modifier.testTag(rowTag),
        selectModifier = Modifier.testTag(switchTag),
    )
}

@Composable
internal fun ConfirmDialog(
    title: String,
    text: String,
    confirmLabel: String,
    destructive: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = if (text.isBlank()) null else {
            { Text(text) }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    confirmLabel,
                    color = if (destructive) MaterialTheme.colorScheme.error else Color.Unspecified
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } }
    )
}
