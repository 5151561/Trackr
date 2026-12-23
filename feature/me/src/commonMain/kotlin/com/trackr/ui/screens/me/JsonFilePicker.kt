package com.trackr.ui.screens.me

import androidx.compose.runtime.Composable
import com.trackr.core.network.provider.rule.RuleValidator

/**
 * 平台 `.json` 文件选择结果。
 */
internal sealed interface JsonFilePickResult {
    data class Content(val text: String, val displayName: String? = null) : JsonFilePickResult
    data class Error(val message: String) : JsonFilePickResult
}

/**
 * 调起系统文件选择器导入本地 JSON 文件（Android SAF / iOS `UIDocumentPickerViewController`）。
 * 返回 null 表示当前环境不支持文件选择（此时页面仍可通过粘贴 JSON 导入）。
 */
@Composable
internal expect fun rememberJsonFilePicker(
    maxBytes: Int = RuleValidator.MAX_RULE_BYTES,
    onResult: (JsonFilePickResult) -> Unit
): (() -> Unit)?
