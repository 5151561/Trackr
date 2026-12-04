package com.trackr.core.network.provider.rule

import com.trackr.core.domain.math.CoordTransform
import com.trackr.core.domain.math.RouteProjectionMath
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.BusLineSummary
import com.trackr.core.model.BusStop
import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.LineOperatingState
import com.trackr.core.model.LineTimetable
import com.trackr.core.model.LiveBus
import com.trackr.core.model.NearbyStop
import com.trackr.core.model.NearbyStopLineStatus
import com.trackr.core.model.ProvinceCityCatalog
import com.trackr.core.model.StandardCityCatalog
import com.trackr.core.model.TimetableSegment
import com.trackr.core.model.TransitCity
import com.trackr.core.model.TransitSearchResult
import com.trackr.core.network.provider.ITransitProvider
import com.trackr.core.network.provider.custom.CustomTransitProvider
import com.trackr.core.network.provider.custom.DataSourceNotConfiguredException
import com.trackr.core.network.provider.custom.ProtocolCity
import com.trackr.core.network.provider.model.LineDetailRequest
import com.trackr.core.network.provider.model.StopDetailRequest
import com.trackr.core.network.remote.common.BaseTransitApiClient
import com.trackr.core.network.remote.common.NetworkErrors
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.setBody
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.Url
import io.ktor.http.content.TextContent
import io.ktor.http.contentLength
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.concurrent.Volatile

/**
 * 本地声明式 JSON 规则数据源解释器。
 *
 * 直接运行在 `:core:network` 的 `commonMain` 中，Android / iOS 共用。
 * 所有网络调用都会经过：
 * 1. 导入期静态审计 + 运行时 HTTPS 白名单复核（[RuleValidator.assertRuntimeUrlAllowed]）；
 * 2. 独立禁重定向 `HttpClient`（收到 3xx 立即中止）；
 * 3. 单次响应体流式 2 MB 上限截断 + 列表元素数量上限。
 */
