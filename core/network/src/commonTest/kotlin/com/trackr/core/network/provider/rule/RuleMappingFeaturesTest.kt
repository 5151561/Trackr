package com.trackr.core.network.provider.rule

import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.model.LineOperatingState
import com.trackr.core.model.TransitCity
import com.trackr.core.network.provider.model.LineDetailRequest
import com.trackr.core.network.provider.model.StopDetailRequest
import com.trackr.core.network.remote.common.createRuleHttpClient
import com.trackr.core.network.testing.MockHandler
import com.trackr.core.network.testing.MockReply
import com.trackr.core.network.testing.MockRequest
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** defaultRequest / query / form、映射 vars、req.* 变量、按名补区划码、从车辆请求读运营状态 */
class RuleMappingFeaturesTest {

    private val yulin = TransitCity(cityId = "玉林市", cityName = "玉林市", mygolbsCityCode = "450900")

    private fun ruleHttpClient(handler: MockHandler): HttpClient = createRuleHttpClient(
        engine = MockEngine { data ->
            val reply = handler.handle(MockRequest(data))
            respond(
                content = reply.body,
                status = HttpStatusCode.fromValue(reply.code),
                headers = headersOf(HttpHeaders.ContentType, "application/json; charset=utf-8")
            )
        }
    )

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

    private val rule = """
        {
          "schemaVersion": 1,
          "name": "表单规则",
          "baseUrl": "https://form.example.org",
          "defaultRequest": {
            "method": "POST",
            "url": "{{baseUrl}}/ApiData.do",
            "form": { "CITYNAME": "{{city.cityId}}", "CITYCODE": "" },
            "successCheck": { "path": "$.status", "equals": "1" }
          },
          "endpoints": {
            "cities": {
              "request": { "form": { "CMD": "101" } },
              "itemsPath": "$.data[*]",
              "cityName": "$.cityname"
            },
            "search": {
              "request": { "form": { "CMD": "119", "KEY": "{{keyword}}" } },
              "lines": {
                "itemsPath": "$.buslines[*]",
                "vars": { "routeId": "$.routeBean.id" },
                "lineId": { "template": "{{routeId}}&DIRECTION={{upperOrDown}}" },
                "name": "$.lineName",
                "direction": { "template": "{{upperOrDown}}", "offset": -1 }
              }
            },
            "line": {
              "request": { "form": { "CMD": "103", "LINE": "{{lineId}}" } },
              "extractVars": { "rid": "$.rid" },
              "vars": {
                "routeId": "$.rid",
                "revDir": { "path": "$.dir", "valueMap": { "1": "2", "2": "1" } }
              },
              "line": { "lineId": { "template": "{{req.lineId}}" }, "name": "$.name" },
              "reverseDirection": {
                "lineId": { "template": "{{routeId}}&DIRECTION={{revDir}}" },
                "name": "$.name"
              },
              "stops": { "itemsPath": "$.stops[*]", "name": "$.n" },
              "busesRequest": {
                "request": {
                  "method": "GET",
                  "url": "{{baseUrl}}/rt?v=1",
                  "query": { "line": "{{lineId}}", "rid": "{{detail.rid}}" }
                },
                "buses": {
                  "itemsPath": "$.buses[*]",
                  "order": "$.o",
                  "etaSeconds": "$.travels[0].t"
                },
                "operatingState": { "path": "$.state", "valueMap": { "0": "RUNNING", "-2": "SUSPENDED" } },
                "statusDescription": "$.desc"
              }
            },
            "stop": {
              "request": { "form": { "CMD": "115", "NAME": "{{stopName}}" } },
              "stops": {
                "itemsPath": "$",
                "name": { "template": "{{req.stopName}}" },
                "stopId": { "template": "{{req.stopId}}" },
                "lines": {
                  "itemsPath": "$.lines[*]",
                  "line": { "lineId": "$.id", "name": "$.name" },
                  "targetStopName": { "template": "{{req.stopName}}" }
                }
              }
            }
          }
        }
    """.trimIndent()

