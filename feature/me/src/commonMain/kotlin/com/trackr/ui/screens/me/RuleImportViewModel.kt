package com.trackr.ui.screens.me

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackr.core.data.repository.PendingRuleImport
import com.trackr.core.data.repository.PendingRuleImportHolder
import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.network.provider.rule.RuleInspection
import com.trackr.core.network.provider.rule.RuleUrlFetchResult
import com.trackr.core.network.provider.rule.RuleUrlFetcher
import com.trackr.core.network.provider.rule.RuleValidationResult
import com.trackr.core.network.provider.rule.RuleValidator
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 规则会访问的一个域名 */
data class RuleHostUi(val host: String, val receivesLocation: Boolean, val endpoints: String)

/** 校验通过的规则摘要（页面和确认弹框用） */
data class RuleSummaryUi(
    val name: String,
    val hosts: List<RuleHostUi>,
    val capabilities: List<String>
)

/**
 * 「导入规则」页状态。规则原文只放在 ViewModel 内存里（最长 256 KB，不进 SavedState）。
 *
 * @param fileName 从文件载入时的文件名
 * @param summary 校验通过的规则摘要；没校验完或没通过为 null
 * @param alreadyApproved 这份规则导入过、域名也确认过：直接切过去，不用再确认
 * @param libraryFull 规则已经存满，又不是替换已有的同一份
 * @param confirming 正在显示域名与定位确认弹框
 * @param closed 导入完了，Route 返回上一页
 */
data class RuleImportUiState(
    val urlFetchSupported: Boolean = false,
    val urlInput: String = "",
    val fetchingUrl: Boolean = false,
    val urlError: String? = null,
    val ruleJson: String = "",
    val token: String = "",
    val fileName: String? = null,
    val fileError: String? = null,
    val validating: Boolean = false,
    val errors: List<String> = emptyList(),
    val summary: RuleSummaryUi? = null,
    val alreadyApproved: Boolean = false,
    val libraryFull: Boolean = false,
    val confirming: Boolean = false,
    val closed: Boolean = false,
    val protocolBaseUrl: String = "",
    val protocolToken: String = "",
    val protocolUrlError: Boolean = false,
    val canSaveProtocol: Boolean = false
) {
    val canFetchUrl: Boolean get() = urlFetchSupported && !fetchingUrl && urlInput.isNotBlank()
    val canSubmit: Boolean get() = summary != null && !libraryFull && !closed
}

sealed interface RuleImportEvent {
    data class EditUrl(val text: String) : RuleImportEvent
    data object FetchUrl : RuleImportEvent
    data class EditJson(val text: String) : RuleImportEvent
    data class EditToken(val text: String) : RuleImportEvent
    data class FileLoaded(val text: String, val displayName: String?) : RuleImportEvent
    data class FileFailed(val message: String) : RuleImportEvent
    data object Clear : RuleImportEvent
    /** 底部按钮：没确认过域名先弹确认，确认过直接导入 */
    data object Submit : RuleImportEvent
    data object ConfirmHosts : RuleImportEvent
    data object DismissConfirm : RuleImportEvent

    /** 统一添加页的「自建服务」分支 */
    data class EditProtocolBaseUrl(val text: String) : RuleImportEvent
    data class EditProtocolToken(val text: String) : RuleImportEvent
    data object SaveProtocol : RuleImportEvent

    /** 调起文件选择器（Route 处理） */
    data object PickFile : RuleImportEvent
    data object Back : RuleImportEvent
}

/** 输入停下这么久才校验（第一次粘贴、载入文件不等） */
private const val RULE_VALIDATION_DEBOUNCE_MS = 300L

/** 某一版规则原文的校验结果；原文和输入框不一致说明结果已过期 */
private class RuleCheck(val json: String, val result: RuleValidationResult)

private data class ImportInput(
    val urlInput: String = "",
    val fetchingUrl: Boolean = false,
    val urlError: String? = null,
    val ruleJson: String = "",
    val token: String = "",
    val fileName: String? = null,
    val fileError: String? = null,
    val confirming: Boolean = false,
    val closed: Boolean = false,
    val protocolBaseUrl: String = "",
    val protocolToken: String = ""
)

