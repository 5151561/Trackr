package com.trackr.core.network.provider.rule

import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.model.TransitCity
import com.trackr.core.network.provider.model.LineDetailRequest
import com.trackr.core.network.provider.model.StopDetailRequest
import com.trackr.core.network.remote.common.createRuleHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.test.Test

/**
 * 规则检查：用录好的响应把一份规则完整跑一遍，打印每个请求和映射结果，不连真服务器。
 *
 * 不直接跑，经 Gradle 任务调用（见 docs/rule-schema-v1.md「规则检查」）：
 * ```
 * ./gradlew :core:network:ruleCheck -Prule=my-rule.json -Pfixtures=fixtures.json -Pkeyword=1路 -PlineId=...
 * ```
 * 没传 `-Prule` 时这个测试什么都不做。
 */
class RuleCheckRunner {

    @Serializable
    private data class Fixtures(val responses: List<Fixture> = emptyList())

    /** 一条录好的响应：按 URL / 请求体里包含的片段匹配，先写的先匹配 */
    @Serializable
    private data class Fixture(
        val urlContains: String? = null,
        val bodyContains: String? = null,
        val file: String? = null,
        val text: String? = null,
        val status: Int = 200
    )

    private val pretty = Json { prettyPrint = true; encodeDefaults = false }
    private val lenient = Json { ignoreUnknownKeys = true }

    private fun prop(name: String): String? = System.getProperty("ruleCheck.$name")?.takeIf { it.isNotBlank() }

    @Test
    fun run() {
        val rulePath = prop("rule") ?: return
        val out = StringBuilder()
        try {
            check(File(rulePath), prop("fixtures")?.let(::File), out)
        } catch (e: Throwable) {
            out.appendLine().appendLine("!! 检查中断：${e::class.simpleName}: ${e.message}")
        }
        val report = prop("out")?.let(::File)
        if (report != null) {
            report.parentFile?.mkdirs()
            report.writeText(out.toString())
        } else {
            println(out)
        }
    }

