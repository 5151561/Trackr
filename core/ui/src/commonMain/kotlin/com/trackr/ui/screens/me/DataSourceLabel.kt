package com.trackr.ui.screens.me

import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode

/** 「数据源」那一行右侧的状态文字：没接入写「未接入」，接入了显示服务主机名或规则名称 */
fun customSourceLabel(config: CustomSourceConfig): String {
    if (!config.isConfigured) return "未接入"
    return when (config.mode) {
        CustomSourceMode.PROTOCOL_V1 -> protocolHost(config.normalizedBaseUrl).ifBlank { "已接入" }
        CustomSourceMode.LOCAL_RULE -> {
            val label = config.ruleName.trim().ifBlank { config.approvedHosts.firstOrNull().orEmpty() }
            if (label.isBlank()) "本地规则" else "规则：$label"
        }
    }
}

/** 地址里的主机名（`https://a.b/c` → `a.b`） */
fun protocolHost(url: String): String =
    url.trim().substringAfter("://").substringBefore('/')
