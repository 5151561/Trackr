package com.trackr.core.network.provider.rule

import io.ktor.http.URLProtocol
import io.ktor.http.Url
import kotlinx.io.IOException
import kotlinx.serialization.json.Json

/** 某个目标域名的隐私审计摘要（用于导入二次确认弹窗展示） */
data class RuleHostInfo(
    val host: String,
    val receivesLocation: Boolean,
    val endpoints: List<String>
)

/** 通过静态校验后的规则解析与隐私审计结果 */
data class RuleInspection(
    val document: RuleDocument,
    val digest: String,
    val ruleName: String,
    val hosts: List<RuleHostInfo>,
    val hasLocationHosts: Boolean,
    val capabilities: RuleEffectiveCapabilities
) {
    val approvedHostsCsv: String
        get() = hosts.map { it.host }.sorted().joinToString(",")
}

sealed interface RuleValidationResult {
    data class Valid(val inspection: RuleInspection) : RuleValidationResult
    data class Invalid(val errors: List<String>) : RuleValidationResult
}

/**
 * 本地 JSON 规则静态校验器与运行时安全护栏。
 *
 * 防护要点：
 * 1. 规则文件 ≤ 256 KB，防止超大配置膨胀本地存储或拖慢解析。
 * 2. 所有端点 URL 展开 `{{baseUrl}}` 后，scheme 与 host 必须是静态字面 HTTPS 常量（禁止动态拼域名）。
 * 3. 禁止 localhost / 私有网段 / 链路本地地址（防 SSRF）与 `user@host` 凭据欺骗语法。
 * 4. 静态汇总所有目标域名以及是否发送定位坐标（`lat`/`lng`/`userLat`/`userLng`），供导入前二次确认。
 * 5. 运行时发请求前按 [assertRuntimeUrlAllowed] 二次复核最终 URL 在已确认的白名单内。
 */
object RuleValidator {

    const val MAX_RULE_BYTES = 256 * 1024
    const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
    const val MAX_ITEMS = 2_000

    private val LOCATION_VARS = setOf("lat", "lng", "userLat", "userLng")

    internal val ruleJson = Json {
        ignoreUnknownKeys = true
        isLenient = false
        explicitNulls = false
        coerceInputValues = true
    }

    fun inspect(rawJson: String): RuleValidationResult {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty()) {
            return RuleValidationResult.Invalid(listOf("规则 JSON 不能为空"))
        }
        val bytes = trimmed.encodeToByteArray()
        if (bytes.size > MAX_RULE_BYTES) {
            return RuleValidationResult.Invalid(listOf("规则 JSON 大小不能超过 ${MAX_RULE_BYTES / 1024} KB"))
        }

        val doc = try {
            ruleJson.decodeFromString(RuleDocument.serializer(), trimmed)
        } catch (e: Exception) {
            return RuleValidationResult.Invalid(listOf("JSON 解析失败：${e.message ?: "格式错误"}"))
        }

        val errors = ArrayList<String>()

        if (doc.schemaVersion != RuleDocument.CURRENT_SCHEMA_VERSION) {
            errors += "不支持的 schemaVersion：${doc.schemaVersion}（当前仅支持 ${RuleDocument.CURRENT_SCHEMA_VERSION}）"
        }

        val normalizedBaseUrl = doc.baseUrl.trim().trimEnd('/')
        if (normalizedBaseUrl.isNotEmpty()) {
            validateStaticHttpsAuthority(normalizedBaseUrl, "baseUrl", errors)
        }

        for ((k, v) in doc.defaultHeaders) {
            RuleTemplate.validate(v)?.let { errors += "defaultHeaders[$k]：$it" }
        }
        // defaultHeaders 会渲染进每一个请求，用到的变量要算进每个端点的隐私审计
        val defaultHeaderVars = doc.defaultHeaders.values.flatMapTo(HashSet()) { RuleTemplate.extractVariables(it) }

