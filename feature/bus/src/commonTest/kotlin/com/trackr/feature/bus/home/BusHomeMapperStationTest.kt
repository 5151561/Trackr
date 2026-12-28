package com.trackr.feature.bus.home

import com.trackr.core.domain.arrival.ArrivalTone
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.FavoriteItem
import com.trackr.core.model.FavoriteStation
import com.trackr.core.model.GroupColor
import com.trackr.core.model.LiveBus
import com.trackr.core.model.NearbyStop
import com.trackr.core.model.NearbyStopLineStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** 首页收藏的站（issue #47，方案 A 一行）：标题、按到站先后取前 3 条、几种状态 */
class BusHomeMapperStationTest {

    private val station = FavoriteStation(
        id = "034_LEGACY_SOURCE_科技园", cityId = "034", stopName = "科技园", stopId = "s-north", physicalStId = "p-north",
        namesakeStId = "ns1", platformLabel = "往北", wgsLat = 31.2, wgsLng = 121.4, source = DataSourceType.CUSTOM
    )
    private val item = FavoriteItem.Station(station, groupId = "work", sortOrder = 0)

    private fun status(name: String, end: String, etaSeconds: Int? = null, order: Int = 3) = NearbyStopLineStatus(
        line = BusLineDirection(lineId = "L$name", name = name, startStop = "起点", endStop = end),
        targetOrder = 5,
        targetStopId = "s-north",
        targetStopName = "科技园",
        approachingBuses = etaSeconds?.let { listOf(LiveBus(busId = "b$name", plateOrFleetNo = "", order = order, etaSeconds = it)) }.orEmpty()
    )

    private fun stateWith(platform: NearbyStop?) = BusHomeUiState(
        favoriteGroups = listOf(FavoriteGroup(id = "work", name = "上班", color = GroupColor.Preset.BLUE)),
        favoriteItems = listOf(item),
        favoritesRealtime = platform?.let { mapOf(item.key to it) }.orEmpty()
    )

    private fun rowOf(platform: NearbyStop?): FavoriteRowUi.Station =
        assertIs<FavoriteRowUi.Station>(BusHomeMapper.favoriteRows(stateWith(platform)).single())

    @Test
    fun progressiveRefresh_onlyMapsChangedStation_inFixedLibraries() {
        for (count in listOf(6, 50, 200)) {
            var reads = 0
            val line = status("19", "终点", 120)
            val lines = object : AbstractList<NearbyStopLineStatus>() {
                override val size = 1
                override fun get(index: Int): NearbyStopLineStatus {
                    reads++
                    return line
                }
            }
            val items = List(count) { item.copy(station = station.copy(id = "$it"), sortOrder = it) }
            val empty = BusHomeUiState()
            var state = BusHomeMapper.derive(empty, empty.copy(favoriteItems = items))
            items.forEachIndexed { index, entry ->
                val stop = NearbyStop(stopId = "$index", name = "科技园", lines = lines)
                state = BusHomeMapper.derive(state, state.copy(favoritesRealtime = state.favoritesRealtime + (entry.key to stop)))
                assertEquals(StationStatus.Ready, (state.favoriteRows[index] as FavoriteRowUi.Station).status)
                assertEquals(index + 1, reads, "N=$count，每条到达只读取新站的线路")
            }
        }
    }

    @Test
    fun stationFailure_isDifferentFromLoadingAndNoPlatforms() {
        val failed = stateWith(null).copy(favoriteFailures = mapOf(item.key to "更新失败"))
        val row = assertIs<FavoriteRowUi.Station>(BusHomeMapper.favoriteRows(failed).single())
        assertEquals(StationStatus.Failed, row.status)
        assertEquals("更新失败", row.warning)
        assertNull(row.arrival)
    }

