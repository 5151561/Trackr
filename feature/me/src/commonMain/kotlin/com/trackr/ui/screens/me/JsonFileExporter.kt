package com.trackr.ui.screens.me

import androidx.compose.runtime.Composable

/**
 * 平台 `.json` 文件导出结果。
 */
internal sealed interface JsonFileExportResult {
    data class Saved(val displayName: String?) : JsonFileExportResult
    data class Error(val message: String) : JsonFileExportResult
}

/**
 * 调起系统保存 / 分享对话框导出本地 `.json` 文件（Android SAF `CreateDocument` / iOS `UIActivityViewController`）。
 * 返回 null 表示当前环境不支持文件导出（此时页面仍可通过复制 JSON 导出）。
 */
@Composable
internal expect fun rememberJsonFileExporter(
    onResult: (JsonFileExportResult) -> Unit,
): ((suggestedFileName: String, content: String) -> Unit)?
