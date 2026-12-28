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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.io.IOException
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.incrementAndFetch
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * [DefaultRealtimeRepository] 线路详情 in-flight 去重与短 TTL 缓存测试（数据源为假 Provider，不发 HTTP）。
 */
@OptIn(ExperimentalAtomicApi::class)
class RealtimeRepositoryLineDetailCacheTest {

    private class GatedLineProvider(override val sourceType: DataSourceType) : ITransitProvider {
        val lineDetailCalls = AtomicInt(0)
        @kotlin.concurrent.Volatile var gate: CompletableDeferred<Unit>? = null
        @kotlin.concurrent.Volatile var failNext: Boolean = false
        @kotlin.concurrent.Volatile var timetableNextDeparture: String? = null
        @kotlin.concurrent.Volatile var timetableGate: CompletableDeferred<Unit>? = null
        @kotlin.concurrent.Volatile var lineGates: Map<String, CompletableDeferred<Unit>> = emptyMap()

        override fun supportsLine(lineId: String): Boolean = true
        override fun supportsStop(request: StopDetailRequest): Boolean = true
        override fun supportsLocationRadar(): Boolean = false
        var cities: List<TransitCity> = emptyList()
        @kotlin.concurrent.Volatile var omitStops = false
        override suspend fun getSupportedCities(): List<TransitCity> = cities
        override suspend fun resolveCityByLocation(wgsLat: Double, wgsLng: Double): String? = null
        override suspend fun search(city: TransitCity, keyword: String, userLat: Double?, userLng: Double?) =
            TransitSearchResult(keyword)
        override suspend fun getNearbyStops(city: TransitCity, wgsLat: Double, wgsLng: Double, limit: Int) =
            emptyList<NearbyStop>()
        override suspend fun getStopDetail(city: TransitCity, request: StopDetailRequest) = emptyList<NearbyStop>()
        override suspend fun getTimetable(city: TransitCity, line: BusLineDirection, atTimeHHMM: String?): LineTimetable {
            timetableGate?.await()
            return LineTimetable(
                lineId = line.lineId,
                lineName = line.name,
                nextDeparture = timetableNextDeparture
            )
        }

        override suspend fun getLineDetail(city: TransitCity, request: LineDetailRequest): BusLineDetail {
            val requestGate = gate
            val n = lineDetailCalls.incrementAndFetch()
            requestGate?.await()
            lineGates[request.lineId]?.await()
            if (failNext) {
                failNext = false
                throw IOException("upstream error")
            }
            return BusLineDetail(
                line = BusLineDirection(lineId = request.lineId, name = "49路", startStop = "A", endStop = "B", source = sourceType),
                stops = if (omitStops) emptyList() else listOf(BusStop(stopId = "s1", name = "A", order = 1)),
                buses = emptyList(),
                targetOrder = request.targetOrder ?: 0,
                updatedAtMillis = n.toLong()
            )
        }
    }

    private val city = TransitCity(cityId = "034", cityName = "上海")
    private var now = 10_000L
    private val settings = FakeSettingsRepository()
    private lateinit var provider: GatedLineProvider
    private lateinit var repository: DefaultRealtimeRepository

    @BeforeTest
    fun setUp() {
        provider = GatedLineProvider(DataSourceType.CUSTOM)
        repository = DefaultRealtimeRepository(
            coordinator = TransitProviderCoordinator(provider),
            settings = settings,
            favoritesRepository = FakeFavoritesRepository(),
            searchHistory = FakeSearchHistoryRepository(),
            userLocation = { null },
            clock = MonotonicClock { now },
            fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        )
    }

    private suspend fun awaitCalls(expected: Int) {
        withTimeout(2_000L) {
            while (provider.lineDetailCalls.load() < expected) delay(5)
        }
    }

    @Test
    fun sourceSwitch_dropsCachedCitiesAndStaticStopsEvenWhenProviderKeyIsUnchanged() = runBlocking {
        provider.cities = listOf(city)
        assertEquals("上海", repository.getSupportedCities().getOrThrow().single().cityName)
        assertEquals("A", repository.getLineDetail(city, "L", targetOrder = 1).getOrThrow().stops.single().name)
        settings.setCustomSource(settings.customSource.value.copy(token = "changed"))
        provider.cities = listOf(TransitCity(cityId = "002", cityName = "北京"))
        provider.omitStops = true
        assertEquals("北京", repository.getSupportedCities().getOrThrow().single().cityName)
        assertTrue(repository.getLineDetail(city, "L", targetOrder = 2).getOrThrow().stops.isEmpty())
    }

