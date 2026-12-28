package com.trackr.ui.screens.routeedit

import com.trackr.core.domain.math.CoordTransform
import com.trackr.core.domain.math.RouteProjectionMath
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusStop
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.NearbyStopLineStatus
import com.trackr.core.model.NearbyStop
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg

internal fun groupToDraftLegs(
    existing: TransitGroup?,
    nextLegKey: () -> String
): List<DraftLeg> {
    if (existing == null || existing.legs.isEmpty()) {
        return listOf(DraftLeg(key = nextLegKey()))
    }
    return existing.legs.map { leg ->
        val (fromWgsLat, fromWgsLng) = if (leg.fromStopLat > 0.0 && leg.fromStopLng > 0.0) {
            CoordTransform.gcj02ToWgs84(leg.fromStopLat, leg.fromStopLng)
        } else {
            0.0 to 0.0
        }
        val (toWgsLat, toWgsLng) = if (leg.toStopLat > 0.0 && leg.toStopLng > 0.0) {
            CoordTransform.gcj02ToWgs84(leg.toStopLat, leg.toStopLng)
        } else {
            0.0 to 0.0
        }
        DraftLeg(
            key = nextLegKey(),
            fromStop = leg.fromStopName.takeIf { it.isNotBlank() }?.let {
                DraftStop(
                    stopId = leg.fromStopId,
                    name = it,
                    wgsLat = fromWgsLat,
                    wgsLng = fromWgsLng
                )
            },
            candidateLines = leg.candidateLines,
            toStop = leg.toStopName.takeIf { it.isNotBlank() }?.let {
                DraftStop(
                    stopId = leg.toStopId,
                    name = it,
                    wgsLat = toWgsLat,
                    wgsLng = toWgsLng
                )
            }
        )
    }
}

internal fun draftLegsToTransitLegs(legs: List<DraftLeg>): List<TransitLeg> =
    legs.mapIndexed { index, leg ->
        val from = requireNotNull(leg.fromStop)
        val to = leg.toStop
        val (fromGcjLat, fromGcjLng) = if (from.wgsLat > 0.0 && from.wgsLng > 0.0) {
            CoordTransform.wgs84ToGcj02(from.wgsLat, from.wgsLng)
        } else {
            0.0 to 0.0
        }
        val (toGcjLat, toGcjLng) = if (to != null && to.wgsLat > 0.0 && to.wgsLng > 0.0) {
            CoordTransform.wgs84ToGcj02(to.wgsLat, to.wgsLng)
        } else {
            0.0 to 0.0
        }
        TransitLeg(
            legIndex = index,
            fromStopName = from.name,
            fromStopId = from.stopId,
            toStopName = to?.name.orEmpty(),
            toStopId = to?.stopId.orEmpty(),
            fromStopLat = fromGcjLat,
            fromStopLng = fromGcjLng,
            toStopLat = toGcjLat,
            toStopLng = toGcjLng,
            candidateLines = leg.candidateLines
        )
    }

internal fun validateDraftLegs(legs: List<DraftLeg>): String? {
    if (legs.isEmpty()) return "请至少添加 1 程"
    legs.forEachIndexed { index, leg ->
        if (leg.fromStop == null) return "请为第 ${index + 1} 程选择上车站"
        if (leg.candidateLines.isEmpty()) return "请为第 ${index + 1} 程勾选至少 1 条候选线路"
        if (index < legs.lastIndex && leg.toStop == null) return "第 ${index + 1} 程需要换乘，请先选择下车站"
    }
    return null
}

internal fun findSiblingPlatforms(stop: DraftStop, pool: List<NearbyStop>): List<NearbyStop> {
    val targetCore = RouteProjectionMath.coreStopName(stop.name)
    return pool.filter { candidate ->
        (!stop.namesakeStId.isNullOrBlank() && candidate.namesakeStId == stop.namesakeStId) ||
            (targetCore.isNotBlank() && RouteProjectionMath.coreStopName(candidate.name) == targetCore)
    }.distinctBy { "${it.physicalStId.orEmpty()}|${it.stopId}" }
}

