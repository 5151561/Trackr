package com.trackr.ui.screens.me

import androidx.compose.runtime.Composable

/**
 * 平台 `.json` 规则文件选择结果。
 */
internal sealed interface JsonFilePickResult {
    data class Content(val text: String, val displayName: String? = null) : JsonFilePickResult
    data class Error(val message: String) : JsonFilePickResult
}

/**
 * 调起系统文件选择器导入本地 JSON 规则文件（Android SAF / iOS `UIDocumentPickerViewController`）。
 * 返回 null 表示当前环境不支持文件选择（此时页面仍可通过粘贴 JSON 导入）。
 */
@Composable
internal expect fun rememberJsonFilePicker(
    onResult: (JsonFilePickResult) -> Unit
): (() -> Unit)?
