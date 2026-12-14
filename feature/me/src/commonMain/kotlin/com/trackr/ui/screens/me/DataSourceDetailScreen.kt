@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.trackr.ui.screens.me

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.dashboard.DashChip
import com.trackr.core.designsystem.component.dashboard.DashIcon
import com.trackr.core.designsystem.component.dashboard.DashRow
import com.trackr.core.designsystem.component.dashboard.DashTile
import com.trackr.core.designsystem.component.dashboard.DashTop
import com.trackr.core.designsystem.component.dashboard.InstrumentLabel
import com.trackr.core.designsystem.component.dashboard.SignalDot
import com.trackr.core.designsystem.component.dashboard.isDashboard
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_delete
import com.trackr.core.designsystem.theme.TrackrTheme
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

private val TonalFieldShape = RoundedCornerShape(16.dp)

/**
 * 「数据源详情」页（08E）：
 * - [ruleDigest] 非空：展示本地 JSON 规则的状态、能力、域名隐私清单、内联令牌编辑与删除；
 * - [ruleDigest] 为 null：展示自建 Trackr Protocol v1 服务的状态、内联地址/令牌编辑与删除。
 */
@Composable
fun DataSourceDetailScreen(
    ruleDigest: String?,
    state: DataSourceUiState,
    onEvent: (DataSourceEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    val dashboard = isDashboard
    val colors = MaterialTheme.colorScheme
    val rule = ruleDigest?.let { digest -> state.rules.firstOrNull { it.digest == digest } }
    val isProtocol = ruleDigest == null

    var confirmDelete by rememberSaveable(ruleDigest) { mutableStateOf(false) }
    var confirmDisconnect by rememberSaveable(ruleDigest) { mutableStateOf(false) }
    var ruleTokenInput by rememberSaveable(rule?.digest, rule?.token) { mutableStateOf(rule?.token.orEmpty()) }

    val pageTitle = when {
        rule != null -> rule.name
        isProtocol -> state.protocolHost.ifBlank { "自建服务" }
        else -> "数据源详情"
    }
    val pageSubtitle = when {
        rule != null -> "JSON RULE · SCHEMA V1"
        isProtocol -> "SELF-HOSTED · PROTOCOL V1"
        else -> "DATA SOURCE"
    }
    val isActive = when {
        rule != null -> rule.active
        isProtocol -> state.protocolInUse
        else -> false
    }
    val canDelete = rule != null || (isProtocol && state.protocolConfigured)

    Scaffold(
        modifier = modifier,
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { MeMessageHost(state.userMessages) { onEvent(DataSourceEvent.MessageShown(it)) } },
        topBar = {
            if (dashboard) {
                DashTop(
                    title = pageTitle,
                    subtitle = pageSubtitle,
                    back = { onEvent(DataSourceEvent.Back) },
                    actions = {
                        if (canDelete) {
                            DashIcon(
                                icon = Res.drawable.ic_delete,
                                label = "删除",
                                modifier = Modifier.testTag("btn_delete_source"),
                                tint = colors.error,
                                onClick = { confirmDelete = true }
                            )
                        } else {
                            Spacer(Modifier.size(44.dp))
                        }
                    }
                )
            } else {
                TopAppBar(
                    title = {
                        Text(
                            text = pageTitle,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { onEvent(DataSourceEvent.Back) }) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.ic_back),
                                contentDescription = stringResource(Res.string.action_back)
                            )
                        }
                    },
                    actions = {
                        if (canDelete) {
                            IconButton(
                                onClick = { confirmDelete = true },
                                modifier = Modifier.testTag("btn_delete_source")
                            ) {
                                Icon(
                                    imageVector = vectorResource(Res.drawable.ic_delete),
                                    contentDescription = "删除",
                                    tint = colors.error
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
                )
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = innerPadding.calculateTopPadding() + 8.dp,
                end = 16.dp,
                bottom = innerPadding.calculateBottomPadding() + 32.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (rule == null && !isProtocol) {
                item(key = "not_found") {
                    DashTile(padding = 20, gap = 6) {
                        InstrumentLabel("NOT FOUND", size = 11)
                        Text("这份规则已不存在或已被删除。", fontSize = 14.sp, color = colors.onSurfaceVariant)
                    }
                }
                return@LazyColumn
            }

            // 1. 状态与一键启用/停用卡
            item(key = "status") {
                if (isActive) {
                    val ink = colors.inverseOnSurface
                    DashTile(inverse = true, padding = 18, gap = 0) {
                        DashRow {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SignalDot()
                                    InstrumentLabel("ACTIVE · 使用中", color = ink, size = 11)
                                }
                                InstrumentLabel(
                                    text = "当前正用于全部实时公交查询",
                                    color = ink.copy(alpha = 0.68f),
                                    size = 10
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(ink.copy(alpha = 0.14f))
                                    .clickable { confirmDisconnect = true }
                                    .testTag("btn_disconnect_source")
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                InstrumentLabel("停用", color = ink, size = 11)
                            }
                        }
                    }
                } else {
                    DashTile(padding = 18, gap = 0) {
                        DashRow {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    SignalDot(colors.outline)
                                    InstrumentLabel("INACTIVE · 未启用", color = colors.onSurface, size = 11)
                                }
                                InstrumentLabel("点击右侧按钮切换为当前数据源", size = 10)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(colors.inverseSurface)
                                    .clickable {
                                        if (rule != null) onEvent(DataSourceEvent.UseRule(rule.digest))
                                        else onEvent(DataSourceEvent.UseProtocol)
                                    }
                                    .testTag("btn_activate_source")
                                    .padding(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                InstrumentLabel("设为使用中", color = colors.inverseOnSurface, size = 11)
                            }
                        }
                    }
                }
            }

            // 2. 规则详情 or 自建服务详情
            if (rule != null) {
                item(key = "capabilities_and_domains") {
                    DashTile(padding = 18, gap = 14) {
                        val summary = rule.summary
                        if (summary != null && summary.capabilities.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                InstrumentLabel("CAPABILITIES · 支持能力", size = 10)
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    summary.capabilities.forEach { cap ->
                                        DashChip(
                                            label = cap,
                                            background = colors.background,
                                            ink = colors.onSurface,
                                            size = 10
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = colors.background)
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            InstrumentLabel("DOMAINS · 允许访问的域名", size = 10)
                            if (summary != null && summary.hosts.isNotEmpty()) {
                                summary.hosts.forEach { host ->
                                    DomainAuditRow(host = host.host, receivesLocation = host.receivesLocation)
                                }
                            } else {
                                rule.hosts.split("、").filter { it.isNotBlank() }.forEach { host ->
                                    DomainAuditRow(host = host, receivesLocation = false)
                                }
                            }
                        }
                    }
                }

                // 3. 内联访问令牌编辑（无需弹出 AlertDialog）
                item(key = "rule_token") {
                    val tokenChanged = ruleTokenInput.trim() != rule.token
                    DashTile(padding = 18, gap = 12) {
                        DashRow {
                            InstrumentLabel("ACCESS TOKEN · 访问令牌", Modifier.weight(1f), size = 10)
                            if (rule.token.isNotBlank()) {
                                InstrumentLabel("已配置", color = TrackrTheme.colors.go, size = 10)
                            }
                        }
                        TonalInputField(
                            value = ruleTokenInput,
                            onValueChange = { ruleTokenInput = it },
                            placeholder = "留空或输入 {{token}}",
                            isPassword = true,
                            testTag = "input_detail_rule_token"
                        )
                        DashRow {
                            Text(
                                text = "通过 {{token}} 引用，留空保存可清除",
                                fontSize = 11.sp,
                                color = colors.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (tokenChanged) colors.inverseSurface else colors.surfaceVariant)
                                    .clickable(enabled = tokenChanged) {
                                        onEvent(DataSourceEvent.SetRuleToken(rule.digest, ruleTokenInput))
                                    }
                                    .testTag("btn_save_rule_token")
                                    .padding(horizontal = 16.dp, vertical = 7.dp)
                            ) {
                                InstrumentLabel(
                                    text = "保存",
                                    color = if (tokenChanged) colors.inverseOnSurface else colors.onSurfaceVariant,
                                    size = 11
                                )
                            }
                        }
                    }
                }
            } else {
                // 自建服务内联编辑
                item(key = "protocol_edit") {
                    DashTile(padding = 18, gap = 14) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            InstrumentLabel("ENDPOINT URL · 服务地址", size = 10)
                            TonalInputField(
                                value = state.baseUrlInput,
                                onValueChange = { onEvent(DataSourceEvent.EditBaseUrl(it)) },
                                placeholder = "https://example.com/trackr",
                                keyboardType = KeyboardType.Uri,
                                testTag = "input_base_url"
                            )
                            if (state.baseUrlError) {
                                Text(
                                    text = "需为 https:// 开头的地址",
                                    fontSize = 11.sp,
                                    color = colors.error
                                )
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            InstrumentLabel("ACCESS TOKEN · 访问令牌（可选）", size = 10)
                            TonalInputField(
                                value = state.protocolTokenInput,
                                onValueChange = { onEvent(DataSourceEvent.EditProtocolToken(it)) },
                                placeholder = "留空表示不需要令牌",
                                isPassword = true,
                                testTag = "input_protocol_token"
                            )
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (state.canSaveProtocol) colors.inverseSurface else colors.surfaceVariant)
                                    .clickable(enabled = state.canSaveProtocol) { onEvent(DataSourceEvent.SaveProtocol) }
                                    .testTag("btn_save_protocol")
                                    .padding(horizontal = 20.dp, vertical = 10.dp)
                            ) {
                                InstrumentLabel(
                                    text = if (state.protocolInUse) "保存" else "保存并使用",
                                    color = if (state.canSaveProtocol) colors.inverseOnSurface else colors.onSurfaceVariant,
                                    size = 11
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmDelete) {
        ConfirmDialog(
            title = if (rule != null) "删除规则「${rule.name}」？" else "删除自建服务？",
            text = when {
                rule != null && rule.active -> "这份规则正在使用，删除后要重新导入或换一个数据源才能查车。"
                rule != null -> "删除后要用的话得重新导入。"
                state.protocolInUse -> "会清掉自建服务的地址和令牌，删除后查不了实时公交。"
                else -> "会清掉已保存的自建服务地址和令牌。"
            },
            confirmLabel = "删除",
            destructive = true,
            onConfirm = {
                confirmDelete = false
                if (rule != null) onEvent(DataSourceEvent.DeleteRule(rule.digest))
                else onEvent(DataSourceEvent.DeleteProtocol)
            },
            onDismiss = { confirmDelete = false }
        )
    }

    if (confirmDisconnect && isActive) {
        ConfirmDialog(
            title = "停用数据源？",
            text = if (rule != null) {
                "规则「${rule.name}」会留在列表里，随时可以再选。停用后查不了实时公交。"
            } else {
                "会清掉自建服务的地址和令牌。停用后查不了实时公交。"
            },
            confirmLabel = "停用",
            destructive = true,
            onConfirm = {
                confirmDisconnect = false
                onEvent(DataSourceEvent.Disconnect)
            },
            onDismiss = { confirmDisconnect = false }
        )
    }
}

@Composable
internal fun DomainAuditRow(host: String, receivesLocation: Boolean) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(TonalFieldShape)
            .background(colors.background)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = host,
            fontSize = 12.sp,
            fontFamily = FontFamily.Monospace,
            color = colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (receivesLocation) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.inverseSurface)
                    .padding(horizontal = 8.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                SignalDot(modifier = Modifier.size(6.dp))
                InstrumentLabel("发送定位", color = colors.inverseOnSurface, size = 9)
            }
        }
    }
}

@Composable
internal fun TonalInputField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 8,
    isPassword: Boolean = false,
    keyboardType: KeyboardType = if (isPassword) KeyboardType.Password else KeyboardType.Text,
    testTag: String? = null
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(TonalFieldShape)
            .background(colors.background)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart
    ) {
        if (value.isEmpty()) {
            Text(
                text = placeholder,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                color = colors.onSurfaceVariant,
                maxLines = if (singleLine) 1 else 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            minLines = minLines,
            maxLines = maxLines,
            textStyle = TextStyle(
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                color = colors.onSurface
            ),
            cursorBrush = SolidColor(colors.onSurface),
            visualTransformation = if (isPassword) PasswordVisualTransformation() else VisualTransformation.None,
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
        )
    }
}
