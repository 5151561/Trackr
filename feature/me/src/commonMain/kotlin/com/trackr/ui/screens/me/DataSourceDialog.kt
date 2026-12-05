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
import androidx.compose.material3.RadioButton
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
import com.trackr.core.model.SavedRule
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
 * 保存「标准协议」页签：只改协议地址和令牌，本地规则（含已导入的规则列表）原样保留。
 * 地址留空时不切换模式：正在用协议模式就等于断开，只是切过来看一眼就不影响当前在用的规则（连规则的令牌也不动）。
 */
internal fun saveProtocolSource(current: CustomSourceConfig, baseUrl: String, token: String): CustomSourceConfig {
    if (baseUrl.isBlank() && current.mode == CustomSourceMode.LOCAL_RULE) return current.copy(baseUrl = baseUrl)
    val edited = current.copy(baseUrl = baseUrl, token = token)
    return if (baseUrl.isBlank()) edited else edited.copy(mode = CustomSourceMode.PROTOCOL_V1)
}

/**
 * 「本地规则」页签什么都没选就保存：不用规则了。已导入的规则列表留着（[library]：去掉删掉的那些），
 * 协议地址原样保留，也不切换模式（正在用规则模式就等于断开，只是切过来看一眼就不影响当前在用的协议服务）。
 */
internal fun clearRuleSource(
    current: CustomSourceConfig,
    library: List<SavedRule> = current.ruleLibrary
): CustomSourceConfig =
    current.copy(
        // 规则的令牌跟着规则走；协议在用时令牌是协议的，不动
        token = if (current.mode == CustomSourceMode.LOCAL_RULE) "" else current.token,
        ruleJson = "",
        ruleName = "",
        ruleDigest = "",
        approvedHostsCsv = "",
        privacyConfirmed = false,
        savedRules = library
    )

/** 切到已导入的某份规则（导入时已确认过域名）：切到规则模式，协议地址原样保留 */
internal fun activateSavedRule(
    current: CustomSourceConfig,
    rule: SavedRule,
    library: List<SavedRule> = current.ruleLibrary
): CustomSourceConfig {
    val updated = library.map { if (it.ruleDigest == rule.ruleDigest) rule else it }
        .let { if (it.any { r -> r.ruleDigest == rule.ruleDigest }) it else it + rule }
    return current.copy(
        mode = CustomSourceMode.LOCAL_RULE,
        token = rule.token,
        ruleJson = rule.ruleJson,
        ruleName = rule.ruleName,
        ruleDigest = rule.ruleDigest,
        approvedHostsCsv = rule.approvedHostsCsv,
        privacyConfirmed = true,
        savedRules = updated
    )
}

/** 用户确认过域名后启用新导入的规则：加进规则列表（同一份规则重复导入只替换那一条）并切过去 */
internal fun approvedRuleSource(
    current: CustomSourceConfig,
    token: String,
    ruleJson: String,
    inspection: RuleInspection,
    library: List<SavedRule> = current.ruleLibrary
): CustomSourceConfig = activateSavedRule(
    current = current,
    rule = SavedRule(
        ruleJson = ruleJson.trim(),
        ruleName = inspection.ruleName,
        ruleDigest = inspection.digest,
        approvedHostsCsv = inspection.approvedHostsCsv,
        token = token.trim()
    ),
    library = library
)