internal fun resolveDefaultPlatformIndex(
    platforms: List<NearbyStop>,
    from: DraftStop,
    existingIds: Set<String>
): Int = platforms.indexOfFirst { p ->
    existingIds.isNotEmpty() && p.lines.any { it.line.lineId in existingIds }
}.takeIf { it >= 0 }
    ?: platforms.indexOfFirst {
        !from.physicalStId.isNullOrBlank() && it.physicalStId == from.physicalStId
    }.takeIf { it >= 0 }
    ?: platforms.indexOfFirst { from.stopId.isNotBlank() && it.stopId == from.stopId }.takeIf { it >= 0 }
    ?: 0

internal fun computeDirectLineOrders(
    lines: List<NearbyStopLineStatus>,
    details: Map<String, BusLineDetail>,
    fromCore: String,
    toCore: String
): Map<String, Pair<Int, Int>> {
    val directOrders = LinkedHashMap<String, Pair<Int, Int>>()
    for (status in lines) {
        val detail = details[status.line.lineId] ?: continue
        val stops = detail.stops.sortedBy { it.order }
        if (stops.isEmpty()) continue
        val matchedFrom = matchStopInList(stops, fromCore, preferredOrder = status.targetOrder) ?: continue
        val downstream = stops.filter { it.order > matchedFrom.order }
        val matchedTo = matchStopInList(downstream, toCore) ?: continue
        directOrders[status.line.lineId] = matchedFrom.order to matchedTo.order
    }
    return directOrders
}

internal fun enrichCandidates(
    candidates: List<CandidateLine>,
    details: Map<String, BusLineDetail>,
    fromName: String
): List<CandidateLine> {
    val resolvedFromOrders = resolveFromOrders(candidates, details, fromName)
    return candidates.map { c ->
        val detail = details[c.lineId]
        val order = resolvedFromOrders[c.lineId] ?: c.fromStopOrder
        c.copy(
            fromStopOrder = order,
            startStopName = c.startStopName.ifBlank {
                detail?.line?.startStop.orEmpty().ifBlank { detail?.stops?.firstOrNull()?.name.orEmpty() }
            },
            endStopName = c.endStopName.ifBlank {
                detail?.line?.endStop.orEmpty().ifBlank { detail?.stops?.lastOrNull()?.name.orEmpty() }
            }
        )
    }
}

internal fun buildProvisionalReversed(
    candidates: List<CandidateLine>,
    currentDetails: Map<String, BusLineDetail>
): Pair<List<CandidateLine>, Int> {
    var reversedCount = 0
    val reversed = candidates.map { c ->
        val rev = currentDetails[c.lineId]?.reverseDirection?.takeIf { it.lineId.isNotBlank() }
        if (rev != null) {
            reversedCount++
            c.copy(
                lineId = rev.lineId,
                lineName = rev.name.ifBlank { c.lineName },
                direction = rev.direction,
                fromStopOrder = 0,
                toStopOrder = 0,
                startStopName = rev.startStop.ifBlank { c.endStopName },
                endStopName = rev.endStop.ifBlank { c.startStopName },
                mygolbsCityCode = rev.mygolbsCityCode.ifBlank { c.mygolbsCityCode }
            )
        } else {
            c.copy(toStopOrder = 0)
        }
    }
    return reversed to reversedCount
}

internal fun finalizeReversedCandidates(
    provisional: List<CandidateLine>,
    reversedDetails: Map<String, BusLineDetail>,
    resolvedFromOrders: Map<String, Int>
): List<CandidateLine> = provisional.map { c ->
    val detail = reversedDetails[c.lineId]
    val order = resolvedFromOrders[c.lineId] ?: c.fromStopOrder.coerceAtLeast(1)
    c.copy(
        fromStopOrder = order,
        startStopName = detail?.line?.startStop?.takeIf { it.isNotBlank() }
            ?: detail?.stops?.firstOrNull()?.name?.takeIf { it.isNotBlank() }
            ?: c.startStopName,
        endStopName = detail?.line?.endStop?.takeIf { it.isNotBlank() }
            ?: detail?.stops?.lastOrNull()?.name?.takeIf { it.isNotBlank() }
            ?: c.endStopName
    )
}

