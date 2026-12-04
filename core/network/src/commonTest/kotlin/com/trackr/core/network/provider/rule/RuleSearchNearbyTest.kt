package com.trackr.core.network.provider.rule

import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.model.TransitCity
import com.trackr.core.network.testing.MockReply
import com.trackr.core.network.testing.HitCounter
import com.trackr.core.network.testing.mockHttpClient
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** 搜索的第二个请求（search.stopsRequest）、附近站逐站补查线路（nearby.fillLinesFromStop）、字段取数字（numberAt） */
class RuleSearchNearbyTest {

    private val city = TransitCity(cityId = "c1", cityName = "示例市", mygolbsCityCode = "450900")

    private fun approvedConfig(ruleJson: String): CustomSourceConfig {
        val result = RuleValidator.inspect(ruleJson)
        val valid = result as? RuleValidationResult.Valid
            ?: error("规则未通过校验：${(result as RuleValidationResult.Invalid).errors}")
        return CustomSourceConfig(
            mode = CustomSourceMode.LOCAL_RULE,
            ruleJson = ruleJson,
            ruleName = valid.inspection.ruleName,
            ruleDigest = valid.inspection.digest,
            approvedHostsCsv = valid.inspection.approvedHostsCsv,
            privacyConfirmed = true
        )
    }

    private fun rule(searchExtra: String = "", nearby: String = ""): String = """
        {
          "schemaVersion": 1,
          "name": "示例",
          "baseUrl": "https://api.example.org",
          "endpoints": {
            "cities": { "static": ["450900"] },
            "search": {
              "request": { "url": "{{baseUrl}}/lines", "query": { "q": "{{keyword}}" } },
              "lines": { "itemsPath": "$.lines[*]", "lineId": "$.id", "name": "$.name" }
              $searchExtra
            },
            "line": {
              "request": { "url": "{{baseUrl}}/line", "query": { "id": "{{lineId}}" } },
              "stops": { "itemsPath": "$.stops[*]", "name": "$.name" }
            },
            "stop": {
              "request": { "url": "https://stop.example.org/stop", "query": { "name": "{{stopName}}" } },
              "stops": {
                "itemsPath": "$",
                "name": { "template": "{{req.stopName}}" },
                "lines": {
                  "itemsPath": "$.lines[*]",
                  "line": { "lineId": "$.id", "name": "$.name" },
                  "statusText": "$.near"
                }
              }
            }
            $nearby
          }
        }
    """.trimIndent()

    private val stopsRequest = """,
        "stopsRequest": {
          "request": { "url": "{{baseUrl}}/stations", "query": { "kw": "{{keyword}}" } },
          "stops": {
            "itemsPath": "$.stations[*]",
            "stopId": { "template": "N={{name}}" },
            "name": "$.name"
          }
        }
    """

    @Test
    fun searchStopsComeFromSecondRequest() = runTest {
        val ruleJson = rule(searchExtra = stopsRequest)
        val counter = HitCounter()
        val provider = RuleBasedTransitProvider(
            mockHttpClient { req ->
                counter.hit(req.encodedPath)
                when (req.encodedPath) {
                    "/lines" -> MockReply("""{"lines":[{"id":"L1","name":"1路"}]}""")
                    "/stations" -> {
                        assertEquals("大十字", req.queryParameter("kw"))
                        MockReply("""{"stations":[{"name":"大十字"},{"name":"大十字②"}]}""")
                    }
                    else -> error("unexpected ${req.url}")
                }
            }
        ) { approvedConfig(ruleJson) }

        val result = provider.search(city, "大十字", null, null)

        assertEquals(listOf("1路"), result.lines.map { it.name })
        assertEquals(listOf("N=大十字", "N=大十字②"), result.stops.map { it.stopId })
        assertEquals(1, counter.count("/lines"))
        assertEquals(1, counter.count("/stations"))
    }

    @Test
    fun searchKeepsLinesWhenStopsRequestFails() = runTest {
        val ruleJson = rule(searchExtra = stopsRequest)
        val provider = RuleBasedTransitProvider(
            mockHttpClient { req ->
                when (req.encodedPath) {
                    "/lines" -> MockReply("""{"lines":[{"id":"L1","name":"1路"}]}""")
                    else -> MockReply("oops", code = 500)
                }
            }
        ) { approvedConfig(ruleJson) }

        val result = provider.search(city, "1", null, null)

        assertEquals(listOf("1路"), result.lines.map { it.name })
        assertTrue(result.stops.isEmpty())
    }

    @Test
    fun stopsAndStopsRequestTogetherIsInvalid() {
        val both = rule(
            searchExtra = """, "stops": { "itemsPath": "$.stations[*]", "name": "$.name" }""" + stopsRequest
        )
        val result = RuleValidator.inspect(both)
        assertIs<RuleValidationResult.Invalid>(result)
        assertTrue(result.errors.any { "stopsRequest" in it }, result.errors.toString())
    }

