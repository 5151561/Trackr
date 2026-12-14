package com.trackr.ui.screens.me

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.network.provider.rule.RuleValidationResult
import com.trackr.core.network.provider.rule.RuleValidator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** 当前在用的数据源（「正在使用」卡片） */
data class ActiveSourceUi(
    val isRule: Boolean,
    /** 规则名 / 服务主机名 */
    val title: String,
    /** 规则访问的域名 / 服务完整地址 */
    val detail: String
)

/** 已导入的一份规则 */
data class SavedRuleUi(
    val digest: String,
    val name: String,
    val hosts: String,
    val hostCount: Int = 0,
    val active: Boolean,
    val token: String,
    val summary: RuleSummaryUi? = null
)

/**
 * 「数据源」页状态（统一列表 + 详情页）。
 *
 * 选规则、切换自建服务、删规则、改令牌、停用都是点了就生效（删除和停用先确认）；自建服务的地址和令牌要点「保存」。
 *
 * @param active 当前在用的数据源；没接入为 null
 * @param canAddRule 规则没存满 [CustomSourceConfig.MAX_SAVED_RULES] 份
 * @param protocolConfigured 已保存过自建服务地址（即使当前正在使用本地规则，也会出现在统一列表中）
 * @param protocolInUse 当前在用的是自建服务
 * @param canSaveProtocol 地址合法，且和在用的不一样（或自建服务没在用）
 */
data class DataSourceUiState(
    val active: ActiveSourceUi? = null,
    val rules: List<SavedRuleUi> = emptyList(),
    val canAddRule: Boolean = true,
    val maxRules: Int = CustomSourceConfig.MAX_SAVED_RULES,
    val protocolConfigured: Boolean = false,
    val protocolHost: String = "",
    val protocolBaseUrl: String = "",
    val baseUrlInput: String = "",
    val protocolTokenInput: String = "",
    val baseUrlError: Boolean = false,
    val protocolInUse: Boolean = false,
    val canSaveProtocol: Boolean = false,
    val userMessages: List<UserMessage> = emptyList()
)

sealed interface DataSourceEvent {
    data class UseRule(val digest: String) : DataSourceEvent
    data class DeleteRule(val digest: String) : DataSourceEvent
    data class SetRuleToken(val digest: String, val token: String) : DataSourceEvent
    data class EditBaseUrl(val text: String) : DataSourceEvent
    data class EditProtocolToken(val text: String) : DataSourceEvent
    data object SaveProtocol : DataSourceEvent
    /** 一键切换到已保存的自建服务 */
    data object UseProtocol : DataSourceEvent
    /** 删除已保存的自建服务配置 */
    data object DeleteProtocol : DataSourceEvent
    /** 停用当前数据源（页面先确认） */
    data object Disconnect : DataSourceEvent
    data class MessageShown(val id: Long) : DataSourceEvent

    /** 打开规则详情页（Route 处理） */
    data class OpenRuleDetail(val digest: String) : DataSourceEvent
    /** 打开自建服务详情页（Route 处理） */
    data object OpenProtocolDetail : DataSourceEvent
    /** 去「添加数据源」页（Route 处理） */
    data object AddRule : DataSourceEvent
    data object Back : DataSourceEvent
}