internal fun updateFromStopForReversed(
    curFrom: DraftStop?,
    finalCandidates: List<CandidateLine>,
    resolvedFromOrders: Map<String, Int>,
    reversedDetails: Map<String, BusLineDetail>
): DraftStop? {
    if (curFrom == null) return null
    val matchedFromBusStop = finalCandidates.firstNotNullOfOrNull { c ->
        val order = resolvedFromOrders[c.lineId] ?: return@firstNotNullOfOrNull null
        reversedDetails[c.lineId]?.stops?.firstOrNull { it.order == order }
    }
    return if (matchedFromBusStop != null &&
        RouteProjectionMath.coreStopName(matchedFromBusStop.name) == RouteProjectionMath.coreStopName(curFrom.name)
    ) {
        curFrom.copy(
            stopId = matchedFromBusStop.stopId.ifBlank { curFrom.stopId },
            physicalStId = matchedFromBusStop.physicalStId ?: curFrom.physicalStId,
            namesakeStId = matchedFromBusStop.namesakeStId ?: curFrom.namesakeStId,
            wgsLat = matchedFromBusStop.wgsLat.takeIf { it > 0.0 } ?: curFrom.wgsLat,
            wgsLng = matchedFromBusStop.wgsLng.takeIf { it > 0.0 } ?: curFrom.wgsLng
        )
    } else {
        curFrom
    }
}

internal fun matchStopInList(
    stops: List<BusStop>,
    targetCore: String,
    preferredOrder: Int = 0
): BusStop? {
    if (targetCore.isBlank()) return null
    if (preferredOrder > 0) {
        val byOrder = stops.firstOrNull { it.order == preferredOrder }
        if (byOrder != null && isStopNameMatch(byOrder.name, targetCore)) return byOrder
    }
    return stops.firstOrNull { RouteProjectionMath.coreStopName(it.name) == targetCore }
        ?: stops.firstOrNull { isStopNameMatch(it.name, targetCore) }
}

private fun isStopNameMatch(stopName: String, targetCore: String): Boolean {
    val core = RouteProjectionMath.coreStopName(stopName)
    if (core.isBlank() || targetCore.isBlank()) return false
    return core == targetCore || core.contains(targetCore) || targetCore.contains(core)
}

internal fun samePlatform(a: NearbyStop, b: NearbyStop): Boolean {
    if (!a.physicalStId.isNullOrBlank() && a.physicalStId == b.physicalStId) return true
    if (a.stopId.isNotBlank() && a.stopId == b.stopId) return true
    return false
}

/**
 * 合并同一站点的多站台列表：保留已有站台已加载出的线路，避免切换站台后旧站台被空壳覆盖，
 * 同时把新返回的站台补充进来。
 */
internal fun mergePlatforms(
    existing: List<NearbyStop>,
    incoming: List<NearbyStop>
): List<NearbyStop> {
    if (existing.isEmpty()) return incoming
    if (incoming.isEmpty()) return existing
    val merged = existing.toMutableList()
    for (inc in incoming) {
        val idx = merged.indexOfFirst { samePlatform(it, inc) }
        if (idx >= 0) {
            val prev = merged[idx]
            val lines = if (inc.lines.isNotEmpty()) inc.lines else prev.lines
            merged[idx] = inc.copy(
                stopId = inc.stopId.ifBlank { prev.stopId },
                name = inc.name.ifBlank { prev.name },
                physicalStId = inc.physicalStId ?: prev.physicalStId,
                namesakeStId = inc.namesakeStId ?: prev.namesakeStId,
                wgsLat = inc.wgsLat.takeIf { it > 0.0 } ?: prev.wgsLat,
                wgsLng = inc.wgsLng.takeIf { it > 0.0 } ?: prev.wgsLng,
                lines = lines
            )
        } else {
            merged += inc
        }
    }
    return merged
}

/**
 * 计算各物理站台的方向名：已加载出线路的站台取终点站出现最多的那个（「往 X」），
 * 尚未加载出线路的空壳站台或发生重名时退回「站台 N」。
 */
internal fun platformLabels(stops: List<NearbyStop>): List<String> {
    if (stops.isEmpty()) return emptyList()
    val rawLabels = stops.map { stop ->
        val ends = stop.lines
            .filter { it.line.lineId.isNotBlank() }
            .map { it.line.endStop.trim() }
            .filter { it.isNotEmpty() }
        if (ends.isEmpty()) {
            null
        } else {
            val counts = ends.groupingBy { it }.eachCount()
            val top = counts.values.max()
            "往 ${ends.first { counts[it] == top }}"
        }
    }
    val nonNullCounts = rawLabels.filterNotNull().groupingBy { it }.eachCount()
    return rawLabels.mapIndexed { idx, label ->
        if (label != null && (nonNullCounts[label] ?: 0) == 1) label else "站台 ${idx + 1}"
    }
}

