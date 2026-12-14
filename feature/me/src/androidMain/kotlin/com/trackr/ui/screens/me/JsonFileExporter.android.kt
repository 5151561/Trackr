package com.trackr.ui.screens.me

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberJsonFileExporter(
    onResult: (JsonFileExportResult) -> Unit,
): ((suggestedFileName: String, content: String) -> Unit)? {
    val context = LocalContext.current
    val latestOnResult = rememberUpdatedState(onResult)
    var pendingContent by remember { mutableStateOf<String?>(null) }
    var pendingFileName by remember { mutableStateOf<String?>(null) }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        val content = pendingContent
        val fileName = pendingFileName
        pendingContent = null
        pendingFileName = null
        if (uri == null || content == null) return@rememberLauncherForActivityResult
        val result = try {
            val stream = context.contentResolver.openOutputStream(uri)
                ?: return@rememberLauncherForActivityResult latestOnResult.value(
                    JsonFileExportResult.Error("无法写入目标文件")
                )
            stream.use { it.write(content.encodeToByteArray()) }
            JsonFileExportResult.Saved(fileName)
        } catch (e: Exception) {
            JsonFileExportResult.Error("保存文件失败：${e.message ?: "未知错误"}")
        }
        latestOnResult.value(result)
    }

    return remember(launcher) {
        { suggestedFileName, content ->
            val safeName = suggestedFileName.trim().ifEmpty { "trackr-theme" }.let {
                if (it.endsWith(".json", ignoreCase = true)) it else "$it.json"
            }
            pendingContent = content
            pendingFileName = safeName
            try {
                launcher.launch(safeName)
            } catch (_: ActivityNotFoundException) {
                pendingContent = null
                pendingFileName = null
                latestOnResult.value(JsonFileExportResult.Error("无法打开系统保存窗口，请改用复制 JSON"))
            }
        }
    }
}
