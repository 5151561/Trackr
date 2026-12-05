package com.trackr.ui.screens.me

import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.model.SavedRule
import com.trackr.core.network.provider.rule.RuleInspection

/*
 * 数据源配置的纯函数：「数据源」页和「导入规则」页的每个操作都是 `当前配置 -> 新配置`，再交给 [DataSourceSwitcher] 写入。
 * 规则：协议地址和已导入的规则列表互不影响；每份规则的令牌各存各的，切换规则不会把 A 的令牌发给 B 的域名。
 */

/** 「数据源」那一行右侧的状态文字：没接入写「未接入」，接入了显示服务主机名或规则名称 */
internal fun customSourceLabel(config: CustomSourceConfig): String {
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
internal fun protocolHost(url: String): String =
    url.trim().substringAfter("://").substringBefore('/')

/** 规则显示名：没写 name 用第一个域名 */
internal fun SavedRule.displayName(): String =
    ruleName.trim().ifBlank { approvedHosts.firstOrNull().orEmpty() }

/**
 * 保存自建服务（标准协议）：只改协议地址和令牌，本地规则（含已导入的规则列表）原样保留。
 * 地址留空时不切换模式：正在用协议模式就等于断开，正在用规则就不影响（连规则的令牌也不动）。
 */
internal fun saveProtocolSource(current: CustomSourceConfig, baseUrl: String, token: String): CustomSourceConfig {
    if (baseUrl.isBlank() && current.mode == CustomSourceMode.LOCAL_RULE) return current.copy(baseUrl = baseUrl)
    val edited = current.copy(baseUrl = baseUrl, token = token)
    return if (baseUrl.isBlank()) edited else edited.copy(mode = CustomSourceMode.PROTOCOL_V1)
}

/**
 * 不用规则了：已导入的规则列表留着（[library]：去掉删掉的那些），
 * 协议地址原样保留，也不切换模式（正在用规则模式就等于断开，正在用协议就不影响）。
 */
internal fun clearRuleSource(
    current: CustomSourceConfig,
    library: List<SavedRule> = current.ruleLibrary
): CustomSourceConfig =
    current.copy(
        // 规则的令牌跟着规则走；协议在用时令牌是协议的，不动
        token = if (current.mode == CustomSourceMode.LOCAL_RULE) "" else current.token,
        ruleJson = "",
        ruleName = "",
        ruleDigest = "",
        approvedHostsCsv = "",
        privacyConfirmed = false,
        savedRules = library
    )

/** 切到已导入的某份规则（导入时已确认过域名）：切到规则模式，协议地址原样保留 */
internal fun activateSavedRule(
    current: CustomSourceConfig,
    rule: SavedRule,
    library: List<SavedRule> = current.ruleLibrary
): CustomSourceConfig {
    val updated = library.map { if (it.ruleDigest == rule.ruleDigest) rule else it }
        .let { if (it.any { r -> r.ruleDigest == rule.ruleDigest }) it else it + rule }
    return current.copy(
        mode = CustomSourceMode.LOCAL_RULE,
        token = rule.token,
        ruleJson = rule.ruleJson,
        ruleName = rule.ruleName,
        ruleDigest = rule.ruleDigest,
        approvedHostsCsv = rule.approvedHostsCsv,
        privacyConfirmed = true,
        savedRules = updated
    )
}

/** 用户确认过域名后启用新导入的规则：加进规则列表（同一份规则重复导入只替换那一条）并切过去 */
internal fun approvedRuleSource(
    current: CustomSourceConfig,
    token: String,
    ruleJson: String,
    inspection: RuleInspection,
    library: List<SavedRule> = current.ruleLibrary
): CustomSourceConfig = activateSavedRule(
    current = current,
    rule = SavedRule(
        ruleJson = ruleJson.trim(),
        ruleName = inspection.ruleName,
        ruleDigest = inspection.digest,
        approvedHostsCsv = inspection.approvedHostsCsv,
        token = token.trim()
    ),
    library = library
)

/** 这份规则（按摘要和域名）在列表里已经确认过：再导入同一份不用再确认一遍 */
internal fun isRuleApproved(library: List<SavedRule>, inspection: RuleInspection): Boolean =
    library.any { it.ruleDigest == inspection.digest && it.approvedHostsCsv == inspection.approvedHostsCsv }

/**
 * 删掉一份已导入的规则。删的是在用的那份就等于不用规则了；
 * 当前配置里留着的规则副本（协议在用时也可能有）一起清掉，不然 [CustomSourceConfig.ruleLibrary] 会把它补回来。
 */
internal fun removeSavedRule(current: CustomSourceConfig, digest: String): CustomSourceConfig {
    val library = current.ruleLibrary.filterNot { it.ruleDigest == digest }
    return if (current.ruleDigest == digest) clearRuleSource(current, library) else current.copy(savedRules = library)
}

/** 改某份规则的令牌；改的是在用的那份时，当前令牌一起换 */
internal fun setSavedRuleToken(current: CustomSourceConfig, digest: String, token: String): CustomSourceConfig {
    val trimmed = token.trim()
    val library = current.ruleLibrary.map { if (it.ruleDigest == digest) it.copy(token = trimmed) else it }
    val active = library.firstOrNull { it.ruleDigest == digest }?.takeIf { current.isActiveRule(it) }
    return if (active != null) current.copy(token = trimmed, savedRules = library) else current.copy(savedRules = library)
}

/**
 * 停用当前数据源：规则模式就不用规则（列表留着）；协议模式清掉地址和令牌（没有单独的「停用」开关，地址空着就是没接入）。
 */
internal fun disconnectSource(current: CustomSourceConfig): CustomSourceConfig = when (current.mode) {
    CustomSourceMode.LOCAL_RULE -> clearRuleSource(current)
    CustomSourceMode.PROTOCOL_V1 -> current.copy(baseUrl = "", token = "")
}
