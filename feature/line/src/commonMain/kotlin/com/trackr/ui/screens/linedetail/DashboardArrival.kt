package com.trackr.ui.screens.linedetail

import com.trackr.core.domain.arrival.ArrivalState
import com.trackr.core.domain.arrival.ArrivalText
import com.trackr.core.domain.arrival.OperatingWindow
import com.trackr.core.model.LineOperatingState
import kotlinx.datetime.LocalTime

/** 仅在实时快照携带有效时间戳（> 0）时解析本地时刻；0L 表示未知时刻，返回 null 而非 08:00。 */
internal fun stationArrivalNow(live: LineLive?): LocalTime? =
    live?.updatedAtMillis?.takeIf { it > 0L }?.let(ArrivalText::localTimeOf)

/**
 * 候车站此刻的到站状态（Classic 主卡、Bento 看板、长辈版线路页与「读给我听」共用）：
 * 实时没回来是「正在查车」；全部车过站时下一班用实时给的，没给就用时刻表补的 [LineLive.fallbackNextDeparture]。
 */
internal fun stationArrivalState(
    static: LineStatic,
    live: LineLive?,
    targetOrder: Int,
    now: LocalTime? = stationArrivalNow(live),
): ArrivalState {
    if (live == null) return ArrivalState.Loading
    val line = static.line
    return ArrivalText.stateFor(
        targetOrder = targetOrder,
        buses = live.buses,
        operatingState = live.operatingState,
        startStop = line.startStop,
        firstTime = line.firstTime,
        lastTime = line.lastTime,
        nextDeparture = live.nextDepartureFromStart?.takeIf { it.isNotBlank() } ?: live.fallbackNextDeparture,
        statusDescription = live.statusDescription,
        now = now
    )
}

internal data class DashboardArrival(
    val arrival: ArrivalState,
    val label: String,
    val isLive: Boolean = false,
)

/**
 * 基于统一算出的 [arrival] 计算 Bento 顶卡展示标签与实时灯状态；绝不覆写 [ArrivalState]。
 */
internal fun dashboardArrivalFor(
    arrival: ArrivalState,
    static: LineStatic,
    live: LineLive?,
    now: LocalTime? = stationArrivalNow(live),
): DashboardArrival {
    if (live == null) return DashboardArrival(arrival, "正在更新")
    if (live.operatingState != LineOperatingState.RUNNING) {
        return DashboardArrival(arrival, live.operatingState.defaultLabel)
    }
    val window = ArrivalText.operatingWindow(now, static.line.firstTime, static.line.lastTime)
    if (window == OperatingWindow.BeforeFirst || window == OperatingWindow.AfterLast) {
        val label = if (live.buses.isNotEmpty()) "车辆信息" else "非运营时段"
        return DashboardArrival(arrival, label, isLive = false)
    }
    val approaching = arrival is ArrivalState.Arriving || arrival is ArrivalState.OnTheWay
    return DashboardArrival(arrival, "到站信息", isLive = approaching)
}

/** 便捷入口：先走统一 [stationArrivalState]，再推导 Bento 标签与实时灯状态。 */
internal fun dashboardArrival(
    static: LineStatic,
    live: LineLive?,
    order: Int,
    now: LocalTime? = stationArrivalNow(live),
): DashboardArrival = dashboardArrivalFor(
    arrival = stationArrivalState(static, live, order, now),
    static = static,
    live = live,
    now = now,
)