internal fun buildDirectionSummary(candidates: List<CandidateLine>): String {
    val ends = candidates.map { it.endStopName.trim() }.filter { it.isNotEmpty() }.distinct()
    return when {
        ends.isEmpty() -> ""
        ends.size == 1 -> "往 ${ends[0]}"
        else -> "往 ${ends[0]} 等"
    }
}

internal fun buildAutoRouteName(legs: List<TransitLeg>): String {
    val first = legs.firstOrNull() ?: return "自定义路线"
    val last = legs.last()
    val dest = last.toStopName.ifBlank { "" }
    return when {
        dest.isNotBlank() -> "${first.fromStopName} → $dest"
        legs.size == 1 -> "${first.fromStopName} 一起等 ${first.candidateLines.joinToString("、") { it.lineName }}"
        else -> "${first.fromStopName} → ${last.fromStopName}"
    }
}

internal fun resolveFromOrders(
    candidates: List<CandidateLine>,
    details: Map<String, BusLineDetail>,
    fromStopName: String
): Map<String, Int> {
    val targetCore = RouteProjectionMath.coreStopName(fromStopName)
    val result = mutableMapOf<String, Int>()
    for (c in candidates) {
        val stops = details[c.lineId]?.stops.orEmpty().sortedBy { it.order }
        if (stops.isEmpty()) continue
        val matchedByName = stops.firstOrNull { RouteProjectionMath.coreStopName(it.name) == targetCore }
        val matchedByOrder = stops.firstOrNull { it.order == c.fromStopOrder }
        val order = when {
            matchedByOrder != null && RouteProjectionMath.coreStopName(matchedByOrder.name) == targetCore -> matchedByOrder.order
            matchedByName != null -> matchedByName.order
            c.fromStopOrder > 0 -> c.fromStopOrder
            else -> stops.first().order
        }
        result[c.lineId] = order
    }
    return result
}

/**
 * 计算所有已拉取到站表的候选线路在上车站之后的**共同下游站点**，按第一条线的站序排列。
 */
internal fun computeCommonDownstreamStops(
    candidates: List<CandidateLine>,
    details: Map<String, BusLineDetail>,
    fromStopName: String
): List<CommonDownstreamStop> {
    val activeLines = candidates.filter { details[it.lineId]?.stops?.isNotEmpty() == true }
    if (activeLines.isEmpty()) return emptyList()
    val fromOrders = resolveFromOrders(activeLines, details, fromStopName)

    // lineId -> (coreStopName -> BusStop)
    val downstreamByLine: Map<String, Map<String, BusStop>> = activeLines.associate { c ->
        val fromOrder = fromOrders[c.lineId] ?: c.fromStopOrder
        val stops = details[c.lineId]?.stops.orEmpty()
            .filter { it.order > fromOrder }
            .sortedBy { it.order }
        val byCore = LinkedHashMap<String, BusStop>()
        for (stop in stops) {
            val core = RouteProjectionMath.coreStopName(stop.name)
            if (core.isNotBlank() && core !in byCore) {
                byCore[core] = stop
            }
        }
        c.lineId to byCore
    }

    val firstLine = activeLines.first()
    val firstDownstream = downstreamByLine[firstLine.lineId].orEmpty()
    val result = mutableListOf<CommonDownstreamStop>()
    for ((core, representativeStop) in firstDownstream) {
        val perLineOrders = LinkedHashMap<String, Int>()
        var minRide = Int.MAX_VALUE
        var maxRide = 0
        var allMatch = true
        for (c in activeLines) {
            val stopOnLine = downstreamByLine[c.lineId]?.get(core)
            if (stopOnLine == null) {
                allMatch = false
                break
            }
            perLineOrders[c.lineId] = stopOnLine.order
            val fromOrder = fromOrders[c.lineId] ?: c.fromStopOrder
            val ride = (stopOnLine.order - fromOrder).coerceAtLeast(1)
            if (ride < minRide) minRide = ride
            if (ride > maxRide) maxRide = ride
        }
        if (allMatch) {
            result += CommonDownstreamStop(
                stop = representativeStop,
                perLineOrders = perLineOrders,
                minRideStops = minRide,
                maxRideStops = maxRide
            )
        }
    }
    return result
}
