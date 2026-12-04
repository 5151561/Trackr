package com.trackr.core.network.provider.rule

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * 本地声明式 JSON 规则数据源 Schema（v1，见 docs/rule-schema-v1.md）。
 *
 * 所有模型均位于 `:core:network` 的 `commonMain`，Android / iOS 共享同一套纯 Kotlin 解释器，
 * 不执行任何脚本代码。
 */
@Serializable
data class RuleDocument(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val name: String = "",
    val description: String = "",
    val baseUrl: String = "",
    val timeoutMs: Long = DEFAULT_TIMEOUT_MS,
    val coordSystem: RuleCoordSystem = RuleCoordSystem(),
    val defaultHeaders: Map<String, String> = emptyMap(),
    val capabilities: RuleCapabilities? = null,
    val endpoints: RuleEndpoints
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
        const val MIN_TIMEOUT_MS = 3_000L
        const val DEFAULT_TIMEOUT_MS = 15_000L
        const val MAX_TIMEOUT_MS = 20_000L
    }
}

@Serializable(with = CoordSystemTypeSerializer::class)
enum class CoordSystemType {
    WGS84,
    GCJ02,
    BD09;

    companion object {
        fun parse(raw: String?): CoordSystemType? {
            val normalized = raw?.trim()?.uppercase()?.replace("-", "")?.replace("_", "") ?: return null
            return when (normalized) {
                "WGS84" -> WGS84
                "GCJ02" -> GCJ02
                "BD09" -> BD09
                else -> null
            }
        }
    }
}

internal object CoordSystemTypeSerializer : KSerializer<CoordSystemType> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("com.trackr.core.network.provider.rule.CoordSystemType", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: CoordSystemType) = encoder.encodeString(value.name)

    override fun deserialize(decoder: Decoder): CoordSystemType {
        val raw = decoder.decodeString()
        return CoordSystemType.parse(raw)
            ?: throw IllegalArgumentException("不支持的坐标系：$raw（仅支持 WGS84 / GCJ02 / BD09）")
    }
}

@Serializable
data class RuleCoordSystem(
    val request: CoordSystemType = CoordSystemType.WGS84,
    val response: CoordSystemType = CoordSystemType.WGS84
)

@Serializable
data class RuleCapabilities(
    val nearby: Boolean? = null,
    val geocode: Boolean? = null,
    val timetable: Boolean? = null,
    val stopDetailIncludesBuses: Boolean? = null,
    val listAllLines: Boolean? = null
)

/** 结合端点配置与可选显式声明算出的有效能力集合 */
data class RuleEffectiveCapabilities(
    val nearby: Boolean,
    val geocode: Boolean,
    val timetable: Boolean,
    val stopDetailIncludesBuses: Boolean,
    val listAllLines: Boolean
)

@Serializable
data class RuleEndpoints(
    val cities: CitiesEndpoint,
    val search: SearchEndpoint,
    val line: LineEndpoint,
    val stop: StopEndpoint,
    val nearby: StopEndpoint? = null,
    val geocode: GeocodeEndpoint? = null,
    val timetable: TimetableEndpoint? = null,
    val lines: LinesEndpoint? = null
)

@Serializable
data class RuleRequest(
    val method: String = "GET",
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val body: String? = null,
    val contentType: String = "application/json",
    val successCheck: SuccessCheck? = null
)

@Serializable
data class SuccessCheck(
    val path: String,
    val equals: String,
    val messagePath: String? = null
)

/**
 * 字段映射规则：JSON 中支持简写字符串 `"$.name"` 或完整对象 `{"path": ["$.a", "$.b"], ...}`。
 */
@Serializable(with = FieldRuleSerializer::class)
data class FieldRule(
    val paths: List<String> = emptyList(),
    val default: JsonPrimitive? = null,
    val scale: Double? = null,
    val offset: Double? = null,
    val split: String? = null,
    val index: Int? = null,
    val equals: String? = null,
    val trueValues: List<String> = emptyList(),
    val valueMap: Map<String, String> = emptyMap(),
    val template: String? = null
)

internal object FieldRuleSerializer : KSerializer<FieldRule> {
    override val descriptor: SerialDescriptor = JsonElement.serializer().descriptor

