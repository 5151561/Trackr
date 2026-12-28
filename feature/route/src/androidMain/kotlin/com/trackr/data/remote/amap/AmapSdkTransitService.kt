package com.trackr.data.remote.amap

import android.content.Context
import com.amap.api.services.core.AMapException
import com.amap.api.services.core.LatLonPoint
import com.amap.api.services.help.Inputtips
import com.amap.api.services.help.InputtipsQuery
import com.amap.api.services.poisearch.PoiSearch
import com.amap.api.services.route.BusPath
import com.amap.api.services.route.BusRouteResult
import com.amap.api.services.route.RouteBusWalkItem
import com.amap.api.services.route.RouteSearch
import com.trackr.core.domain.coroutines.suspendRunCatching
import com.trackr.core.model.AmapBusStopItem
import com.trackr.core.model.AmapTipItem
import com.trackr.core.model.AmapTransitSchemeResult
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.GeoPoint
import com.trackr.core.model.GroupCategory
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg
import com.trackr.core.network.remote.amap.AmapTransitApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import java.util.UUID

/**
 * 基于高德轻量级 Android 搜索 SDK（com.amap.api:search）实现的公交路径规划与地点提示服务。
 * 遵循开源安全规范，所有 Key 均由外部注入或通过 AmapSdkManager 动态设置，源码零硬编码。
 */
