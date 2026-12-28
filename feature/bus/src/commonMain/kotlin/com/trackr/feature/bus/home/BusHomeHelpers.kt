package com.trackr.feature.bus.home

import com.trackr.core.data.repository.FavoritesRepository
import com.trackr.core.data.repository.LocationRepository
import com.trackr.core.data.repository.RealtimeRepository
import com.trackr.core.model.BusLineSummary
import com.trackr.core.model.FavoriteItem
import com.trackr.core.model.NearbyStop
import com.trackr.core.model.ProvinceCityCatalog
import com.trackr.core.model.TransitCity
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private val ROUTE_NUMBER_PREFIX_REGEX = Regex("^(\\d+)路")

/** 线路名开头的「1路」「10路」取出数字用于排序；没编号的排到最后 */
internal fun routeNumberOrderOf(lineName: String): Int {
    val match = ROUTE_NUMBER_PREFIX_REGEX.find(lineName.trim()) ?: return Int.MAX_VALUE
    return match.groupValues[1].toIntOrNull() ?: Int.MAX_VALUE
}

internal fun mapCityLines(city: TransitCity, summaries: List<BusLineSummary>): List<CityLineUi> =
    summaries
        .sortedWith(compareBy({ routeNumberOrderOf(it.name) }, { it.name }))
        .mapNotNull { summary ->
            val direction = summary.primaryDirection ?: return@mapNotNull null
            CityLineUi(
                key = summary.name,
                lineName = summary.name,
                startStop = direction.startStop,
                endStop = direction.endStop,
                isBidirectional = summary.directions.size > 1,
                open = LineTarget(
                    cityId = city.cityId,
                    lineId = direction.lineId,
                    targetOrder = 1,
                    stopId = "",
                    source = direction.source,
                    lineName = summary.name
                )
            )
        }

internal fun formatNearbyError(error: Throwable?): String {
    val detail = error?.message?.trim().orEmpty()
    return if (detail.isNotEmpty()) "附近站加载失败：$detail" else BusHomeViewModel.NEARBY_FAILED
}

/**
 * [LocationRepository.bestFix] 没给定位时，分清是哪一层的锅（提示文案和按钮都为它服务）。
 *
 * 顺序不能反：没授权时说「手机定位服务未开启」是误导（用户第一件事该是授权）；
 * 两层都正常时才是「这一轮没取到」。
 */
internal fun diagnoseLocationIssue(locationRepository: LocationRepository): LocationIssue = when {
    !locationRepository.hasPermission() -> LocationIssue.PermissionMissing
    !locationRepository.isSystemLocationEnabled() -> LocationIssue.ServiceDisabled
    else -> LocationIssue.Unavailable
}

internal fun provinceOf(city: TransitCity): String =
    city.province.ifBlank { ProvinceCityCatalog.inferProvince(city.cityName, city.mygolbsCityCode) }

internal fun updatedRecentCities(
    currentCity: TransitCity,
    existing: List<TransitCity>,
    selected: TransitCity
): List<TransitCity> =
    (listOf(currentCity) + existing)
        .filterNot { previous -> previous.matchesCity(selected) || previous.cityName.isBlank() }
        .distinctBy { previous -> previous.uniqueKey }
        .take(5)

internal fun resolveLocationFallbackCoords(state: BusHomeUiState): Pair<Double, Double> {
    val center = ProvinceCityCatalog.getCityCenterCoordinates(state.currentCity.cityName)
    val lat = if (state.currentLat > 0.0) state.currentLat else center.first
    val lng = if (state.currentLng > 0.0) state.currentLng else center.second
    return lat to lng
}

/**
 * 收藏实时批量加载器：
 * 仓库只回调成功项。首条立即显示，其余短时间内一起到达的结果合并发布（40ms 窗口），结束时才判缺项失败。
 */
internal class FavoriteRealtimeBatchLoader(
    private val favorites: FavoritesRepository,
    private val realtime: RealtimeRepository,
    private val favoriteUpdateTime: () -> String,
    private val onPublish: (updates: Map<String, NearbyStop>) -> Unit,
    private val onComplete: (
        updates: Map<String, NearbyStop>,
        liveExpected: Set<String>,
        failures: Map<String, String>
    ) -> Unit
) {
    private val lastFavoriteUpdate = mutableMapOf<String, String>()

    fun clearHistory() {
        lastFavoriteUpdate.clear()
    }

    suspend fun load(isLatest: () -> Boolean) = coroutineScope {
        val expected = currentFavoriteKeys()
        val updates = Channel<Pair<String, NearbyStop>>(Channel.UNLIMITED)
        val received = mutableSetOf<String>()
        val pending = mutableMapOf<String, NearbyStop>()
        var flushJob: Job? = null
        fun current() = isActive && isLatest()
        fun recordTimes() {
            if (pending.isEmpty()) return
            val time = favoriteUpdateTime()
            pending.keys.forEach { lastFavoriteUpdate[it] = time }
        }
        fun accept(key: String, stop: NearbyStop) {
            if (key !in expected || !current()) return
            received += key
            pending[key] = stop
        }
        fun publish() {
            if (!current() || pending.isEmpty()) return
            recordTimes()
            onPublish(pending.toMap())
            pending.clear()
        }

        // 单消费者协程独占维护 received / pending / lastFavoriteUpdate，避免多线程回调并发写可变集合。
        // flushJob 挂在外层 coroutineScope：批次结束关闭 Channel 后 consumer.join() 不必干等 40ms 定时。
        val batchScope = this
        val consumer = launch(start = CoroutineStart.UNDISPATCHED) {
            for ((key, stop) in updates) {
                accept(key, stop)
                if (received.size == 1) publish()
                else if (pending.isNotEmpty() && flushJob?.isActive != true) {
                    flushJob = batchScope.launch {
                        delay(40)
                        publish()
                    }
                }
            }
        }

        val result = try {
            realtime.refreshFavoritesRealtime { key, stop ->
                updates.trySend(key to stop)
            }
        } finally {
            updates.close()
        }
        consumer.join()
        flushJob?.cancel()
        if (!current()) return@coroutineScope
        result.getOrNull()?.forEach { (key, stop) ->
            if (key !in received) accept(key, stop)
        }
        recordTimes()
        val liveExpected = currentFavoriteKeys()
        lastFavoriteUpdate.keys.retainAll(liveExpected)
        val failures = ((expected intersect liveExpected) - received).associateWith { key ->
            lastFavoriteUpdate[key]?.let { "已过期 · $it" } ?: "更新失败"
        }
        onComplete(pending.toMap(), liveExpected, failures)
    }

    private fun currentFavoriteKeys(): Set<String> = buildSet {
        favorites.favorites.value.forEach { add(it.id) }
        favorites.favoriteStations.value.forEach { add(FavoriteItem.stationKey(it.id)) }
    }
}
