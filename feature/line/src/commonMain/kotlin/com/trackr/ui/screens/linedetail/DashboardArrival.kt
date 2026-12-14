package com.trackr.ui.screens.linedetail

import com.trackr.core.domain.arrival.ArrivalState
import com.trackr.core.domain.arrival.ArrivalText
import com.trackr.core.model.LineOperatingState
import com.trackr.ui.screens.linedetail.components.stationArrivalState
import kotlinx.datetime.LocalTime

internal data class DashboardArrival(
    val arrival: ArrivalState,
    val label: String,
    val isLive: Boolean = false,
)

/** 上游可能默认返回 RUNNING。用本次快照的本地时刻补判班次，不把空车列表当成实时来车。 */
internal fun dashboardArrival(
    static: LineStatic, live: LineLive?, order: Int, now: LocalTime?,
): DashboardArrival {
    val arrival = stationArrivalState(static, live, order, now)
    if (live == null) return DashboardArrival(arrival, "正在更新")
    if (live.operatingState != LineOperatingState.RUNNING) {
        return DashboardArrival(arrival, live.operatingState.defaultLabel)
    }

    val line = static.line
    val first = ArrivalText.parseClock(line.firstTime)
    val last = ArrivalText.parseClock(line.lastTime)
    val time = now?.let { LocalTime(it.hour, it.minute) }
    val beforeFirst = if (time == null || first == null || last == null || first == last) {
        false
    } else if (first < last) {
        time < first
    } else {
        // 夜班跨零点，末班至当晚首班之间才是休息时段。
        time > last && time < first
    }
    val afterLast = first != null && last != null && first < last && time != null && time > last
    if (beforeFirst || afterLast) {
        // 已发出的末班车仍可在路上，保留车辆及到站预估。
        if (live.buses.isNotEmpty()) return DashboardArrival(arrival, "车辆信息")
        val next = live.nextDepartureFromStart?.takeIf { it.isNotBlank() } ?: live.fallbackNextDeparture
        val scheduled = if (beforeFirst) {
            ArrivalState.NotStarted(line.firstTime, next?.takeIf { it.isNotBlank() }, line.startStop)
        } else {
            ArrivalState.Ended(line.firstTime, line.lastTime)
        }
        return DashboardArrival(scheduled, "非运营时段")
    }
    val approaching = arrival is ArrivalState.Arriving || arrival is ArrivalState.OnTheWay
    return DashboardArrival(arrival, "到站信息", isLive = approaching)
}
