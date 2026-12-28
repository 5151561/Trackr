package com.trackr.ui.screens.me

import androidx.compose.runtime.Composable

/** 默认 JSON 文件大小上限（256 KB，与规则文件上限一致）。 */
const val DEFAULT_MAX_JSON_BYTES = 256 * 1024

/**
 * 平台 `.json` 文件选择结果。
 */
sealed interface JsonFilePickResult {
    data class Content(val text: String, val displayName: String? = null) : JsonFilePickResult
    data class Error(val message: String) : JsonFilePickResult
}

/**
 * 调起系统文件选择器导入本地 JSON 文件（Android SAF / iOS `UIDocumentPickerViewController`）。
 * 返回 null 表示当前环境不支持文件选择（此时页面仍可通过粘贴 JSON 导入）。
 */
@Composable
expect fun rememberJsonFilePicker(
    maxBytes: Int = DEFAULT_MAX_JSON_BYTES,
    onResult: (JsonFilePickResult) -> Unit
): (() -> Unit)?
