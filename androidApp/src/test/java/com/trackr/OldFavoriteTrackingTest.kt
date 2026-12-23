package com.trackr

import androidx.lifecycle.viewModelScope
import com.trackr.core.data.provider.TransitProviderCoordinator
import com.trackr.core.data.repository.DefaultRealtimeRepository
import com.trackr.core.data.repository.DefaultTrackingRepository
import com.trackr.core.data.repository.InMemoryTrackingSessionStore
import com.trackr.core.data.repository.RealtimeRepository
import com.trackr.core.data.repository.TrackingPoller
import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.FavoriteStationLine
import com.trackr.core.model.TransitCity
import com.trackr.core.network.provider.custom.CustomTransitProvider
import com.trackr.core.testing.FakeClock
import com.trackr.core.testing.FakeFavoritesRepository
import com.trackr.core.testing.FakeLocationRepository
import com.trackr.core.testing.FakeRealtimeRepository
import com.trackr.core.testing.FakeSearchHistoryRepository
import com.trackr.core.testing.FakeSettingsRepository
import com.trackr.core.testing.FakeTrackingController
import com.trackr.core.testing.FakeTransitCodeLauncher
import com.trackr.core.testing.FakeUserLocationStore
import com.trackr.core.testing.MainDispatcherHolder
import com.trackr.data.repository.FakeScheduledReminderRepository
import com.trackr.feature.bus.home.BusHomeViewModel
import com.trackr.feature.bus.home.FavoriteRowUi
import com.trackr.ui.screens.linedetail.LineDetailViewModel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.seconds

/** #83：用真实协议和轮询器走完收藏 → 详情 → 追踪。假服务返回的线路刻意不带城市字段。 */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [34])
class OldFavoriteTrackingTest {
    private val main = MainDispatcherHolder()
    private val sh = TransitCity("sh", "上海", "shanghai", mygolbsCityCode = "310000")
    private val bj = TransitCity("bj", "北京", "beijing", mygolbsCityCode = "110000")

    @Before fun setup() = main.install()
    @After fun tearDown() = main.reset()

    @Test fun oldFavoriteWithNameOnly() = simulate(TransitCity("", "上海市"))
    @Test fun oldFavoriteWithoutCity() = simulate(TransitCity("", ""))
    @Test fun oldFavoriteWithCodeOnly() = simulate(TransitCity("", "", mygolbsCityCode = "310000"))
    @Test fun newFavorite() = simulate(sh)
    @Test fun switchCityBeforePolling() = simulate(TransitCity("", "上海市"), switchCity = true)

