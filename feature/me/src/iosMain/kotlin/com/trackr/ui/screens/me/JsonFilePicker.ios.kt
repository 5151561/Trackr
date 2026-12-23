@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.trackr.ui.screens.me

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import platform.Foundation.NSData
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UniformTypeIdentifiers.UTTypeJSON
import platform.UniformTypeIdentifiers.UTTypePlainText
import platform.darwin.NSObject

@Composable
internal actual fun rememberJsonFilePicker(
    maxBytes: Int,
    onResult: (JsonFilePickResult) -> Unit
): (() -> Unit)? {
    val latestOnResult = rememberUpdatedState(onResult)
    val latestMaxBytes = rememberUpdatedState(maxBytes)
    var activeDelegate by remember { mutableStateOf<IosJsonPickerDelegate?>(null) }
    DisposableEffect(Unit) {
        onDispose { activeDelegate = null }
    }
    return remember {
        {
            val presenter = findTopViewController()
            if (presenter == null) {
                latestOnResult.value(JsonFilePickResult.Error("无法打开系统文件选择器，请直接粘贴 JSON"))
            } else {
                val delegate = IosJsonPickerDelegate(latestMaxBytes.value) { result ->
                    activeDelegate = null
                    if (result != null) latestOnResult.value(result)
                }
                activeDelegate = delegate
                val picker = UIDocumentPickerViewController(
                    forOpeningContentTypes = listOf(UTTypeJSON, UTTypePlainText),
                    asCopy = true
                )
                picker.allowsMultipleSelection = false
                picker.delegate = delegate
                presenter.presentViewController(picker, animated = true, completion = null)
            }
        }
    }
}

private class IosJsonPickerDelegate(
    private val maxBytes: Int,
    private val onFinish: (JsonFilePickResult?) -> Unit
) : NSObject(), UIDocumentPickerDelegateProtocol {

    override fun documentPicker(
        controller: UIDocumentPickerViewController,
        didPickDocumentsAtURLs: List<*>
    ) {
        val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL
        if (url == null) {
            onFinish(null)
            return
        }
        val scoped = url.startAccessingSecurityScopedResource()
        val result = try {
            val data = NSData.dataWithContentsOfURL(url)
            if (data == null) {
                JsonFilePickResult.Error("无法读取所选文件")
            } else if (data.length.toLong() > maxBytes.toLong()) {
                val limitLabel = if (maxBytes >= 1024 * 1024) "${maxBytes / (1024 * 1024)} MB" else "${maxBytes / 1024} KB"
                JsonFilePickResult.Error("文件超过 $limitLabel 上限")
            } else {
                val text = NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
                if (text.isNullOrBlank()) {
                    JsonFilePickResult.Error("所选文件不是有效的 UTF-8 文本或内容为空")
                } else {
                    JsonFilePickResult.Content(text = text, displayName = url.lastPathComponent)
                }
            }
        } catch (e: Exception) {
            JsonFilePickResult.Error("读取文件失败：${e.message ?: "未知错误"}")
        } finally {
            if (scoped) url.stopAccessingSecurityScopedResource()
        }
        onFinish(result)
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        onFinish(null)
    }
}

private fun findTopViewController(): UIViewController? {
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
