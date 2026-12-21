package com.trackr.core.network.remote.amap

import com.trackr.core.network.json.JSONArray
import com.trackr.core.network.testing.MockReply
import com.trackr.core.network.testing.mockHttpClient
import com.trackr.core.network.testing.unusedHttpClient
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AmapTransitApiClientTest {

    private val client = AmapTransitApiClient(unusedHttpClient())

    @Test
    fun parseTransitsToSchemes_parsesCorrectly() {
        val sampleJson = """
        [
          {
            "cost": "3.0",
            "duration": 2400,
            "walking_distance": 350,
            "segments": [
              {
                "walking": { "distance": 150 },
                "bus": {
                  "buslines": [
                    {
                      "name": "101路(红树林--海上世界)",
                      "id": "1101",
                      "departure_stop": { "name": "高新南十一道", "location": "113.951,22.531" },
                      "arrival_stop": { "name": "世界之窗地铁站", "location": "113.972,22.534" },
                      "via_num": 4
                    }
                  ]
                }
              },
              {
                "walking": { "distance": 200 },
                "bus": {
                  "buslines": [
                    {
                      "name": "52路(东昌总站--福田口岸)",
                      "id": "1152",
                      "departure_stop": { "name": "世界之窗地铁站", "location": "113.972,22.534" },
                      "arrival_stop": { "name": "科技园总站", "location": "113.985,22.540" },
                      "via_num": 3
                    }
                  ]
                }
              }
            ]
          }
        ]
        """.trimIndent()

        val jsonArray = JSONArray(sampleJson)
        val schemes = client.parseTransitsToSchemes(
            transitsArray = jsonArray,
            originName = "高新南",
            destName = "科技园",
            cityName = "深圳"
        )

        assertEquals(1, schemes.size)
        val scheme = schemes[0]
        assertEquals("101路 ➔ 52路 · 1次换乘", scheme.title)
        assertEquals(40, scheme.durationMinutes) // (2400 + 59) / 60 = 40
        assertEquals(350, scheme.walkingMeters)
        assertEquals("3.0", scheme.costYuan)
        assertEquals(1, scheme.transferCount)

        val group = scheme.group
        assertNotNull(group)
        assertTrue(group.isTemporary)
        assertEquals(2, group.legs.size)

        // 验证第 1 程
        val leg1 = group.legs[0]
        assertEquals("高新南十一道", leg1.fromStopName)
        assertEquals("世界之窗地铁站", leg1.toStopName)
        assertEquals("101路", leg1.primaryLine?.lineName)
        assertEquals(150, leg1.walkingDistanceMeters)

        // 验证第 2 程
        val leg2 = group.legs[1]
        assertEquals("世界之窗地铁站", leg2.fromStopName)
        assertEquals("科技园总站", leg2.toStopName)
        assertEquals("52路", leg2.primaryLine?.lineName)
        assertEquals(200, leg2.walkingDistanceMeters)
    }

    @Test
    fun parseTransitsToSchemes_parsesPolylineAndFinalWalk() {
        // 一程公交（带 polyline）+ 末段步行（segments 最后一段只有 walking，bus.buslines 空）
        val sampleJson = """
        [
          {
            "cost": "2.0",
            "duration": 1800,
            "walking_distance": 300,
            "segments": [
              {
                "walking": {
                  "steps": [
                    { "polyline": "121.100,31.100;121.101,31.101" }
                  ]
                },
                "bus": {
                  "buslines": [
                    {
                      "name": "100路",
                      "id": "b100",
                      "departure_stop": { "name": "起点站", "location": "121.102,31.102" },
                      "arrival_stop": { "name": "终点站", "location": "121.110,31.110" },
                      "via_num": 5,
                      "polyline": "121.102,31.102;121.105,31.105;121.110,31.110"
                    }
                  ]
                }
              },
              {
                "walking": {
                  "steps": [
                    { "polyline": "121.110,31.110;121.111,31.111;121.112,31.112" }
                  ]
                },
                "bus": { "buslines": [] }
              }
            ]
          }
        ]
        """.trimIndent()

        val schemes = client.parseTransitsToSchemes(
            transitsArray = JSONArray(sampleJson),
            originName = "家",
            destName = "公司",
            cityName = "上海"
        )

        assertEquals(1, schemes.size)
        val scheme = schemes[0]
        val leg = scheme.group.legs[0]

        // 乘车轨迹 ridePath 被解析（3 个点）
        assertEquals(3, leg.ridePath.size)
        assertEquals(31.102, leg.ridePath.first().lat, 1e-6)
        assertEquals(121.102, leg.ridePath.first().lng, 1e-6)

        // 上车前步行轨迹被解析（2 个点）
        assertEquals(2, leg.walkPathBefore.size)

        // 末段步行（末站 -> 目的地）被解析（3 个点）
        assertEquals(3, scheme.finalWalkPath.size)
        assertEquals(31.112, scheme.finalWalkPath.last().lat, 1e-6)
    }

    @Test
    fun parseTransitsToSchemes_multiCandidate_usesMainLineStation() {
        // 同一程多条候选线路：站名/坐标应以第一条（主线路）为准，不被最后一条覆盖
        val sampleJson = """
        [
          {
            "cost": "2.0",
            "duration": 1200,
            "walking_distance": 0,
            "segments": [
              {
                "bus": {
                  "buslines": [
                    {
                      "name": "1路",
                      "id": "l1",
                      "departure_stop": { "name": "主线上车站", "location": "120.0,30.0" },
                      "arrival_stop": { "name": "主线下车站", "location": "120.1,30.1" },
                      "via_num": 3
                    },
                    {
                      "name": "2路",
                      "id": "l2",
                      "departure_stop": { "name": "备选上车站", "location": "120.5,30.5" },
                      "arrival_stop": { "name": "备选下车站", "location": "120.6,30.6" },
                      "via_num": 4
                    }
                  ]
                }
              }
            ]
          }
        ]
        """.trimIndent()

        val schemes = client.parseTransitsToSchemes(
            transitsArray = JSONArray(sampleJson),
            originName = "起",
            destName = "终",
            cityName = "杭州"
        )

        val leg = schemes[0].group.legs[0]
        assertEquals("主线上车站", leg.fromStopName)
        assertEquals("主线下车站", leg.toStopName)
        assertEquals(30.0, leg.fromStopLat, 1e-6)
        assertEquals(2, leg.candidateLines.size)
    }

    @Test
    fun parseTransitsToSchemes_directBus_parsesCorrectly() {
        val sampleJson = """
        [
          {
            "cost": "2.0",
            "duration": 1800,
            "walking_distance": 100,
            "segments": [
              {
                "walking": { "distance": 100 },
                "bus": {
                  "buslines": [
                    {
                      "name": "911路",
                      "id": "911",
                      "departure_stop": { "name": "老西门", "location": "121.49,31.22" },
                      "arrival_stop": { "name": "静安寺", "location": "121.44,31.23" },
                      "via_num": 6
                    }
                  ]
                }
              }
            ]
          }
        ]
        """.trimIndent()

        val jsonArray = JSONArray(sampleJson)
        val schemes = client.parseTransitsToSchemes(
            transitsArray = jsonArray,
            originName = "老西门",
            destName = "静安寺",
            cityName = "上海"
        )

        assertEquals(1, schemes.size)
        val scheme = schemes[0]
        assertEquals("911路 直达", scheme.title)
        assertEquals(0, scheme.transferCount)
        assertEquals(1, scheme.group.legs.size)
        assertEquals("老西门", scheme.group.legs[0].fromStopName)
        assertEquals("静安寺", scheme.group.legs[0].toStopName)
    }

    @Test
    fun buildTransitIntegratedUrl_formatsCoordinatesToSixDecimalsAndEncodes() {
        val url = AmapTransitApiClient.buildTransitIntegratedUrl(
            originLngLat = "120.12345678, 30.1",
            destinationLngLat = "121.5,31.23456789",
            city = "杭州",
            key = "k",
            cityd = "310100",
            nightFlag = 1
        )
        assertTrue(url.contains("origin=120.123457%2C30.100000"))
        assertTrue(url.contains("destination=121.500000%2C31.234568"))
        assertTrue(url.contains("&cityd=310100"))
        assertTrue(url.contains("&nightflag=1"))
        assertTrue(url.contains("&city=%E6%9D%AD%E5%B7%9E"))
    }

    @Test
    fun buildTransitIntegratedUrl_sameCity_omitsCityd() {
        val url = AmapTransitApiClient.buildTransitIntegratedUrl(
            originLngLat = "120.1,30.1",
            destinationLngLat = "120.2,30.2",
            city = "杭州",
            key = "k"
        )
        assertFalse(url.contains("cityd="))
        assertTrue(url.contains("&nightflag=0"))
    }

    // formatLngLat_usesDotDecimalSeparatorRegardlessOfLocale 要改系统 Locale，只能在 JVM 上跑：见 androidHostTest 的 AmapFormatJvmTest

    @Test
    fun formatLngLat_roundsHalfUpToSixDecimals() {
        assertEquals("120.100000,30.200000", AmapTransitApiClient.formatLngLat("120.1,30.2"))
        assertEquals("120.123457,30.000000", AmapTransitApiClient.formatLngLat("120.1234565,30"))
        assertEquals("-0.500000,1.000000", AmapTransitApiClient.formatLngLat("-0.5,0.9999999"))
        assertNull(AmapTransitApiClient.formatLngLat("bad"))
    }

    /** Ktor 发出去的地址必须和拼好的串一字不差（不能把 %2C 之类再编码一遍） */
    @Test
    fun planTransit_sendsBuiltUrlUnchanged() = runBlocking {
        var sentUrl = ""
        val web = AmapTransitApiClient(mockHttpClient { request ->
            sentUrl = request.url
            MockReply("""{"status":"1","route":{"transits":[]}}""")
        })
        val result = web.planTransit(
            originLngLat = "120.1,30.1",
            destinationLngLat = "120.2,30.2",
            city = "杭州",
            apiKey = "k+/=",
            nightFlag = 0
        )
        assertTrue(result.isSuccess)
        val expected = AmapTransitApiClient.buildTransitIntegratedUrl(
            originLngLat = "120.1,30.1",
            destinationLngLat = "120.2,30.2",
            city = "杭州",
            key = "k+/=",
            nightFlag = 0
        )
        assertEquals(expected, sentUrl)
    }

    @Test
    fun searchPoiTips_parsesTipsAndKeepsOnlyValidAdcode() = runBlocking {
        val web = AmapTransitApiClient(mockHttpClient { _ ->
            MockReply(
                """{"status":"1","tips":[
                    {"name":"人民广场","location":"121.47,31.23","district":"上海市黄浦区","address":[],"adcode":"310101"},
                    {"name":"无坐标","location":[],"adcode":[]},
                    {"name":"公交站","location":"121.48,31.24","adcode":[]}
                ]}"""
            )
        })
        val tips = web.searchPoiTips("人民", "上海", apiKey = "k").getOrThrow()
        assertEquals(listOf("人民广场", "公交站"), tips.map { it.name })
        assertEquals("310101", tips[0].adcode)
        assertEquals("", tips[1].adcode)
        assertEquals("[]", tips[0].address)
    }

    @Test
    fun buildInputTipsUrl_allowsCrossCityByDefault_andSupportsCityLimit() {
        val defaultUrl = AmapTransitApiClient.buildInputTipsUrl("昆山南站", "上海", "k", location = "121.47,31.23")
        assertTrue(defaultUrl.contains("&city=%E4%B8%8A%E6%B5%B7"))
        assertFalse(defaultUrl.contains("citylimit=true"))
        assertTrue(defaultUrl.contains("&location=121.470000%2C31.230000"))

        val limitedUrl = AmapTransitApiClient.buildInputTipsUrl("人民广场", "上海", "k", cityLimit = true)
        assertTrue(limitedUrl.contains("&citylimit=true"))

        val noCity = AmapTransitApiClient.buildInputTipsUrl("人民广场", "", "k", cityLimit = true)
        assertFalse(noCity.contains("citylimit"))
    }

    @Test
    fun nightFlagFor_isOneBetween22And5() {
        assertEquals(1, AmapTransitApiClient.nightFlagFor(22))
        assertEquals(1, AmapTransitApiClient.nightFlagFor(23))
        assertEquals(1, AmapTransitApiClient.nightFlagFor(0))
        assertEquals(1, AmapTransitApiClient.nightFlagFor(4))
        assertEquals(0, AmapTransitApiClient.nightFlagFor(5))
        assertEquals(0, AmapTransitApiClient.nightFlagFor(12))
        assertEquals(0, AmapTransitApiClient.nightFlagFor(21))
    }

    @Test
    fun cityAdcodeOf_normalizesDistrictToCity() {
        assertEquals("330100", AmapTransitApiClient.cityAdcodeOf("330106"))
        assertNull(AmapTransitApiClient.cityAdcodeOf("[]"))
        assertNull(AmapTransitApiClient.cityAdcodeOf(""))
    }

    @Test
    fun cleanBusStopName_stripsAmapBusStopSuffix() {
        assertEquals("文三路东", AmapTransitApiClient.cleanBusStopName("文三路东(公交站)"))
        assertEquals("西湖文化广场", AmapTransitApiClient.cleanBusStopName("西湖文化广场（公交站）"))
        assertEquals("武林门", AmapTransitApiClient.cleanBusStopName(" 武林门 "))
    }

    @Test
    fun searchNearbyBusStops_parsesValidPoisAndCleansNames() = runBlocking {
        var sentUrl = ""
        val web = AmapTransitApiClient(mockHttpClient { request ->
            sentUrl = request.url
            MockReply(
                """{"status":"1","pois":[
                    {"id":"B01","name":"文三路东(公交站)","location":"120.151234,30.275678","address":"10路;11路","adcode":"330106"},
                    {"id":"B02","name":"无效坐标站","location":""},
                    {"id":"B03","name":"学院路（公交站）","location":"120.140000,30.270000","address":"24路","adcode":"[]"}
                ]}"""
            )
        })
        val stops = web.searchNearbyBusStops(
            centerLngLat = "120.15,30.27",
            radiusMeters = 800,
            apiKey = "k"
        ).getOrThrow()

        assertTrue(sentUrl.contains("/place/around?"))
        assertTrue(sentUrl.contains("types=150700"))
        assertTrue(sentUrl.contains("radius=800"))
        assertEquals(2, stops.size)
        assertEquals("B01", stops[0].id)
        assertEquals("文三路东", stops[0].name)
        assertEquals("10路;11路", stops[0].linesSummary)
        assertEquals("330106", stops[0].adcode)
        assertEquals("学院路", stops[1].name)
        assertEquals("", stops[1].adcode)
    }
}