    private fun nearbyRule(fill: Boolean) = rule(
        nearby = """,
            "nearby": {
              "request": { "url": "{{baseUrl}}/near", "query": { "lat": "{{lat}}", "lng": "{{lng}}" } },
              "stops": { "itemsPath": "$.data[*]", "name": "$.name", "lat": "$.lat", "lng": "$.lon" },
              "fillLinesFromStop": $fill
            }
        """
    )

    private val nearbyHandler = { stopHits: HitCounter ->
        mockHttpClient { req ->
            when {
                req.encodedPath == "/near" -> MockReply(
                    """{"data":[
                        {"name":"甲站","lat":"26.57","lon":"106.71"},
                        {"name":"乙站","lat":"26.58","lon":"106.72"},
                        {"name":"丙站","lat":"26.59","lon":"106.73"}
                    ]}"""
                )
                req.url.startsWith("https://stop.example.org/stop") -> {
                    val name = req.queryParameter("name").orEmpty()
                    stopHits.hit(name)
                    // 补查不带用户定位
                    assertEquals(null, req.queryParameter("lat"))
                    when (name) {
                        "甲站" -> MockReply("""{"lines":[{"id":"L1","name":"1路","near":"即将到站"}]}""")
                        "乙站" -> MockReply("""{"lines":[{"id":"L2","name":"2路"},{"id":"L3","name":"3路"}]}""")
                        else -> MockReply("busy", code = 503)
                    }
                }
                else -> error("unexpected ${req.url}")
            }
        }
    }

    @Test
    fun nearbyFillsLinesFromStopEndpoint() = runTest {
        val ruleJson = nearbyRule(fill = true)
        val hits = HitCounter()
        val provider = RuleBasedTransitProvider(nearbyHandler(hits)) { approvedConfig(ruleJson) }

        val stops = provider.getNearbyStops(city, 26.57, 106.71, limit = 6)

        assertEquals(listOf("甲站", "乙站", "丙站"), stops.map { it.name })
        assertEquals(listOf("1路"), stops[0].lines.map { it.line.name })
        assertEquals("即将到站", stops[0].lines[0].statusText)
        assertEquals(listOf("2路", "3路"), stops[1].lines.map { it.line.name })
        // 补查失败的站保持没有线路，不影响别的站
        assertTrue(stops[2].lines.isEmpty())
        assertEquals(1, hits.count("甲站"))
    }

    @Test
    fun nearbyFillReusesLinesWithinTtl() = runTest {
        val ruleJson = nearbyRule(fill = true)
        val hits = HitCounter()
        val clock = kotlin.time.TestTimeSource()
        val provider = RuleBasedTransitProvider(nearbyHandler(hits)) { approvedConfig(ruleJson) }
        provider.fillTimeSource = clock

        provider.getNearbyStops(city, 26.57, 106.71, limit = 6)
        clock += kotlin.time.Duration.parse("10s")
        val second = provider.getNearbyStops(city, 26.57, 106.71, limit = 6)

        // 20 秒内复用上次的线路；失败的站不缓存，每轮都再查
        assertEquals(listOf("1路"), second[0].lines.map { it.line.name })
        assertEquals(1, hits.count("甲站"))
        assertEquals(2, hits.count("丙站"))

        clock += kotlin.time.Duration.parse("11s")
        provider.getNearbyStops(city, 26.57, 106.71, limit = 6)
        assertEquals(2, hits.count("甲站"))
    }

    @Test
    fun nearbyFillOnlyCoversReturnedLimit() = runTest {
        val ruleJson = nearbyRule(fill = true)
        val hits = HitCounter()
        val provider = RuleBasedTransitProvider(nearbyHandler(hits)) { approvedConfig(ruleJson) }

        val stops = provider.getNearbyStops(city, 26.57, 106.71, limit = 1)

        assertEquals(1, stops.size)
        assertEquals(0, hits.count("乙站") + hits.count("丙站"))
    }

    @Test
    fun nearbyWithoutFillDoesNotCallStop() = runTest {
        val ruleJson = nearbyRule(fill = false)
        val hits = HitCounter()
        val provider = RuleBasedTransitProvider(nearbyHandler(hits)) { approvedConfig(ruleJson) }

        val stops = provider.getNearbyStops(city, 26.57, 106.71, limit = 6)

        assertTrue(stops.all { it.lines.isEmpty() })
        assertEquals(0, hits.count("甲站"))
    }

    @Test
    fun nearbyFillMarksStopHostAsReceivingLocation() {
        fun stopHost(fill: Boolean) = (RuleValidator.inspect(nearbyRule(fill)) as RuleValidationResult.Valid)
            .inspection.hosts.first { it.host == "stop.example.org" }
        assertTrue(stopHost(fill = true).receivesLocation)
        assertEquals(false, stopHost(fill = false).receivesLocation)
    }