        // 收集各端点请求并做静态审计
        val endpointRequests = ArrayList<Pair<String, RuleRequest>>()

        // cities: static 或 request 必须二选一
        if (doc.endpoints.cities.static.isEmpty() && doc.endpoints.cities.request == null) {
            errors += "endpoints.cities 必须提供 static 列表或 request"
        }
        doc.endpoints.cities.request?.let { endpointRequests += "cities" to it }
        endpointRequests += "search" to doc.endpoints.search.request
        endpointRequests += "line" to doc.endpoints.line.request
        doc.endpoints.line.busesRequest?.let { endpointRequests += "line.buses" to it.request }
        endpointRequests += "stop" to doc.endpoints.stop.request
        doc.endpoints.nearby?.let { endpointRequests += "nearby" to it.request }
        doc.endpoints.geocode?.let { endpointRequests += "geocode" to it.request }
        doc.endpoints.timetable?.let { endpointRequests += "timetable" to it.request }
        doc.endpoints.lines?.let { endpointRequests += "lines" to it.request }

        val hostEndpoints = LinkedHashMap<String, MutableList<String>>()
        val hostReceivesLocation = HashMap<String, Boolean>()

        for ((label, req) in endpointRequests) {
            val method = req.method.trim().uppercase()
            if (method != "GET" && method != "POST") {
                errors += "endpoints.$label.request.method 仅支持 GET 或 POST（当前：$method）"
            }
            RuleTemplate.validate(req.url)?.let { errors += "endpoints.$label.request.url：$it" }
            req.body?.let { body ->
                RuleTemplate.validate(body)?.let { errors += "endpoints.$label.request.body：$it" }
            }
            for ((hk, hv) in req.headers) {
                RuleTemplate.validate(hv)?.let { errors += "endpoints.$label.request.headers[$hk]：$it" }
            }
            req.successCheck?.let { sc ->
                RuleJsonPath.validate(sc.path)?.let { errors += "endpoints.$label.successCheck.path：$it" }
                sc.messagePath?.let { mp ->
                    RuleJsonPath.validate(mp)?.let { errors += "endpoints.$label.successCheck.messagePath：$it" }
                }
            }

            val expandedBase = expandBaseUrlOnly(req.url, normalizedBaseUrl)
            val host = validateStaticHttpsAuthority(expandedBase, "endpoints.$label.request.url", errors)
            if (host != null) {
                val list = hostEndpoints.getOrPut(host) { ArrayList() }
                if (label !in list) list += label

                val varsUsed = buildSet {
                    addAll(defaultHeaderVars)
                    addAll(RuleTemplate.extractVariables(req.url))
                    req.headers.values.forEach { addAll(RuleTemplate.extractVariables(it)) }
                    req.body?.let { addAll(RuleTemplate.extractVariables(it)) }
                }
                val sendsLoc = label == "nearby" || label == "geocode" || varsUsed.any { it in LOCATION_VARS }
                if (sendsLoc) hostReceivesLocation[host] = true
            }
        }

        if (hostEndpoints.isEmpty()) {
            errors += "规则中未检测到任何有效的 HTTPS 目标域名"
        }

        // 校验所有 JSONPath 与枚举配置
        validateMappings(doc, errors)

        if (errors.isNotEmpty()) {
            return RuleValidationResult.Invalid(errors)
        }

        val hosts = hostEndpoints.map { (host, eps) ->
            RuleHostInfo(
                host = host,
                receivesLocation = hostReceivesLocation[host] == true,
                endpoints = eps
            )
        }
        val capabilities = resolveCapabilities(doc)
        val ruleName = doc.name.trim().ifBlank { hosts.first().host }
        val digest = sha256Hex(bytes)

