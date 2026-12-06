package com.trackr.deeplink

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.IntentCompat
import com.trackr.core.data.repository.PendingRuleImport
import com.trackr.core.navigation.ScreenKey
import com.trackr.core.navigation.deeplink.DeepLink
import com.trackr.core.network.provider.rule.RuleValidator
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * 处理系统「用 Trackr 打开」(`ACTION_VIEW`) 或「分享到 Trackr」(`ACTION_SEND`) 传入的 `.json` 规则文件。
 *
 * `MainActivity` 是导出的，这里作为外部文件入口的信任边界：
 * - 只接受 `content://` 与 `file://`；
 * - 拒绝指向本应用私有目录或本应用 `FileProvider` 的 URI，防止外部应用借导入框读取应用私有文件；
 * - 读取大小严格限制在 [RuleValidator.MAX_RULE_BYTES]（256 KB）以内；
 * - 永远不自动保存或启用规则，只送进「导入规则」页由用户审核域名并手动确认。
 */
object RuleFileIntents {

    private const val MAX_DISPLAY_NAME_LENGTH = 128

    /** 落到「我的 → 数据源 → 导入规则」，导入完或按返回回到「数据源」页（提示也在那边显示）。 */
    fun importDeepLink(): DeepLink.Stack = DeepLink.Stack(
        tab = ScreenKey.More,
        keys = listOf(ScreenKey.DataSource, ScreenKey.DataSourceImport)
    )

    /** 提取外部打开/分享传入的文件 URI；不是文件 Intent 或 scheme 不受支持时返回 null。 */
    fun extractUri(intent: Intent?): Uri? {
        if (intent == null) return null
        val uri = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> runCatching {
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            }.getOrNull()
            else -> null
        } ?: return null
        return uri.takeIf(::isSupportedScheme)
    }

    /** 一次性消费：清掉 Intent 里的文件 URI，防止配置变更或重复回调时再次导入。 */
    fun consume(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                if (intent.data?.let(::isSupportedScheme) == true) {
                    intent.data = null
                    intent.clipData = null
                }
            }
            Intent.ACTION_SEND -> {
                runCatching { intent.removeExtra(Intent.EXTRA_STREAM) }
                intent.clipData = null
                intent.action = null
            }
        }
    }

    /** 从 [uri] 读取规则 JSON 原文；超限、空文件、无权限或指向本应用私有文件时返回错误结果。 */
    fun readJson(context: Context, uri: Uri): PendingRuleImport {
        if (!isSupportedScheme(uri)) {
            return PendingRuleImport.Error("不支持的文件地址")
        }
        if (isPrivateAppUri(context, uri)) {
            return PendingRuleImport.Error("无法读取应用内部文件")
        }
        return try {
            val displayName = queryDisplayName(context, uri)
            val input = context.contentResolver.openInputStream(uri)
                ?: return PendingRuleImport.Error("无法读取所选文件")
            val maxBytes = RuleValidator.MAX_RULE_BYTES
            val bytes = input.use { stream ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    val n = stream.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) {
                        return PendingRuleImport.Error("规则文件超过 ${maxBytes / 1024} KB 上限")
                    }
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
            val text = bytes.decodeToString()
            if (text.isBlank()) {
                PendingRuleImport.Error("所选文件为空")
            } else {
                PendingRuleImport.Content(text = text, displayName = displayName)
            }
        } catch (_: SecurityException) {
            PendingRuleImport.Error("无法读取所选文件（没有访问权限）")
        } catch (e: Exception) {
            PendingRuleImport.Error("读取文件失败：${e.message ?: "未知错误"}")
        }
    }

    private fun isSupportedScheme(uri: Uri): Boolean =
        uri.scheme.equals("content", ignoreCase = true) || uri.scheme.equals("file", ignoreCase = true)

    private fun isPrivateAppUri(context: Context, uri: Uri): Boolean {
        if (uri.scheme.equals("content", ignoreCase = true)) {
            val authority = uri.authority.orEmpty()
            val pkg = context.packageName
            return authority.equals(pkg, ignoreCase = true) ||
                authority.startsWith("$pkg.", ignoreCase = true)
        }
        if (uri.scheme.equals("file", ignoreCase = true)) {
            val rawPath = uri.path ?: return true
            return runCatching {
                val target = File(rawPath).canonicalPath
                val appDataDir = context.dataDir.canonicalPath
                target == appDataDir || target.startsWith(appDataDir + File.separator)
            }.getOrDefault(true)
        }
        return false
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        val raw = if (uri.scheme.equals("content", ignoreCase = true)) {
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull() ?: uri.lastPathSegment
        } else {
            uri.lastPathSegment
        }
        return raw
            ?.filterNot(Char::isISOControl)
            ?.trim()
            ?.take(MAX_DISPLAY_NAME_LENGTH)
            ?.takeIf { it.isNotEmpty() }
    }
}