class RuleImportViewModel(
    private val switcher: DataSourceSwitcher,
    private val notices: MeNotices,
    /** 解析 + SHA-256 最多 256 KB，放到后台线程；测试传当前调度器 */
    private val validationDispatcher: CoroutineDispatcher = Dispatchers.Default,
    /** 外部「用 Trackr 打开」.json 文件的一次性暂存槽；测试可不传 */
    private val pendingImport: PendingRuleImportHolder? = null,
    /** 从 HTTPS 链接拉取规则 JSON；为 null 时不展示链接获取入口 */
    private val ruleUrlFetcher: RuleUrlFetcher? = null
) : ViewModel() {

    private val input = MutableStateFlow(ImportInput())
    private val check = MutableStateFlow<RuleCheck?>(null)
    private var fetchJob: Job? = null

    val uiState: StateFlow<RuleImportUiState> = combine(input, check, switcher.customSource) { input, check, source ->
        buildState(input, check, source)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        RuleImportUiState(urlFetchSupported = ruleUrlFetcher != null)
    )

    init {
        if (pendingImport != null) {
            viewModelScope.launch {
                pendingImport.pending.collect { incoming ->
                    if (incoming == null) return@collect
                    when (val consumed = pendingImport.consume() ?: return@collect) {
                        is PendingRuleImport.Content -> {
                            cancelFetch()
                            input.update {
                                it.copy(
                                    fetchingUrl = false,
                                    urlError = null,
                                    ruleJson = consumed.text,
                                    fileName = consumed.displayName ?: "规则文件",
                                    fileError = null,
                                    confirming = false,
                                    closed = false
                                )
                            }
                        }
                        is PendingRuleImport.Error -> {
                            cancelFetch()
                            input.update {
                                it.copy(
                                    fetchingUrl = false,
                                    ruleJson = "",
                                    fileName = null,
                                    fileError = consumed.message,
                                    confirming = false,
                                    closed = false
                                )
                            }
                        }
                    }
                }
            }
        }
        viewModelScope.launch {
            input.map { it.ruleJson }.distinctUntilChanged().collectLatest { json ->
                if (json.isBlank()) {
                    check.value = null
                    return@collectLatest
                }
                // 已经有一次结果说明在打字：等停下再校验
                if (check.value != null) delay(RULE_VALIDATION_DEBOUNCE_MS)
                val result = withContext(validationDispatcher) { RuleValidator.inspect(json) }
                check.value = RuleCheck(json, result)
            }
        }
    }

    fun onEvent(event: RuleImportEvent) {
        when (event) {
            is RuleImportEvent.EditUrl -> input.update { it.copy(urlInput = event.text, urlError = null) }
            RuleImportEvent.FetchUrl -> fetchFromUrl()
            is RuleImportEvent.EditJson -> {
                cancelFetch()
                input.update { it.copy(fetchingUrl = false, ruleJson = event.text, fileName = null, fileError = null) }
            }
            is RuleImportEvent.EditToken -> input.update { it.copy(token = event.text) }
            is RuleImportEvent.FileLoaded -> {
                cancelFetch()
                input.update {
                    it.copy(
                        fetchingUrl = false,
                        urlError = null,
                        ruleJson = event.text,
                        fileName = event.displayName ?: "规则文件",
                        fileError = null
                    )
                }
            }
            is RuleImportEvent.FileFailed -> input.update { it.copy(fileError = event.message) }
            RuleImportEvent.Clear -> {
                cancelFetch()
                input.update { it.copy(fetchingUrl = false, ruleJson = "", fileName = null, fileError = null) }
            }
            RuleImportEvent.Submit -> submit()
            RuleImportEvent.ConfirmHosts -> {
                if (!input.value.confirming) return
                currentInspection()?.let(::save)
            }
            RuleImportEvent.DismissConfirm -> input.update { it.copy(confirming = false) }
            is RuleImportEvent.EditProtocolBaseUrl -> input.update { it.copy(protocolBaseUrl = event.text) }
            is RuleImportEvent.EditProtocolToken -> input.update { it.copy(protocolToken = event.text) }
            RuleImportEvent.SaveProtocol -> saveProtocol()
            RuleImportEvent.PickFile, RuleImportEvent.Back -> Unit
        }
    }

    private fun cancelFetch() {
        fetchJob?.cancel()
        fetchJob = null
    }

    private fun fetchFromUrl() {
        val fetcher = ruleUrlFetcher ?: return
        val url = input.value.urlInput.trim()
        if (url.isEmpty() || input.value.fetchingUrl) return
        cancelFetch()
        input.update { it.copy(fetchingUrl = true, urlError = null, fileError = null) }
        fetchJob = viewModelScope.launch {
            when (val result = fetcher.fetch(url)) {
                is RuleUrlFetchResult.Success -> input.update {
                    it.copy(
                        fetchingUrl = false,
                        urlError = null,
                        ruleJson = result.text,
                        fileName = result.displayName,
                        fileError = null,
                        confirming = false
                    )
                }
                is RuleUrlFetchResult.Error -> input.update {
                    it.copy(fetchingUrl = false, urlError = result.message)
                }
            }
        }
    }

    private fun submit() {
        // 不读 uiState：它经 combine 异步更新，刚输入完可能还是旧的
        if (!buildState(input.value, check.value, switcher.current).canSubmit) return
        val inspection = currentInspection() ?: return
        if (isRuleApproved(switcher.current.ruleLibrary, inspection)) {
            save(inspection)
        } else {
            input.update { it.copy(confirming = true) }
        }
    }

    /** 只认和输入框当前内容一致的结果，避免拿旧规则的摘要保存新规则 */
    private fun currentInspection(): RuleInspection? {
        val json = input.value.ruleJson
        val result = check.value?.takeIf { it.json == json }?.result
        return (result as? RuleValidationResult.Valid)?.inspection
    }

    private fun save(inspection: RuleInspection) {
        val state = input.value
        if (state.closed || isLibraryFull(switcher.current, inspection)) return
        switcher.save(approvedRuleSource(switcher.current, state.token, state.ruleJson, inspection))
        notices.post("已导入「${inspection.ruleName}」，正在使用")
        input.update { it.copy(confirming = false, closed = true) }
    }

    private fun isLibraryFull(source: CustomSourceConfig, inspection: RuleInspection): Boolean {
        val library = source.ruleLibrary
        return library.none { it.ruleDigest == inspection.digest } &&
            library.size >= CustomSourceConfig.MAX_SAVED_RULES
    }

    private fun saveProtocol() {
        val state = input.value
        if (state.closed) return
        val url = state.protocolBaseUrl.trim()
        val token = state.protocolToken.trim()
        val candidate = CustomSourceConfig(mode = CustomSourceMode.PROTOCOL_V1, baseUrl = url, token = token)
        if (!candidate.isConfigured) return
        switcher.save(saveProtocolSource(switcher.current, url, token))
        notices.post("已切换到自建服务 ${protocolHost(url)}")
        input.update { it.copy(closed = true) }
    }

    private fun buildState(input: ImportInput, check: RuleCheck?, source: CustomSourceConfig): RuleImportUiState {
        val result = check?.takeIf { it.json == input.ruleJson }?.result
        val inspection = (result as? RuleValidationResult.Valid)?.inspection
        val protocolCandidate = CustomSourceConfig(
            mode = CustomSourceMode.PROTOCOL_V1,
            baseUrl = input.protocolBaseUrl,
            token = input.protocolToken
        )
        return RuleImportUiState(
            urlFetchSupported = ruleUrlFetcher != null,
            urlInput = input.urlInput,
            fetchingUrl = input.fetchingUrl,
            urlError = input.urlError,
            ruleJson = input.ruleJson,
            token = input.token,
            fileName = input.fileName,
            fileError = input.fileError,
            validating = input.ruleJson.isNotBlank() && result == null,
            errors = (result as? RuleValidationResult.Invalid)?.errors.orEmpty(),
            summary = inspection?.toSummary(),
            alreadyApproved = inspection != null && isRuleApproved(source.ruleLibrary, inspection),
            libraryFull = inspection != null && isLibraryFull(source, inspection),
            confirming = input.confirming && inspection != null,
            closed = input.closed,
            protocolBaseUrl = input.protocolBaseUrl,
            protocolToken = input.protocolToken,
            protocolUrlError = input.protocolBaseUrl.isNotBlank() && !protocolCandidate.isConfigured,
            canSaveProtocol = protocolCandidate.isConfigured && !input.closed
        )
    }
}

internal fun RuleInspection.toSummary(): RuleSummaryUi = RuleSummaryUi(
    name = ruleName,
    hosts = hosts.map { info ->
        RuleHostUi(info.host, info.receivesLocation, info.endpoints.map(::endpointLabel).distinct().joinToString("、"))
    },
    capabilities = buildList {
        add("查线路和到站")
        if (capabilities.nearby) add("附近站")
        if (capabilities.geocode) add("定位选城")
        if (capabilities.timetable) add("时刻表")
        if (capabilities.listAllLines) add("全部线路")
    }
)

/** 规则端点名的中文说法（确认域名时给人看） */
private fun endpointLabel(endpoint: String): String = when (endpoint) {
    "cities" -> "城市列表"
    "search", "search.stops" -> "搜索"
    "line" -> "线路详情"
    "line.buses" -> "车辆位置"
    "stop" -> "站点"
    "nearby" -> "附近站"
    "geocode" -> "定位选城"
    "timetable" -> "时刻表"
    "lines" -> "全部线路"
    else -> endpoint
}
