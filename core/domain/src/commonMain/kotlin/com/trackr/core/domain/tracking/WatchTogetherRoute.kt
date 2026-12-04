package com.trackr.core.domain.tracking

import com.trackr.core.domain.math.CoordTransform
import com.trackr.core.model.AlertThreshold
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.GroupCategory
import com.trackr.core.model.TrackingTarget
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg
import com.trackr.core.model.WatchLine

/**
 * 站点页「收藏」一组一起等的线（第 21 步，v3「选几条一起等」）：存成只有 1 程、没有下车站的路线；
 * 下次开始这条路线时按一起等追（[TrackingEngine.begin]）。两个方向的换算都在这里，保证存进去的能原样读回。
 */
object WatchTogetherRoute {

    /** 收藏里的一条线还要带的展示信息（[WatchLine] 里没有的） */
    data class LineExtras(val startStopName: String = "")

    /**
     * 一起等目标变成 1 程路线。id 按「城市 + 站 + 线」固定：同一组线再存只会更新，不会多出一条。
     * 上车站坐标：[TrackingTarget.WatchTogether] 里是 WGS-84，[TransitLeg] 里是 GCJ-02，这里做坐标转换后存下，
     * 读回时再转回 WGS-84，保证离线或接口缺坐标时也能正常定位判上车。
     *
     * @param extras lineId -> 展示信息；没有的用默认值
     */
    fun toRoute(
        target: TrackingTarget.WatchTogether,
        extras: Map<String, LineExtras> = emptyMap()
    ): TransitGroup {
        val stopKey = target.stopId.ifBlank { target.physicalStId.orEmpty() }
        val lineKey = target.lines.map { it.lineId }.sorted().joinToString("-")
        val (gcjLat, gcjLng) = if (target.stopLat > 0.0 && target.stopLng > 0.0) {
            CoordTransform.wgs84ToGcj02(target.stopLat, target.stopLng)
        } else {
            0.0 to 0.0
        }
        val candidates = target.lines.map { line ->
            CandidateLine(
                cityId = target.cityId,
                cityName = target.cityName,
                lineId = line.lineId,
                lineName = line.lineName,
                source = line.source,
                direction = line.direction,
                fromStopOrder = line.stopOrder,
                toStopOrder = 0,
                startStopName = extras[line.lineId]?.startStopName.orEmpty(),
                endStopName = line.endStopName,
                mygolbsCityCode = target.mygolbsCityCode.ifBlank { null }
            )
        }
        return TransitGroup(
            id = "watch_${target.cityId}_${stopKey}_$lineKey",
            name = "${target.stopName} 一起等 ${target.lines.joinToString("、") { it.lineName }}",
            category = GroupCategory.CUSTOM,
            legs = listOf(
                TransitLeg(
                    legIndex = 0,
                    fromStopName = target.stopName,
                    fromStopId = target.stopId,
                    toStopName = "",
                    toStopId = "",
                    fromStopLat = gcjLat,
                    fromStopLng = gcjLng,
                    candidateLines = candidates
                )
            ),
            isTemporary = false,
            customGroupId = null
        )
    }

    /** 这一程是不是没有下车站的一起等程段 */
    fun isWatchLeg(leg: TransitLeg): Boolean =
        leg.toStopId.isBlank() && leg.toStopName.isBlank() && leg.candidateLines.isNotEmpty()

    /** 是不是「1 程、没有下车站」的一起等路线 */
    fun isWatchRoute(group: TransitGroup): Boolean {
        val leg = group.legs.singleOrNull() ?: return false
        return isWatchLeg(leg)
    }

    /** 没有下车站的程段换回一起等目标；别的程段返回 null */
    fun watchTargetOfLeg(
        leg: TransitLeg,
        routeGroupId: String = "",
        alertThresholdStops: Int = AlertThreshold.DEFAULT_STOPS
    ): TrackingTarget.WatchTogether? {
        if (!isWatchLeg(leg)) return null
        val first = leg.candidateLines.first()
        val (wgsLat, wgsLng) = if (leg.fromStopLat > 0.0 && leg.fromStopLng > 0.0) {
            CoordTransform.gcj02ToWgs84(leg.fromStopLat, leg.fromStopLng)
        } else {
            0.0 to 0.0
        }
        return TrackingTarget.WatchTogether(
            cityId = first.cityId,
            stopId = leg.fromStopId,
            stopName = leg.fromStopName,
            lines = leg.candidateLines.map { line ->
                WatchLine(
                    lineId = line.lineId,
                    lineName = line.lineName,
                    stopOrder = line.fromStopOrder,
                    endStopName = line.endStopName,
                    direction = line.direction,
                    source = line.source,
                    stopIdOnLine = leg.fromStopId
                )
            },
            cityName = first.cityName,
            stopLat = wgsLat,
            stopLng = wgsLng,
            mygolbsCityCode = leg.candidateLines.firstNotNullOfOrNull { it.mygolbsCityCode?.takeIf { c -> c.isNotBlank() } }.orEmpty(),
            alertThresholdStops = alertThresholdStops,
            routeGroupId = routeGroupId
        )
    }

    /** 1 程无下车站的路线换回一起等目标；别的路线返回 null */
    fun watchTargetOf(
        group: TransitGroup,
        alertThresholdStops: Int = AlertThreshold.DEFAULT_STOPS
    ): TrackingTarget.WatchTogether? {
        if (!isWatchRoute(group)) return null
        return watchTargetOfLeg(
            leg = group.legs.single(),
            routeGroupId = group.id,
            alertThresholdStops = alertThresholdStops
        )
    }
}