class RuleBasedTransitProvider(
    httpClient: HttpClient,
    private val configProvider: () -> CustomSourceConfig
) : BaseTransitApiClient(httpClient), ITransitProvider {

    override val sourceType: DataSourceType = DataSourceType.CUSTOM

    override val cacheKey: String
        get() = configProvider().let { cfg ->
            if (cfg.mode == CustomSourceMode.LOCAL_RULE) cfg.ruleDigest.ifBlank { cfg.ruleName } else ""
        }

    /** 上次解析的规则原文和结果；多个请求并发读写，用 @Volatile 保证看到的是完整发布的那一份 */
    @Volatile
    private var cachedRule: Pair<String, RuleInspection>? = null

    private fun currentInspectionOrNull(): RuleInspection? {
        val cfg = configProvider()
        if (cfg.mode != CustomSourceMode.LOCAL_RULE || !cfg.isConfigured) return null
        val cached = cachedRule
        if (cached != null && cached.first == cfg.ruleJson) return cached.second
        val parsed = (RuleValidator.inspect(cfg.ruleJson) as? RuleValidationResult.Valid)?.inspection ?: return null
        cachedRule = cfg.ruleJson to parsed
        return parsed
    }

    private fun requireRule(): Pair<CustomSourceConfig, RuleInspection> {
        val cfg = configProvider()
        if (cfg.mode != CustomSourceMode.LOCAL_RULE || !cfg.isConfigured) {
            throw DataSourceNotConfiguredException()
        }
        val inspection = currentInspectionOrNull()
            ?: throw IOException("本地规则 JSON 校验未通过，请重新检查并导入")
        if (cfg.ruleDigest.isNotBlank() && cfg.ruleDigest != inspection.digest) {
            throw IOException("安全拦截：规则内容与已确认摘要不一致，请重新导入确认")
        }
        val unapproved = inspection.hosts.map { it.host }.filterNot { it in cfg.approvedHosts }
        if (unapproved.isNotEmpty()) {
            throw IOException("安全拦截：规则包含未经确认的域名（${unapproved.joinToString()}），请重新导入确认")
        }
        return cfg to inspection
    }

    override fun supportsLine(lineId: String): Boolean = true
    override fun supportsStop(request: StopDetailRequest): Boolean = true
    override fun supportsLocationRadar(): Boolean = currentInspectionOrNull()?.capabilities?.nearby == true
    override fun stopDetailIncludesBuses(): Boolean =
        currentInspectionOrNull()?.capabilities?.stopDetailIncludesBuses == true

    override suspend fun listAllLines(city: TransitCity): List<BusLineSummary>? {
        val (cfg, inspection) = runCatching { requireRule() }.getOrNull() ?: return null
        val endpoint = inspection.document.endpoints.lines ?: return null
        if (!inspection.capabilities.listAllLines) return null
        val vars = baseVars(cfg, inspection.document, city)
        val root = executeRuleRequest(cfg, inspection.document, endpoint.request, vars)
        return mapLinesList(root, endpoint.lines)
    }

    override suspend fun getSupportedCities(): List<TransitCity> {
        val (cfg, inspection) = runCatching { requireRule() }.getOrNull() ?: return emptyList()
        val endpoint = inspection.document.endpoints.cities
        if (endpoint.static.isNotEmpty()) {
            return endpoint.static.mapNotNull(::parseStaticCityElement)
        }
        val req = endpoint.request ?: return emptyList()
        val vars = baseVars(cfg, inspection.document, city = null)
        val root = executeRuleRequest(cfg, inspection.document, req, vars)
        val items = RuleJsonPath.selectAll(root, endpoint.itemsPath, RuleValidator.MAX_ITEMS)
        return items.mapNotNull { item ->
            val adcode = RuleFieldMapper.readStringOrNull(item, endpoint.adcode)
            val std = StandardCityCatalog.findByAdcode(adcode)
            val cityName = RuleFieldMapper.readString(item, endpoint.cityName, "").trim()
                .ifBlank { std?.name.orEmpty() }
            if (cityName.isBlank()) return@mapNotNull null
            val cityId = RuleFieldMapper.readString(item, endpoint.cityId, "").trim()
                .ifBlank { if (std != null) adcode.orEmpty() else "" }
            val raw = TransitCity(
                cityId = cityId,
                cityName = cityName,
                pinyin = RuleFieldMapper.readString(item, endpoint.pinyin, ""),
                supportSubway = RuleFieldMapper.readBoolean(item, endpoint.supportSubway, false),
                isHot = RuleFieldMapper.readBoolean(item, endpoint.isHot, false),
                mygolbsCityCode = adcode,
                province = RuleFieldMapper.readString(item, endpoint.province, ""),
                parentCity = RuleFieldMapper.readStringOrNull(item, endpoint.parentCity)
            )
            normalizeCity(raw)
        }
    }

    override suspend fun resolveCityByLocation(wgsLat: Double, wgsLng: Double): String? =
        geocode(wgsLat, wgsLng)?.first

    override suspend fun resolveDistrictByLocation(wgsLat: Double, wgsLng: Double): String? =
        geocode(wgsLat, wgsLng)?.second

    private suspend fun geocode(wgsLat: Double, wgsLng: Double): Pair<String?, String?>? {
        val (cfg, inspection) = runCatching { requireRule() }.getOrNull() ?: return null
        if (!inspection.capabilities.geocode) return null
        val endpoint = inspection.document.endpoints.geocode ?: return null
        val (reqLat, reqLng) = toRequestCoords(wgsLat, wgsLng, inspection.document.coordSystem.request)
        val vars = baseVars(cfg, inspection.document, city = null) + mapOf(
            "lat" to reqLat.toString(),
            "lng" to reqLng.toString()
        )
        val root = executeRuleRequest(cfg, inspection.document, endpoint.request, vars)
        val city = RuleFieldMapper.readStringOrNull(root, endpoint.city)
        val district = RuleFieldMapper.readStringOrNull(root, endpoint.district)
        return city to district
    }

    override suspend fun search(
        city: TransitCity,
        keyword: String,
        userLat: Double?,
        userLng: Double?
    ): TransitSearchResult {
        val (cfg, inspection) = requireRule()
        val endpoint = inspection.document.endpoints.search
        val vars = baseVars(cfg, inspection.document, city) + buildMap {
            put("keyword", keyword)
            putCoords("userLat", "userLng", userLat, userLng, inspection.document.coordSystem.request)
        }
        val root = executeRuleRequest(cfg, inspection.document, endpoint.request, vars)
        val lines = mapLinesList(root, endpoint.lines)
        val stops = endpoint.stops?.let {
            mapStopsList(root, it, inspection.document.coordSystem.response, userLat, userLng)
        }.orEmpty()
        return TransitSearchResult(keyword = keyword, lines = lines, stops = stops)
    }

    override suspend fun getNearbyStops(
        city: TransitCity,
        wgsLat: Double,
        wgsLng: Double,
        limit: Int
    ): List<NearbyStop> {
        val (cfg, inspection) = requireRule()
        if (!inspection.capabilities.nearby) return emptyList()
        val endpoint = inspection.document.endpoints.nearby ?: return emptyList()
        val (reqLat, reqLng) = toRequestCoords(wgsLat, wgsLng, inspection.document.coordSystem.request)
        val vars = baseVars(cfg, inspection.document, city) + mapOf(
            "lat" to reqLat.toString(),
            "lng" to reqLng.toString(),
            "limit" to limit.toString()
        )
        val root = executeRuleRequest(cfg, inspection.document, endpoint.request, vars)
        return mapStopsList(root, endpoint.stops, inspection.document.coordSystem.response, wgsLat, wgsLng)
            .take(limit.coerceAtLeast(1))
    }

    override suspend fun getStopDetail(city: TransitCity, request: StopDetailRequest): List<NearbyStop> {
        val (cfg, inspection) = requireRule()
        val endpoint = inspection.document.endpoints.stop
        val vars = baseVars(cfg, inspection.document, city) + buildMap {
            put("stopId", request.stopId)
            put("stopName", request.stopName)
            put("physicalStId", request.physicalStId)
            put("namesakeStId", request.namesakeStId)
            putCoords("stationLat", "stationLng", request.stationLat, request.stationLng, inspection.document.coordSystem.request)
            putCoords("userLat", "userLng", request.userLat, request.userLng, inspection.document.coordSystem.request)
        }
        val root = executeRuleRequest(cfg, inspection.document, endpoint.request, vars)
        return mapStopsList(root, endpoint.stops, inspection.document.coordSystem.response, request.userLat, request.userLng)
    }

    override suspend fun getLineDetail(city: TransitCity, request: LineDetailRequest): BusLineDetail {
        val (cfg, inspection) = requireRule()
        val doc = inspection.document
        val endpoint = doc.endpoints.line
        val vars = baseVars(cfg, doc, city) + buildMap {
            put("lineId", request.lineId)
            put("targetOrder", request.targetOrder?.toString())
            put("stationId", request.stationId)
            put("lineNameHint", request.lineNameHint)
            put("directionHint", request.directionHint.toString())
            putCoords("userLat", "userLng", request.wgsLat, request.wgsLng, doc.coordSystem.request)
        }
        val root = executeRuleRequest(cfg, doc, endpoint.request, vars)

        val stops = mapBusStops(root, endpoint.stops, doc.coordSystem.response)
        val lineDir = mapDirection(
            element = root,
            mapping = endpoint.line,
            fallbackLineId = request.lineId,
            fallbackName = request.lineNameHint,
            fallbackDirection = request.directionHint,
            fallbackStart = stops.firstOrNull()?.name.orEmpty(),
            fallbackEnd = stops.lastOrNull()?.name.orEmpty()
        )
        val reverseDir = endpoint.reverseDirection?.let { revMap ->
            val mapped = mapDirection(
                element = root,
                mapping = revMap,
                fallbackLineId = "",
                fallbackName = lineDir.name,
                fallbackDirection = if (lineDir.direction == 0) 1 else 0
            )
            mapped.takeIf { it.lineId.isNotBlank() }
        }

        val buses = when {
            endpoint.busesRequest != null -> {
                val extracted = HashMap<String, String?>(endpoint.extractVars.size)
                for ((key, path) in endpoint.extractVars) {
                    val v = RuleJsonPath.selectFirst(root, path)
                    extracted["detail.$key"] = (v as? JsonPrimitive)?.content ?: v?.toString()
                }
                val busesRoot = executeRuleRequest(cfg, doc, endpoint.busesRequest.request, vars + extracted)
                mapLiveBuses(
                    root = busesRoot,
                    mapping = endpoint.busesRequest.buses,
                    stops = stops,
                    orderResolve = endpoint.busesRequest.orderResolve,
                    responseCoordSystem = doc.coordSystem.response
                )
            }
            endpoint.buses != null -> {
                mapLiveBuses(
                    root = root,
                    mapping = endpoint.buses,
                    stops = stops,
                    orderResolve = endpoint.busesOrderResolve,
                    responseCoordSystem = doc.coordSystem.response
                )
            }
            else -> emptyList()
        }

        val stateRaw = RuleFieldMapper.readString(root, endpoint.operatingState, "RUNNING").trim().uppercase()
        val operatingState = LineOperatingState.entries.firstOrNull { it.name == stateRaw }
            ?: LineOperatingState.RUNNING
        val targetOrder = RuleFieldMapper.readInt(root, endpoint.targetOrder, request.targetOrder ?: 0)

        return BusLineDetail(
            line = lineDir,
            reverseDirection = reverseDir,
            stops = stops,
            buses = buses,
            operatingState = operatingState,
            statusDescription = RuleFieldMapper.readString(root, endpoint.statusDescription, ""),
            nextDepartureFromStart = RuleFieldMapper.readStringOrNull(root, endpoint.nextDepartureFromStart),
            targetOrder = targetOrder
        )
    }

    override suspend fun getTimetable(
        city: TransitCity,
        line: BusLineDirection,
        atTimeHHMM: String?
    ): LineTimetable {
        val (cfg, inspection) = requireRule()
        if (!inspection.capabilities.timetable) {
            return LineTimetable(lineId = line.lineId, lineName = line.name, depDesc = "当前数据源未提供时刻表")
        }
        val endpoint = inspection.document.endpoints.timetable
            ?: return LineTimetable(lineId = line.lineId, lineName = line.name, depDesc = "当前数据源未提供时刻表")
        val vars = baseVars(cfg, inspection.document, city) + mapOf(
            "line.lineId" to line.lineId,
            "line.name" to line.name,
            "line.lineNo" to line.lineNo,
            "line.direction" to line.direction.toString(),
            "at" to atTimeHHMM
        )
        val root = executeRuleRequest(cfg, inspection.document, endpoint.request, vars)
        val today = endpoint.todayDeparturesPath?.let { extractStringList(root, it) }.orEmpty()
        val yesterday = endpoint.yesterdayDeparturesPath?.let { extractStringList(root, it) }.orEmpty()
        val segments = endpoint.segments?.let { segMap ->
            RuleJsonPath.selectAll(root, segMap.itemsPath, RuleValidator.MAX_ITEMS).map { el ->
                TimetableSegment(
                    fromTime = RuleFieldMapper.readString(el, segMap.fromTime, ""),
                    toTime = RuleFieldMapper.readString(el, segMap.toTime, ""),
                    intervalMinutes = RuleFieldMapper.readInt(el, segMap.intervalMinutes, -1),
                    intervalTips = RuleFieldMapper.readString(el, segMap.intervalTips, ""),
                    departures = segMap.departuresPath?.let { extractStringList(el, it) }.orEmpty()
                )
            }
        }.orEmpty()
        return LineTimetable(
            lineId = line.lineId,
            lineName = line.name,
            nextDeparture = RuleFieldMapper.readStringOrNull(root, endpoint.nextDeparture),
            nextDepartureSource = RuleFieldMapper.readStringOrNull(root, endpoint.nextDepartureSource),
            todayDepartures = today,
            yesterdayDepartures = yesterday,
            segments = segments,
            depDesc = RuleFieldMapper.readString(root, endpoint.depDesc, "")
        )
    }

    // ---- 映射实现 ----

    private fun mapLinesList(root: JsonElement, mapping: LinesListMapping): List<BusLineSummary> {
        val items = RuleJsonPath.selectAll(root, mapping.itemsPath, RuleValidator.MAX_ITEMS)
        if (mapping.mode.equals("grouped", ignoreCase = true)) {
            val dirPath = mapping.directionsPath ?: return emptyList()
            return items.mapNotNull { item ->
                val name = RuleFieldMapper.readString(item, mapping.name, "").trim()
                val lineNo = RuleFieldMapper.readString(item, mapping.lineNo, name).trim()
                val isSubway = RuleFieldMapper.readBoolean(item, mapping.isSubway, false)
                val dirs = RuleJsonPath.selectAll(item, dirPath, RuleValidator.MAX_ITEMS).mapNotNull { dirEl ->
                    val dir = BusLineDirection(
                        lineId = RuleFieldMapper.readString(dirEl, mapping.lineId, "").trim(),
                        name = RuleFieldMapper.readString(dirEl, mapping.name, name).trim().ifBlank { name },
                        lineNo = RuleFieldMapper.readString(dirEl, mapping.lineNo, lineNo).trim(),
                        direction = RuleFieldMapper.readInt(dirEl, mapping.direction, 0),
                        startStop = RuleFieldMapper.readString(dirEl, mapping.startStop, ""),
                        endStop = RuleFieldMapper.readString(dirEl, mapping.endStop, ""),
                        firstTime = RuleFieldMapper.readString(dirEl, mapping.firstTime, ""),
                        lastTime = RuleFieldMapper.readString(dirEl, mapping.lastTime, ""),
                        price = RuleFieldMapper.readString(dirEl, mapping.price, ""),
                        source = DataSourceType.CUSTOM
                    )
                    dir.takeIf { it.lineId.isNotBlank() && it.name.isNotBlank() }
                }
                if (dirs.isEmpty()) return@mapNotNull null
                BusLineSummary(
                    name = name.ifBlank { dirs.first().name },
                    lineNo = lineNo.ifBlank { dirs.first().lineNo },
                    isSubway = isSubway,
                    directions = dirs,
                    source = DataSourceType.CUSTOM
                )
            }
        }

        // flat 模式：每项代表一个方向，按线路名聚合成 BusLineSummary
        val grouped = LinkedHashMap<String, MutableList<Pair<Boolean, BusLineDirection>>>()
        for (item in items) {
            val lineId = RuleFieldMapper.readString(item, mapping.lineId, "").trim()
            val name = RuleFieldMapper.readString(item, mapping.name, "").trim()
            if (lineId.isBlank() || name.isBlank()) continue
            val isSubway = RuleFieldMapper.readBoolean(item, mapping.isSubway, false)
            val dir = BusLineDirection(
                lineId = lineId,
                name = name,
                lineNo = RuleFieldMapper.readString(item, mapping.lineNo, "").trim(),
                direction = RuleFieldMapper.readInt(item, mapping.direction, 0),
                startStop = RuleFieldMapper.readString(item, mapping.startStop, ""),
                endStop = RuleFieldMapper.readString(item, mapping.endStop, ""),
                firstTime = RuleFieldMapper.readString(item, mapping.firstTime, ""),
                lastTime = RuleFieldMapper.readString(item, mapping.lastTime, ""),
                price = RuleFieldMapper.readString(item, mapping.price, ""),
                source = DataSourceType.CUSTOM
            )
            grouped.getOrPut(name) { ArrayList() }.add(isSubway to dir)
        }
        return grouped.map { (name, list) ->
            val dirs = list.map { it.second }.distinctBy { it.lineId }
            val lineNo = dirs.firstOrNull { it.lineNo.isNotBlank() }?.lineNo.orEmpty()
            BusLineSummary(
                name = name,
                lineNo = lineNo,
                isSubway = list.all { it.first },
                directions = dirs,
                source = DataSourceType.CUSTOM
            )
        }
    }

    private fun mapBusStops(
        root: JsonElement,
        mapping: BusStopMapping,
        responseCoordSystem: CoordSystemType
    ): List<BusStop> {
        val items = RuleJsonPath.selectAll(root, mapping.itemsPath, RuleValidator.MAX_ITEMS)
        return items.mapIndexedNotNull { idx, item ->
            val name = RuleFieldMapper.readString(item, mapping.name, "").trim()
            if (name.isBlank()) return@mapIndexedNotNull null
            val order = RuleFieldMapper.readInt(item, mapping.order, idx + 1).coerceAtLeast(1)
            val stopId = RuleFieldMapper.readString(item, mapping.stopId, "$order").trim()
            val rawLat = RuleFieldMapper.readDouble(item, mapping.lat, 0.0)
            val rawLng = RuleFieldMapper.readDouble(item, mapping.lng, 0.0)
            val (wgsLat, wgsLng) = fromResponseCoords(rawLat, rawLng, responseCoordSystem)
            BusStop(
                stopId = stopId,
                name = name,
                order = order,
                wgsLat = wgsLat,
                wgsLng = wgsLng,
                physicalStId = RuleFieldMapper.readStringOrNull(item, mapping.physicalStId),
                namesakeStId = RuleFieldMapper.readStringOrNull(item, mapping.namesakeStId),
                statusNote = RuleFieldMapper.readStringOrNull(item, mapping.statusNote)
            )
        }
    }

    private fun mapLiveBuses(
        root: JsonElement,
        mapping: LiveBusMapping,
        stops: List<BusStop>,
        orderResolve: String,
        responseCoordSystem: CoordSystemType
    ): List<LiveBus> {
        val items = RuleJsonPath.selectAll(root, mapping.itemsPath, RuleValidator.MAX_ITEMS)
        val stopOrderById = stops.associate { it.stopId to it.order }
        val stopByOrder = stops.associateBy { it.order }
        val resolveMode = orderResolve.trim().lowercase()

        return items.mapIndexedNotNull { idx, item ->
            val rawLat = RuleFieldMapper.readDouble(item, mapping.lat, 0.0)
            val rawLng = RuleFieldMapper.readDouble(item, mapping.lng, 0.0)
            val (wgsLat, wgsLng) = fromResponseCoords(rawLat, rawLng, responseCoordSystem)
            val isArrived = RuleFieldMapper.readBoolean(item, mapping.isArrived, false)

            var projectedProgress: Float? = null
            val order = when (resolveMode) {
                "bystopid" -> {
                    val stopId = RuleFieldMapper.readStringOrNull(item, mapping.currentStopId)
                    stopId?.let { stopOrderById[it] }
                        ?: RuleFieldMapper.readInt(item, mapping.order, 0)
                }
                "bycoord" -> {
                    val proj = projectBusToStops(wgsLat, wgsLng, stops)
                    if (proj != null) {
                        projectedProgress = proj.second
                        proj.first
                    } else {
                        RuleFieldMapper.readInt(item, mapping.order, 0)
                    }
                }
                else -> RuleFieldMapper.readInt(item, mapping.order, 0)
            }
            if (order <= 0) return@mapIndexedNotNull null

            val plate = sanitizeBusPlate(RuleFieldMapper.readString(item, mapping.plateOrFleetNo, ""))
            val busId = RuleFieldMapper.readString(item, mapping.busId, "").trim()
                .ifBlank { plate.ifBlank { "bus-$order-$idx" } }

            val explicitProgress = RuleFieldMapper.readDoubleOrNull(item, mapping.segmentProgress)?.toFloat()
            val segmentProgress = when {
                isArrived -> 1.0f
                explicitProgress != null -> explicitProgress.coerceIn(0f, 1f)
                projectedProgress != null -> projectedProgress.coerceIn(0f, 1f)
                wgsLat != 0.0 && wgsLng != 0.0 -> RouteProjectionMath.computeSegmentProgress(
                    busLat = wgsLat,
                    busLng = wgsLng,
                    isArrived = false,
                    prevStop = stopByOrder[order - 1],
                    targetStop = stopByOrder[order]
                )
                else -> 1.0f
            }

            LiveBus(
                busId = busId,
                plateOrFleetNo = plate,
                order = order,
                segmentProgress = segmentProgress,
                isArrived = isArrived,
                wgsLat = wgsLat,
                wgsLng = wgsLng,
                capacityLevel = RuleFieldMapper.readInt(item, mapping.capacityLevel, 0),
                distanceToTargetMeters = RuleFieldMapper.readIntOrNull(item, mapping.distanceToTargetMeters),
                etaSeconds = RuleFieldMapper.readInt(item, mapping.etaSeconds, -1),
                expectedArrivalTimeText = RuleFieldMapper.readStringOrNull(item, mapping.expectedArrivalTimeText),
                nextStopName = RuleFieldMapper.readStringOrNull(item, mapping.nextStopName)
            )
        }
    }

    private fun mapStopsList(
        root: JsonElement,
        mapping: StopsListMapping,
        responseCoordSystem: CoordSystemType,
        userLat: Double?,
        userLng: Double?
    ): List<NearbyStop> {
        val items = RuleJsonPath.selectAll(root, mapping.itemsPath, RuleValidator.MAX_ITEMS)
        return items.mapNotNull { item ->
            val name = RuleFieldMapper.readString(item, mapping.name, "").trim()
            if (name.isBlank()) return@mapNotNull null
            val stopId = RuleFieldMapper.readString(item, mapping.stopId, name).trim()
            val rawLat = RuleFieldMapper.readDouble(item, mapping.lat, 0.0)
            val rawLng = RuleFieldMapper.readDouble(item, mapping.lng, 0.0)
            val (wgsLat, wgsLng) = fromResponseCoords(rawLat, rawLng, responseCoordSystem)
            val serverDist = RuleFieldMapper.readIntOrNull(item, mapping.distanceMeters)
            val dist = resolveDistance(serverDist, userLat, userLng, wgsLat, wgsLng)
            val isSubway = RuleFieldMapper.readBoolean(item, mapping.isSubway, false) || isSubwayStationName(name)

            val lines = mapping.lines?.let { lm ->
                RuleJsonPath.selectAll(item, lm.itemsPath, RuleValidator.MAX_ITEMS).mapNotNull { lineEl ->
                    val dir = mapDirection(lineEl, lm.line)
                    if (dir.lineId.isBlank() || dir.name.isBlank()) return@mapNotNull null
                    val approaching = lm.approachingBuses?.let { busMap ->
                        mapLiveBuses(lineEl, busMap, emptyList(), "direct", responseCoordSystem)
                    }.orEmpty()
                    NearbyStopLineStatus(
                        line = dir,
                        targetOrder = RuleFieldMapper.readInt(lineEl, lm.targetOrder, 0),
                        targetStopId = RuleFieldMapper.readString(lineEl, lm.targetStopId, stopId),
                        targetStopName = RuleFieldMapper.readString(lineEl, lm.targetStopName, name),
                        statusText = RuleFieldMapper.readString(lineEl, lm.statusText, ""),
                        preArrivalTime = RuleFieldMapper.readStringOrNull(lineEl, lm.preArrivalTime),
                        approachingBuses = approaching
                    )
                }
            }.orEmpty()

            NearbyStop(
                stopId = stopId,
                name = name,
                distanceMeters = dist,
                wgsLat = wgsLat,
                wgsLng = wgsLng,
                physicalStId = RuleFieldMapper.readStringOrNull(item, mapping.physicalStId),
                namesakeStId = RuleFieldMapper.readStringOrNull(item, mapping.namesakeStId),
                isSubway = isSubway,
                lines = lines,
                source = DataSourceType.CUSTOM
            )
        }
    }

    private fun mapDirection(
        element: JsonElement,
        mapping: DirectionMapping?,
        fallbackLineId: String = "",
        fallbackName: String = "",
        fallbackDirection: Int = 0,
        fallbackStart: String = "",
        fallbackEnd: String = ""
    ): BusLineDirection {
        val lineId = RuleFieldMapper.readString(element, mapping?.lineId, fallbackLineId).trim()
        val name = RuleFieldMapper.readString(element, mapping?.name, fallbackName).trim()
        return BusLineDirection(
            lineId = lineId,
            name = name,
            lineNo = RuleFieldMapper.readString(element, mapping?.lineNo, "").trim(),
            direction = RuleFieldMapper.readInt(element, mapping?.direction, fallbackDirection),
            startStop = RuleFieldMapper.readString(element, mapping?.startStop, fallbackStart),
            endStop = RuleFieldMapper.readString(element, mapping?.endStop, fallbackEnd),
            firstTime = RuleFieldMapper.readString(element, mapping?.firstTime, ""),
            lastTime = RuleFieldMapper.readString(element, mapping?.lastTime, ""),
            price = RuleFieldMapper.readString(element, mapping?.price, ""),
            source = DataSourceType.CUSTOM
        )
    }

    private fun parseStaticCityElement(element: JsonElement): TransitCity? = when (element) {
        is JsonPrimitive -> {
            if (!element.isString) return null
            val code = element.content.trim()
            StandardCityCatalog.findByAdcode(code)?.toTransitCity(cityId = code)
        }
        is JsonObject -> {
            val wire = runCatching { CustomTransitProvider.protocolJson.decodeFromJsonElement<ProtocolCity>(element) }
                .getOrNull() ?: return null
            val std = StandardCityCatalog.findByAdcode(wire.adcode)
            val cityName = wire.cityName.trim().ifBlank { std?.name.orEmpty() }
            if (cityName.isBlank()) return null
            val cityId = wire.cityId.trim().ifBlank { if (std != null) wire.adcode?.trim().orEmpty() else "" }
            normalizeCity(wire.copy(cityId = cityId, cityName = cityName).toDomain())
        }
        else -> null
    }

    private fun normalizeCity(city: TransitCity): TransitCity {
        val normalized = StandardCityCatalog.normalize(city)
        return if (normalized.province.isBlank() || normalized.province == "其他") {
            normalized.copy(
                province = ProvinceCityCatalog.inferProvince(normalized.cityName, normalized.mygolbsCityCode)
            )
        } else {
            normalized
        }
    }

    private fun extractStringList(root: JsonElement, path: String): List<String> =
        RuleJsonPath.selectAll(root, path, RuleValidator.MAX_ITEMS)
            .mapNotNull { (it as? JsonPrimitive)?.content?.trim()?.takeIf(String::isNotEmpty) }

    // ---- HTTP 安全沙箱执行 ----

    private suspend fun executeRuleRequest(
        cfg: CustomSourceConfig,
        doc: RuleDocument,
        request: RuleRequest,
        vars: Map<String, String?>
    ): JsonElement {
        val renderedUrl = RuleTemplate.render(request.url, vars).trim()
        val parsedUrl = try {
            Url(renderedUrl)
        } catch (e: Exception) {
            throw IOException("规则生成的请求地址非法：${e.message}", e)
        }
        // 运行时二次复核：强制 HTTPS、禁私网、必须在已确认域名白名单内
        RuleValidator.assertRuntimeUrlAllowed(parsedUrl, cfg.approvedHosts)
        val safeTarget = safeUrl(parsedUrl)

        val effectiveTimeout = doc.timeoutMs.coerceIn(RuleDocument.MIN_TIMEOUT_MS, RuleDocument.MAX_TIMEOUT_MS)
        val method = when (request.method.trim().uppercase()) {
            "POST" -> HttpMethod.Post
            else -> HttpMethod.Get
        }
        val renderedBody = request.body?.let { RuleTemplate.render(it, vars) }
        val builder = HttpRequestBuilder().apply {
            url(parsedUrl)
            this.method = method
            timeout { requestTimeoutMillis = effectiveTimeout }
            for ((k, v) in doc.defaultHeaders) {
                val rendered = RuleTemplate.render(v, vars)
                if (rendered.isNotEmpty()) header(k, rendered)
            }
            for ((k, v) in request.headers) {
                val rendered = RuleTemplate.render(v, vars)
                if (rendered.isNotEmpty()) header(k, rendered)
            }
            if (renderedBody != null && method == HttpMethod.Post) {
                val ct = runCatching { ContentType.parse(request.contentType) }
                    .getOrDefault(ContentType.Application.Json)
                setBody(TextContent(renderedBody, ct))
            }
        }

        val bodyText = try {
            httpClient.prepareRequest(builder).execute { response ->
                val code = response.status.value
                if (code in 300..399) {
                    throw IOException("安全拦截：本地规则数据源不允许重定向（HTTP $code，$safeTarget）")
                }
                if (code !in 200..299) {
                    throw IOException("规则数据源返回 HTTP $code（$safeTarget）")
                }
                val declaredLen = response.contentLength()
                if (declaredLen != null && declaredLen > RuleValidator.MAX_RESPONSE_BYTES) {
                    throw IOException(
                        "规则数据源响应体超过 ${RuleValidator.MAX_RESPONSE_BYTES / (1024 * 1024)} MB 上限（$safeTarget）"
                    )
                }
                readBoundedUtf8(response.bodyAsChannel(), RuleValidator.MAX_RESPONSE_BYTES, safeTarget)
            }
        } catch (ce: CancellationException) {
            currentCoroutineContext().ensureActive()
            throw IOException("规则数据源请求被取消（$safeTarget）")
        } catch (ioe: IOException) {
            throw ioe
        } catch (e: Exception) {
            throw NetworkErrors.sanitize(e, safeTarget)
        }

        if (bodyText.isBlank()) {
            throw IOException("规则数据源返回了空响应（$safeTarget）")
        }
        val root = try {
            RuleValidator.ruleJson.parseToJsonElement(bodyText)
        } catch (e: Exception) {
            throw IOException("规则数据源响应不是合法 JSON（$safeTarget）：${e.message}", e)
        }

        request.successCheck?.let { check ->
            val actual = (RuleJsonPath.selectFirst(root, check.path) as? JsonPrimitive)?.content
            if (actual != check.equals) {
                val msg = check.messagePath
                    ?.let { (RuleJsonPath.selectFirst(root, it) as? JsonPrimitive)?.content }
                    ?.takeIf { it.isNotBlank() }
                    ?: "业务状态码=${actual ?: "空"}"
                throw IOException("规则数据源返回业务错误：$msg（$safeTarget）")
            }
        }
        return root
    }

    private suspend fun readBoundedUtf8(
        channel: ByteReadChannel,
        maxBytes: Int,
        safeTarget: String
    ): String {
        val out = ByteArray(min(maxBytes, 16 * 1024))
        var buf = out
        var total = 0
        val chunk = ByteArray(8 * 1024)
        while (!channel.isClosedForRead) {
            val n = channel.readAvailable(chunk, 0, chunk.size)
            if (n < 0) break
            if (n == 0) {
                // 暂时没数据：挂起等下一段，不能直接 continue，否则会空转吃满 CPU；通道已关则结束
                if (!channel.awaitContent()) break
                continue
            }
            if (total + n > maxBytes) {
                channel.cancel(null)
                throw IOException(
                    "规则数据源响应体超过 ${maxBytes / (1024 * 1024)} MB 上限（$safeTarget）"
                )
            }
            if (total + n > buf.size) {
                val newSize = min(maxBytes, max(buf.size * 2, total + n))
                buf = buf.copyOf(newSize)
            }
            chunk.copyInto(buf, destinationOffset = total, startIndex = 0, endIndex = n)
            total += n
        }
        return buf.decodeToString(startIndex = 0, endIndex = total)
    }

    // ---- 变量与坐标系辅助 ----

    private fun baseVars(
        cfg: CustomSourceConfig,
        doc: RuleDocument,
        city: TransitCity?
    ): Map<String, String?> = buildMap {
        put("baseUrl", doc.baseUrl.trim().trimEnd('/'))
        put("token", cfg.token.trim())
        if (city != null) {
            put("city.cityId", city.cityId)
            put("city.cityName", city.cityName)
            put("city.adcode", city.mygolbsCityCode)
            put("city.province", city.province)
        }
    }

    private fun MutableMap<String, String?>.putCoords(
        latKey: String,
        lngKey: String,
        wgsLat: Double?,
        wgsLng: Double?,
        target: CoordSystemType
    ) {
        if (wgsLat == null || wgsLng == null || (wgsLat == 0.0 && wgsLng == 0.0)) return
        val (lat, lng) = toRequestCoords(wgsLat, wgsLng, target)
        put(latKey, lat.toString())
        put(lngKey, lng.toString())
    }

    private fun toRequestCoords(
        wgsLat: Double,
        wgsLng: Double,
        target: CoordSystemType
    ): Pair<Double, Double> {
        if (wgsLat == 0.0 && wgsLng == 0.0) return 0.0 to 0.0
        return when (target) {
            CoordSystemType.WGS84 -> wgsLat to wgsLng
            CoordSystemType.GCJ02 -> CoordTransform.wgs84ToGcj02(wgsLat, wgsLng)
            CoordSystemType.BD09 -> CoordTransform.wgs84ToBd09(wgsLat, wgsLng)
        }
    }

    private fun fromResponseCoords(
        lat: Double,
        lng: Double,
        source: CoordSystemType
    ): Pair<Double, Double> {
        if (lat == 0.0 && lng == 0.0) return 0.0 to 0.0
        return when (source) {
            CoordSystemType.WGS84 -> lat to lng
            CoordSystemType.GCJ02 -> CoordTransform.gcj02ToWgs84(lat, lng)
            CoordSystemType.BD09 -> CoordTransform.bd09ToWgs84(lat, lng)
        }
    }

    /** 将仅提供坐标的车辆投影到站点折线上，估算 `(targetOrder, segmentProgress)` */
    internal fun projectBusToStops(
        busLat: Double,
        busLng: Double,
        stops: List<BusStop>
    ): Pair<Int, Float>? {
        if (busLat == 0.0 || busLng == 0.0) return null
        val valid = stops.filter { it.wgsLat != 0.0 && it.wgsLng != 0.0 }.sortedBy { it.order }
        if (valid.isEmpty()) return null
        if (valid.size == 1) return valid.first().order to 1.0f

        val k = cos(busLat * PI / 180.0)
        val px = busLng * k
        val py = busLat

        var bestDistSq = Double.POSITIVE_INFINITY
        var bestOrder = valid.first().order
        var bestT = 1.0f

        for (i in 0 until valid.lastIndex) {
            val a = valid[i]
            val b = valid[i + 1]
            val ax = a.wgsLng * k
            val ay = a.wgsLat
            val bx = b.wgsLng * k
            val by = b.wgsLat
            val dx = bx - ax
            val dy = by - ay
            val dd = dx * dx + dy * dy
            val t = if (dd <= 1e-12) 0.0 else (((px - ax) * dx + (py - ay) * dy) / dd).coerceIn(0.0, 1.0)
            val projX = ax + t * dx
            val projY = ay + t * dy
            val distSq = (px - projX) * (px - projX) + (py - projY) * (py - projY)
            if (distSq < bestDistSq) {
                bestDistSq = distSq
                if (i == 0 && t <= 0.01) {
                    bestOrder = a.order
                    bestT = 1.0f
                } else {
                    bestOrder = b.order
                    bestT = t.toFloat()
                }
            }
        }
        return if (sqrt(bestDistSq).isFinite()) bestOrder to bestT else null
    }
}