    private fun simulate(saved: TransitCity, switchCity: Boolean = false) = runTest(main.dispatcher) {
        val favorite = FavoriteStationLine(
            id = "${saved.cityId}_L83_3", cityId = saved.cityId, cityName = saved.cityName,
            mygolbsCityCode = saved.mygolbsCityCode.orEmpty(), lineId = "L83", lineName = "模拟83路",
            startStop = "甲", endStop = "丙", targetStopId = "s3", targetStopName = "丙", targetOrder = 3
        )
        val calls = mutableListOf<JSONObject>()
        val client = HttpClient(MockEngine { request ->
            check(request.url.encodedPath == "/v1/line")
            val body = JSONObject((request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString())
            val city = body.getJSONObject("city")
            val empty = listOf("cityId", "cityName", "adcode").all { city.optString(it).isBlank() }
            val status = if (empty) HttpStatusCode.BadRequest else HttpStatusCode.OK
            calls += body
            println("POST /v1/line #${calls.size} city=$city HTTP ${status.value}")
            respond(if (empty) "缺少城市" else LINE_RESPONSE, status)
        })
        val provider = CustomTransitProvider(client) { CustomSourceConfig(baseUrl = "https://mock.test") }
        val clock = FakeClock()
        val settings = FakeSettingsRepository(sh)
        val favorites = FakeFavoritesRepository(initialFavorites = listOf(favorite))
        val realtime = DefaultRealtimeRepository(
            TransitProviderCoordinator(provider), settings, favorites, FakeSearchHistoryRepository(),
            userLocation = { null }, clock = clock, fetchScope = backgroundScope
        )
        val tracking = DefaultTrackingRepository(InMemoryTrackingSessionStore(), backgroundScope, clock, clock)
        val controller = FakeTrackingController(tracking)
        // 首页其他请求（附近站、城市列表等）不参与这次模拟。
        val refreshed = CompletableDeferred<Boolean>()
        val homeRealtime = object : RealtimeRepository by FakeRealtimeRepository() {
            override suspend fun refreshFavoritesRealtime() = realtime.refreshFavoritesRealtime().also {
                refreshed.complete(it.getOrNull()?.containsKey(favorite.id) == true)
            }

            override suspend fun refreshFavoritesRealtime(onItemLoaded: (String, com.trackr.core.model.NearbyStop) -> Unit) =
                realtime.refreshFavoritesRealtime(onItemLoaded).also {
                    refreshed.complete(it.getOrNull()?.containsKey(favorite.id) == true)
                }
        }
        val home = BusHomeViewModel(
            settings, favorites, homeRealtime, FakeUserLocationStore(), FakeLocationRepository(),
            controller, tracking, FakeTransitCodeLauncher(), enableAutoPolling = false
        )
        var detail: LineDetailViewModel? = null
        try {
            assertTrue("首页收藏刷新失败", refreshed.await())
            val state = home.uiState.first { favorite.id in it.favoritesRealtime && it.favoriteRows.isNotEmpty() }
            val key = state.favoriteRows.filterIsInstance<FavoriteRowUi.Stop>().single().open
            clock.advanceBy(10.seconds) // 超过详情缓存 TTL，确保每一步都实际生成协议请求
            detail = LineDetailViewModel(
                cityId = key.cityId, initialLineId = key.lineId, initialTargetOrder = key.targetOrder,
                entryCityName = key.cityName, entryCityCode = key.mygolbsCityCode,
                initialStationId = key.stopId, initialSource = key.source, lineNameHint = key.lineName,
                settings = settings, favorites = favorites, realtime = realtime,
                reminderRepository = FakeScheduledReminderRepository(), trackingRepository = tracking,
                trackingController = controller, enableAutoPolling = false
            )
            val loaded = detail.uiState.first { !it.isLoading }
            assertEquals("s3", loaded.selectedStop?.stopId)
            assertTrue(detail.startTrackingSelectedStop())
            val session = tracking.sessions.value.single()
            if (switchCity) settings.selectCity(bj)
            val poller = TrackingPoller(
                tracking, realtime, settings, clock, clock, locationEnabled = { false }, serviceFix = { null },
                onEffect = { _, _ -> }, requestDispatcher = main.dispatcher
            )
            clock.advanceBy(10.seconds)
            var rounds = 0
            launch {
                poller.run(session.sessionId, session.generation) {
                    rounds++
                    val result = tracking.sessions.value.single()
                    println("poll=$rounds refreshFailed=${result.refreshFailed} stopsRemaining=${result.state.stopsRemaining}")
                    assertFalse(result.refreshFailed)
                    assertEquals(2, result.state.stopsRemaining)
                    clock.advanceBy(10.seconds)
                    if (rounds == 2) cancel()
                }
            }.join()
            assertEquals(2, rounds)
            assertEquals(4, calls.size)
            calls.forEach { body ->
                assertEquals("L83", body.getString("lineId"))
                assertEquals("s3", body.getString("stationId"))
                assertEquals(3, body.getInt("targetOrder"))
                val city = body.getJSONObject("city")
                assertEquals(sh.cityId, city.getString("cityId"))
                assertEquals(sh.cityName, city.getString("cityName"))
                assertEquals(sh.mygolbsCityCode, city.getString("adcode"))
            }
        } finally {
            detail?.viewModelScope?.cancel()
            home.viewModelScope.cancel()
            client.close()
        }
    }

    private companion object {
        const val LINE_RESPONSE = """{
            "line":{"lineId":"L83","name":"模拟83路","startStop":"甲","endStop":"丙"},
            "stops":[{"stopId":"s1","name":"甲","order":1},{"stopId":"s2","name":"乙","order":2},
                     {"stopId":"s3","name":"丙","order":3}],
            "buses":[{"busId":"mock-bus","plateOrFleetNo":"模拟01","order":1,"etaSeconds":120}],"targetOrder":3
        }"""
    }
}
