package com.trackr.ui.screens.me

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import java.io.ByteArrayOutputStream

@Composable
internal actual fun rememberJsonFilePicker(
    maxBytes: Int,
    onResult: (JsonFilePickResult) -> Unit
): (() -> Unit)? {
    val context = LocalContext.current
    val latestOnResult = rememberUpdatedState(onResult)
    val latestMaxBytes = rememberUpdatedState(maxBytes)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        latestOnResult.value(readJsonFromUri(context, uri, latestMaxBytes.value))
    }
    return remember(launcher) {
        {
            try {
                launcher.launch(arrayOf("application/json", "text/plain", "*/*"))
            } catch (_: ActivityNotFoundException) {
                latestOnResult.value(JsonFilePickResult.Error("无法打开系统文件选择器，请直接粘贴 JSON"))
            }
        }
    }
}

private fun readJsonFromUri(context: Context, uri: Uri, maxBytes: Int): JsonFilePickResult {
    return try {
        val displayName = queryDisplayName(context, uri)
        val input = context.contentResolver.openInputStream(uri)
            ?: return JsonFilePickResult.Error("无法读取所选文件")
        val bytes = input.use { stream ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val n = stream.read(buf)
                if (n < 0) break
                total += n
                if (total > maxBytes) {
                    val limitLabel = if (maxBytes >= 1024 * 1024) "${maxBytes / (1024 * 1024)} MB" else "${maxBytes / 1024} KB"
                    return JsonFilePickResult.Error("文件超过 $limitLabel 上限")
                }
                out.write(buf, 0, n)
            }
            out.toByteArray()
        }
        val text = bytes.decodeToString()
        if (text.isBlank()) {
            JsonFilePickResult.Error("所选文件为空")
        } else {
            JsonFilePickResult.Content(text = text, displayName = displayName)
        }
    } catch (e: Exception) {
        JsonFilePickResult.Error("读取文件失败：${e.message ?: "未知错误"}")
    }
}

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) cursor.getString(0) else null
    }
}.getOrNull()
