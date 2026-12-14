@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.trackr.ui.screens.me

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene

@Composable
internal actual fun rememberJsonFileExporter(
    onResult: (JsonFileExportResult) -> Unit,
): ((suggestedFileName: String, content: String) -> Unit)? {
    val latestOnResult = rememberUpdatedState(onResult)
    return remember {
        { suggestedFileName, content ->
            val presenter = findTopViewControllerForExport()
            if (presenter == null) {
                latestOnResult.value(JsonFileExportResult.Error("无法打开系统分享窗口，请改用复制 JSON"))
            } else {
                val safeName = sanitizeExportFileName(suggestedFileName)
                val path = NSTemporaryDirectory() + safeName
                @Suppress("CAST_NEVER_SUCCEEDS")
                val nsText = content as NSString
                val ok = nsText.writeToFile(
                    path = path,
                    atomically = true,
                    encoding = NSUTF8StringEncoding,
                    error = null,
                )
                if (!ok) {
                    latestOnResult.value(JsonFileExportResult.Error("写入临时文件失败"))
                } else {
                    val fileUrl = NSURL.fileURLWithPath(path)
                    val activity = UIActivityViewController(
                        activityItems = listOf(fileUrl),
                        applicationActivities = null,
                    )
                    presenter.presentViewController(activity, animated = true, completion = null)
                    latestOnResult.value(JsonFileExportResult.Saved(safeName))
                }
            }
        }
    }
}

private fun sanitizeExportFileName(raw: String): String {
    val cleaned = raw.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_").ifEmpty { "trackr-theme" }
    return if (cleaned.endsWith(".json", ignoreCase = true)) cleaned else "$cleaned.json"
}

private fun findTopViewControllerForExport(): UIViewController? {
    val scenes = UIApplication.sharedApplication.connectedScenes
    val windowScene = scenes.firstOrNull { it is UIWindowScene } as? UIWindowScene
    val windows = windowScene?.windows ?: return null
    val keyWindow = (windows.firstOrNull { (it as? UIWindow)?.isKeyWindow() == true }
        ?: windows.firstOrNull()) as? UIWindow
    var top = keyWindow?.rootViewController ?: return null
    while (top.presentedViewController != null) {
        top = top.presentedViewController!!
    }
    return top
}