/** 这份规则（按摘要和域名）在列表里已经确认过：再导入同一份不用再确认一遍 */
internal fun isRuleApproved(library: List<SavedRule>, inspection: RuleInspection): Boolean =
    library.any { it.ruleDigest == inspection.digest && it.approvedHostsCsv == inspection.approvedHostsCsv }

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
 *    可以导入多份（最多 [CustomSourceConfig.MAX_SAVED_RULES] 份），在「已导入的规则」里选一份保存就切过去，各份规则的令牌分开存。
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
    // 协议和规则的令牌分开填：规则的令牌跟着规则存，切规则时换成那份规则自己的
    var token by rememberSaveable {
        mutableStateOf(if (current.mode == CustomSourceMode.PROTOCOL_V1) current.token else "")
    }
    var ruleJson by rememberSaveable(saver = RuleTextSaver) { mutableStateOf("") }
    var importFeedback by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingInspection by remember { mutableStateOf<RuleInspection?>(null) }

    // 已导入的规则：删掉的先记摘要，点「保存」才真的删
    val fullLibrary = remember(current) { current.ruleLibrary }
    var removedDigests by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val library = fullLibrary.filterNot { it.ruleDigest in removedDigests }
    var selectedDigest by rememberSaveable {
        mutableStateOf(current.ruleDigest.takeIf { current.mode == CustomSourceMode.LOCAL_RULE && current.isConfigured })
    }
    val selectedRule = library.firstOrNull { it.ruleDigest == selectedDigest }
    // 列表空时直接显示导入框；有规则时点「添加规则」才显示
    var addingRule by rememberSaveable { mutableStateOf(fullLibrary.isEmpty()) }
    val showEditor = addingRule || library.isEmpty()
    var ruleToken by rememberSaveable { mutableStateOf(selectedRule?.token.orEmpty()) }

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
    // 列表满了只能替换已有的同一份规则
    val libraryFull = validInspection != null &&
        library.none { it.ruleDigest == validInspection.digest } &&
        library.size >= CustomSourceConfig.MAX_SAVED_RULES
    val newRuleApproved = validInspection != null && isRuleApproved(library, validInspection)

    val canSubmit = when (mode) {
        CustomSourceMode.PROTOCOL_V1 -> baseUrl.isBlank() || protocolCandidate.isConfigured
        CustomSourceMode.LOCAL_RULE -> ruleJson.isBlank() || (validInspection != null && !libraryFull)
    }

    fun saveRuleTab() {
        val inspection = validInspection
        when {
            ruleJson.isNotBlank() && inspection != null -> {
                if (newRuleApproved) {
                    onSave(approvedRuleSource(current, ruleToken, ruleJson, inspection, library))
                } else {
                    pendingInspection = inspection
                }
            }
            ruleJson.isNotBlank() -> Unit
            selectedRule != null ->
                onSave(activateSavedRule(current, selectedRule.copy(token = ruleToken.trim()), library))
            else -> onSave(clearRuleSource(current, library))
        }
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
                            text = "导入或粘贴本地声明式 JSON 规则（Schema v1），无需自建中转服务。仅支持 HTTPS，保存前会列出全部访问域名供你确认。" +
                                "可以导入多份规则，点一份再保存就切过去。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (library.isNotEmpty()) {
                            SavedRuleList(
                                rules = library,
                                selectedDigest = selectedDigest.takeIf { ruleJson.isBlank() },
                                onSelect = { rule ->
                                    // 再点一次已选的 = 不用规则
                                    if (selectedDigest == rule.ruleDigest && ruleJson.isBlank()) {
                                        selectedDigest = null
                                        ruleToken = ""
                                    } else {
                                        selectedDigest = rule.ruleDigest
                                        ruleToken = rule.token
                                        ruleJson = ""
                                        importFeedback = null
                                        addingRule = false
                                    }
                                },
                                onDelete = { rule ->
                                    removedDigests = removedDigests + rule.ruleDigest
                                    if (selectedDigest == rule.ruleDigest) {
                                        selectedDigest = null
                                        ruleToken = ""
                                    }
                                }
                            )
                        }
                        if (!showEditor) {
                            OutlinedButton(
                                onClick = {
                                    addingRule = true
                                    ruleToken = ""
                                },
                                enabled = library.size < CustomSourceConfig.MAX_SAVED_RULES
                            ) {
                                Text(
                                    if (library.size < CustomSourceConfig.MAX_SAVED_RULES) {
                                        "添加规则"
                                    } else {
                                        "最多 ${CustomSourceConfig.MAX_SAVED_RULES} 份规则"
                                    }
                                )
                            }
                        } else {
                            RuleEditor(
                                ruleJson = ruleJson,
                                onRuleJsonChange = {
                                    ruleJson = it
                                    importFeedback = null
                                },
                                onPickFile = filePicker,
                                onClear = {
                                    ruleJson = ""
                                    importFeedback = null
                                    if (library.isNotEmpty()) {
                                        addingRule = false
                                        ruleToken = selectedRule?.token.orEmpty()
                                    }
                                },
                                canCancel = library.isNotEmpty(),
                                importFeedback = importFeedback,
                                validating = ruleValidating,
                                errors = ruleErrors,
                                inspection = validInspection,
                                libraryFull = libraryFull
                            )
                        }
                        if (showEditor || selectedRule != null) {
                            OutlinedTextField(
                                value = ruleToken,
                                onValueChange = { ruleToken = it },
                                label = { Text("访问令牌（可选，对应 {{token}}）") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    when (mode) {
                        CustomSourceMode.PROTOCOL_V1 -> onSave(saveProtocolSource(current, baseUrl, token))
                        CustomSourceMode.LOCAL_RULE -> saveRuleTab()
                    }
                },
                enabled = canSubmit
            ) {
                val actionLabel = if (
                    mode == CustomSourceMode.LOCAL_RULE && validInspection != null && !newRuleApproved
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
                onSave(approvedRuleSource(current, ruleToken, ruleJson, toConfirm, library))
            },
            onDismiss = { pendingInspection = null }
        )
    }
}

