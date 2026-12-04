package com.trackr.core.network.provider.rule

import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RuleCodecTest {

    // 测试用密文由 openssl 生成：
    // printf '%s' "$P" | openssl enc -aes-256-ecb -K <key 的十六进制> -nosalt -base64 -A
    private val ecbKey = "0123456789abcdef0123456789abcdef"
    private val ecbCipherB64 =
        "OBOGSVRC6Lp31mJHSv5pTyreqh6QCTGYbToGxH4ztiiwxqqqTosRc/LSdnBvKwQr4JydcKiccCGEkPbNh/N52M58WrnSldgM9tPuSQeAnrUtJCAwIOmCioYyxSfga05x"

    // printf '%s' '{"ok":true,"msg":"CBC 解密"}' | openssl enc -aes-128-cbc -K 0001..0f -iv 0f0e..00 -nosalt | xxd -p
    private val cbcCipherHex = "df9a663affa38c7be8a906fcf0ba7d723f9624d59e59e4a3728db2c2c84423fd"

    private fun ops(json: String) = RuleCodec.parseOps(Json.parseToJsonElement(json) as kotlinx.serialization.json.JsonArray)

    private fun decode(root: JsonElement, path: String, stepsJson: String, vars: Map<String, String?> = emptyMap()) =
        RuleCodec.decode(root, DecodeStep(path, emptyList()), ops(stepsJson), vars)

    @Test
    fun `MD5 与 RFC 1321 测试向量一致`() {
        assertEquals("d41d8cd98f00b204e9800998ecf8427e", RuleCodec.md5Hex(ByteArray(0)))
        assertEquals("900150983cd24fb0d6963f7d28e17f72", RuleCodec.md5Hex("abc".encodeToByteArray()))
        assertEquals(
            "9e107d9d372bb6826bd81d3542a419d6",
            RuleCodec.md5Hex("The quick brown fox jumps over the lazy dog".encodeToByteArray())
        )
        // 跨两个 64 字节分组
        assertEquals(
            "57edf4a22be3c955ac49da2e2107b67a",
            RuleCodec.md5Hex("1234567890".repeat(8).encodeToByteArray())
        )
    }

    @Test
    fun `模板过滤器 md5、sha256、base64 按 UTF-8 计算`() {
        val rendered = RuleTemplate.render("{{a|md5}}/{{a|sha256}}/{{a|base64}}", mapOf("a" to "49路"))
        assertEquals(
            "8ae767898c5ba4d8489c1d6475ab30f3/" +
                "80ac34a23117313fab6630068e1e876a69e95d8807bc7368400772cd755fbdaf/" +
                "NDnot68=",
            rendered
        )
        assertEquals(null, RuleTemplate.validate("{{a|md5}}{{b|sha256}}{{c|base64}}"))
        assertTrue(RuleTemplate.validate("{{a|sha1}}")!!.contains("不支持"))
    }

    @Test
    fun `extract 按标记剥掉前后缀，找不到标记时报错`() {
        val raw = "**YG{\"a\":\"x}YG##\"}YG##"
        assertEquals("{\"a\":\"x}YG##\"}", RuleCodec.extract(raw, ExtractStep(after = "**YG", beforeLast = "YG##")))
        assertEquals("b", RuleCodec.extract("a|b|c", ExtractStep(after = "|", before = "|")))
        assertEquals("c", RuleCodec.extract("a|b|c", ExtractStep(afterLast = "|")))
        assertFailsWith<IOException> { RuleCodec.extract("{}", ExtractStep(after = "**YG")) }
        assertTrue(RuleCodec.validateExtract(ExtractStep())!!.isNotEmpty())
        assertTrue(RuleCodec.validateExtract(ExtractStep(after = "a", afterLast = "b"))!!.isNotEmpty())
        assertTrue(RuleCodec.validateExtract(ExtractStep(before = ""))!!.isNotEmpty())
    }

    @Test
    fun `AES-256-ECB 解密，密钥来自模板变量`() {
        val root = Json.parseToJsonElement("""{"data":{"enc":"$ecbCipherB64"}}""")
        val out = decode(
            root, "$.data.enc",
            """["base64", {"aes": {"mode": "ECB", "key": "{{token}}"}}, "json"]""",
            mapOf("token" to ecbKey)
        )
        assertEquals("RUNNING", out.jsonObject["state"]!!.jsonPrimitive.content)
        assertEquals("测A·0001", RuleJsonPath.selectFirst(out, "$.buses[0].plate")!!.jsonPrimitive.content)
    }

    @Test
    fun `AES-128-CBC 解密，十六进制密钥和 IV`() {
        val root = Json.parseToJsonElement("""{"enc":"$cbcCipherHex"}""")
        val out = decode(
            root, "$.enc",
            """["hex", {"aes": {"mode": "CBC", "padding": "PKCS7",
                "key": "000102030405060708090a0b0c0d0e0f", "keyEncoding": "hex",
                "iv": "0f0e0d0c0b0a09080706050403020100", "ivEncoding": "hex"}}, "utf8", "json"]"""
        )
        assertTrue(out.jsonObject["ok"]!!.jsonPrimitive.boolean)
        assertEquals("CBC 解密", out.jsonObject["msg"]!!.jsonPrimitive.content)
    }

    @Test
    fun `密钥不对、密文长度不对、取不到字符串时报 IOException`() {
        val root = Json.parseToJsonElement("""{"enc":"$ecbCipherB64","short":"AAAA","num":1}""")
        val steps = """["base64", {"aes": {"mode": "ECB", "key": "{{token}}"}}, "json"]"""
        val wrongKey = assertFailsWith<IOException> {
            decode(root, "$.enc", steps, mapOf("token" to "ffffffffffffffffffffffffffffffff"))
        }
        assertTrue(wrongKey.message!!.contains("AES"), wrongKey.message)
        assertFailsWith<IOException> { decode(root, "$.short", steps, mapOf("token" to ecbKey)) }
        assertFailsWith<IOException> { decode(root, "$.num", steps, mapOf("token" to ecbKey)) }
        assertFailsWith<IOException> { decode(root, "$.enc", steps, mapOf("token" to "short-key")) }
    }

    @Test
    fun `解码步骤的类型和参数在导入时检查`() {
        fun err(stepsJson: String): String =
            assertFailsWith<IllegalArgumentException> { ops(stepsJson) }.message!!
        assertTrue(err("""["base64"]""").contains("最后一步必须是 json"))
        assertTrue(err("""[{"aes": {"mode": "ECB", "key": "0123456789abcdef"}}, "json"]""").contains("输入必须是字节"))
        assertTrue(err("""["base64", {"aes": {"mode": "CBC", "key": "0123456789abcdef"}}, "json"]""").contains("iv"))
        assertTrue(err("""["base64", {"aes": {"mode": "ECB", "key": "0123456789abcdef", "iv": "x"}}, "json"]""").contains("ECB"))
        assertTrue(err("""["base64", {"aes": {"mode": "ECB", "key": "too-short"}}, "json"]""").contains("16 / 24 / 32"))
        assertTrue(err("""["base64", {"aes": {"mode": "GCM", "key": "0123456789abcdef"}}, "json"]""").contains("ECB 或 CBC"))
        assertTrue(err("""["base64", {"aes": {"mode": "ECB", "key": "0123456789abcdef", "padding": "NONE"}}, "json"]""").contains("PKCS7"))
        assertTrue(err("""["gzip", "json"]""").contains("不支持"))
        assertTrue(err("""["json", "json"]""").contains("只能出现一次"))
        // 带模板变量的密钥导入时不查长度
        assertEquals(3, ops("""["base64", {"aes": {"mode": "ECB", "key": "{{token}}"}}, "json"]""").size)
    }

    private fun ruleWith(searchRequest: String, extraSearch: String = ""): String = """
        {
          "schemaVersion": 1,
          "baseUrl": "https://api.example.org",
          "endpoints": {
            "cities": { "static": ["310100"] },
            "search": {
              "request": $searchRequest,
              "lines": { "itemsPath": "$.lines[*]", "lineId": "$.id", "name": "$.name" }
              $extraSearch
            },
            "line": {
              "request": { "url": "{{baseUrl}}/lines/{{lineId|url}}" },
              "stops": { "itemsPath": "$.stops[*]", "name": "$.name" }
            },
            "stop": {
              "request": { "url": "{{baseUrl}}/stops/{{stopId|url}}" },
              "stops": { "itemsPath": "$", "name": "$.name" }
            }
          }
        }
    """.trimIndent()

    private fun errorsOf(rule: String): List<String> =
        assertIs<RuleValidationResult.Invalid>(RuleValidator.inspect(rule)).errors

    @Test
    fun `校验器检查计算变量、响应步骤顺序和本地过滤字段`() {
        val ok = ruleWith(
            """{ "url": "{{baseUrl}}/s?q={{keyword|url}}&sign={{src|md5}}",
                 "vars": { "src": "q={{keyword}}&k=1" },
                 "response": [
                   { "extract": { "after": "**", "beforeLast": "##" } },
                   { "decode": { "path": "$.enc", "steps": ["base64", {"aes": {"mode": "ECB", "key": "{{token}}"}}, "json"] } }
                 ] }""",
            """, "keywordFilter": ["name", "startStop"]"""
        )
        assertIs<RuleValidationResult.Valid>(RuleValidator.inspect(ok))

        val reserved = errorsOf(ruleWith("""{ "url": "{{baseUrl}}/s", "vars": { "token": "x", "1bad": "y" } }"""))
        assertTrue(reserved.any { it.contains("token") && it.contains("重名") }, reserved.toString())
        assertTrue(reserved.any { it.contains("1bad") }, reserved.toString())

        val order = errorsOf(
            ruleWith(
                """{ "url": "{{baseUrl}}/s", "response": [
                     { "decode": { "path": "$.enc", "steps": ["base64", "json"] } },
                     { "extract": { "after": "**" } },
                     { "extract": { "after": "a" }, "decode": { "path": "$", "steps": ["json"] } }
                   ] }"""
            )
        )
        assertTrue(order.any { it.contains("extract 必须写在所有 decode 前面") }, order.toString())
        assertTrue(order.any { it.contains("必须且只能") }, order.toString())

        val filter = errorsOf(ruleWith("""{ "url": "{{baseUrl}}/s" }""", """, "keywordFilter": ["price"]"""))
        assertTrue(filter.any { it.contains("keywordFilter") && it.contains("price") }, filter.toString())
    }

    @Test
    fun `计算变量里引用定位并被发出时，域名标为接收定位`() {
        val sendsLoc = ruleWith(
            """{ "url": "{{baseUrl}}/s?q={{keyword|url}}&p={{pos|url}}", "vars": { "inner": "{{userLat}}", "pos": "{{inner}},{{userLng}}" } }"""
        )
        val valid = assertIs<RuleValidationResult.Valid>(RuleValidator.inspect(sendsLoc))
        assertTrue(valid.inspection.hosts.single().receivesLocation)

        // defaultHeaders 引用的计算变量也要展开
        val viaHeader = ruleWith("""{ "url": "{{baseUrl}}/s?q={{keyword|url}}", "vars": { "pos": "{{userLat}}" } }""")
            .replace("\"baseUrl\":", "\"defaultHeaders\": { \"X-P\": \"{{pos}}\" },\n  \"baseUrl\":")
        val valid3 = assertIs<RuleValidationResult.Valid>(RuleValidator.inspect(viaHeader))
        assertTrue(valid3.inspection.hosts.single().receivesLocation)

        // 自引用、互相引用的计算变量不会让校验卡住
        assertIs<RuleValidationResult.Valid>(
            RuleValidator.inspect(ruleWith("""{ "url": "{{baseUrl}}/s?a={{a}}&b={{b}}&c={{c}}", "vars": { "a": "{{b}}", "b": "{{a}}", "c": "{{c}}" } }"""))
        )

        // 定义了但没发出去：不算
        val unused = ruleWith("""{ "url": "{{baseUrl}}/s?q={{keyword|url}}", "vars": { "pos": "{{userLat}}" } }""")
        val valid2 = assertIs<RuleValidationResult.Valid>(RuleValidator.inspect(unused))
        assertFalse(valid2.inspection.hosts.single().receivesLocation)
    }

    @Test
    fun `PKCS7 填充严格检查，不只看最后一个字节`() {
        val block = ByteArray(16) { 'a'.code.toByte() }
        val ok = block.copyOf().also { for (i in 13 until 16) it[i] = 3 }
        assertEquals(13, RuleCodec.stripPkcs7(ok)!!.size)
        val full = ByteArray(16) { 16 }
        assertEquals(0, RuleCodec.stripPkcs7(full)!!.size)
        // 最后一个字节看着像合法填充，前面的不对
        val loose = block.copyOf().also { it[14] = 9; it[15] = 3 }
        assertEquals(null, RuleCodec.stripPkcs7(loose))
        assertEquals(null, RuleCodec.stripPkcs7(block.copyOf().also { it[15] = 0 }))
        assertEquals(null, RuleCodec.stripPkcs7(block.copyOf().also { it[15] = 17 }))
        assertEquals(null, RuleCodec.stripPkcs7(ByteArray(0)))
    }
}
