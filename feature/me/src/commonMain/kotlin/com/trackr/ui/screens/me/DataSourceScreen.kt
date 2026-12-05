@file:OptIn(ExperimentalMaterial3Api::class)

package com.trackr.ui.screens.me

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.action_cancel
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_more
import com.trackr.core.designsystem.resources.ic_plus
import com.trackr.feature.me.resources.Res as MeRes
import com.trackr.feature.me.resources.me_data_source
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/**
 * 「数据源」子页（原来「我的」里的对话框）。在用哪个看列表里的「使用中」，不另做状态卡片：
 * 1. 本地规则：已导入的规则，点一份就切过去，右边菜单改令牌 / 停用 / 删除，最后一行去「导入规则」页；
 * 2. 自建服务：实现了 Trackr 数据源协议 v1 的服务地址和令牌，点保存才生效；在用时旁边能停用。
 *
 * 无状态，只有哪个对话框开着是本地状态。
 */
@Composable
fun DataSourceScreen(
    state: DataSourceUiState,
    onEvent: (DataSourceEvent) -> Unit,
    modifier: Modifier = Modifier
) {
    var tokenEditing by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDisconnect by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { MeMessageHost(state.userMessages) { onEvent(DataSourceEvent.MessageShown(it)) } },
        topBar = {
            TopAppBar(
                title = { Text(text = stringResource(MeRes.string.me_data_source), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { onEvent(DataSourceEvent.Back) }) {
                        Icon(
                            imageVector = vectorResource(Res.drawable.ic_back),
                            contentDescription = stringResource(Res.string.action_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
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
            verticalArrangement = Arrangement.spacedBy(24.dp)
        ) {
            item(key = "rules") {
                Section(
                    title = "本地规则",
                    trailing = if (state.rules.isEmpty()) null else "${state.rules.size} / ${state.maxRules}",
                    footer = null
                ) {
                    state.rules.forEachIndexed { index, rule ->
                        if (index > 0) RowDivider()
                        SavedRuleRow(
                            rule = rule,
                            onUse = { onEvent(DataSourceEvent.UseRule(rule.digest)) },
                            onEditToken = { tokenEditing = rule.digest },
                            onDisconnect = { confirmDisconnect = true },
                            onDelete = { deleting = rule.digest }
                        )
                    }
                    if (state.rules.isNotEmpty()) RowDivider()
                    AddRuleRow(
                        enabled = state.canAddRule,
                        maxRules = state.maxRules,
                        onClick = { onEvent(DataSourceEvent.AddRule) }
                    )
                }
            }

            item(key = "protocol") {
                Section(
                    title = "自建服务",
                    trailing = null,
                    footer = "Trackr 不内置任何公交数据源，数据的来源与合规性由你自行负责。"
                ) {
                    ProtocolForm(state = state, onEvent = onEvent, onDisconnect = { confirmDisconnect = true })
                }
            }
        }
    }

    // 规则在别处被删了就不显示（不在组合里改状态）
    state.rules.firstOrNull { it.digest == tokenEditing }?.let { rule ->
        RuleTokenDialog(
            rule = rule,
            onSave = {
                onEvent(DataSourceEvent.SetRuleToken(rule.digest, it))
                tokenEditing = null
            },
            onDismiss = { tokenEditing = null }
        )
    }

    state.rules.firstOrNull { it.digest == deleting }?.let { rule ->
        ConfirmDialog(
            title = "删除规则「${rule.name}」？",
            text = if (rule.active) "这份规则正在使用，删除后要重新导入或换一个数据源才能查车。" else "删除后要用的话得重新导入。",
            confirmLabel = "删除",
            destructive = true,
            onConfirm = {
                onEvent(DataSourceEvent.DeleteRule(rule.digest))
                deleting = null
            },
            onDismiss = { deleting = null }
        )
    }

    val activeToStop = state.active
    if (confirmDisconnect && activeToStop != null) {
        val active = activeToStop
        ConfirmDialog(
            title = "停用数据源？",
            text = when {
                active.isRule -> "规则「${active.title}」会留在列表里，随时可以再选。停用后查不了实时公交。"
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

/** 一节：标题（右边可选小字）+ 卡片 + 卡片下的说明 */
@Composable
private fun Section(
    title: String,
    trailing: String?,
    footer: String?,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            if (trailing != null) {
                Text(
                    text = trailing,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
            content = content
        )
        if (footer != null) {
            Text(
                text = footer,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    )
}

/** 一份已导入的规则：整行点 = 用它；右边「⋮」改令牌 / 停用（在用的那份）/ 删除 */
@Composable
private fun SavedRuleRow(
    rule: SavedRuleUi,
    onUse: () -> Unit,
    onEditToken: () -> Unit,
    onDisconnect: () -> Unit,
    onDelete: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_rule_${rule.digest}")
            .selectable(selected = rule.active, role = Role.RadioButton, onClick = onUse)
            .heightIn(min = 64.dp)
            .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = rule.active, onClick = null, modifier = Modifier.padding(horizontal = 12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = rule.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (rule.active) FontWeight.SemiBold else null,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (rule.active) {
                    Spacer(Modifier.width(8.dp))
                    StatusPill("使用中")
                }
            }
            Text(
                text = rule.hosts,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
            if (rule.token.isNotBlank()) {
                Text(
                    text = "已填访问令牌",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
        }
        Box {
            IconButton(onClick = { menuOpen = true }, modifier = Modifier.testTag("rule_menu_${rule.digest}")) {
                Icon(
                    imageVector = vectorResource(Res.drawable.ic_more),
                    contentDescription = "更多操作",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(
                    text = { Text(if (rule.token.isBlank()) "填写访问令牌" else "修改访问令牌") },
                    onClick = {
                        menuOpen = false
                        onEditToken()
                    }
                )
                if (rule.active) {
                    DropdownMenuItem(
                        text = { Text("停用") },
                        onClick = {
                            menuOpen = false
                            onDisconnect()
                        },
                        modifier = Modifier.testTag("btn_disconnect_source")
                    )
                }
                DropdownMenuItem(
                    text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                    onClick = {
                        menuOpen = false
                        onDelete()
                    }
                )
            }
        }
    }
}

@Composable
private fun StatusPill(text: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primary
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
        )
    }
}

/** 列表最后一行：去「导入规则」页 */
@Composable
private fun AddRuleRow(
    enabled: Boolean,
    maxRules: Int,
    onClick: () -> Unit
) {
    val color = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("btn_add_rule")
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = vectorResource(Res.drawable.ic_plus),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(16.dp))
        Column {
            Text(text = "导入规则", style = MaterialTheme.typography.bodyLarge, color = color)
            if (!enabled) {
                Text(
                    text = "最多 $maxRules 份，先删掉一份再导入",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** 自建服务：地址、令牌、保存 */
@Composable
private fun ProtocolForm(
    state: DataSourceUiState,
    onEvent: (DataSourceEvent) -> Unit,
    onDisconnect: () -> Unit
) {
    Column(
        modifier = Modifier.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedTextField(
            value = state.baseUrlInput,
            onValueChange = { onEvent(DataSourceEvent.EditBaseUrl(it)) },
            label = { Text("服务地址") },
            placeholder = { Text("https://example.com/trackr") },
            singleLine = true,
            isError = state.baseUrlError,
            supportingText = if (state.baseUrlError) {
                { Text("需为 https:// 开头的地址") }
            } else {
                null
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth().testTag("input_base_url")
        )
        OutlinedTextField(
            value = state.protocolTokenInput,
            onValueChange = { onEvent(DataSourceEvent.EditProtocolToken(it)) },
            label = { Text("访问令牌（可选）") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.protocolInUse) {
                StatusPill("使用中")
                TextButton(onClick = onDisconnect, modifier = Modifier.testTag("btn_disconnect_protocol")) {
                    Text("停用")
                }
            }
            Spacer(Modifier.weight(1f))
            Button(
                onClick = { onEvent(DataSourceEvent.SaveProtocol) },
                enabled = state.canSaveProtocol,
                modifier = Modifier.testTag("btn_save_protocol")
            ) {
                Text(if (state.protocolInUse) "保存" else "保存并使用")
            }
        }
    }
}

/** 改某份规则的访问令牌（规则里的 `{{token}}`）；留空保存 = 清除 */
@Composable
private fun RuleTokenDialog(
    rule: SavedRuleUi,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var token by rememberSaveable(rule.digest) { mutableStateOf(rule.token) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("访问令牌") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "「${rule.name}」里用 {{token}} 引用它；只发给这份规则的域名。不需要就留空。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = token,
                    onValueChange = { token = it },
                    label = { Text("访问令牌") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(token) }) { Text("保存") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.action_cancel)) } }
    )
}

@Composable
private fun ConfirmDialog(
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
