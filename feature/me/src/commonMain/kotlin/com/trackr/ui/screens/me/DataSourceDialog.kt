package com.trackr.ui.screens.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.network.provider.rule.RuleInspection
import com.trackr.core.network.provider.rule.RuleValidationResult
import com.trackr.core.network.provider.rule.RuleValidator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** 「数据源」那一行右侧的状态文字：没接入写「未接入」，接入了显示服务主机名或规则名称 */
internal fun customSourceLabel(config: CustomSourceConfig): String {
    if (!config.isConfigured) return "未接入"
    return when (config.mode) {
        CustomSourceMode.PROTOCOL_V1 -> config.normalizedBaseUrl
            .substringAfter("://")
            .substringBefore('/')
            .ifBlank { "已接入" }
        CustomSourceMode.LOCAL_RULE -> {
            val label = config.ruleName.trim().ifBlank { config.approvedHosts.firstOrNull().orEmpty() }
            if (label.isBlank()) "本地规则" else "规则：$label"
        }
    }
}

/**
 * 保存「标准协议」页签：只改协议地址和令牌，本地规则字段原样保留。
 * 地址留空时不切换模式：正在用协议模式就等于断开，只是切过来看一眼就不影响当前在用的规则。
 */
internal fun saveProtocolSource(current: CustomSourceConfig, baseUrl: String, token: String): CustomSourceConfig {
    val edited = current.copy(baseUrl = baseUrl, token = token)
    return if (baseUrl.isBlank()) edited else edited.copy(mode = CustomSourceMode.PROTOCOL_V1)
}

/**
 * 「本地规则」页签留空保存：清掉规则字段，协议地址原样保留，也不切换模式
 * （正在用规则模式就等于断开，只是切过来看一眼就不影响当前在用的协议服务）。
 */
internal fun clearRuleSource(current: CustomSourceConfig, token: String): CustomSourceConfig =
    current.copy(
        token = token,
        ruleJson = "",
        ruleName = "",
        ruleDigest = "",
        approvedHostsCsv = "",
        privacyConfirmed = false
    )

/** 用户确认过域名后启用规则：切到规则模式，协议地址原样保留 */
internal fun approvedRuleSource(
    current: CustomSourceConfig,
    token: String,
    ruleJson: String,
    inspection: RuleInspection
): CustomSourceConfig = current.copy(
    mode = CustomSourceMode.LOCAL_RULE,
    token = token,
    ruleJson = ruleJson.trim(),
    ruleName = inspection.ruleName,
    ruleDigest = inspection.digest,
    approvedHostsCsv = inspection.approvedHostsCsv,
    privacyConfirmed = true
)

/**
 * 规则原文最长 256 KB，按 UTF-16 写进 Bundle 会翻倍，打开文件选择器时 Activity 保存状态可能超出 Binder 上限而崩溃。
 * 超过这个长度就不存，界面重建后回到已保存的规则（粘贴的长规则需要重新粘贴）。
 */
private const val MAX_SAVED_RULE_CHARS = 32 * 1024

private val RuleTextSaver = Saver<MutableState<String>, String>(
    save = { state -> state.value.takeIf { it.length <= MAX_SAVED_RULE_CHARS } },
    restore = { mutableStateOf(it) }
)

/** 输入停下这么久才校验（首次打开已有规则不等） */
private const val RULE_VALIDATION_DEBOUNCE_MS = 300L

/** 某一版规则原文的校验结果；原文和输入框不一致说明结果已过期 */
private class RuleCheck(val json: String, val result: RuleValidationResult)

/**
 * 「我的 → 数据源」：支持两种用户自行接入模式：
 * 1. 标准协议（v1）：填写自己部署的、实现了 Trackr 数据源协议（docs/provider-api.md）的服务地址；
 * 2. 本地规则：直接导入或粘贴声明式 JSON 规则（docs/rule-schema-v1.md），导入前列出所有目标域名并做定位隐私二次确认。
 */
