package com.trackr.core.data.repository

import com.trackr.core.data.provider.TransitProviderCoordinator
import com.trackr.core.domain.platform.MonotonicClock
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.BusStop
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.FavoriteStationLine
import com.trackr.core.model.LineTimetable
import com.trackr.core.model.NearbyStop
import com.trackr.core.model.TransitCity
import com.trackr.core.model.TransitSearchResult
import com.trackr.core.network.provider.ITransitProvider
import com.trackr.core.network.provider.model.LineDetailRequest
import com.trackr.core.network.provider.model.StopDetailRequest
import com.trackr.core.testing.FakeFavoritesRepository
import com.trackr.core.testing.FakeSearchHistoryRepository
import com.trackr.core.testing.FakeSettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.concurrent.Volatile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * 验证 [DefaultRealtimeRepository] 跨数据源切换时的代次隔离：
 * 定位解析（逆地理 / 系统 Geocoder / 城市表）、城市可达探测与收藏时刻表兜底不得跨越数据源代次返回旧结果。
 */
class RealtimeRepositorySourceGenerationTest {

    private class GatedSourceProvider : ITransitProvider {
        override val sourceType: DataSourceType = DataSourceType.CUSTOM
        @Volatile var cacheKeyValue: String = "source-a"
        override val cacheKey: String get() = cacheKeyValue

        @Volatile var resolveLocationStarted: CompletableDeferred<Unit>? = null
        @Volatile var resolveLocationGate: CompletableDeferred<Unit>? = null
        @Volatile var resolvedLocation: Pair<String?, String?> = null to null

        @Volatile var citiesStarted: CompletableDeferred<Unit>? = null
        @Volatile var citiesGate: CompletableDeferred<Unit>? = null
        @Volatile var cities: List<TransitCity> = emptyList()

        @Volatile var reachableStarted: CompletableDeferred<Unit>? = null
        @Volatile var reachableGate: CompletableDeferred<Unit>? = null
        @Volatile var unreachableCityNames: Set<String> = emptySet()

        @Volatile var timetableStarted: CompletableDeferred<Unit>? = null
        @Volatile var timetableGate: CompletableDeferred<Unit>? = null
        @Volatile var timetableNextDeparture: String? = null

        override fun supportsLine(lineId: String): Boolean = true
        override fun supportsStop(request: StopDetailRequest): Boolean = true
        override fun supportsLocationRadar(): Boolean = true

        override suspend fun resolveLocationByCoords(wgsLat: Double, wgsLng: Double): Pair<String?, String?> {
            resolveLocationStarted?.complete(Unit)
            resolveLocationGate?.await()
            return resolvedLocation
        }

        override suspend fun resolveCityByLocation(wgsLat: Double, wgsLng: Double): String? =
            resolveLocationByCoords(wgsLat, wgsLng).first

        override suspend fun getSupportedCities(): List<TransitCity> {
            citiesStarted?.complete(Unit)
            citiesGate?.await()
            return cities
        }

        override suspend fun isCityReachable(city: TransitCity): Boolean {
            reachableStarted?.complete(Unit)
            reachableGate?.await()
            return city.cityName !in unreachableCityNames
        }

        override suspend fun getLineDetail(city: TransitCity, request: LineDetailRequest): BusLineDetail =
            BusLineDetail(
                line = BusLineDirection(
                    lineId = request.lineId,
                    name = "49路",
                    startStop = "A",
                    endStop = "B",
                    source = sourceType
                ),
                stops = listOf(BusStop(stopId = "s1", name = "A", order = 1)),
                buses = emptyList(),
                targetOrder = request.targetOrder ?: 1
            )

        override suspend fun getTimetable(city: TransitCity, line: BusLineDirection, atTimeHHMM: String?): LineTimetable {
            timetableStarted?.complete(Unit)
            timetableGate?.await()
            return LineTimetable(
                lineId = line.lineId,
                lineName = line.name,
                nextDeparture = timetableNextDeparture
            )
        }

        override suspend fun getNearbyStops(city: TransitCity, wgsLat: Double, wgsLng: Double, limit: Int): List<NearbyStop> =
            emptyList()

        override suspend fun getStopDetail(city: TransitCity, request: StopDetailRequest): List<NearbyStop> =
            emptyList()

        override suspend fun search(city: TransitCity, keyword: String, userLat: Double?, userLng: Double?): TransitSearchResult =
            TransitSearchResult(keyword)
    }

    private fun switchSource(settings: FakeSettingsRepository, provider: GatedSourceProvider, newKey: String = "source-b") {
        provider.cacheKeyValue = newKey
        settings.setCustomSource(settings.customSource.value.copy(baseUrl = "https://$newKey.test"))
    }

