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
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.dashboard.DashChip
import com.trackr.core.designsystem.component.dashboard.DashRow
import com.trackr.core.designsystem.component.dashboard.DashTile
import com.trackr.core.designsystem.component.dashboard.DashTop
import com.trackr.core.designsystem.component.dashboard.InstrumentLabel
import com.trackr.core.designsystem.component.dashboard.SignalDot
import com.trackr.core.designsystem.component.dashboard.isDashboard
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_place
import com.trackr.core.designsystem.resources.ic_warning
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.CustomSourceConfig
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

private enum class AddSourceTab { RULE, PROTOCOL }
private enum class RuleInputMethod { URL, FILE, PASTE }

/**
 * 「添加数据源」统一页（08D）：
 * - 顶部分段切换「JSON 规则」/「自建服务」；
 * - 「JSON 规则」下用三等分大胶囊切换「链接 / 文件 / 粘贴」，校验通过后展示能力与域名隐私审计；
 * - 「自建服务」下直接填写 Trackr Protocol v1 地址与可选令牌并保存启用。
 */
@Composable
fun RuleImportScreen(
    state: RuleImportUiState,
    onEvent: (RuleImportEvent) -> Unit,
    canPickFile: Boolean,
    modifier: Modifier = Modifier
) {
    val dashboard = isDashboard
    val colors = MaterialTheme.colorScheme
    var selectedTab by rememberSaveable { mutableStateOf(AddSourceTab.RULE) }

    val availableMethods = buildList {
        if (state.urlFetchSupported) add(RuleInputMethod.URL)
        if (canPickFile) add(RuleInputMethod.FILE)
        add(RuleInputMethod.PASTE)
    }
    val defaultMethod = if (state.urlFetchSupported) RuleInputMethod.URL else RuleInputMethod.PASTE
    var selectedMethod by rememberSaveable(state.urlFetchSupported, canPickFile) { mutableStateOf(defaultMethod) }
    if (selectedMethod !in availableMethods) {
        selectedMethod = availableMethods.first()
    }

    Scaffold(
        modifier = modifier,
        containerColor = colors.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            if (dashboard) {
                DashTop(
                    title = "添加数据源",
                    subtitle = "ADD DATA SOURCE",
                    back = { onEvent(RuleImportEvent.Back) },
                    actions = { Spacer(Modifier.size(44.dp)) }
                )
            } else {
                TopAppBar(
                    title = { Text(text = "添加数据源", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = { onEvent(RuleImportEvent.Back) }) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.ic_back),
                                contentDescription = stringResource(Res.string.action_back)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.background)
                )
            }
        },
        bottomBar = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.background)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                if (selectedTab == AddSourceTab.RULE) {
                    val enabled = state.canSubmit
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(CircleShape)
                            .background(if (enabled) colors.inverseSurface else colors.surfaceVariant)
                            .clickable(enabled = enabled) { onEvent(RuleImportEvent.Submit) }
                            .testTag("btn_import_submit"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (enabled) {
                            SignalDot()
                            Spacer(Modifier.width(8.dp))
                        }
                        InstrumentLabel(
                            text = when {
                                state.summary == null -> "导入规则"
                                state.alreadyApproved -> "使用这份规则"
                                else -> "下一步：确认域名"
                            },
                            color = if (enabled) colors.inverseOnSurface else colors.onSurfaceVariant,
                            size = 12
                        )
                    }
                } else {
                    val enabled = state.canSaveProtocol
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .clip(CircleShape)
                            .background(if (enabled) colors.inverseSurface else colors.surfaceVariant)
                            .clickable(enabled = enabled) { onEvent(RuleImportEvent.SaveProtocol) }
                            .testTag("btn_save_protocol"),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (enabled) {
                            SignalDot()
                            Spacer(Modifier.width(8.dp))
                        }
                        InstrumentLabel(
                            text = "保存并使用",
                            color = if (enabled) colors.inverseOnSurface else colors.onSurfaceVariant,
                            size = 12
                        )
                    }
                }
            }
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
            // 顶部分段：JSON 规则 | 自建服务
            item(key = "source_type_tabs") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CircleShape)
                        .background(colors.surfaceVariant)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SegmentedTabButton(
                        label = "JSON 规则",
                        selected = selectedTab == AddSourceTab.RULE,
                        onClick = { selectedTab = AddSourceTab.RULE },
                        modifier = Modifier.weight(1f).testTag("tab_add_rule")
                    )
                    SegmentedTabButton(
                        label = "自建服务",
                        selected = selectedTab == AddSourceTab.PROTOCOL,
                        onClick = { selectedTab = AddSourceTab.PROTOCOL },
                        modifier = Modifier.weight(1f).testTag("tab_add_protocol")
                    )
                }
            }

            if (selectedTab == AddSourceTab.RULE) {
                // 获取方式卡：大胶囊分段（链接 / 文件 / 粘贴）+ 当前输入区
                item(key = "rule_input") {
                    DashTile(padding = 18, gap = 12) {
                        InstrumentLabel("IMPORT METHOD · 获取方式", size = 10)

                        if (availableMethods.size > 1) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(CircleShape)
                                    .background(colors.background)
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                availableMethods.forEach { method ->
                                    val label = when (method) {
                                        RuleInputMethod.URL -> "链接"
                                        RuleInputMethod.FILE -> "文件"
                                        RuleInputMethod.PASTE -> "粘贴"
                                    }
                                    val tag = when (method) {
                                        RuleInputMethod.URL -> "tab_method_url"
                                        RuleInputMethod.FILE -> "tab_method_file"
                                        RuleInputMethod.PASTE -> "tab_method_paste"
                                    }
                                    SegmentedTabButton(
                                        label = label,
                                        selected = selectedMethod == method,
                                        onClick = { selectedMethod = method },
                                        height = 40,
                                        modifier = Modifier.weight(1f).testTag(tag)
                                    )
                                }
                            }
                        }

                        when (selectedMethod) {
                            RuleInputMethod.URL -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TonalInputField(
                                        value = state.urlInput,
                                        onValueChange = { onEvent(RuleImportEvent.EditUrl(it)) },
                                        placeholder = "https://example.com/rule.json",
                                        enabled = !state.fetchingUrl,
                                        keyboardType = KeyboardType.Uri,
                                        testTag = "input_rule_url",
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .height(44.dp)
                                            .clip(CircleShape)
                                            .background(if (state.canFetchUrl) colors.inverseSurface else colors.surfaceVariant)
                                            .clickable(enabled = state.canFetchUrl) { onEvent(RuleImportEvent.FetchUrl) }
                                            .testTag("btn_fetch_rule_url")
                                            .padding(horizontal = 16.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (state.fetchingUrl) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = colors.onSurfaceVariant
                                            )
                                        } else {
                                            InstrumentLabel(
                                                text = "获取",
                                                color = if (state.canFetchUrl) colors.inverseOnSurface else colors.onSurfaceVariant,
                                                size = 11
                                            )
                                        }
                                    }
                                }
                                state.urlError?.let { err ->
                                    Text(text = err, fontSize = 11.sp, color = colors.error)
                                }
                            }

                            RuleInputMethod.FILE -> {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .clip(CircleShape)
                                        .background(colors.background)
                                        .clickable { onEvent(RuleImportEvent.PickFile) }
                                        .testTag("btn_pick_rule_file"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    InstrumentLabel("选择 .json 文件", color = colors.onSurface, size = 12)
                                }
                            }

                            RuleInputMethod.PASTE -> {
                                TonalInputField(
                                    value = state.ruleJson,
                                    onValueChange = { onEvent(RuleImportEvent.EditJson(it)) },
                                    placeholder = "{\"schemaVersion\": 1, \"name\": \"…\", …}",
                                    singleLine = false,
                                    minLines = 5,
                                    maxLines = 10,
                                    testTag = "input_rule_json"
                                )
                                if (state.ruleJson.isNotEmpty()) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(colors.background)
                                                .clickable { onEvent(RuleImportEvent.Clear) }
                                                .padding(horizontal = 12.dp, vertical = 5.dp)
                                        ) {
                                            InstrumentLabel("清空", color = colors.onSurfaceVariant, size = 10)
                                        }
                                    }
                                }
                            }
                        }

                        val fileNote = state.fileError ?: state.fileName?.let { "已载入：$it" }
                        if (fileNote != null) {
                            DashRow {
                                SignalDot(if (state.fileError != null) colors.error else TrackrTheme.colors.go)
                                Text(
                                    text = fileNote,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (state.fileError != null) colors.error else colors.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                if (state.ruleJson.isNotEmpty()) {
                                    InstrumentLabel(
                                        text = "清空",
                                        modifier = Modifier
                                            .clickable { onEvent(RuleImportEvent.Clear) }
                                            .padding(horizontal = 4.dp, vertical = 2.dp),
                                        size = 10
                                    )
                                }
                            }
                        }
                    }
                }

                // 校验状态 / 错误 / 摘要
                item(key = "result") {
                    when {
                        state.validating -> DashTile(padding = 16, gap = 0) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                Spacer(Modifier.width(10.dp))
                                InstrumentLabel("正在校验规则…", size = 11)
                            }
                        }
                        state.errors.isNotEmpty() -> RuleErrorsCard(state.errors)
                        state.summary != null -> RuleSummaryCard(state.summary, state.libraryFull)
                    }
                }

                // 可选访问令牌
                if (state.summary != null) {
                    item(key = "token") {
                        DashTile(padding = 18, gap = 10) {
                            InstrumentLabel("ACCESS TOKEN · 访问令牌（可选）", size = 10)
                            TonalInputField(
                                value = state.token,
                                onValueChange = { onEvent(RuleImportEvent.EditToken(it)) },
                                placeholder = "留空或输入 {{token}}",
                                isPassword = true,
                                testTag = "input_rule_token"
                            )
                            Text(
                                text = "规则里用 {{token}} 引用，只发给这份规则的域名",
                                fontSize = 11.sp,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                // 自建服务表单（统一添加页内）
                item(key = "protocol_add") {
                    DashTile(padding = 18, gap = 14) {
                        InstrumentLabel("SELF-HOSTED · TRACKR PROTOCOL V1", size = 10)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            InstrumentLabel("ENDPOINT URL · 服务地址", size = 10)
                            TonalInputField(
                                value = state.protocolBaseUrl,
                                onValueChange = { onEvent(RuleImportEvent.EditProtocolBaseUrl(it)) },
                                placeholder = "https://example.com/trackr",
                                keyboardType = KeyboardType.Uri,
                                testTag = "input_base_url"
                            )
                            if (state.protocolUrlError) {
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
                                value = state.protocolToken,
                                onValueChange = { onEvent(RuleImportEvent.EditProtocolToken(it)) },
                                placeholder = "留空表示不需要令牌",
                                isPassword = true,
                                testTag = "input_protocol_token"
                            )
                        }
                    }
                }
            }
        }
    }

    val summary = state.summary
    if (state.confirming && summary != null) {
        RulePrivacyConfirmDialog(
            summary = summary,
            onConfirm = { onEvent(RuleImportEvent.ConfirmHosts) },
            onDismiss = { onEvent(RuleImportEvent.DismissConfirm) }
        )
    }
}

