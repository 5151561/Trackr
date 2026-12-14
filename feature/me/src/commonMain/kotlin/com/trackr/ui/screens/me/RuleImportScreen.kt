@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.trackr.ui.screens.me

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.TrackrBottomActionBar
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_check
import com.trackr.core.designsystem.resources.ic_place
import com.trackr.core.designsystem.resources.ic_warning
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.CustomSourceConfig
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/**
 * 「导入规则」子页：选 .json 文件或粘贴原文 → 自动校验 → 看规则要访问哪些域名、能做什么 → 可选填令牌 → 底部按钮。
 * 规则没确认过域名时，底部按钮先弹 [RulePrivacyConfirmDialog]，确认了才导入。
 *
 * @param canPickFile 平台能调起文件选择器（点了发 [RuleImportEvent.PickFile]）；不能时只能粘贴
 */
@Composable
fun RuleImportScreen(
    state: RuleImportUiState,
    onEvent: (RuleImportEvent) -> Unit,
    canPickFile: Boolean,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = { Text(text = "导入规则", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { onEvent(RuleImportEvent.Back) }) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.ic_back),
                            contentDescription = stringResource(Res.string.action_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        bottomBar = {
            TrackrBottomActionBar {
                Button(
                    onClick = { onEvent(RuleImportEvent.Submit) },
                    enabled = state.canSubmit,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("btn_import_submit")
                ) {
                    Text(
                        when {
                            state.summary == null -> "导入"
                            state.alreadyApproved -> "使用这份规则"
                            else -> "下一步：确认域名"
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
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
            if (state.urlFetchSupported) {
                item(key = "url") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        OutlinedTextField(
                            value = state.urlInput,
                            onValueChange = { onEvent(RuleImportEvent.EditUrl(it)) },
                            label = { Text("从链接获取规则") },
                            placeholder = { Text("https://example.com/rule.json") },
                            singleLine = true,
                            enabled = !state.fetchingUrl,
                            isError = state.urlError != null,
                            supportingText = state.urlError?.let { err -> { Text(err) } },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Uri,
                                imeAction = ImeAction.Go
                            ),
                            keyboardActions = KeyboardActions(onGo = { onEvent(RuleImportEvent.FetchUrl) }),
                            modifier = Modifier.weight(1f).testTag("input_rule_url")
                        )
                        FilledTonalButton(
                            onClick = { onEvent(RuleImportEvent.FetchUrl) },
                            enabled = state.canFetchUrl,
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            modifier = Modifier
                                .padding(top = 8.dp)
                                .height(56.dp)
                                .testTag("btn_fetch_rule_url")
                        ) {
                            if (state.fetchingUrl) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text("获取")
                            }
                        }
                    }
                }
            }

            if (canPickFile) {
                item(key = "pick") {
                    FilledTonalButton(
                        onClick = { onEvent(RuleImportEvent.PickFile) },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_pick_rule_file")
                    ) {
                        Text("选择 .json 文件")
                    }
                }
            }

            val fileNote = state.fileError ?: state.fileName?.let { "已载入：$it" }
            if (fileNote != null) {
                item(key = "file_note") {
                    Text(
                        text = fileNote,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (state.fileError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            item(key = "paste") {
                OutlinedTextField(
                    value = state.ruleJson,
                    onValueChange = { onEvent(RuleImportEvent.EditJson(it)) },
                    label = { Text(if (canPickFile || state.urlFetchSupported) "或粘贴规则内容" else "粘贴规则内容") },
                    placeholder = { Text("{\"schemaVersion\": 1, \"name\": \"…\", …}") },
                    minLines = 5,
                    maxLines = 10,
                    isError = state.errors.isNotEmpty(),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    trailingIcon = if (state.ruleJson.isNotEmpty()) {
                        { TextButton(onClick = { onEvent(RuleImportEvent.Clear) }) { Text("清空") } }
                    } else {
                        null
                    },
                    modifier = Modifier.fillMaxWidth().testTag("input_rule_json")
                )
            }

            item(key = "result") {
                when {
                    state.validating -> Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "正在校验规则…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    state.errors.isNotEmpty() -> RuleErrorsCard(state.errors)
                    state.summary != null -> RuleSummaryCard(state.summary, state.libraryFull)
                }
            }

            if (state.summary != null) {
                item(key = "token") {
                    OutlinedTextField(
                        value = state.token,
                        onValueChange = { onEvent(RuleImportEvent.EditToken(it)) },
                        label = { Text("访问令牌（可选）") },
                        supportingText = { Text("规则里用 {{token}} 引用，只发给这份规则的域名") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        modifier = Modifier.fillMaxWidth()
                    )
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
private fun RuleErrorsCard(errors: List<String>) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = vectorResource(Res.drawable.ic_warning),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "规则有 ${errors.size} 处问题",
                    style = MaterialTheme.typography.titleSmall
                )
            }
            errors.take(MAX_SHOWN_ERRORS).forEach { err ->
                Text(text = "• $err", style = MaterialTheme.typography.bodySmall)
            }
            if (errors.size > MAX_SHOWN_ERRORS) {
                Text(
                    text = "另有 ${errors.size - MAX_SHOWN_ERRORS} 处…",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}

private const val MAX_SHOWN_ERRORS = 4

/** 校验通过：规则名、能做什么、要访问的域名（会发定位的标出来） */
@Composable
private fun RuleSummaryCard(summary: RuleSummaryUi, libraryFull: Boolean) {
    Card(
        modifier = Modifier.fillMaxWidth().testTag("card_rule_summary"),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = vectorResource(Res.drawable.ic_check),
                    contentDescription = null,
                    tint = TrackrTheme.colors.go,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "校验通过",
                    style = MaterialTheme.typography.labelLarge,
                    color = TrackrTheme.colors.go
                )
            }
            Text(
                text = summary.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(top = 6.dp)
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.padding(top = 10.dp)
            ) {
                summary.capabilities.forEach { CapabilityChip(it) }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 14.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
            )

            Text(
                text = "会访问 ${summary.hosts.size} 个域名",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Column(
                modifier = Modifier.padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                summary.hosts.forEach { HostLine(it) }
            }

            if (libraryFull) {
                Text(
                    text = "最多存 ${CustomSourceConfig.MAX_SAVED_RULES} 份规则，先回上一页删掉一份",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(top = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun CapabilityChip(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/** 一个域名：等宽主机名，会收到定位的加一行警示 */
@Composable
private fun HostLine(host: RuleHostUi) {
    Column {
        Text(
            text = host.host,
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface
        )
        if (host.receivesLocation) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                Icon(
                    imageVector = vectorResource(Res.drawable.ic_place),
                    contentDescription = null,
                    tint = TrackrTheme.colors.warn,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "会发送定位坐标",
                    style = MaterialTheme.typography.labelSmall,
                    color = TrackrTheme.colors.warn
                )
            }
        }
        Text(
            text = "用于：${host.endpoints}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

/**
 * 导入本地规则前的域名与定位隐私二次确认弹框。
 */
@Composable
internal fun RulePrivacyConfirmDialog(
    summary: RuleSummaryUi,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val locationHosts = summary.hosts.filter { it.receivesLocation }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("确认规则访问的域名") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "规则「${summary.name}」会通过 HTTPS 访问以下域名，运行时不允许重定向或访问列表外的地址：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    summary.hosts.forEach { info ->
                        Text(
                            text = info.host,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Medium
                            ),
                            color = if (info.receivesLocation) TrackrTheme.colors.warn else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                if (locationHosts.isNotEmpty()) {
                    Text(
                        text = "其中 ${locationHosts.joinToString("、") { it.host }} 会发送定位坐标。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TrackrTheme.colors.warn
                    )
                }
                Text(
                    text = "使用附近站、定位选城或实时查车功能时，你的位置坐标将被发送至上述域名。" +
                        "这些服务由规则指向的第三方或你自己提供，Trackr 不收集、不中转，也不对其数据来源与合规性负责。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text("确认并启用") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("返回修改") }
        }
    )
}