/** 已导入的规则：点一行选它（保存后切过去），右边删除 */
@Composable
private fun SavedRuleList(
    rules: List<SavedRule>,
    selectedDigest: String?,
    onSelect: (SavedRule) -> Unit,
    onDelete: (SavedRule) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "已导入的规则",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        rules.forEach { rule ->
            val selected = rule.ruleDigest == selectedDigest
            Surface(
                onClick = { onSelect(rule) },
                color = if (selected) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHigh
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("saved_rule_${rule.ruleDigest}")
            ) {
                Row(
                    modifier = Modifier.padding(start = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selected, onClick = { onSelect(rule) })
                    Column(modifier = Modifier.weight(1f).padding(vertical = 8.dp)) {
                        Text(
                            text = rule.ruleName.ifBlank { rule.approvedHosts.firstOrNull().orEmpty() },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                        )
                        Text(
                            text = rule.approvedHosts.joinToString(", "),
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    TextButton(onClick = { onDelete(rule) }) { Text("删除") }
                }
            }
        }
    }
}

/** 新规则的导入 / 粘贴框和校验结果 */
@Composable
private fun RuleEditor(
    ruleJson: String,
    onRuleJsonChange: (String) -> Unit,
    onPickFile: (() -> Unit)?,
    onClear: () -> Unit,
    canCancel: Boolean,
    importFeedback: String?,
    validating: Boolean,
    errors: List<String>,
    inspection: RuleInspection?,
    libraryFull: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onPickFile != null) {
            OutlinedButton(onClick = onPickFile) {
                Text("导入 .json 文件")
            }
        }
        if (ruleJson.isNotBlank() || canCancel) {
            TextButton(onClick = onClear) {
                Text(if (canCancel) "取消添加" else "清空")
            }
        }
    }
    if (!importFeedback.isNullOrBlank()) {
        Text(
            text = importFeedback,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
    OutlinedTextField(
        value = ruleJson,
        onValueChange = onRuleJsonChange,
        label = { Text("JSON 规则内容") },
        placeholder = { Text("{\"schemaVersion\": 1, \"name\": \"...\", ...}") },
        minLines = 4,
        maxLines = 8,
        isError = errors.isNotEmpty(),
        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("input_rule_json")
    )
    if (validating) {
        Text(
            text = "正在校验规则…",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    } else if (errors.isNotEmpty()) {
        Surface(
            color = MaterialTheme.colorScheme.errorContainer,
            shape = RoundedCornerShape(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                errors.take(4).forEach { err ->
                    Text(
                        text = "• $err",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
                if (errors.size > 4) {
                    Text(
                        text = "另有 ${errors.size - 4} 项错误…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    } else if (inspection != null) {
        RuleSummaryCard(inspection)
        if (libraryFull) {
            Text(
                text = "最多存 ${CustomSourceConfig.MAX_SAVED_RULES} 份规则，请先删掉一份",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
        }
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