@Composable
private fun SegmentedTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Int = 38
) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = modifier
            .height(height.dp)
            .clip(CircleShape)
            .background(if (selected) colors.inverseSurface else colors.surfaceVariant.copy(alpha = 0f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        InstrumentLabel(
            text = label,
            color = if (selected) colors.inverseOnSurface else colors.onSurfaceVariant,
            size = 11
        )
    }
}

@Composable
private fun RuleErrorsCard(errors: List<String>) {
    val colors = MaterialTheme.colorScheme
    DashTile(color = colors.errorContainer, padding = 16, gap = 6) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = vectorResource(Res.drawable.ic_warning),
                contentDescription = null,
                tint = colors.onErrorContainer,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "规则有 ${errors.size} 处问题",
                style = MaterialTheme.typography.titleSmall,
                color = colors.onErrorContainer
            )
        }
        errors.take(MAX_SHOWN_ERRORS).forEach { err ->
            Text(text = "• $err", style = MaterialTheme.typography.bodySmall, color = colors.onErrorContainer)
        }
        if (errors.size > MAX_SHOWN_ERRORS) {
            Text(
                text = "另有 ${errors.size - MAX_SHOWN_ERRORS} 处…",
                style = MaterialTheme.typography.labelSmall,
                color = colors.onErrorContainer
            )
        }
    }
}