    @Test
    fun sourceSwitch_isolatesFlightsAndRejectsLateBroadcastEvenAfterSwitchingBack() = runBlocking {
        val original = settings.customSource.value
        val updates = Channel<Long>(Channel.UNLIMITED)
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            repository.lineDetailUpdates.collect { updates.send(it.detail.updatedAtMillis) }
        }
        val gate = CompletableDeferred<Unit>()
        provider.gate = gate
        val old = async { repository.getLineDetail(city, "L", targetOrder = 1) }
        try {
            awaitCalls(1)
            provider.gate = null
            settings.setCustomSource(original.copy(baseUrl = "https://other.test"))
            withTimeout(2_000L) {
                assertEquals(2L, repository.getLineDetail(city, "L", targetOrder = 1).getOrThrow().updatedAtMillis)
                assertEquals(2L, updates.receive())
                settings.setCustomSource(original)
                assertEquals(3L, repository.getLineDetail(city, "L", targetOrder = 1).getOrThrow().updatedAtMillis)
                assertEquals(3L, updates.receive())
            }
            gate.complete(Unit)
            assertTrue(old.await().isFailure)
            kotlinx.coroutines.yield()
            assertTrue(updates.tryReceive().isFailure)
        } finally {
            gate.complete(Unit)
            collector.cancelAndJoin()
        }
    }

    @Test
    fun concurrentSameKey_requestsUpstreamOnce() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        provider.gate = gate

        val a = async(Dispatchers.Default) { repository.getLineDetail(city, "line_1", targetOrder = 3, stationId = "s3") }
        awaitCalls(1)
        val b = async(Dispatchers.Default) { repository.getLineDetail(city, "line_1", targetOrder = 3, stationId = "s3") }
        delay(50)
        gate.complete(Unit)

        assertTrue(a.await().isSuccess)
        assertTrue(b.await().isSuccess)
        assertEquals(1, provider.lineDetailCalls.load())
    }

    @Test
    fun withinTtl_reusesResult_andRefetchesAfterTtl() = runBlocking {
        val first = repository.getLineDetail(city, "line_1", targetOrder = 3).getOrThrow()
        now += DefaultRealtimeRepository.LINE_DETAIL_CACHE_TTL_MS - 1
        val second = repository.getLineDetail(city, "line_1", targetOrder = 3).getOrThrow()
        assertEquals(first.updatedAtMillis, second.updatedAtMillis)
        assertEquals(1, provider.lineDetailCalls.load())

        now += 1
        repository.getLineDetail(city, "line_1", targetOrder = 3).getOrThrow()
        assertEquals(2, provider.lineDetailCalls.load())
    }

    @Test
    fun differentTargetOrder_isSeparateKey() = runBlocking {
        repository.getLineDetail(city, "line_1", targetOrder = 3)
        repository.getLineDetail(city, "line_1", targetOrder = 4)
        repository.getLineDetail(city, "line_1", targetOrder = null)
        assertEquals(3, provider.lineDetailCalls.load())
    }

    @Test
    fun failure_isNotCached() = runBlocking {
        provider.failNext = true
        val failed = repository.getLineDetail(city, "line_1", targetOrder = 3)
        assertTrue(failed.isFailure)

        val ok = repository.getLineDetail(city, "line_1", targetOrder = 3)
        assertTrue(ok.isSuccess)
        assertEquals(2, provider.lineDetailCalls.load())
    }

    @Test
    fun cancelledCaller_doesNotFailOtherWaiter() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        provider.gate = gate

        val a = async(Dispatchers.Default) { repository.getLineDetail(city, "line_1", targetOrder = 3) }
        awaitCalls(1)
        val b = async(Dispatchers.Default) { repository.getLineDetail(city, "line_1", targetOrder = 3) }
        delay(50)

        a.cancelAndJoin()
        gate.complete(Unit)

        assertTrue(b.await().isSuccess)
        assertEquals(1, provider.lineDetailCalls.load())
    }

    @Test
    fun favoriteWithoutBuses_fallsBackToTimetableNextDeparture() = runBlocking {
        provider.timetableNextDeparture = "07:20"
        val favorites = FakeFavoritesRepository(
            initialFavorites = listOf(
                FavoriteStationLine(
                    id = "fav_1",
                    cityId = city.cityId,
                    cityName = city.cityName,
                    lineId = "line_1",
                    lineName = "49路",
                    startStop = "A",
                    endStop = "B",
                    targetStopId = "s1",
                    targetStopName = "A",
                    targetOrder = 1
                )
            )
        )
        val repo = DefaultRealtimeRepository(
            coordinator = TransitProviderCoordinator(provider),
            settings = settings,
            favoritesRepository = favorites,
            searchHistory = FakeSearchHistoryRepository(),
            userLocation = { null },
            clock = MonotonicClock { now },
            fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            nowHHmm = { "07:00" }
        )

        val result = repo.refreshFavoritesRealtime().getOrThrow()

        assertEquals("07:20", result.getValue("fav_1").lines.single().preArrivalTime)
        settings.setCustomSource(settings.customSource.value.copy(baseUrl = "https://other.test"))
        provider.timetableNextDeparture = "08:40"
        val switched = repo.refreshFavoritesRealtime().getOrThrow()
        assertEquals("08:40", switched.getValue("fav_1").lines.single().preArrivalTime)
    }

    @Test
    fun favoriteWithoutBuses_filtersExpiredTimetableNextDeparture() = runBlocking {
        provider.timetableNextDeparture = "12:15"
        val favorites = FakeFavoritesRepository(
            initialFavorites = listOf(
                FavoriteStationLine(
                    id = "fav_1",
                    cityId = city.cityId,
                    cityName = city.cityName,
                    lineId = "line_1",
                    lineName = "49路",
                    startStop = "A",
                    endStop = "B",
                    targetStopId = "s1",
                    targetStopName = "A",
                    targetOrder = 1
                )
            )
        )
        val repo = DefaultRealtimeRepository(
            coordinator = TransitProviderCoordinator(provider),
            settings = settings,
            favoritesRepository = favorites,
            searchHistory = FakeSearchHistoryRepository(),
            userLocation = { null },
            clock = MonotonicClock { now },
            fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            nowHHmm = { "15:00" }
        )

        val result = repo.refreshFavoritesRealtime().getOrThrow()

        assertEquals(null, result.getValue("fav_1").lines.single().preArrivalTime)
    }

    @Test
    fun refreshFavoritesRealtime_emitsFastItemBeforeSlowItemFinishes() = runBlocking {
        val slowGate = CompletableDeferred<Unit>()
        provider.lineGates = mapOf("line_slow" to slowGate)
        val favorites = FakeFavoritesRepository(
            initialFavorites = listOf(
                FavoriteStationLine(
                    id = "fav_fast",
                    cityId = city.cityId,
                    cityName = city.cityName,
                    lineId = "line_fast",
                    lineName = "1路",
                    startStop = "A",
                    endStop = "B",
                    targetStopId = "s1",
                    targetStopName = "A",
                    targetOrder = 1
                ),
                FavoriteStationLine(
                    id = "fav_slow",
                    cityId = city.cityId,
                    cityName = city.cityName,
                    lineId = "line_slow",
                    lineName = "2路",
                    startStop = "A",
                    endStop = "B",
                    targetStopId = "s1",
                    targetStopName = "A",
                    targetOrder = 1
                )
            )
        )
        val repo = DefaultRealtimeRepository(
            coordinator = TransitProviderCoordinator(provider),
            settings = settings,
            favoritesRepository = favorites,
            searchHistory = FakeSearchHistoryRepository(),
            userLocation = { null },
            clock = MonotonicClock { now },
            fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            nowHHmm = { "07:00" }
        )

        val fastArrived = CompletableDeferred<String>()
        val job = async(Dispatchers.Default) {
            repo.refreshFavoritesRealtime { key, _ ->
                if (key == "fav_fast") fastArrived.complete(key)
            }
        }

        // 快的那条在慢的那条还没放行前就已经回调出来了
        assertEquals("fav_fast", withTimeout(1_000L) { fastArrived.await() })
        slowGate.complete(Unit)
        val all = job.await().getOrThrow()
        assertEquals(setOf("fav_fast", "fav_slow"), all.keys)
    }

    @Test
    fun sourceSwitch_rejectsStaleNearbyStopAndSearchWithoutSavingHistory() = runBlocking {
        val nearbyGate = CompletableDeferred<Unit>()
        val stopGate = CompletableDeferred<Unit>()
        val searchGate = CompletableDeferred<Unit>()
        val history = FakeSearchHistoryRepository()
        val gated = object : ITransitProvider by provider {
            override fun supportsLocationRadar(): Boolean = true
            override suspend fun getNearbyStops(city: TransitCity, wgsLat: Double, wgsLng: Double, limit: Int): List<NearbyStop> {
                nearbyGate.await()
                return listOf(NearbyStop("n1", "旧附近站"))
            }
            override suspend fun getStopDetail(city: TransitCity, request: StopDetailRequest): List<NearbyStop> {
                stopGate.await()
                return listOf(NearbyStop("s1", "旧站台"))
            }
            override suspend fun search(city: TransitCity, keyword: String, userLat: Double?, userLng: Double?): TransitSearchResult {
                searchGate.await()
                return TransitSearchResult(keyword, stops = listOf(NearbyStop("s2", "旧搜索站")))
            }
        }
        val repo = DefaultRealtimeRepository(
            coordinator = TransitProviderCoordinator(gated),
            settings = settings,
            favoritesRepository = FakeFavoritesRepository(),
            searchHistory = history,
            userLocation = { null },
            clock = MonotonicClock { now },
            fetchScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        )
        val nearbyCall = async { repo.getNearbyStops(city, 31.2, 121.4) }
        val stopCall = async { repo.getStopDetail(city, stopId = "s1", stopName = "站") }
        val searchCall = async { repo.search(city, "49") }
        kotlinx.coroutines.yield()
        settings.setCustomSource(settings.customSource.value.copy(baseUrl = "https://other.test"))
        nearbyGate.complete(Unit)
        stopGate.complete(Unit)
        searchGate.complete(Unit)
        assertTrue(nearbyCall.await().isFailure)
        assertTrue(stopCall.await().isFailure)
        assertTrue(searchCall.await().isFailure)
        assertTrue(history.searchHistory.value.isEmpty())
    }
}