    private fun stationBusesRule(keep: Boolean, declareIncludesBuses: Boolean? = null): String {
        val caps = declareIncludesBuses?.let { """"capabilities": { "stopDetailIncludesBuses": $it },""" }.orEmpty()
        return """
            {
              "schemaVersion": 1,
              "baseUrl": "https://api.example.org",
              $caps
              "endpoints": {
                "cities": { "static": ["450900"] },
                "search": {
                  "request": { "url": "{{baseUrl}}/lines" },
                  "lines": { "itemsPath": "$.lines[*]", "lineId": "$.id", "name": "$.name" }
                },
                "line": {
                  "request": { "url": "{{baseUrl}}/line" },
                  "stops": { "itemsPath": "$.stops[*]", "name": "$.name" }
                },
                "stop": {
                  "request": { "url": "{{baseUrl}}/station", "query": { "id": "{{stopId}}" } },
                  "stops": {
                    "itemsPath": "$",
                    "stopId": "$.sId",
                    "name": "$.sn",
                    "lines": {
                      "itemsPath": "$.lines[*]",
                      "line": { "lineId": "$.id", "name": "$.name" },
                      "targetOrder": "$.target",
                      "approachingBuses": {
                        "itemsPath": "$.states[*]",
                        "busId": "$.busId",
                        "order": "$.order",
                        "etaSeconds": { "path": "$.travelTime", "default": -1 },
                        "keepWithoutOrder": $keep
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()
    }

    private val stationReply = """{"sId":"S1","sn":"甲站","lines":[{"id":"L1","name":"1路","target":6,"states":[
        {"busId":"B1","order":0,"travelTime":127},
        {"busId":"B2","order":0},
        {"busId":"B3","order":4,"travelTime":300}
    ]}]}"""

    private suspend fun stationBuses(keep: Boolean): List<String> {
        val ruleJson = stationBusesRule(keep)
        val provider = RuleBasedTransitProvider(mockHttpClient { MockReply(stationReply) }) { approvedConfig(ruleJson) }
        return provider.getStopDetail(
            city,
            com.trackr.core.network.provider.model.StopDetailRequest(stopId = "S1")
        ).single().lines.single().approachingBuses.map { "${it.busId}@${it.order}" }
    }

    @Test
    fun stationBusesWithoutOrderNeedOptIn() = runTest {
        assertEquals(listOf("B3@4"), stationBuses(keep = false))
        // 开了之后：有 ETA 的无站序车保留（order 记 0），既没站序也没 ETA 的仍丢掉
        assertEquals(listOf("B1@0", "B3@4"), stationBuses(keep = true))
    }

    @Test
    fun keepWithoutOrderTurnsOffStopDetailIncludesBuses() {
        fun caps(keep: Boolean) = (RuleValidator.inspect(stationBusesRule(keep)) as RuleValidationResult.Valid)
            .inspection.capabilities.stopDetailIncludesBuses
        assertTrue(caps(keep = false))
        assertEquals(false, caps(keep = true))
        val declared = RuleValidator.inspect(stationBusesRule(keep = true, declareIncludesBuses = true))
        assertIs<RuleValidationResult.Invalid>(declared)
        assertTrue(declared.errors.any { "keepWithoutOrder" in it }, declared.errors.toString())
    }

    private fun field(json: String): FieldRule = RuleValidator.ruleJson.decodeFromString(FieldRule.serializer(), json)
    private fun el(json: String): JsonElement = Json.parseToJsonElement(json)

    @Test
    fun numberAtPicksNthNumber() {
        val item = el("""{"neardis":"2分钟/480米","tip":"小于1分钟/240米","text":"即将到站"}""")
        assertEquals(120, RuleFieldMapper.readInt(item, field("""{"path":"$.neardis","numberAt":0,"scale":60}"""), -1))
        assertEquals(480, RuleFieldMapper.readInt(item, field("""{"path":"$.neardis","numberAt":1}"""), -1))
        assertEquals(480, RuleFieldMapper.readInt(item, field("""{"path":"$.neardis","numberAt":-1}"""), -1))
        assertEquals(60, RuleFieldMapper.readInt(item, field("""{"path":"$.tip","split":"/","index":0,"numberAt":0,"scale":60}"""), -1))
        // 没有数字：按没取到，走 default
        assertEquals(-1, RuleFieldMapper.readInt(item, field("""{"path":"$.text","numberAt":0,"default":-1}"""), 0))
        assertEquals(-1, RuleFieldMapper.readInt(item, field("""{"path":"$.neardis","numberAt":2,"default":-1}"""), 0))
        // 模板结果也能取
        assertEquals(
            "480",
            RuleFieldMapper.readString(item, field("""{"template":"{{neardis}}","numberAt":1}"""))
        )
    }

    @Test
    fun numberAtSurvivesSerializationRoundTrip() {
        val rule = field("""{"path":"$.a","numberAt":1}""")
        val encoded = RuleValidator.ruleJson.encodeToString(FieldRule.serializer(), rule)
        assertEquals(rule, field(encoded))
    }
}