class DataSourceViewModel(
    private val switcher: DataSourceSwitcher,
    private val notices: MeNotices
) : ViewModel() {

    private val config: CustomSourceConfig get() = switcher.current

    private val summaryCache = mutableMapOf<String, RuleSummaryUi?>()

    private val baseUrlInput = MutableStateFlow(config.baseUrl)

    // 协议和规则的令牌分开：规则在用时当前令牌是规则的，不填进这里
    private val protocolTokenInput = MutableStateFlow(
        if (config.mode == CustomSourceMode.PROTOCOL_V1) config.token else ""
    )

    val uiState: StateFlow<DataSourceUiState> = combine(
        switcher.customSource,
        baseUrlInput,
        protocolTokenInput,
        notices.messages
    ) { source, url, token, messages -> buildState(source, url, token, messages) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = buildState(config, baseUrlInput.value, protocolTokenInput.value, notices.messages.value)
        )

    fun onEvent(event: DataSourceEvent) {
        when (event) {
            is DataSourceEvent.UseRule -> {
                val rule = config.ruleLibrary.firstOrNull { it.ruleDigest == event.digest } ?: return
                if (config.isActiveRule(rule)) return
                switcher.save(activateSavedRule(config, rule))
                notices.post("已切换到「${rule.displayName()}」")
            }
            is DataSourceEvent.DeleteRule -> {
                val rule = config.ruleLibrary.firstOrNull { it.ruleDigest == event.digest } ?: return
                val wasActive = config.isActiveRule(rule)
                switcher.save(removeSavedRule(config, event.digest))
                notices.post(
                    if (wasActive) "已删除「${rule.displayName()}」，现在没有在用的数据源"
                    else "已删除「${rule.displayName()}」"
                )
            }
            is DataSourceEvent.SetRuleToken -> {
                if (config.ruleLibrary.none { it.ruleDigest == event.digest }) return
                switcher.save(setSavedRuleToken(config, event.digest, event.token))
                notices.post(if (event.token.isBlank()) "已清除令牌" else "令牌已保存")
            }
            is DataSourceEvent.EditBaseUrl -> baseUrlInput.value = event.text
            is DataSourceEvent.EditProtocolToken -> protocolTokenInput.value = event.text
            DataSourceEvent.SaveProtocol -> saveProtocol()
            DataSourceEvent.UseProtocol -> {
                val url = config.normalizedBaseUrl
                if (url.isBlank()) return
                if (config.mode == CustomSourceMode.PROTOCOL_V1 && config.isConfigured) return
                switcher.save(saveProtocolSource(config, url, protocolTokenInput.value.trim()))
                notices.post("已切换到自建服务 ${protocolHost(url)}")
            }
            DataSourceEvent.DeleteProtocol -> {
                val wasActive = config.mode == CustomSourceMode.PROTOCOL_V1 && config.isConfigured
                switcher.save(
                    if (config.mode == CustomSourceMode.PROTOCOL_V1) config.copy(baseUrl = "", token = "")
                    else config.copy(baseUrl = "")
                )
                baseUrlInput.value = ""
                protocolTokenInput.value = ""
                notices.post(if (wasActive) "已删除自建服务，现在没有在用的数据源" else "已删除自建服务")
            }
            DataSourceEvent.Disconnect -> {
                if (!config.isConfigured) return
                val wasProtocol = config.mode == CustomSourceMode.PROTOCOL_V1
                switcher.save(disconnectSource(config))
                if (wasProtocol) {
                    baseUrlInput.value = ""
                    protocolTokenInput.value = ""
                }
                notices.post("已停用数据源")
            }
            is DataSourceEvent.MessageShown -> notices.consume(event.id)
            is DataSourceEvent.OpenRuleDetail,
            DataSourceEvent.OpenProtocolDetail,
            DataSourceEvent.AddRule,
            DataSourceEvent.Back -> Unit
        }
    }

    private fun saveProtocol() {
        // 不读 uiState：它经 combine 异步更新，刚输入完可能还是旧的
        val state = buildState(config, baseUrlInput.value, protocolTokenInput.value, emptyList())
        if (!state.canSaveProtocol) return
        val wasInUse = state.protocolInUse
        val url = baseUrlInput.value.trim()
        switcher.save(saveProtocolSource(config, url, protocolTokenInput.value.trim()))
        baseUrlInput.value = url
        notices.post(if (wasInUse) "已保存" else "已切换到自建服务 ${protocolHost(url)}")
    }

    private fun buildState(
        source: CustomSourceConfig,
        url: String,
        token: String,
        messages: List<UserMessage>
    ): DataSourceUiState {
        val library = source.ruleLibrary
        val protocolInUse = source.mode == CustomSourceMode.PROTOCOL_V1 && source.isConfigured
        val savedProtocolUrl = source.normalizedBaseUrl
        val protocolConfigured = savedProtocolUrl.isNotBlank() &&
            CustomSourceConfig(mode = CustomSourceMode.PROTOCOL_V1, baseUrl = savedProtocolUrl).isConfigured
        val candidate = CustomSourceConfig(mode = CustomSourceMode.PROTOCOL_V1, baseUrl = url, token = token)
        val changed = !protocolInUse ||
            candidate.normalizedBaseUrl != source.normalizedBaseUrl ||
            token.trim() != source.token
        return DataSourceUiState(
            active = activeSource(source),
            rules = library.map { rule ->
                val summary = summaryCache.getOrPut(rule.ruleDigest) {
                    (RuleValidator.inspect(rule.ruleJson) as? RuleValidationResult.Valid)?.inspection?.toSummary()
                }
                SavedRuleUi(
                    digest = rule.ruleDigest,
                    name = rule.displayName(),
                    hosts = rule.approvedHosts.joinToString("、"),
                    hostCount = rule.approvedHosts.size,
                    active = source.isActiveRule(rule),
                    token = rule.token,
                    summary = summary
                )
            },
            canAddRule = library.size < CustomSourceConfig.MAX_SAVED_RULES,
            protocolConfigured = protocolConfigured,
            protocolHost = protocolHost(savedProtocolUrl),
            protocolBaseUrl = savedProtocolUrl,
            baseUrlInput = url,
            protocolTokenInput = token,
            baseUrlError = url.isNotBlank() && !candidate.isConfigured,
            protocolInUse = protocolInUse,
            canSaveProtocol = candidate.isConfigured && changed,
            userMessages = messages
        )
    }

    private fun activeSource(source: CustomSourceConfig): ActiveSourceUi? {
        if (!source.isConfigured) return null
        return when (source.mode) {
            CustomSourceMode.LOCAL_RULE -> {
                val hosts = source.approvedHosts.toList()
                ActiveSourceUi(
                    isRule = true,
                    title = source.ruleName.trim().ifBlank { hosts.firstOrNull().orEmpty() },
                    detail = hosts.joinToString("、")
                )
            }
            CustomSourceMode.PROTOCOL_V1 -> ActiveSourceUi(
                isRule = false,
                title = protocolHost(source.normalizedBaseUrl),
                detail = source.normalizedBaseUrl
            )
        }
    }
}