    @Test
    fun `defaultRequest 与表单、query、映射 vars、req 变量、车辆请求里的运营状态端到端`() = runTest {
        val seen = ArrayList<MockRequest>()
        val client = ruleHttpClient { req ->
            seen += req
            when {
                req.encodedPath == "/rt" -> MockReply(
                    """{"status":1,"state":"-2","desc":"临时停运","buses":[{"o":3,"travels":[{"t":120}]}]}"""
                )
                req.body.contains("CMD=101") -> MockReply(
                    """{"status":1,"data":[{"cityname":"玉林市"},{"cityname":"北流市"},{"cityname":"朝阳区"}]}"""
                )
                req.body.contains("CMD=119") -> MockReply(
                    """{"status":1,"buslines":[{"lineName":"1路","upperOrDown":"1","routeBean":{"id":"R9"}}]}"""
                )
                req.body.contains("CMD=103") -> MockReply(
                    """{"status":1,"rid":"R9","dir":"1","name":"1路","stops":[{"n":"A"},{"n":"B"},{"n":"C"}]}"""
                )
                req.body.contains("CMD=115") -> MockReply("""{"status":1,"lines":[{"id":"L1","name":"1路"}]}""")
                else -> MockReply("{}", 404)
            }
        }
        val provider = RuleBasedTransitProvider(client) { approvedConfig(rule) }

        // 远程城市只给名字：按名字补区划码，城市 ID 用名字；有歧义的不补
        val cities = provider.getSupportedCities()
        assertEquals(listOf("玉林市", "北流市", "朝阳区"), cities.map { it.cityName })
        assertEquals("450900", cities[0].mygolbsCityCode)
        assertEquals("玉林市", cities[0].cityId)
        assertTrue(cities[0].province.isNotBlank() && cities[0].province != "其他", cities[0].province)
        assertEquals("450981", cities[1].mygolbsCityCode)
        assertEquals("玉林", cities[1].parentCity)
        assertNull(cities[2].mygolbsCityCode)
        assertEquals("朝阳区", cities[2].cityId)
        assertEquals("CITYNAME=&CITYCODE=&CMD=101", seen.last().body)

        // 表单：默认部分在前，值由引擎编码；Content-Type 自动是表单
        val result = provider.search(yulin, "1路", null, null)
        val searchReq = seen.last()
        assertEquals("CITYNAME=%E7%8E%89%E6%9E%97%E5%B8%82&CITYCODE=&CMD=119&KEY=1%E8%B7%AF", searchReq.body)
        assertTrue(searchReq.contentType.orEmpty().startsWith("application/x-www-form-urlencoded"), searchReq.contentType)
        val dir = result.lines.single().directions.single()
        assertEquals("R9&DIRECTION=1", dir.lineId) // 嵌套字段经 vars 进模板
        assertEquals(0, dir.direction) // 数值字段也能用模板

        val detail = provider.getLineDetail(yulin, LineDetailRequest("R9&DIRECTION=1"))
        assertEquals("R9&DIRECTION=1", detail.line.lineId)
        assertEquals("R9&DIRECTION=2", detail.reverseDirection?.lineId) // valueMap 换向
        val rt = seen.last()
        assertEquals("GET", rt.data.method.value)
        assertEquals("1", rt.queryParameter("v"))
        assertEquals("R9&DIRECTION=1", rt.queryParameter("line"))
        assertEquals("R9", rt.queryParameter("rid"))
        assertEquals(LineOperatingState.SUSPENDED, detail.operatingState) // 读自车辆请求
        assertEquals("临时停运", detail.statusDescription)
        assertEquals(120, detail.buses.single().etaSeconds)

        // 站点接口不回站名 / ID 时，用请求时传入的
        val stop = provider.getStopDetail(yulin, StopDetailRequest(stopId = "S1", stopName = "玉林站")).single()
        assertEquals("玉林站", stop.name)
        assertEquals("S1", stop.stopId)
        assertEquals("玉林站", stop.lines.single().targetStopName)
        assertEquals("CITYNAME=%E7%8E%89%E6%9E%97%E5%B8%82&CITYCODE=&CMD=115&NAME=%E7%8E%89%E6%9E%97%E7%AB%99", seen.last().body)
    }