class AmapSdkTransitService(
    private val context: Context
) {

    /**
     * POI 输入关键字联想与提示
     * @param location 当前位置 "lng,lat"（GCJ-02），用于让结果按距离排序；可为空
     * @param cityLimit 是否严格限定只在 [city] 内返回；默认 false 以支持城际公交搜邻城地点（#66）
     */
    suspend fun searchPoiTips(
        keyword: String,
        city: String = "",
        customApiKey: String? = null,
        location: String? = null,
        cityLimit: Boolean = false
    ): Result<List<AmapTipItem>> = withContext(Dispatchers.IO) {
        suspendRunCatching {
            val kw = keyword.trim()
            if (kw.isEmpty()) return@suspendRunCatching emptyList()

            // 动态注入自备 Key 与隐私合规
            val hasKey = AmapSdkManager.applyApiKey(context, customApiKey)
            if (!hasKey) {
                throw IllegalStateException("未配置有效的高德 Android Key，请在「更多」页配置自备 Key")
            }

            val cityTrimmed = city.trim()
            val query = InputtipsQuery(kw, cityTrimmed)
            // 传 city 让高德以本城优先，默认不锁死 cityLimit，避免城际出行搜不到相邻城市地点（#66）
            query.cityLimit = cityLimit && cityTrimmed.isNotEmpty()
            parseLatLonPoint(location)?.let { query.location = it }
            val inputtips = Inputtips(context, query)
            val tips = inputtips.requestInputtips() ?: return@suspendRunCatching emptyList()

            val result = mutableListOf<AmapTipItem>()
            for (tip in tips) {
                val name = tip.name?.trim().orEmpty()
                val point = tip.point
                if (name.isNotEmpty() && point != null) {
                    val tipLocation = "${point.longitude},${point.latitude}"
                    result.add(
                        AmapTipItem(
                            name = name,
                            district = tip.district?.trim().orEmpty(),
                            address = tip.address?.trim().orEmpty(),
                            location = tipLocation,
                            adcode = tip.adcode?.trim()
                                ?.takeIf { AmapTransitApiClient.cityAdcodeOf(it) != null }
                                .orEmpty()
                        )
                    )
                }
            }
            result
        }
    }

    /**
     * 高德公交路径规划
     * @param originLngLat 起点坐标 "lng,lat"
     * @param destinationLngLat 终点坐标 "lng,lat"
     * @param cityd 跨城时的终点城市（adcode / 名称），同城传 null
     * @param nightFlag 是否计算夜班车（1 计算，0 不计算）
     */
    suspend fun planTransit(
        originLngLat: String,
        destinationLngLat: String,
        originName: String = "起点",
        destName: String = "终点",
        city: String,
        customApiKey: String? = null,
        cityd: String? = null,
        nightFlag: Int = AmapTransitApiClient.currentNightFlag()
    ): Result<List<AmapTransitSchemeResult>> = withContext(Dispatchers.IO) {
        suspendRunCatching {
            val hasKey = AmapSdkManager.applyApiKey(context, customApiKey)
            if (!hasKey) {
                throw IllegalStateException("未配置有效的高德 Android Key，请在「更多」页配置自备 Key")
            }

            val originParts = originLngLat.split(",")
            val destParts = destinationLngLat.split(",")
            if (originParts.size != 2 || destParts.size != 2) {
                throw IllegalArgumentException("起终点经纬度格式错误")
            }

            val originLng = originParts[0].toDoubleOrNull() ?: throw IllegalArgumentException("起点经度无效")
            val originLat = originParts[1].toDoubleOrNull() ?: throw IllegalArgumentException("起点纬度无效")
            val destLng = destParts[0].toDoubleOrNull() ?: throw IllegalArgumentException("终点经度无效")
            val destLat = destParts[1].toDoubleOrNull() ?: throw IllegalArgumentException("终点纬度无效")

            val fromPoint = LatLonPoint(originLat, originLng)
            val toPoint = LatLonPoint(destLat, destLng)

            val fromAndTo = RouteSearch.FromAndTo(fromPoint, toPoint)
            val busRouteQuery = RouteSearch.BusRouteQuery(
                fromAndTo,
                RouteSearch.BUS_DEFAULT,
                city.trim(),
                if (nightFlag == 1) 1 else 0
            )
            cityd?.trim()?.ifBlank { null }?.let { busRouteQuery.cityd = it }

            val routeSearch = RouteSearch(context)
            val busRouteResult = routeSearch.calculateBusRoute(busRouteQuery)
                ?: throw IllegalStateException("未能规划出公交路径")

            parseBusRouteResult(busRouteResult, originName, destName, city)
        }
    }

    /**
     * 高德周边公交站检索（GCJ-02）。
     * 使用 POI 分类码 [AmapTransitApiClient.BUS_STOP_POI_TYPE]（150700：公交车站相关）。
     */
    suspend fun searchNearbyBusStops(
        centerLngLat: String,
        city: String = "",
        radiusMeters: Int = 1000,
        customApiKey: String? = null
    ): Result<List<AmapBusStopItem>> = withContext(Dispatchers.IO) {
        suspendRunCatching {
            val hasKey = AmapSdkManager.applyApiKey(context, customApiKey)
            if (!hasKey) {
                throw IllegalStateException("未配置有效的高德 Android Key，请在「更多」页配置自备 Key")
            }
            val center = parseLatLonPoint(centerLngLat)
                ?: throw IllegalArgumentException("中心点经纬度格式错误")
            val query = PoiSearch.Query("", AmapTransitApiClient.BUS_STOP_POI_TYPE, city.trim()).apply {
                pageSize = 20
                pageNum = 1
            }
            val search = PoiSearch(context, query).apply {
                bound = PoiSearch.SearchBound(center, radiusMeters.coerceIn(100, 5000), true)
            }
            val page = search.searchPOI() ?: return@suspendRunCatching emptyList()
            val pois = page.pois ?: return@suspendRunCatching emptyList()
            val result = mutableListOf<AmapBusStopItem>()
            for (poi in pois) {
                val rawName = poi.title?.trim().orEmpty()
                val pt = poi.latLonPoint ?: continue
                if (rawName.isEmpty() || pt.latitude <= 0.0 || pt.longitude <= 0.0) continue
                val id = poi.poiId?.trim().orEmpty().ifEmpty { "$rawName|${pt.longitude},${pt.latitude}" }
                val adcode = poi.adCode?.trim()
                    ?.takeIf { AmapTransitApiClient.cityAdcodeOf(it) != null }
                    .orEmpty()
                result.add(
                    AmapBusStopItem(
                        id = id,
                        name = AmapTransitApiClient.cleanBusStopName(rawName),
                        point = GeoPoint(lat = pt.latitude, lng = pt.longitude),
                        linesSummary = poi.snippet?.trim().orEmpty(),
                        adcode = adcode
                    )
                )
            }
            result
        }
    }

    companion object {
        /** 解析 "lng,lat" 为 SDK 坐标；格式非法时返回 null */
        internal fun parseLatLonPoint(lngLat: String?): LatLonPoint? {
            val parts = lngLat?.split(",") ?: return null
            if (parts.size != 2) return null
            val lng = parts[0].trim().toDoubleOrNull() ?: return null
            val lat = parts[1].trim().toDoubleOrNull() ?: return null
            return LatLonPoint(lat, lng)
        }

        /**
         * 将 SDK 返回的 [BusRouteResult] 转换为统一的 [AmapTransitSchemeResult]
         */
        fun parseBusRouteResult(
            busRouteResult: BusRouteResult,
            originName: String,
            destName: String,
            cityName: String
        ): List<AmapTransitSchemeResult> {
            val paths = busRouteResult.paths ?: return emptyList()
            val schemeResults = mutableListOf<AmapTransitSchemeResult>()

            for (path in paths) {
                val scheme = convertBusPathToScheme(path, originName, destName, cityName)
                if (scheme != null) {
                    schemeResults.add(scheme)
                }
            }
            return schemeResults
        }

        fun convertBusPathToScheme(
            path: BusPath,
            originName: String,
            destName: String,
            cityName: String
        ): AmapTransitSchemeResult? {
            val durationSeconds = path.duration.toInt()
            val durationMinutes = (durationSeconds + 59) / 60
            val walkingMeters = path.walkDistance.toInt()
            val costYuan = String.format(Locale.ROOT, "%.1f", path.cost)

            val steps = path.steps ?: return null
            val legs = mutableListOf<TransitLeg>()
            var legIndex = 0
            // 末段步行（最后一个只有 walk、busLines 为空的 step）：末站 -> 目的地 POI
            var finalWalkPath: List<GeoPoint> = emptyList()

            for (step in steps) {
                // 本 step 的 walk 是“乘车前”步行（上一段下车点/起点 -> 本段上车站）
                val walkItem = step.walk
                val walkingDist = walkItem?.distance?.toInt() ?: 0
                val walkPathBefore = parseWalkItemPolyline(walkItem)

                val busLines = step.busLines
                if (busLines.isNullOrEmpty()) {
                    // 纯步行 step：视为末段步行
                    if (walkPathBefore.isNotEmpty()) {
                        finalWalkPath = walkPathBefore
                    }
                    continue
                }

                val candidateLines = mutableListOf<CandidateLine>()
                // 站名/坐标/行驶轨迹以第一条候选线路（主线路）为准，不被后续候选线路覆盖
                var departureStopName = ""
                var arrivalStopName = ""
                var fromLat = 0.0
                var fromLng = 0.0
                var toLat = 0.0
                var toLng = 0.0
                var ridePath: List<GeoPoint> = emptyList()

                busLines.forEachIndexed { k, lineItem ->
                    val rawName = lineItem.busLineName.orEmpty()
                    val lineName = rawName.substringBefore("(").trim()
                    val lineId = lineItem.busLineId.orEmpty()

                    val depStop = lineItem.departureBusStation
                    val arrStop = lineItem.arrivalBusStation

                    var lineDepName: String
                    var lineDepLat = 0.0
                    var lineDepLng = 0.0
                    if (depStop != null && !depStop.busStationName.isNullOrEmpty()) {
                        lineDepName = depStop.busStationName.orEmpty()
                        depStop.latLonPoint?.let { pt ->
                            lineDepLng = pt.longitude
                            lineDepLat = pt.latitude
                        }
                    } else {
                        val firstStation = lineItem.busStations?.firstOrNull()
                        lineDepName = firstStation?.busStationName?.ifBlank { null } ?: originName
                        firstStation?.latLonPoint?.let { pt ->
                            lineDepLng = pt.longitude
                            lineDepLat = pt.latitude
                        }
                    }

                    var lineArrName: String
                    var lineArrLat = 0.0
                    var lineArrLng = 0.0
                    if (arrStop != null && !arrStop.busStationName.isNullOrEmpty()) {
                        lineArrName = arrStop.busStationName.orEmpty()
                        arrStop.latLonPoint?.let { pt ->
                            lineArrLng = pt.longitude
                            lineArrLat = pt.latitude
                        }
                    } else {
                        val lastStation = lineItem.busStations?.lastOrNull()
                        lineArrName = lastStation?.busStationName?.ifBlank { null } ?: destName
                        lastStation?.latLonPoint?.let { pt ->
                            lineArrLng = pt.longitude
                            lineArrLat = pt.latitude
                        }
                    }

                    val viaNum = lineItem.passStationNum.coerceAtLeast(1)

                    // 仅以第一条候选线路（主线路）填充站名、坐标与行驶轨迹
                    if (k == 0) {
                        departureStopName = lineDepName
                        arrivalStopName = lineArrName
                        fromLat = lineDepLat
                        fromLng = lineDepLng
                        toLat = lineArrLat
                        toLng = lineArrLng
                        ridePath = lineItem.polyline?.map { GeoPoint(lat = it.latitude, lng = it.longitude) }
                            .orEmpty()
                    }

                    candidateLines.add(
                        CandidateLine(
                            cityId = "",
                            cityName = cityName,
                            lineId = lineId,
                            lineName = lineName,
                            source = DataSourceType.CUSTOM,
                            direction = 0,
                            fromStopOrder = 1,
                            toStopOrder = 1 + viaNum,
                            startStopName = lineDepName,
                            endStopName = lineArrName
                        )
                    )
                }

                if (departureStopName.isNotEmpty() && arrivalStopName.isNotEmpty() && candidateLines.isNotEmpty()) {
                    legs.add(
                        TransitLeg(
                            legIndex = legIndex++,
                            fromStopName = departureStopName,
                            fromStopId = "",
                            fromStopLat = fromLat,
                            fromStopLng = fromLng,
                            toStopName = arrivalStopName,
                            toStopId = "",
                            toStopLat = toLat,
                            toStopLng = toLng,
                            candidateLines = candidateLines,
                            walkingDistanceMeters = walkingDist,
                            ridePath = ridePath,
                            walkPathBefore = walkPathBefore
                        )
                    )
                }
            }

            if (legs.isEmpty()) return null

            val transferCount = (legs.size - 1).coerceAtLeast(0)
            val lineNamesSummary = legs.mapNotNull { it.primaryLine?.lineName }.joinToString(" ➔ ")
            val title = if (transferCount == 0) {
                "$lineNamesSummary 直达"
            } else {
                "$lineNamesSummary · ${transferCount}次换乘"
            }

            val group = TransitGroup(
                id = UUID.randomUUID().toString(),
                name = "$originName ➔ $destName ($title)",
                category = GroupCategory.TEMPORARY,
                legs = legs,
                isTemporary = true,
                sortOrder = 0
            )

            return AmapTransitSchemeResult(
                title = title,
                durationMinutes = durationMinutes,
                walkingMeters = walkingMeters,
                costYuan = if (costYuan.isNotEmpty()) costYuan else "2.0",
                transferCount = transferCount,
                group = group,
                finalWalkPath = finalWalkPath
            )
        }

        /**
         * 拼接 [RouteBusWalkItem] 内各 WalkStep 的 polyline 为完整步行轨迹（GCJ-02）
         */
        private fun parseWalkItemPolyline(walkItem: RouteBusWalkItem?): List<GeoPoint> {
            if (walkItem == null) return emptyList()
            val steps = walkItem.steps ?: return emptyList()
            val points = mutableListOf<GeoPoint>()
            for (ws in steps) {
                ws.polyline?.forEach { pt ->
                    points.add(GeoPoint(lat = pt.latitude, lng = pt.longitude))
                }
            }
            return points
        }
    }
}
