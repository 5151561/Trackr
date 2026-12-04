package com.trackr.core.network.provider.rule

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RuleValidatorTest {

    private val minimalValidRule = """
        {
          "schemaVersion": 1,
          "name": "示例规则",
          "baseUrl": "https://api.example.org/transit",
          "endpoints": {
            "cities": { "static": ["310100"] },
            "search": {
              "request": { "method": "GET", "url": "{{baseUrl}}/search?q={{keyword|url}}" },
              "lines": { "itemsPath": "$.lines[*]", "lineId": "$.id", "name": "$.name" }
            },
            "line": {
              "request": { "method": "GET", "url": "{{baseUrl}}/lines/{{lineId|url}}" },
              "stops": { "itemsPath": "$.stops[*]", "name": "$.name" }
            },
            "stop": {
              "request": { "method": "GET", "url": "{{baseUrl}}/stops/{{stopId|url}}" },
              "stops": { "itemsPath": "$", "name": "$.name" }
            },
            "nearby": {
              "request": { "method": "GET", "url": "https://geo.example.org/nearby?lat={{lat}}&lng={{lng}}" },
              "stops": { "itemsPath": "$.stops[*]", "name": "$.name" }
            }
          }
        }
    """.trimIndent()

    @Test
    fun `合法规则提取域名清单与定位发送标记`() {
        val result = RuleValidator.inspect(minimalValidRule)
        val valid = assertIs<RuleValidationResult.Valid>(result)
        val info = valid.inspection

        assertEquals("示例规则", info.ruleName)
        assertEquals(64, info.digest.length)
        assertTrue(info.hasLocationHosts)
        assertTrue(info.capabilities.nearby)
        assertFalse(info.capabilities.timetable)

        val byHost = info.hosts.associateBy { it.host }
        assertEquals(setOf("api.example.org", "geo.example.org"), byHost.keys)
        assertFalse(byHost.getValue("api.example.org").receivesLocation)
        assertTrue(byHost.getValue("geo.example.org").receivesLocation)
    }

    @Test
    fun `拒绝明文 HTTP、动态域名、凭据欺骗与私网 SSRF`() {
        val cases = listOf(
            "http://api.example.org/transit",
            "https://{{keyword}}.evil.example.org/transit",
            "https://good.example.org@evil.example.org/transit",
            "https://localhost/transit",
            "https://127.0.0.1/transit",
            "https://10.0.0.1/transit",
            "https://192.168.1.1/transit",
            "https://169.254.169.254/latest",
            "https://[::1]/transit",
            "https://internal-service/transit",
            // IPv6 等价写法与内嵌 IPv4
            "https://[0:0:0:0:0:ffff:7f00:1]/transit",
            "https://[::ffff:127.0.0.1]/transit",
            "https://[::ffff:c0a8:101]/transit",
            "https://[fe80::1]/transit",
            "https://[fd12:3456::1]/transit",
            "https://[64:ff9b::a00:1]/transit",
            "https://[2002:c0a8:0101::1]/transit",
            // 系统解析器可能当成 IP 的主机名
            "https://2130706433/transit",
            "https://127.1/transit",
            "https://0x7f.0.0.1/transit",
            "https://010.0.0.1/transit"
        )
        for (badBase in cases) {
            val badRule = minimalValidRule.replace("https://api.example.org/transit", badBase)
            val result = RuleValidator.inspect(badRule)
            assertIs<RuleValidationResult.Invalid>(result, "应拒绝不安全地址：$badBase")
        }
    }

    @Test
    fun `defaultHeaders 里用到定位变量时所有域名都标为接收定位`() {
        val withLocHeader = minimalValidRule.replace(
            "\"endpoints\": {",
            "\"defaultHeaders\": { \"X-Loc\": \"{{userLat}},{{userLng}}\" },\n  \"endpoints\": {"
        )
        val info = assertIs<RuleValidationResult.Valid>(RuleValidator.inspect(withLocHeader)).inspection
        assertTrue(info.hosts.single { it.host == "api.example.org" }.receivesLocation)
        assertTrue(info.hosts.all { it.receivesLocation })
    }

    @Test
    fun `公网 IP 字面量与普通域名不受影响`() {
        assertFalse(RuleValidator.isForbiddenHost("8.8.8.8"))
        assertFalse(RuleValidator.isForbiddenHost("[2001:4860:4860::8888]"))
        assertFalse(RuleValidator.isForbiddenHost("::ffff:8.8.8.8"))
        assertFalse(RuleValidator.isForbiddenHost("api.example.org"))
        assertFalse(RuleValidator.isForbiddenHost("1api.example.org"))
    }

    @Test
    fun `拒绝超过 256 KB 的超大规则`() {
        val hugeDesc = "a".repeat(RuleValidator.MAX_RULE_BYTES + 100)
        val oversized = minimalValidRule.replace("\"示例规则\"", "\"$hugeDesc\"")
        val result = RuleValidator.inspect(oversized)
        assertIs<RuleValidationResult.Invalid>(result)
    }

    @Test
    fun `拒绝递归扫描或脚本过滤等高危 JSONPath`() {
        val recursive = minimalValidRule.replace("$.lines[*]", "$..lines[*]")
        assertIs<RuleValidationResult.Invalid>(RuleValidator.inspect(recursive))

        val scriptFilter = minimalValidRule.replace("$.lines[*]", "$.lines[?(@.id==1)]")
        assertIs<RuleValidationResult.Invalid>(RuleValidator.inspect(scriptFilter))

        val tooDeep = "$" + ".a".repeat(RuleJsonPath.MAX_DEPTH + 1)
        assertNotNull(RuleJsonPath.validate(tooDeep))
        assertNull(RuleJsonPath.validate("$.a.b[0]['c.d'][-1]"))
    }

    @Test
    fun `RuleTemplate 正确执行 url 与 json 转义`() {
        val rendered = RuleTemplate.render(
            template = "q={{kw|url}}&body={\"k\":\"{{raw|json}}\"}",
            vars = mapOf("kw" to "49路 A/B", "raw" to "a\"b\\c\nd")
        )
        assertEquals("q=49%E8%B7%AF%20A%2FB&body={\"k\":\"a\\\"b\\\\c\\nd\"}", rendered)
        assertEquals(setOf("kw", "raw"), RuleTemplate.extractVariables("{{kw|url}} {{raw|json}}"))
        assertNotNull(RuleTemplate.validate("{{kw|eval}}"))
        assertNotNull(RuleTemplate.validate("{{unclosed"))
    }

    @Test
    fun `RuleFieldMapper 支持路径回退、拆分坐标、缩放偏移、布尔匹配与字典映射`() {
        val json = Json.parseToJsonElement(
            """
            {
              "loc": "121.4737,31.2304",
              "seq": 0,
              "etaMin": "3.5",
              "status": "STOPPED",
              "op": "2",
              "line": "49路",
              "dir": 1
            }
            """.trimIndent()
        )
        assertEquals(31.2304, RuleFieldMapper.readDouble(json, FieldRule(paths = listOf("$.missing", "$.loc"), split = ",", index = 1)), 1e-6)
        assertEquals(121.4737, RuleFieldMapper.readDouble(json, FieldRule(paths = listOf("$.loc"), split = ",", index = 0)), 1e-6)
        assertEquals(1, RuleFieldMapper.readInt(json, FieldRule(paths = listOf("$.seq"), offset = 1.0)))
        assertEquals(210, RuleFieldMapper.readInt(json, FieldRule(paths = listOf("$.etaMin"), scale = 60.0)))
        assertTrue(RuleFieldMapper.readBoolean(json, FieldRule(paths = listOf("$.status"), equals = "STOPPED")))
        assertEquals(
            "SUSPENDED",
            RuleFieldMapper.readString(json, FieldRule(paths = listOf("$.op"), valueMap = mapOf("2" to "SUSPENDED")))
        )
        assertEquals(
            "49路-1",
            RuleFieldMapper.readString(json, FieldRule(template = "{{line}}-{{dir}}"))
        )
        // 模板字段缺失时不出残缺串，回退到 path / default / fallback
        assertEquals(
            "49路",
            RuleFieldMapper.readString(json, FieldRule(paths = listOf("$.line"), template = "{{line}}-{{missing}}"))
        )
        assertEquals(
            "未知",
            RuleFieldMapper.readString(json, FieldRule(template = "{{missing}}-{{dir}}"), fallback = "未知")
        )
    }

    @Test
    fun `SHA-256 与标准测试向量一致`() {
        // FIPS 180-4 标准向量：sha256("abc")
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            RuleValidator.sha256Hex("abc".encodeToByteArray())
        )
    }
}
