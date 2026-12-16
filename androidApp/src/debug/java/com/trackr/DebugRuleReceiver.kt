package com.trackr

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.trackr.core.network.provider.rule.RuleValidationResult
import com.trackr.core.network.provider.rule.RuleValidator
import com.trackr.ui.screens.me.DataSourceSwitcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.core.context.GlobalContext
import java.io.File

/** scripts/import-rule.sh 传入一次性文件编号。JSON 和令牌均不经过 Intent。 */
class DebugRuleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("id") ?: return
        if (!id.matches(Regex("[a-f0-9]{32}"))) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            val file = File(context.cacheDir, "import-$id.json")
            try {
                require(file.length() in 1L..RuleValidator.MAX_RULE_BYTES.toLong()) { "规则为空或超过 256 KB" }
                val result = importDebugRule(file.readText(), GlobalContext.get().get())
                pending.setResult(1, result, null)
            } catch (e: Exception) {
                pending.setResult(0, e.message?.take(500) ?: "导入失败", null)
            } finally {
                file.delete()
                pending.finish()
            }
        }
    }
}

internal suspend fun importDebugRule(json: String, switcher: DataSourceSwitcher): String {
    val inspection = when (val result = RuleValidator.inspect(json)) {
        is RuleValidationResult.Invalid -> error(result.errors.joinToString("，"))
        is RuleValidationResult.Valid -> result.inspection
    }
    return withContext(Dispatchers.Main.immediate) {
        val existing = switcher.current.ruleLibrary.firstOrNull { it.ruleDigest == inspection.digest }
        check(switcher.saveApprovedRule(json, inspection, existing?.token.orEmpty())) { "规则库已满" }
        "已启用 ${inspection.ruleName} (${inspection.approvedHostsCsv})"
    }
}
