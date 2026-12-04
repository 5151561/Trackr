package com.trackr.core.network.provider.rule

import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.BusLineSummary
import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.LineTimetable
import com.trackr.core.model.NearbyStop
import com.trackr.core.model.TransitCity
import com.trackr.core.model.TransitSearchResult
import com.trackr.core.network.provider.ITransitProvider
import com.trackr.core.network.provider.custom.CustomTransitProvider
import com.trackr.core.network.provider.model.LineDetailRequest
import com.trackr.core.network.provider.model.StopDetailRequest

/**
 * 双模式数据源路由包装器：按当前 [CustomSourceConfig.mode] 动态分发至
 * [CustomTransitProvider]（标准协议 v1）或 [RuleBasedTransitProvider]（本地 JSON 规则）。
 *
 * 对上层 [com.trackr.core.data.provider.TransitProviderCoordinator] 与所有业务模块保持完全透明。
 */
class DelegatingCustomTransitProvider(
    private val protocolProvider: CustomTransitProvider,
    private val ruleProvider: RuleBasedTransitProvider,
    private val configProvider: () -> CustomSourceConfig
) : ITransitProvider {

    override val sourceType: DataSourceType = DataSourceType.CUSTOM

    private fun active(): ITransitProvider = when (configProvider().mode) {
        CustomSourceMode.PROTOCOL_V1 -> protocolProvider
        CustomSourceMode.LOCAL_RULE -> ruleProvider
    }

    override val cacheKey: String
        get() = when (configProvider().mode) {
            CustomSourceMode.PROTOCOL_V1 -> "v1:${protocolProvider.cacheKey}"
            CustomSourceMode.LOCAL_RULE -> "rule:${ruleProvider.cacheKey}"
        }

    override fun supportsLine(lineId: String): Boolean = active().supportsLine(lineId)
    override fun supportsStop(request: StopDetailRequest): Boolean = active().supportsStop(request)
    override fun supportsLocationRadar(): Boolean = active().supportsLocationRadar()
    override fun stopDetailIncludesBuses(): Boolean = active().stopDetailIncludesBuses()
    override suspend fun isCityReachable(city: TransitCity): Boolean = active().isCityReachable(city)
    override suspend fun listAllLines(city: TransitCity): List<BusLineSummary>? = active().listAllLines(city)
    override suspend fun getSupportedCities(): List<TransitCity> = active().getSupportedCities()
    override suspend fun resolveCityByLocation(wgsLat: Double, wgsLng: Double): String? =
        active().resolveCityByLocation(wgsLat, wgsLng)
    override suspend fun resolveDistrictByLocation(wgsLat: Double, wgsLng: Double): String? =
        active().resolveDistrictByLocation(wgsLat, wgsLng)
    override suspend fun resolveLocationByCoords(wgsLat: Double, wgsLng: Double): Pair<String?, String?> =
        active().resolveLocationByCoords(wgsLat, wgsLng)
    override suspend fun search(
        city: TransitCity,
        keyword: String,
        userLat: Double?,
        userLng: Double?
    ): TransitSearchResult = active().search(city, keyword, userLat, userLng)
    override suspend fun getNearbyStops(
        city: TransitCity,
        wgsLat: Double,
        wgsLng: Double,
        limit: Int
    ): List<NearbyStop> = active().getNearbyStops(city, wgsLat, wgsLng, limit)
    override suspend fun getStopDetail(city: TransitCity, request: StopDetailRequest): List<NearbyStop> =
        active().getStopDetail(city, request)
    override suspend fun getLineDetail(city: TransitCity, request: LineDetailRequest): BusLineDetail =
        active().getLineDetail(city, request)
    override suspend fun getTimetable(
        city: TransitCity,
        line: BusLineDirection,
        atTimeHHMM: String?
    ): LineTimetable = active().getTimetable(city, line, atTimeHHMM)
}
