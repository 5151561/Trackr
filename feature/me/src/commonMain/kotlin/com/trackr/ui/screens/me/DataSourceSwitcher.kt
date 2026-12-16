package com.trackr.ui.screens.me

import com.trackr.core.data.repository.RealtimeRepository
import com.trackr.core.data.repository.SettingsRepository
import com.trackr.core.data.repository.UserLocationStore
import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.model.TransitCity
import com.trackr.core.model.findSameCity
import com.trackr.core.network.provider.rule.RuleInspection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * 写入数据源配置（Koin single，「数据源」页和「导入规则」页共用）。
 *
 * 换成了另一个数据源（另一份规则 / 另一个服务）时，各数据源的城市 id 写法不同，已选城市原样带过去会什么都查不到：
 * 按新城市表把它换成同一个城市，对不上就提示用户重选。等城市表要发请求，所以用自己的 [scope] 跑，
 * 用户保存完马上返回、页面的 ViewModel 没了也照样做完。
 *
 * @param realtime 换数据源后拉新城市表用；没有就不对（测试）
 * @param userLocationStore 用户还没选过城市时，按最近一次定位选城市（和首页自动切城市一致）
 */
class DataSourceSwitcher(
    private val settings: SettingsRepository,
    private val notices: MeNotices,
    private val realtime: RealtimeRepository? = null,
    private val userLocationStore: UserLocationStore? = null,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
) {

    val customSource: StateFlow<CustomSourceConfig> get() = settings.customSource

    /** 当前配置（页面按它算出新配置再交回 [save]） */
    val current: CustomSourceConfig get() = settings.customSource.value

    /** 调用方已完成规则校验和域名确认。规则库满时仍允许重新启用已有规则。 */
    fun saveApprovedRule(json: String, inspection: RuleInspection, token: String): Boolean {
        val source = current
        if (isLibraryFull(source, inspection)) return false
        save(approvedRuleSource(source, token, json, inspection))
        return true
    }

    fun save(config: CustomSourceConfig) {
        val before = settings.customSource.value
        settings.setCustomSource(config)
        val repo = realtime ?: return
        if (!config.isConfigured || sourceIdentity(before) == sourceIdentity(config)) return
        scope.launch {
            val cities = repo.getSupportedCities(forceRefresh = true).getOrNull().orEmpty()
            // 等城市表回来时用户又改了数据源：交给那一次去对
            if (sourceIdentity(settings.customSource.value) != sourceIdentity(config) || cities.isEmpty()) return@launch
            val selected = settings.selectedCity.value
            // 还没选过城市（用的是默认城市）：首页只在这时按定位自动切城市，而 selectCity 会把它标成选过；
            // 所以先按定位找所在城市，找不到再按默认城市对，免得新用户导入规则后被钉在默认城市上
            val located = if (!settings.hasSavedCity.value) locatedCity(repo, cities) else null
            val matched = located ?: cities.findSameCity(selected)
            when {
                matched == null -> notices.post("新数据源里没有「${selected.cityName}」，请在首页重新选择城市")
                matched != selected -> settings.selectCity(matched)
            }
        }
    }

    fun close() {
        scope.cancel()
    }

    /** 最近一次定位所在的城市（新数据源城市表里的那一条）；没有定位或解析不出返回 null */
    private suspend fun locatedCity(repo: RealtimeRepository, cities: List<TransitCity>): TransitCity? {
        val (lat, lng) = userLocationStore?.userLocation?.value ?: return null
        val resolved = repo.resolveCityByLocation(lat, lng).getOrNull() ?: return null
        return cities.findSameCity(resolved)
    }

    /** 数据源的身份：模式 + 规则摘要或服务地址；只改令牌不算换数据源 */
    private fun sourceIdentity(config: CustomSourceConfig): String = when (config.mode) {
        CustomSourceMode.PROTOCOL_V1 -> "v1:${config.normalizedBaseUrl}"
        CustomSourceMode.LOCAL_RULE -> "rule:${config.ruleDigest}"
    }
}

internal fun isLibraryFull(source: CustomSourceConfig, inspection: RuleInspection): Boolean {
    val library = source.ruleLibrary
    return library.none { it.ruleDigest == inspection.digest } &&
        library.size >= CustomSourceConfig.MAX_SAVED_RULES
}