    @Test
    fun `grouped 模式下线路层的 vars 传到方向层，站点层的 vars 传到经停线路`() = runTest {
        val grouped = """
            {
              "schemaVersion": 1,
              "baseUrl": "https://g.example.org",
              "endpoints": {
                "cities": { "static": ["450900"] },
                "search": {
                  "request": { "url": "{{baseUrl}}/s" },
                  "lines": {
                    "mode": "grouped",
                    "itemsPath": "$.lines[*]",
                    "directionsPath": "$.dirs[*]",
                    "vars": { "rid": "$.route.id", "d": "$.d" },
                    "name": "$.name",
                    "lineId": { "template": "{{rid}}-{{d}}" }
                  }
                },
                "line": {
                  "request": { "url": "{{baseUrl}}/l" },
                  "stops": { "itemsPath": "$.stops[*]", "name": "$.n" }
                },
                "stop": {
                  "request": { "url": "{{baseUrl}}/st" },
                  "stops": {
                    "itemsPath": "$.stops[*]",
                    "vars": { "sid": "$.code" },
                    "name": "$.n",
                    "lines": {
                      "itemsPath": "$.lines[*]",
                      "line": { "lineId": "$.id", "name": "$.name" },
                      "targetStopId": { "template": "{{sid}}" }
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val client = ruleHttpClient { req ->
            when (req.encodedPath) {
                "/s" -> MockReply("""{"lines":[{"name":"1路","route":{"id":"R1"},"dirs":[{"d":"1"},{"d":"2"}]}]}""")
                "/st" -> MockReply("""{"stops":[{"n":"A站","code":"S9","lines":[{"id":"L1","name":"1路"}]}]}""")
                else -> MockReply("{}", 404)
            }
        }
        val provider = RuleBasedTransitProvider(client) { approvedConfig(grouped) }
        val dirs = provider.search(yulin, "1", null, null).lines.single().directions
        assertEquals(listOf("R1-1", "R1-2"), dirs.map { it.lineId })
        val stop = provider.getStopDetail(yulin, StopDetailRequest(stopName = "A站")).single()
        assertEquals("S9", stop.lines.single().targetStopId)
    }

    @Test
    fun `join 按车牌关联另一个数组取到站时间，关联不上的车不受影响`() = runTest {
        val joinRule = """
            {
              "schemaVersion": 1,
              "baseUrl": "https://j.example.org",
              "endpoints": {
                "cities": { "static": ["450900"] },
                "search": {
                  "request": { "url": "{{baseUrl}}/s" },
                  "lines": { "itemsPath": "$.lines[*]", "lineId": "$.id", "name": "$.name" }
                },
                "line": {
                  "request": { "url": "{{baseUrl}}/l" },
                  "stops": { "itemsPath": "$.stops[*]", "name": "$.n" },
                  "buses": {
                    "itemsPath": "$.buses[*]",
                    "join": [{
                      "itemsPath": "$.etas[*]",
                      "key": "$.busNumber",
                      "on": "$.plate",
                      "vars": { "etaMin": "$.min", "tip": "$.tip" }
                    }],
                    "plateOrFleetNo": "$.plate",
                    "order": "$.o",
                    "etaSeconds": { "template": "{{etaMin}}", "scale": 60, "default": -1 },
                    "expectedArrivalTimeText": { "template": "{{tip}}" }
                  }
                },
                "stop": {
                  "request": { "url": "{{baseUrl}}/st" },
                  "stops": { "itemsPath": "$", "name": "$.n" }
                }
              }
            }
        """.trimIndent()
        val client = ruleHttpClient {
            MockReply(
                """{"stops":[{"n":"A"},{"n":"B"},{"n":"C"}],
                    "buses":[{"plate":"桂K12345","o":2},{"plate":"桂K99999","o":3}],
                    "etas":[{"busNumber":" 桂K12345 ","min":"3","tip":"约3分钟"},{"busNumber":"桂K12345","min":"9"}]}"""
            )
        }
        val provider = RuleBasedTransitProvider(client) { approvedConfig(joinRule) }
        val buses = provider.getLineDetail(yulin, LineDetailRequest("L1")).buses
        assertEquals(listOf(180, -1), buses.map { it.etaSeconds })
        assertEquals(listOf("约3分钟", null), buses.map { it.expectedArrivalTimeText })

        val noVars = joinRule.replace("\"vars\": { \"etaMin\": \"$.min\", \"tip\": \"$.tip\" }", "\"vars\": {}")
        val errors = assertIs<RuleValidationResult.Invalid>(RuleValidator.inspect(noVars)).errors
        assertTrue(errors.any { it.contains("join[0].vars 不能为空") }, errors.toString())
    }

    @Test
    fun `defaultRequest 合并规则`() {
        val defaults = RequestDefaults(
            method = "post",
            url = "https://a.example.org/x",
            headers = mapOf("A" to "1", "B" to "1"),
            query = mapOf("s" to "h5"),
            form = mapOf("CMD" to "0"),
            vars = mapOf("v1" to "a"),
            response = listOf(ResponseStep(extract = ExtractStep(after = "**")))
        )
        val merged = RuleRequest(headers = mapOf("B" to "2"), form = mapOf("K" to "1")).withDefaults(defaults)
        assertEquals("POST", merged.method)
        assertEquals("https://a.example.org/x", merged.url)
        assertEquals(mapOf("A" to "1", "B" to "2"), merged.headers)
        assertEquals(listOf("CMD", "K"), merged.form.keys.toList())
        assertEquals(FORM_CONTENT_TYPE, merged.contentType)
        assertEquals(1, merged.response?.size)
        assertEquals(mapOf("s" to "h5"), merged.query)

        // 写了空数组 = 不做预处理；GET 不合默认表单；自己写了 body 也不合
        val get = RuleRequest(method = "GET", response = emptyList()).withDefaults(defaults)
        assertEquals(emptyList(), get.response)
        assertTrue(get.form.isEmpty())
        assertEquals("application/json", get.contentType)
        val withBody = RuleRequest(body = "{}").withDefaults(defaults)
        assertTrue(withBody.form.isEmpty())
    }

    @Test
    fun `校验器拦下 req 里的令牌和定位、query 里的 url 过滤器、GET 表单、缺 url`() {
        fun errorsOf(json: String) = assertIs<RuleValidationResult.Invalid>(RuleValidator.inspect(json)).errors

        val leaky = rule.replace("\"name\": { \"template\": \"{{req.stopName}}\" }", "\"name\": { \"template\": \"{{req.token}}\" }")
        assertTrue(leaky != rule)
        assertTrue(errorsOf(leaky).any { it.contains("req.token") }, errorsOf(leaky).toString())

        val leakyVar = rule.replace("\"routeId\": \"\$.routeBean.id\"", "\"routeId\": { \"template\": \"{{req.userLat}}\" }")
        assertTrue(errorsOf(leakyVar).any { it.contains("req.userLat") }, errorsOf(leakyVar).toString())

        val doubleEncoded = rule.replace("\"line\": \"{{lineId}}\"", "\"line\": \"{{lineId|url}}\"")
        assertTrue(errorsOf(doubleEncoded).any { it.contains("不要再写 |url") }, errorsOf(doubleEncoded).toString())

        val getForm = rule.replace(
            "\"query\": { \"line\": \"{{lineId}}\", \"rid\": \"{{detail.rid}}\" }",
            "\"form\": { \"line\": \"{{lineId}}\" }"
        )
        assertTrue(errorsOf(getForm).any { it.contains("只能用在 POST") }, errorsOf(getForm).toString())

        val noUrl = rule.replace("\"url\": \"{{baseUrl}}/ApiData.do\",", "")
        assertTrue(errorsOf(noUrl).any { it.contains("url 不能为空") }, errorsOf(noUrl).toString())

        val badVarName = rule.replace("\"revDir\": {", "\"rev-dir\": {")
        assertTrue(errorsOf(badVarName).any { it.contains("rev-dir") }, errorsOf(badVarName).toString())
    }

    @Test
    fun `query 和 form 里引用定位时，域名标为接收定位`() {
        val withLoc = rule.replace("\"KEY\": \"{{keyword}}\"", "\"KEY\": \"{{keyword}}\", \"LAT\": \"{{userLat}}\"")
        val valid = assertIs<RuleValidationResult.Valid>(RuleValidator.inspect(withLoc))
        assertTrue(valid.inspection.hosts.single().receivesLocation)
        val plain = assertIs<RuleValidationResult.Valid>(RuleValidator.inspect(rule))
        assertTrue(!plain.inspection.hosts.single().receivesLocation)
    }
}