private const val MAX_SHOWN_ERRORS = 4

@Composable
private fun RuleSummaryCard(summary: RuleSummaryUi, libraryFull: Boolean) {
    val colors = MaterialTheme.colorScheme
    DashTile(modifier = Modifier.testTag("card_rule_summary"), padding = 18, gap = 12) {
        DashRow {
            Text(
                text = summary.name,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.onSurface,
                modifier = Modifier.weight(1f)
            )
            InstrumentLabel("校验通过", color = TrackrTheme.colors.go, size = 10)
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            summary.capabilities.forEach { cap ->
                DashChip(label = cap, background = colors.background, ink = colors.onSurface, size = 10)
            }
        }

        HorizontalDivider(color = colors.background)

        InstrumentLabel("DOMAINS · 将访问 ${summary.hosts.size} 个域名", size = 10)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            summary.hosts.forEach { host ->
                DomainAuditRow(host = host.host, receivesLocation = host.receivesLocation)
            }
        }

        if (libraryFull) {
            Text(
                text = "规则最多存 ${CustomSourceConfig.MAX_SAVED_RULES} 份，请先在数据源列表里删掉一份再导入。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.error
            )
        }
    }
}

/** 域名与定位隐私二次确认弹框：列出所有将要请求的域名，以及哪些接口会发用户坐标 */
@Composable
private fun RulePrivacyConfirmDialog(
    summary: RuleSummaryUi,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val sendsLocation = summary.hosts.any { it.receivesLocation }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("确认规则访问的域名") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "规则「${summary.name}」会向以下域名发送请求：",
                    style = MaterialTheme.typography.bodyMedium
                )
                summary.hosts.forEach { host ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = host.host,
                            style = MaterialTheme.typography.bodyMedium,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = buildString {
                                append(host.endpoints)
                                if (host.receivesLocation) append(" · 会发送定位坐标")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (host.receivesLocation) TrackrTheme.colors.warn else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (sendsLocation) {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.ic_place),
                            contentDescription = null,
                            tint = TrackrTheme.colors.warn,
                            modifier = Modifier.padding(top = 2.dp).size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "你的位置坐标将被发送至上述域名（用于附近站点或定位选城）。",
                            style = MaterialTheme.typography.bodySmall,
                            color = TrackrTheme.colors.warn
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("确认并启用") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