    private fun check(ruleFile: File, fixturesFile: File?, out: StringBuilder) {
        val ruleJson = ruleFile.readText()
        val token = prop("token").orEmpty()
        fun mask(s: String) = if (token.isEmpty()) s else s.replace(token, "<token>")

        out.appendLine("== 规则：${ruleFile.path}")
        val inspection = when (val r = RuleValidator.inspect(ruleJson)) {
            is RuleValidationResult.Invalid -> {
                out.appendLine("校验未通过（${r.errors.size} 条）：")
                r.errors.forEach { out.appendLine("  - $it") }
                return
            }
            is RuleValidationResult.Valid -> r.inspection
        }
        out.appendLine("校验通过：${inspection.ruleName}")
        inspection.hosts.forEach { h ->
            out.appendLine("  域名 ${h.host}${if (h.receivesLocation) "（会收到定位）" else ""}：${h.endpoints.joinToString()}")
        }
        out.appendLine("  能力：${inspection.capabilities}")

        val fixtureDir = fixturesFile?.absoluteFile?.parentFile
        val fixtures = fixturesFile?.let { lenient.decodeFromString(Fixtures.serializer(), it.readText()).responses }.orEmpty()
        if (fixturesFile == null) out.appendLine("（没给 -Pfixtures：所有请求都会回 404，只能看请求长什么样）")

        var requestNo = 0
        // 线路详情的主请求和车辆请求可能同时发：一次只应答一个，请求编号和输出不会交错
        val logLock = Mutex()
        val engine = MockEngine { data -> logLock.withLock {
            requestNo++
            val body = when (val c = data.body) {
                is TextContent -> c.text
                is OutgoingContent.ByteArrayContent -> c.bytes().decodeToString()
                else -> ""
            }
            val url = data.url.toString()
            out.appendLine("  → 请求 #$requestNo ${data.method.value} ${mask(url)}")
            data.headers.entries().forEach { (k, v) -> out.appendLine("      $k: ${mask(v.joinToString())}") }
            data.body.contentType?.let { out.appendLine("      Content-Type: $it") }
            if (body.isNotEmpty()) out.appendLine("      body: ${mask(body)}")
            val hit = fixtures.firstOrNull { f ->
                (f.urlContains == null || url.contains(f.urlContains)) &&
                    (f.bodyContains == null || body.contains(f.bodyContains))
            }
            val (status, text) = when {
                hit == null -> 404 to ""
                hit.text != null -> hit.status to hit.text
                hit.file != null -> hit.status to File(fixtureDir, hit.file).readText()
                else -> hit.status to ""
            }
            out.appendLine(
                "  ← " + when {
                    hit == null -> "没有匹配的录制响应，回 HTTP 404"
                    else -> "HTTP $status，${hit.file ?: "text"}（${text.length} 字符）"
                }
            )
            respond(text, HttpStatusCode.fromValue(status), headersOf(HttpHeaders.ContentType, "application/json; charset=utf-8"))
        } }
        val config = CustomSourceConfig(
            mode = CustomSourceMode.LOCAL_RULE,
            token = token,
            ruleJson = ruleJson,
            ruleName = inspection.ruleName,
            ruleDigest = inspection.digest,
            approvedHostsCsv = inspection.approvedHostsCsv,
            privacyConfirmed = true
        )
        val provider = RuleBasedTransitProvider(createRuleHttpClient(engine = engine)) { config }

        fun section(title: String, block: suspend () -> Any?) {
            out.appendLine().appendLine("== $title")
            try {
                val result = runBlocking { block() }
                out.appendLine(render(result))
            } catch (e: Throwable) {
                out.appendLine("!! 失败：${e::class.simpleName}: ${e.message}")
            }
        }

        var cities: List<TransitCity> = emptyList()
        section("城市列表") {
            cities = provider.getSupportedCities()
            "共 ${cities.size} 个，前 10 个：\n" + render(cities.take(10))
        }
        val wanted = prop("city")
        val city = cities.firstOrNull { c ->
            wanted != null && (c.cityId == wanted || c.mygolbsCityCode == wanted || c.cityName == wanted)
        } ?: cities.firstOrNull()
        if (city == null) {
            out.appendLine("没有可用城市，后面的端点不跑")
            return
        }
        out.appendLine().appendLine("== 用这个城市跑后面的端点：${city.cityName}（cityId=${city.cityId}，adcode=${city.mygolbsCityCode}）")

        prop("keyword")?.let { kw -> section("搜索「$kw」") { provider.search(city, kw, null, null) } }
        if (inspection.capabilities.listAllLines && prop("allLines") != null) {
            section("全部线路") { provider.listAllLines(city) }
        }
        val lineId = prop("lineId")
        if (lineId != null) {
            var detail: com.trackr.core.model.BusLineDetail? = null
            section("线路详情 $lineId") {
                provider.getLineDetail(
                    city,
                    LineDetailRequest(lineId = lineId, targetOrder = prop("targetOrder")?.toIntOrNull())
                ).also { detail = it }
            }
            val d = detail
            if (prop("timetable") != null && d != null) {
                section("时刻表") { provider.getTimetable(city, d.line, null) }
            }
        }
        val nearbyLat = prop("nearbyLat")?.toDoubleOrNull()
        val nearbyLng = prop("nearbyLng")?.toDoubleOrNull()
        if (nearbyLat != null && nearbyLng != null) {
            section("附近站 $nearbyLat,$nearbyLng（WGS-84）") {
                if (!inspection.capabilities.nearby) "规则没开附近站能力" else provider.getNearbyStops(city, nearbyLat, nearbyLng, 6)
            }
        }
        val stopId = prop("stopId")
        val stopName = prop("stopName")
        val physicalStId = prop("physicalStId")
        if (stopId != null || stopName != null || physicalStId != null) {
            section("站点详情 ${stopName ?: stopId}") {
                provider.getStopDetail(
                    city,
                    StopDetailRequest(
                        stopId = stopId,
                        stopName = stopName,
                        physicalStId = physicalStId,
                        namesakeStId = prop("namesakeStId"),
                        stationLat = prop("stationLat")?.toDoubleOrNull(),
                        stationLng = prop("stationLng")?.toDoubleOrNull()
                    )
                )
            }
        }
    }

    private fun render(value: Any?): String = when (value) {
        null -> "（空）"
        is String -> value
        is List<*> -> if (value.isEmpty()) "[]" else value.joinToString(",\n", "[\n", "\n]") { render(it) }
        else -> runCatching { encode(value) }.getOrElse { value.toString() }
    }

    @Suppress("UNCHECKED_CAST")
    private fun encode(value: Any): String {
        val serializer = kotlinx.serialization.serializer(value::class.java) as kotlinx.serialization.KSerializer<Any>
        return pretty.encodeToString(serializer, value)
    }
}