    @Test
    fun resolveCityByLocation_failsWhenSourceSwitchesDuringResolveLocationByCoords() = runBlocking {
        val settings = FakeSettingsRepository()
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val provider = GatedSourceProvider().apply {
            resolveLocationStarted = started
            resolveLocationGate = gate
            resolvedLocation = "上海" to "黄浦区"
            cities = listOf(TransitCity(cityId = "new-sh", cityName = "上海", province = "上海"))
        }
        val repo = DefaultRealtimeRepository(
            coordinator = TransitProviderCoordinator(provider),
            settings = settings,
            favoritesRepository = FakeFavoritesRepository(),
            searchHistory = FakeSearchHistoryRepository(),
            userLocation = { null },
            clock = MonotonicClock { 0L },
            fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        )

        val call = async { repo.resolveCityByLocation(31.23, 121.47) }
        withTimeout(2_000L) { started.await() }
        switchSource(settings, provider)
        gate.complete(Unit)

        val result = withTimeout(2_000L) { call.await() }
        assertTrue(result.isFailure)
        assertEquals("数据源已切换", result.exceptionOrNull()?.message)
    }

    @Test
    fun resolveCityByLocation_failsWhenSourceSwitchesDuringPlatformGeocoder() = runBlocking {
        val settings = FakeSettingsRepository()
        val geoStarted = CompletableDeferred<Unit>()
        val geoGate = CompletableDeferred<Unit>()
        val provider = GatedSourceProvider().apply {
            // 只返回地级市，触发 PlatformGeocoder 补齐区县
            resolvedLocation = "玉林" to null
            cities = listOf(
                TransitCity(cityId = "new-yl", cityName = "玉林", mygolbsCityCode = "450900", province = "广西"),
                TransitCity(cityId = "new-bl", cityName = "北流", mygolbsCityCode = "450981", province = "广西")
            )
        }
        val repo = DefaultRealtimeRepository(
            coordinator = TransitProviderCoordinator(provider),
            settings = settings,
            favoritesRepository = FakeFavoritesRepository(),
            searchHistory = FakeSearchHistoryRepository(),
            userLocation = { null },
            geocoder = PlatformGeocoder { _, _ ->
                geoStarted.complete(Unit)
                geoGate.await()
                "玉林市" to "北流市"
            },
            clock = MonotonicClock { 0L },
            fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        )

        val call = async { repo.resolveCityByLocation(22.708, 110.354) }
        withTimeout(2_000L) { geoStarted.await() }
        switchSource(settings, provider)
        geoGate.complete(Unit)

        val result = withTimeout(2_000L) { call.await() }
        assertTrue(result.isFailure)
        assertEquals("数据源已切换", result.exceptionOrNull()?.message)
    }

    @Test
    fun resolveCityByLocation_failsWhenSourceSwitchesDuringPlatformGeocoderError() = runBlocking {
        val settings = FakeSettingsRepository()
        val geoStarted = CompletableDeferred<Unit>()
        val geoGate = CompletableDeferred<Unit>()
        val provider = GatedSourceProvider().apply {
            resolvedLocation = "上海" to null
            cities = listOf(TransitCity(cityId = "new-sh", cityName = "上海", province = "上海"))
        }
        val repo = DefaultRealtimeRepository(
            coordinator = TransitProviderCoordinator(provider),
            settings = settings,
            favoritesRepository = FakeFavoritesRepository(),
            searchHistory = FakeSearchHistoryRepository(),
            userLocation = { null },
            geocoder = PlatformGeocoder { _, _ ->
                geoStarted.complete(Unit)
                geoGate.await()
                throw IllegalStateException("geocoder unavailable")
            },
            clock = MonotonicClock { 0L },
            fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        )

        val call = async { repo.resolveCityByLocation(31.23, 121.47) }
        withTimeout(2_000L) { geoStarted.await() }
        switchSource(settings, provider)
        geoGate.complete(Unit)

        val result = withTimeout(2_000L) { call.await() }
        assertTrue(result.isFailure)
        assertEquals("数据源已切换", result.exceptionOrNull()?.message)
    }

    @Test
    fun resolveCityByLocation_propagatesCancellationFromPlatformGeocoder() = runBlocking<Unit> {
        val provider = GatedSourceProvider().apply {
            resolvedLocation = null to null
        }
        val repo = DefaultRealtimeRepository(
            coordinator = TransitProviderCoordinator(provider),
            settings = FakeSettingsRepository(),
            favoritesRepository = FakeFavoritesRepository(),
            searchHistory = FakeSearchHistoryRepository(),
            userLocation = { null },
            geocoder = PlatformGeocoder { _, _ -> throw CancellationException("cancelled") },
            clock = MonotonicClock { 0L },
            fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        )

        assertFailsWith<CancellationException> {
            repo.resolveCityByLocation(31.23, 121.47)
        }
    }