@Composable
internal fun CustomSourceDialog(
    current: CustomSourceConfig,
    onSave: (CustomSourceConfig) -> Unit,
    onDismiss: () -> Unit,
    validationDispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    var mode by rememberSaveable { mutableStateOf(current.mode) }
    var baseUrl by rememberSaveable { mutableStateOf(current.baseUrl) }
    var token by rememberSaveable { mutableStateOf(current.token) }
    var ruleJson by rememberSaveable(saver = RuleTextSaver) { mutableStateOf(current.ruleJson) }
    var importFeedback by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingInspection by remember { mutableStateOf<RuleInspection?>(null) }

    val filePicker = rememberJsonFilePicker { result ->
        when (result) {
            is JsonFilePickResult.Content -> {
                ruleJson = result.text
                importFeedback = result.displayName?.let { "已载入文件：$it" } ?: "已载入规则文件"
            }
            is JsonFilePickResult.Error -> {
                importFeedback = result.message
            }
        }
    }

    val protocolCandidate = CustomSourceConfig(
        mode = CustomSourceMode.PROTOCOL_V1,
        baseUrl = baseUrl,
        token = token
    )
    val urlError = baseUrl.isNotBlank() && !protocolCandidate.isConfigured

    // 解析 + SHA-256 最多 256 KB，放到后台线程并防抖，不在组合里同步做
    val ruleCheck by produceState<RuleCheck?>(initialValue = null, ruleJson) {
        if (ruleJson.isBlank()) {
            value = null
            return@produceState
        }
        if (value != null) delay(RULE_VALIDATION_DEBOUNCE_MS)
        val json = ruleJson
        val result = withContext(validationDispatcher) { RuleValidator.inspect(json) }
        value = RuleCheck(json, result)
    }
    // 只认和输入框当前内容一致的结果，避免拿旧规则的摘要保存新规则
    val ruleValidation = ruleCheck?.takeIf { it.json == ruleJson }?.result
    val ruleValidating = ruleJson.isNotBlank() && ruleValidation == null
    val validInspection = (ruleValidation as? RuleValidationResult.Valid)?.inspection
    val ruleErrors = (ruleValidation as? RuleValidationResult.Invalid)?.errors.orEmpty()

    val canSubmit = when (mode) {
        CustomSourceMode.PROTOCOL_V1 -> baseUrl.isBlank() || protocolCandidate.isConfigured
        CustomSourceMode.LOCAL_RULE -> ruleJson.isBlank() || validInspection != null
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("数据源") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                DataSourceModeSwitcher(
                    selected = mode,
                    onSelect = { mode = it }
                )

                when (mode) {
                    CustomSourceMode.PROTOCOL_V1 -> {
                        Text(
                            text = "Trackr 不内置任何实时公交数据源。请填写你自己部署的、实现了 Trackr 数据源协议（v1）的服务地址；" +
                                "数据来源及其合规性由你自行负责。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = baseUrl,
                            onValueChange = { baseUrl = it },
                            label = { Text("服务地址") },
                            placeholder = { Text("https://example.com/trackr") },
                            singleLine = true,
                            isError = urlError,
                            supportingText = if (urlError) {
                                { Text("需为 https:// 开头的地址") }
                            } else {
                                null
                            },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = token,
                            onValueChange = { token = it },
                            label = { Text("访问令牌（可选）") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    CustomSourceMode.LOCAL_RULE -> {
                        Text(
                            text = "导入或粘贴本地声明式 JSON 规则（Schema v1），无需自建中转服务。仅支持 HTTPS，保存前会列出全部访问域名供你确认。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (filePicker != null) {
                                OutlinedButton(onClick = filePicker) {
                                    Text("导入 .json 文件")
                                }
                            }
                            if (ruleJson.isNotBlank()) {
                                TextButton(
                                    onClick = {
                                        ruleJson = ""
                                        importFeedback = null
                                    }
                                ) {
                                    Text("清空")
                                }
                            }
                        }
                        if (!importFeedback.isNullOrBlank()) {
                            Text(
                                text = importFeedback!!,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        OutlinedTextField(
                            value = ruleJson,
                            onValueChange = {
                                ruleJson = it
                                importFeedback = null
                            },
                            label = { Text("JSON 规则内容") },
                            placeholder = { Text("{\"schemaVersion\": 1, \"name\": \"...\", ...}") },
                            minLines = 4,
                            maxLines = 8,
                            isError = ruleErrors.isNotEmpty(),
                            textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_rule_json")
                        )
                        if (ruleValidating) {
                            Text(
                                text = "正在校验规则…",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else if (ruleErrors.isNotEmpty()) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    ruleErrors.take(4).forEach { err ->
                                        Text(
                                            text = "• $err",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                    if (ruleErrors.size > 4) {
                                        Text(
                                            text = "另有 ${ruleErrors.size - 4} 项错误…",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                        } else if (validInspection != null) {
                            RuleSummaryCard(validInspection)
                        }
                        OutlinedTextField(
                            value = token,
                            onValueChange = { token = it },
                            label = { Text("访问令牌（可选，对应 {{token}}）") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when (mode) {
                        CustomSourceMode.PROTOCOL_V1 -> onSave(saveProtocolSource(current, baseUrl, token))
                        CustomSourceMode.LOCAL_RULE -> {
                            val inspection = validInspection
                            if (ruleJson.isBlank()) {
                                onSave(clearRuleSource(current, token))
                            } else if (inspection != null) {
                                val alreadyApproved = current.mode == CustomSourceMode.LOCAL_RULE &&
                                    current.privacyConfirmed &&
                                    current.ruleDigest == inspection.digest &&
                                    current.approvedHostsCsv == inspection.approvedHostsCsv
                                if (alreadyApproved) {
                                    onSave(approvedRuleSource(current, token, ruleJson, inspection))
                                } else {
                                    pendingInspection = inspection
                                }
                            }
                        }
                    }
                },
                enabled = canSubmit
            ) {
                val actionLabel = if (
                    mode == CustomSourceMode.LOCAL_RULE &&
                    validInspection != null &&
                    !(current.mode == CustomSourceMode.LOCAL_RULE &&
                        current.privacyConfirmed &&
                        current.ruleDigest == validInspection.digest)
                ) {
                    "下一步"
                } else {
                    "保存"
                }
                Text(actionLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )

    val toConfirm = pendingInspection
    if (toConfirm != null) {
        RulePrivacyConfirmDialog(
            inspection = toConfirm,
            onConfirm = {
                pendingInspection = null
                onSave(approvedRuleSource(current, token, ruleJson, toConfirm))
            },
            onDismiss = { pendingInspection = null }
        )
    }
}

@Composable
private fun DataSourceModeSwitcher(
    selected: CustomSourceMode,
    onSelect: (CustomSourceMode) -> Unit
) {
    val modes = listOf(
        CustomSourceMode.PROTOCOL_V1 to "标准协议",
        CustomSourceMode.LOCAL_RULE to "本地规则"
    )
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            modes.forEach { (itemMode, label) ->
                val isSelected = selected == itemMode
                Surface(
                    onClick = { onSelect(itemMode) },
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RuleSummaryCard(inspection: RuleInspection) {
    val caps = buildList {
        if (inspection.capabilities.nearby) add("附近站")
        if (inspection.capabilities.geocode) add("定位选城")
        if (inspection.capabilities.timetable) add("时刻表")
        if (inspection.capabilities.listAllLines) add("全部线路")
    }.ifEmpty { listOf("基础查车") }

    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "校验通过：${inspection.ruleName}",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
            Text(
                text = "目标域名 ${inspection.hosts.size} 个 · 能力：${caps.joinToString(" / ")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

/**
 * 导入本地规则前的域名与定位隐私二次确认弹框。
 */
@Composable
internal fun RulePrivacyConfirmDialog(
    inspection: RuleInspection,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("确认规则访问的域名") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "规则「${inspection.ruleName}」将会通过 HTTPS 访问以下域名（运行时不允许重定向或访问列表外的地址）：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        inspection.hosts.forEachIndexed { idx, info ->
                            if (idx > 0) HorizontalDivider()
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = info.host,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val tag = if (info.receivesLocation) {
                                    "会发送定位坐标 · 端点：${info.endpoints.joinToString(", ")}"
                                } else {
                                    "端点：${info.endpoints.joinToString(", ")}"
                                }
                                Text(
                                    text = tag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (info.receivesLocation) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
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