    @Test
    fun emptyFilteredFavorites_stillReuseDerivedListAndOtherCityFlag() {
        val otherCityItem = item.copy(station = station.copy(cityId = "999", cityName = "北京"))
        val raw = BusHomeUiState(
            favoriteItems = listOf(otherCityItem),
            favoritesCurrentCityOnly = true,
            currentCity = com.trackr.core.model.TransitCity(cityId = "034", cityName = "上海")
        )
        val first = BusHomeMapper.derive(BusHomeUiState(), raw)
        assertTrue(first.favoriteRows.isEmpty())
        assertTrue(first.hasOtherCityFavorites)
        val second = BusHomeMapper.derive(first, first.copy(isRefreshing = true))
        assertTrue(first.favoriteRows === second.favoriteRows)
        assertTrue(second.hasOtherCityFavorites)
    }

    @Test
    fun ready_sortsByArrival_takesThree_leadsWithFirst() {
        val platform = NearbyStop(
            stopId = "s-north", name = "科技园",
            lines = listOf(
                status("325", "科技园", etaSeconds = 240),
                status("M194", "西丽", etaSeconds = 540),
                status("B796", "深圳湾"),
                status("19", "蛇口港", etaSeconds = 120),
                status("204", "南山中心", etaSeconds = 660)
            )
        )

        val row = rowOf(platform)

        assertEquals("station_034_LEGACY_SOURCE_科技园", row.key)
        assertEquals("科技园 · 往北", row.title)
        assertEquals(StationStatus.Ready, row.status)
        assertEquals(listOf("19", "325", "M194"), row.lines.map { it.lineName })
        assertEquals("→ 蛇口港", row.lines.first().direction)
        assertEquals(5, row.lineCount)
        assertEquals("2 分钟", row.arrival?.big)
        assertEquals("5 条线", row.arrival?.small)
        assertEquals(GroupColor.Preset.BLUE, row.groupColor)
        assertTrue(row.spoken.isNotBlank())
        // 点开站点页停在默认站台
        assertEquals(
            StopTarget(cityId = "034", stopId = "s-north", stopName = "科技园", physicalStId = "p-north", namesakeStId = "ns1", lat = 31.2, lng = 121.4),
            row.open
        )
    }

    @Test
    fun noRealtimeYet_isLoading() {
        val row = rowOf(null)
        assertEquals(StationStatus.Loading, row.status)
        assertTrue(row.lines.isEmpty())
        assertEquals(ArrivalTone.Mute, row.arrival?.tone)
    }

    @Test
    fun platformWithoutLines_isNotFound() {
        val row = rowOf(NearbyStop(stopId = "s-north", name = "科技园"))
        assertEquals(StationStatus.NotFound, row.status)
        assertNull(row.arrival)
    }

    @Test
    fun noBusesAnywhere_keepsInterfaceOrder_noSinglePlatformLabel() {
        val single = item.copy(station = station.copy(platformLabel = ""))
        val state = BusHomeUiState(
            favoriteItems = listOf(single),
            favoritesRealtime = mapOf(
                single.key to NearbyStop(stopId = "s", name = "科技园", lines = listOf(status("A", "x"), status("B", "y")))
            )
        )

        val row = assertIs<FavoriteRowUi.Station>(BusHomeMapper.favoriteRows(state).single())

        assertEquals("科技园", row.title)
        assertEquals(listOf("A", "B"), row.lines.map { it.lineName })
    }

    @Test
    fun nearbyCard_sortToggle_byArrivalOrSourceOrder() {
        val stop = NearbyStop(
            stopId = "s-north",
            name = "科技园",
            lines = listOf(
                status("1路", "A", etaSeconds = 1920),
                status("2路", "B"),
                status("3路", "C", etaSeconds = 360),
                status("4路", "D", etaSeconds = 900)
            )
        )

        val sorted = BusHomeMapper.nearbyCards(BusHomeUiState(nearbyStops = listOf(stop), sortNearbyByArrival = true)).single()
        assertEquals(listOf("3路", "4路", "1路", "2路"), sorted.lines.map { it.lineName })

        // 默认（关着）按接口顺序
        val plain = BusHomeMapper.nearbyCards(BusHomeUiState(nearbyStops = listOf(stop))).single()
        assertEquals(listOf("1路", "2路", "3路", "4路"), plain.lines.map { it.lineName })
    }
}