    @Test
    fun resolveCityByLocation_failsWhenSourceSwitchesDuringGetSupportedCities() = runBlocking {
        val settings = FakeSettingsRepository()
        val citiesStarted = CompletableDeferred<Unit>()
        val citiesGate = CompletableDeferred<Unit>()
        val provider = GatedSourceProvider().apply {
            resolvedLocation = "上海" to "黄浦区"
            this.citiesStarted = citiesStarted
            this.citiesGate = citiesGate
            cities = listOf(TransitCity(cityId = "old-sh", cityName = "上海", province = "上海"))
        }
        val repo = DefaultRealtimeRepository(
            coordinator = TransitProviderCoordinator(provider),
            settings = settings,
            favoritesRepository = FakeFavoritesRepository(),
            searchHistory = FakeSearchHistoryRepository(),
            userLocation = { null },
            clock = MonotonicClock { 0L },
            fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        )

        val call = async { repo.resolveCityByLocation(31.23, 121.47) }
        withTimeout(2_000L) { citiesStarted.await() }
        switchSource(settings, provider)
        citiesGate.complete(Unit)

        val result = withTimeout(2_000L) { call.await() }
        assertTrue(result.isFailure)
        assertEquals("数据源已切换", result.exceptionOrNull()?.message)
    }

    @Test
    fun unreachableCities_returnsEmptySetWhenSourceSwitchesMidProbe() = runBlocking {
        val settings = FakeSettingsRepository()
        val probeStarted = CompletableDeferred<Unit>()
        val probeGate = CompletableDeferred<Unit>()
        val shanghai = TransitCity(cityId = "034", cityName = "上海", province = "上海")
        val beijing = TransitCity(cityId = "002", cityName = "北京", province = "北京")
        val provider = GatedSourceProvider().apply {
            reachableStarted = probeStarted
            reachableGate = probeGate
            unreachableCityNames = setOf("上海")
        }
        val repo = DefaultRealtimeRepository(
            coordinator = TransitProviderCoordinator(provider),
            settings = settings,
            favoritesRepository = FakeFavoritesRepository(),
            searchHistory = FakeSearchHistoryRepository(),
            userLocation = { null },
            clock = MonotonicClock { 0L },
            fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        )

        // 先确认未切换时能正常识别不可达城市
        probeGate.complete(Unit)
        assertEquals(setOf("上海"), repo.unreachableCities(listOf(shanghai, beijing)))

        // 探测中途切换数据源，必须丢弃旧源探测结果返回空集
        val secondStarted = CompletableDeferred<Unit>()
        val secondGate = CompletableDeferred<Unit>()
        provider.reachableStarted = secondStarted
        provider.reachableGate = secondGate

        val probeCall = async { repo.unreachableCities(listOf(shanghai, beijing)) }
        withTimeout(2_000L) { secondStarted.await() }
        switchSource(settings, provider)
        secondGate.complete(Unit)

        val result = withTimeout(2_000L) { probeCall.await() }
        assertTrue(result.isEmpty())
    }

    @Test
    fun refreshFavoritesRealtime_failsWhenSourceSwitchesDuringTimetableFallback() = runBlocking {
        val settings = FakeSettingsRepository()
        val timetableStarted = CompletableDeferred<Unit>()
        val timetableGate = CompletableDeferred<Unit>()
        val provider = GatedSourceProvider().apply {
            this.timetableStarted = timetableStarted
            this.timetableGate = timetableGate
            timetableNextDeparture = "07:20"
        }
        val fav = FavoriteStationLine(
            id = "fav_1",
            cityId = "034",
            cityName = "上海",
            lineId = "line_1",
            lineName = "49路",
            startStop = "A",
            endStop = "B",
            targetStopId = "s1",
            targetStopName = "A",
            targetOrder = 1
        )
        val repo = DefaultRealtimeRepository(
            coordinator = TransitProviderCoordinator(provider),
            settings = settings,
            favoritesRepository = FakeFavoritesRepository(initialFavorites = listOf(fav)),
            searchHistory = FakeSearchHistoryRepository(),
            userLocation = { null },
            clock = MonotonicClock { 10_000L },
            fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            nowHHmm = { "07:00" }
        )

        val emitted = mutableListOf<String>()
        val call = async {
            repo.refreshFavoritesRealtime { key, _ -> emitted += key }
        }
        withTimeout(2_000L) { timetableStarted.await() }
        switchSource(settings, provider)
        timetableGate.complete(Unit)

        val result = withTimeout(2_000L) { call.await() }
        assertTrue(result.isFailure)
        assertEquals("数据源已切换", result.exceptionOrNull()?.message)
        assertTrue(emitted.isEmpty(), "切换后不得把旧代次收藏结果回调给调用方")
    }
}