    override fun deserialize(decoder: Decoder): FieldRule {
        val jsonDecoder = decoder as? JsonDecoder
            ?: throw IllegalStateException("FieldRuleSerializer 仅支持 JSON")
        return when (val element = jsonDecoder.decodeJsonElement()) {
            is JsonPrimitive -> {
                if (!element.isString) throw IllegalArgumentException("字段映射简写必须是 JSONPath 字符串")
                FieldRule(paths = listOf(element.content))
            }
            is JsonObject -> {
                val paths = when (val p = element["path"]) {
                    null, is JsonNull -> emptyList()
                    is JsonPrimitive -> if (p.isString) listOf(p.content) else emptyList()
                    is JsonArray -> p.mapNotNull { (it as? JsonPrimitive)?.takeIf { prim -> prim.isString }?.content }
                    else -> throw IllegalArgumentException("FieldRule.path 必须是字符串或字符串数组")
                }
                val defaultPrim = (element["default"] as? JsonPrimitive)?.takeUnless { it is JsonNull }
                val scale = (element["scale"] as? JsonPrimitive)?.doubleOrNull
                val offset = (element["offset"] as? JsonPrimitive)?.doubleOrNull
                val split = (element["split"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                val index = (element["index"] as? JsonPrimitive)?.intOrNull
                val equals = (element["equals"] as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content
                val trueValues = (element["trueValues"] as? JsonArray)?.mapNotNull {
                    (it as? JsonPrimitive)?.takeUnless { prim -> prim is JsonNull }?.content
                }.orEmpty()
                val valueMap = (element["valueMap"] as? JsonObject)?.mapNotNull { (k, v) ->
                    val prim = (v as? JsonPrimitive)?.takeUnless { it is JsonNull } ?: return@mapNotNull null
                    k to prim.content
                }?.toMap().orEmpty()
                val template = (element["template"] as? JsonPrimitive)?.takeIf { it.isString }?.content
                FieldRule(
                    paths = paths,
                    default = defaultPrim,
                    scale = scale,
                    offset = offset,
                    split = split,
                    index = index,
                    equals = equals,
                    trueValues = trueValues,
                    valueMap = valueMap,
                    template = template
                )
            }
            else -> throw IllegalArgumentException("字段映射必须是字符串或对象")
        }
    }

    override fun serialize(encoder: Encoder, value: FieldRule) {
        val jsonEncoder = encoder as? JsonEncoder
            ?: throw IllegalStateException("FieldRuleSerializer 仅支持 JSON")
        val isSimple = value.paths.size == 1 &&
            value.default == null &&
            value.scale == null &&
            value.offset == null &&
            value.split == null &&
            value.index == null &&
            value.equals == null &&
            value.trueValues.isEmpty() &&
            value.valueMap.isEmpty() &&
            value.template == null
        if (isSimple) {
            jsonEncoder.encodeJsonElement(JsonPrimitive(value.paths.first()))
            return
        }
        val obj = buildJsonObject {
            if (value.paths.size == 1) {
                put("path", value.paths.first())
            } else if (value.paths.size > 1) {
                put("path", JsonArray(value.paths.map(::JsonPrimitive)))
            }
            value.default?.let { put("default", it) }
            value.scale?.let { put("scale", it) }
            value.offset?.let { put("offset", it) }
            value.split?.let { put("split", it) }
            value.index?.let { put("index", it) }
            value.equals?.let { put("equals", it) }
            if (value.trueValues.isNotEmpty()) {
                put("trueValues", JsonArray(value.trueValues.map(::JsonPrimitive)))
            }
            if (value.valueMap.isNotEmpty()) {
                put("valueMap", JsonObject(value.valueMap.mapValues { JsonPrimitive(it.value) }))
            }
            value.template?.let { put("template", it) }
        }
        jsonEncoder.encodeJsonElement(obj)
    }
}

@Serializable
data class CitiesEndpoint(
    val static: List<JsonElement> = emptyList(),
    val request: RuleRequest? = null,
    val itemsPath: String = "$[*]",
    val adcode: FieldRule? = null,
    val cityId: FieldRule? = null,
    val cityName: FieldRule? = null,
    val pinyin: FieldRule? = null,
    val province: FieldRule? = null,
    val parentCity: FieldRule? = null,
    val isHot: FieldRule? = null,
    val supportSubway: FieldRule? = null
)

@Serializable
data class DirectionMapping(
    val lineId: FieldRule? = null,
    val name: FieldRule? = null,
    val lineNo: FieldRule? = null,
    val direction: FieldRule? = null,
    val startStop: FieldRule? = null,
    val endStop: FieldRule? = null,
    val firstTime: FieldRule? = null,
    val lastTime: FieldRule? = null,
    val price: FieldRule? = null
)

@Serializable
data class LinesListMapping(
    /** `"flat"`（每项是一条方向，按线路名聚合）或 `"grouped"`（每项含 `directionsPath` 子数组） */
    val mode: String = "flat",
    val itemsPath: String,
    val directionsPath: String? = null,
    val name: FieldRule? = null,
    val lineNo: FieldRule? = null,
    val isSubway: FieldRule? = null,
    val lineId: FieldRule? = null,
    val direction: FieldRule? = null,
    val startStop: FieldRule? = null,
    val endStop: FieldRule? = null,
    val firstTime: FieldRule? = null,
    val lastTime: FieldRule? = null,
    val price: FieldRule? = null
)

@Serializable
data class SearchEndpoint(
    val request: RuleRequest,
    val lines: LinesListMapping,
    val stops: StopsListMapping? = null
)

@Serializable
data class LinesEndpoint(
    val request: RuleRequest,
    val lines: LinesListMapping
)

@Serializable
data class BusStopMapping(
    val itemsPath: String,
    val stopId: FieldRule? = null,
    val name: FieldRule,
    val order: FieldRule? = null,
    val lat: FieldRule? = null,
    val lng: FieldRule? = null,
    val physicalStId: FieldRule? = null,
    val namesakeStId: FieldRule? = null,
    val statusNote: FieldRule? = null
)

@Serializable
data class LiveBusMapping(
    val itemsPath: String,
    val busId: FieldRule? = null,
    val plateOrFleetNo: FieldRule? = null,
    val order: FieldRule? = null,
    /** 当接口用站点 ID 标识车辆位置时，配合 `orderResolve = "byStopId"` 反查 1-based 站序 */
    val currentStopId: FieldRule? = null,
    val isArrived: FieldRule? = null,
    val segmentProgress: FieldRule? = null,
    val lat: FieldRule? = null,
    val lng: FieldRule? = null,
    val etaSeconds: FieldRule? = null,
    val distanceToTargetMeters: FieldRule? = null,
    val expectedArrivalTimeText: FieldRule? = null,
    val capacityLevel: FieldRule? = null,
    val nextStopName: FieldRule? = null
)

@Serializable
data class LineBusesRequest(
    val request: RuleRequest,
    /** `"direct"`（直接读 order）| `"byStopId"`（按 currentStopId 匹配站表）| `"byCoord"`（按经纬度投影到站表） */
    val orderResolve: String = "direct",
    val buses: LiveBusMapping
)

@Serializable
data class LineEndpoint(
    val request: RuleRequest,
    /** 从主请求响应提取给 `busesRequest` 使用的变量，模板中通过 `{{detail.<key>}}` 引用 */
    val extractVars: Map<String, String> = emptyMap(),
    val line: DirectionMapping? = null,
    val reverseDirection: DirectionMapping? = null,
    val operatingState: FieldRule? = null,
    val statusDescription: FieldRule? = null,
    val nextDepartureFromStart: FieldRule? = null,
    val targetOrder: FieldRule? = null,
    val stops: BusStopMapping,
    val buses: LiveBusMapping? = null,
    val busesOrderResolve: String = "direct",
    val busesRequest: LineBusesRequest? = null
)

@Serializable
data class StopLineMapping(
    val itemsPath: String,
    val line: DirectionMapping,
    val targetOrder: FieldRule? = null,
    val targetStopId: FieldRule? = null,
    val targetStopName: FieldRule? = null,
    val statusText: FieldRule? = null,
    val preArrivalTime: FieldRule? = null,
    val approachingBuses: LiveBusMapping? = null
)

@Serializable
data class StopsListMapping(
    val itemsPath: String,
    val stopId: FieldRule? = null,
    val name: FieldRule,
    val distanceMeters: FieldRule? = null,
    val lat: FieldRule? = null,
    val lng: FieldRule? = null,
    val physicalStId: FieldRule? = null,
    val namesakeStId: FieldRule? = null,
    val isSubway: FieldRule? = null,
    val lines: StopLineMapping? = null
)

@Serializable
data class StopEndpoint(
    val request: RuleRequest,
    val stops: StopsListMapping
)

@Serializable
data class GeocodeEndpoint(
    val request: RuleRequest,
    val city: FieldRule? = null,
    val district: FieldRule? = null
)

@Serializable
data class TimetableSegmentMapping(
    val itemsPath: String,
    val fromTime: FieldRule? = null,
    val toTime: FieldRule? = null,
    val intervalMinutes: FieldRule? = null,
    val intervalTips: FieldRule? = null,
    val departuresPath: String? = null
)

@Serializable
data class TimetableEndpoint(
    val request: RuleRequest,
    val nextDeparture: FieldRule? = null,
    val nextDepartureSource: FieldRule? = null,
    val todayDeparturesPath: String? = null,
    val yesterdayDeparturesPath: String? = null,
    val depDesc: FieldRule? = null,
    val segments: TimetableSegmentMapping? = null
)