        return RuleValidationResult.Valid(
            RuleInspection(
                document = doc,
                digest = digest,
                ruleName = ruleName,
                hosts = hosts,
                hasLocationHosts = hosts.any { it.receivesLocation },
                capabilities = capabilities
            )
        )
    }

    /** 运行时发包前二次复核：必须为 HTTPS、不能是私网地址、且必须在已确认域名白名单内 */
    fun assertRuntimeUrlAllowed(url: Url, approvedHosts: Set<String>) {
        if (url.protocol != URLProtocol.HTTPS) {
            throw IOException("安全拦截：本地规则模式仅允许 HTTPS 请求")
        }
        if (url.user != null || url.password != null) {
            throw IOException("安全拦截：不允许在 URL 中携带凭据")
        }
        val host = url.host.trim().lowercase()
        if (host.isEmpty() || isForbiddenHost(host)) {
            throw IOException("安全拦截：不允许访问本地或内网地址")
        }
        if (host !in approvedHosts) {
            throw IOException("安全拦截：目标域名 $host 未在导入确认的白名单中")
        }
    }

    internal fun resolveCapabilities(doc: RuleDocument): RuleEffectiveCapabilities {
        val declared = doc.capabilities
        val nearby = (declared?.nearby ?: (doc.endpoints.nearby != null)) && doc.endpoints.nearby != null
        val geocode = (declared?.geocode ?: (doc.endpoints.geocode != null)) && doc.endpoints.geocode != null
        val timetable = (declared?.timetable ?: (doc.endpoints.timetable != null)) && doc.endpoints.timetable != null
        val stopHasBuses = declared?.stopDetailIncludesBuses
            ?: (doc.endpoints.stop.stops.lines?.approachingBuses != null)
        val listAllLines = (declared?.listAllLines ?: (doc.endpoints.lines != null)) && doc.endpoints.lines != null
        return RuleEffectiveCapabilities(
            nearby = nearby,
            geocode = geocode,
            timetable = timetable,
            stopDetailIncludesBuses = stopHasBuses,
            listAllLines = listAllLines
        )
    }

    private fun expandBaseUrlOnly(urlTemplate: String, normalizedBaseUrl: String): String =
        urlTemplate.replace(Regex("""\{\{\s*baseUrl\s*\}\}"""), normalizedBaseUrl).trim()

    private fun validateStaticHttpsAuthority(
        urlWithBaseExpanded: String,
        fieldName: String,
        errors: MutableList<String>
    ): String? {
        if (!urlWithBaseExpanded.startsWith("https://", ignoreCase = true)) {
            errors += "$fieldName 必须使用 https:// 协议"
            return null
        }
        val afterScheme = urlWithBaseExpanded.substring("https://".length)
        val authorityEnd = afterScheme.indexOfAny(charArrayOf('/', '?', '#')).let {
            if (it < 0) afterScheme.length else it
        }
        val authority = afterScheme.substring(0, authorityEnd)
        if (authority.isEmpty()) {
            errors += "$fieldName 缺少域名"
            return null
        }
        if (authority.contains("{{") || authority.contains("}}")) {
            errors += "$fieldName 的域名部分不允许包含动态模板变量"
            return null
        }
        if (authority.contains('@')) {
            errors += "$fieldName 不允许包含 '@' 凭据语法"
            return null
        }
        if (authority.any { it.isWhitespace() || it.code < 0x20 }) {
            errors += "$fieldName 包含非法空白字符"
            return null
        }
        // 解析 host（兼容可选端口和 IPv6 字面量）
        val host = if (authority.startsWith("[")) {
            val endBracket = authority.indexOf(']')
            if (endBracket < 0) {
                errors += "$fieldName 的 IPv6 主机格式非法"
                return null
            }
            authority.substring(1, endBracket).lowercase()
        } else {
            val colon = authority.lastIndexOf(':')
            if (colon >= 0) {
                val portStr = authority.substring(colon + 1)
                val port = portStr.toIntOrNull()
                if (port == null || port !in 1..65535) {
                    errors += "$fieldName 端口号非法：$portStr"
                    return null
                }
                authority.substring(0, colon).lowercase()
            } else {
                authority.lowercase()
            }
        }
        if (host.isEmpty() || !isValidHostnameSyntax(host)) {
            errors += "$fieldName 域名格式非法：$host"
            return null
        }
        if (isForbiddenHost(host)) {
            errors += "$fieldName 不允许指向本地或私网地址：$host"
            return null
        }
        return host
    }

    private fun isValidHostnameSyntax(host: String): Boolean {
        if (host.contains(':')) return true // IPv6 已由方括号校验，下面由 isForbiddenHost 进一步拦截
        if (host.startsWith('.') || host.endsWith('.') || host.contains("..")) return false
        return host.all { it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '.' }
    }

    /**
     * 静态拦截：localhost、内网 / 回环 / 链路本地等 IP 字面量（IPv6 各种等价写法统一解析后判断）、
     * 不是严格点分十进制却像 IP 的主机名、无点单标签内网主机。
     *
     * 这里只看字面写法；域名解析到内网的情况由规则专用客户端在解析后拦截（见 [RuleAddressPolicy]）。
     */
    internal fun isForbiddenHost(rawHost: String): Boolean {
        val host = rawHost.trim().lowercase().removePrefix("[").removeSuffix("]")
        if (host.isEmpty()) return true
        if (host == "localhost" || host.endsWith(".localhost") || host.endsWith(".local") || host.endsWith(".internal")) {
            return true
        }
        // IPv6 字面量：解析成 16 字节再判断，解析不了一律拒绝
        if (host.contains(':')) {
            val addr = RuleAddressPolicy.parseIpv6(host) ?: return true
            return RuleAddressPolicy.isForbiddenAddress(addr)
        }
        // 严格点分十进制 IPv4
        RuleAddressPolicy.parseIpv4Strict(host)?.let { return RuleAddressPolicy.isForbiddenAddress(it) }
        // 2130706433、127.1、0x7f.0.0.1 这类系统可能当成 IP 的写法
        if (RuleAddressPolicy.looksLikeNumericHost(host)) return true
        // 无点主机名（如内网 Docker 服务名 `redis` / `backend`）
        if (!host.contains('.')) return true
        return false
    }

    private fun validateMappings(doc: RuleDocument, errors: MutableList<String>) {
        fun checkPath(path: String?, where: String) {
            if (path == null) return
            RuleJsonPath.validate(path)?.let { errors += "$where：$it" }
        }

        fun checkField(rule: FieldRule?, where: String) {
            if (rule == null) return
            rule.paths.forEach { p -> checkPath(p, where) }
            rule.template?.let { tpl ->
                RuleTemplate.validate(tpl)?.let { errors += "$where.template：$it" }
            }
        }

        fun checkDirection(m: DirectionMapping?, where: String) {
            if (m == null) return
            checkField(m.lineId, "$where.lineId")
            checkField(m.name, "$where.name")
            checkField(m.lineNo, "$where.lineNo")
            checkField(m.direction, "$where.direction")
            checkField(m.startStop, "$where.startStop")
            checkField(m.endStop, "$where.endStop")
            checkField(m.firstTime, "$where.firstTime")
            checkField(m.lastTime, "$where.lastTime")
            checkField(m.price, "$where.price")
        }

        fun checkBuses(m: LiveBusMapping?, where: String) {
            if (m == null) return
            checkPath(m.itemsPath, "$where.itemsPath")
            checkField(m.busId, "$where.busId")
            checkField(m.plateOrFleetNo, "$where.plateOrFleetNo")
            checkField(m.order, "$where.order")
            checkField(m.currentStopId, "$where.currentStopId")
            checkField(m.isArrived, "$where.isArrived")
            checkField(m.segmentProgress, "$where.segmentProgress")
            checkField(m.lat, "$where.lat")
            checkField(m.lng, "$where.lng")
            checkField(m.etaSeconds, "$where.etaSeconds")
            checkField(m.distanceToTargetMeters, "$where.distanceToTargetMeters")
            checkField(m.expectedArrivalTimeText, "$where.expectedArrivalTimeText")
            checkField(m.capacityLevel, "$where.capacityLevel")
            checkField(m.nextStopName, "$where.nextStopName")
        }

        fun checkStops(m: StopsListMapping?, where: String) {
            if (m == null) return
            checkPath(m.itemsPath, "$where.itemsPath")
            checkField(m.stopId, "$where.stopId")
            checkField(m.name, "$where.name")
            checkField(m.distanceMeters, "$where.distanceMeters")
            checkField(m.lat, "$where.lat")
            checkField(m.lng, "$where.lng")
            checkField(m.physicalStId, "$where.physicalStId")
            checkField(m.namesakeStId, "$where.namesakeStId")
            checkField(m.isSubway, "$where.isSubway")
            m.lines?.let { lm ->
                checkPath(lm.itemsPath, "$where.lines.itemsPath")
                checkDirection(lm.line, "$where.lines.line")
                checkField(lm.targetOrder, "$where.lines.targetOrder")
                checkField(lm.targetStopId, "$where.lines.targetStopId")
                checkField(lm.targetStopName, "$where.lines.targetStopName")
                checkField(lm.statusText, "$where.lines.statusText")
                checkField(lm.preArrivalTime, "$where.lines.preArrivalTime")
                checkBuses(lm.approachingBuses, "$where.lines.approachingBuses")
            }
        }

        fun checkLinesList(m: LinesListMapping, where: String) {
            val mode = m.mode.trim().lowercase()
            if (mode != "flat" && mode != "grouped") {
                errors += "$where.mode 仅支持 flat 或 grouped（当前：${m.mode}）"
            }
            if (mode == "grouped" && m.directionsPath.isNullOrBlank()) {
                errors += "$where.mode 为 grouped 时必须提供 directionsPath"
            }
            checkPath(m.itemsPath, "$where.itemsPath")
            checkPath(m.directionsPath, "$where.directionsPath")
            checkField(m.name, "$where.name")
            checkField(m.lineNo, "$where.lineNo")
            checkField(m.isSubway, "$where.isSubway")
            checkField(m.lineId, "$where.lineId")
            checkField(m.direction, "$where.direction")
            checkField(m.startStop, "$where.startStop")
            checkField(m.endStop, "$where.endStop")
            checkField(m.firstTime, "$where.firstTime")
            checkField(m.lastTime, "$where.lastTime")
            checkField(m.price, "$where.price")
        }

        val eps = doc.endpoints
        if (eps.cities.request != null) {
            checkPath(eps.cities.itemsPath, "endpoints.cities.itemsPath")
            checkField(eps.cities.adcode, "endpoints.cities.adcode")
            checkField(eps.cities.cityId, "endpoints.cities.cityId")
            checkField(eps.cities.cityName, "endpoints.cities.cityName")
            checkField(eps.cities.pinyin, "endpoints.cities.pinyin")
            checkField(eps.cities.province, "endpoints.cities.province")
            checkField(eps.cities.parentCity, "endpoints.cities.parentCity")
            checkField(eps.cities.isHot, "endpoints.cities.isHot")
            checkField(eps.cities.supportSubway, "endpoints.cities.supportSubway")
        }

        checkLinesList(eps.search.lines, "endpoints.search.lines")
        checkStops(eps.search.stops, "endpoints.search.stops")

        eps.line.extractVars.forEach { (k, p) -> checkPath(p, "endpoints.line.extractVars[$k]") }
        checkDirection(eps.line.line, "endpoints.line.line")
        checkDirection(eps.line.reverseDirection, "endpoints.line.reverseDirection")
        checkField(eps.line.operatingState, "endpoints.line.operatingState")
        checkField(eps.line.statusDescription, "endpoints.line.statusDescription")
        checkField(eps.line.nextDepartureFromStart, "endpoints.line.nextDepartureFromStart")
        checkField(eps.line.targetOrder, "endpoints.line.targetOrder")
        checkPath(eps.line.stops.itemsPath, "endpoints.line.stops.itemsPath")
        checkField(eps.line.stops.stopId, "endpoints.line.stops.stopId")
        checkField(eps.line.stops.name, "endpoints.line.stops.name")
        checkField(eps.line.stops.order, "endpoints.line.stops.order")
        checkField(eps.line.stops.lat, "endpoints.line.stops.lat")
        checkField(eps.line.stops.lng, "endpoints.line.stops.lng")
        checkField(eps.line.stops.physicalStId, "endpoints.line.stops.physicalStId")
        checkField(eps.line.stops.namesakeStId, "endpoints.line.stops.namesakeStId")
        checkField(eps.line.stops.statusNote, "endpoints.line.stops.statusNote")
        checkBuses(eps.line.buses, "endpoints.line.buses")
        val lineResolve = eps.line.busesOrderResolve.trim().lowercase()
        if (lineResolve !in setOf("direct", "bystopid", "bycoord")) {
            errors += "endpoints.line.busesOrderResolve 仅支持 direct / byStopId / byCoord"
        }
        eps.line.busesRequest?.let { br ->
            val r = br.orderResolve.trim().lowercase()
            if (r !in setOf("direct", "bystopid", "bycoord")) {
                errors += "endpoints.line.busesRequest.orderResolve 仅支持 direct / byStopId / byCoord"
            }
            checkBuses(br.buses, "endpoints.line.busesRequest.buses")
        }

        checkStops(eps.stop.stops, "endpoints.stop.stops")
        eps.nearby?.let { checkStops(it.stops, "endpoints.nearby.stops") }
        eps.geocode?.let {
            checkField(it.city, "endpoints.geocode.city")
            checkField(it.district, "endpoints.geocode.district")
        }
        eps.timetable?.let { tt ->
            checkField(tt.nextDeparture, "endpoints.timetable.nextDeparture")
            checkField(tt.nextDepartureSource, "endpoints.timetable.nextDepartureSource")
            checkPath(tt.todayDeparturesPath, "endpoints.timetable.todayDeparturesPath")
            checkPath(tt.yesterdayDeparturesPath, "endpoints.timetable.yesterdayDeparturesPath")
            checkField(tt.depDesc, "endpoints.timetable.depDesc")
            tt.segments?.let { seg ->
                checkPath(seg.itemsPath, "endpoints.timetable.segments.itemsPath")
                checkField(seg.fromTime, "endpoints.timetable.segments.fromTime")
                checkField(seg.toTime, "endpoints.timetable.segments.toTime")
                checkField(seg.intervalMinutes, "endpoints.timetable.segments.intervalMinutes")
                checkField(seg.intervalTips, "endpoints.timetable.segments.intervalTips")
                checkPath(seg.departuresPath, "endpoints.timetable.segments.departuresPath")
            }
        }
        eps.lines?.let { checkLinesList(it.lines, "endpoints.lines.lines") }
    }

    /** 纯 Kotlin SHA-256（无 JVM/iOS 平台依赖），输出 64 位小写十六进制 */
    internal fun sha256Hex(input: ByteArray): String {
        val k = intArrayOf(
            0x428a2f98, 0x71374491, 0xb5c0fbcf.toInt(), 0xe9b5dba5.toInt(),
            0x3956c25b, 0x59f111f1, 0x923f82a4.toInt(), 0xab1c5ed5.toInt(),
            0xd807aa98.toInt(), 0x12835b01, 0x243185be, 0x550c7dc3,
            0x72be5d74, 0x80deb1fe.toInt(), 0x9bdc06a7.toInt(), 0xc19bf174.toInt(),
            0xe49b69c1.toInt(), 0xefbe4786.toInt(), 0x0fc19dc6, 0x240ca1cc,
            0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
            0x983e5152.toInt(), 0xa831c66d.toInt(), 0xb00327c8.toInt(), 0xbf597fc7.toInt(),
            0xc6e00bf3.toInt(), 0xd5a79147.toInt(), 0x06ca6351, 0x14292967,
            0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13,
            0x650a7354, 0x766a0abb, 0x81c2c92e.toInt(), 0x92722c85.toInt(),
            0xa2bfe8a1.toInt(), 0xa81a664b.toInt(), 0xc24b8b70.toInt(), 0xc76c51a3.toInt(),
            0xd192e819.toInt(), 0xd6990624.toInt(), 0xf40e3585.toInt(), 0x106aa070,
            0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5,
            0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
            0x748f82ee, 0x78a5636f, 0x84c87814.toInt(), 0x8cc70208.toInt(),
            0x90befffa.toInt(), 0xa4506ceb.toInt(), 0xbef9a3f7.toInt(), 0xc67178f2.toInt()
        )
        var h0 = 0x6a09e667
        var h1 = 0xbb67ae85.toInt()
        var h2 = 0x3c6ef372
        var h3 = 0xa54ff53a.toInt()
        var h4 = 0x510e527f
        var h5 = 0x9b05688c.toInt()
        var h6 = 0x1f83d9ab
        var h7 = 0x5be0cd19

        val bitLen = input.size.toLong() * 8L
        val padLen = ((56 - (input.size + 1) % 64) + 64) % 64
        val padded = ByteArray(input.size + 1 + padLen + 8)
        input.copyInto(padded)
        padded[input.size] = 0x80.toByte()
        for (i in 0 until 8) {
            padded[padded.size - 8 + i] = ((bitLen ushr ((7 - i) * 8)) and 0xFFL).toByte()
        }

        val w = IntArray(64)
        var offset = 0
        while (offset < padded.size) {
            for (i in 0 until 16) {
                val j = offset + i * 4
                w[i] = ((padded[j].toInt() and 0xFF) shl 24) or
                    ((padded[j + 1].toInt() and 0xFF) shl 16) or
                    ((padded[j + 2].toInt() and 0xFF) shl 8) or
                    (padded[j + 3].toInt() and 0xFF)
            }
            for (i in 16 until 64) {
                val s0 = w[i - 15].rotateRight(7) xor w[i - 15].rotateRight(18) xor (w[i - 15] ushr 3)
                val s1 = w[i - 2].rotateRight(17) xor w[i - 2].rotateRight(19) xor (w[i - 2] ushr 10)
                w[i] = w[i - 16] + s0 + w[i - 7] + s1
            }
            var a = h0; var b = h1; var c = h2; var d = h3
            var e = h4; var f = h5; var g = h6; var h = h7
            for (i in 0 until 64) {
                val s1 = e.rotateRight(6) xor e.rotateRight(11) xor e.rotateRight(25)
                val ch = (e and f) xor (e.inv() and g)
                val temp1 = h + s1 + ch + k[i] + w[i]
                val s0 = a.rotateRight(2) xor a.rotateRight(13) xor a.rotateRight(22)
                val maj = (a and b) xor (a and c) xor (b and c)
                val temp2 = s0 + maj
                h = g; g = f; f = e; e = d + temp1
                d = c; c = b; b = a; a = temp1 + temp2
            }
            h0 += a; h1 += b; h2 += c; h3 += d
            h4 += e; h5 += f; h6 += g; h7 += h
            offset += 64
        }

        val hex = "0123456789abcdef"
        val out = StringBuilder(64)
        for (word in intArrayOf(h0, h1, h2, h3, h4, h5, h6, h7)) {
            for (shift in 28 downTo 0 step 4) {
                out.append(hex[(word ushr shift) and 0xF])
            }
        }
        return out.toString()
    }
}
