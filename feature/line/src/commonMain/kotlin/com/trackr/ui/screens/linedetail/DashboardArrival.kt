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

/** Bento 顶卡状态栏纯语义状态；展示文案统一由 UI 层经 `stringResource` 解析。 */
internal sealed interface DashboardArrivalStatus {
    data object Updating : DashboardArrivalStatus
    data class OperatingState(val state: LineOperatingState) : DashboardArrivalStatus
    data object BusInfo : DashboardArrivalStatus
    data object OffHours : DashboardArrivalStatus
    data object ArrivalInfo : DashboardArrivalStatus
}

internal data class DashboardArrival(
    val arrival: ArrivalState,
    val status: DashboardArrivalStatus,
    val isLive: Boolean = false,
)

/**
 * 基于统一算出的 [arrival] 计算 Bento 顶卡语义状态与实时灯状态；绝不覆写 [ArrivalState]。
 */
internal fun dashboardArrivalFor(
    arrival: ArrivalState,
    static: LineStatic,
    live: LineLive?,
    now: LocalTime? = stationArrivalNow(live),
): DashboardArrival {
    if (live == null) return DashboardArrival(arrival, DashboardArrivalStatus.Updating)
    if (live.operatingState != LineOperatingState.RUNNING) {
        return DashboardArrival(arrival, DashboardArrivalStatus.OperatingState(live.operatingState))
    }
    val window = ArrivalText.operatingWindow(now, static.line.firstTime, static.line.lastTime)
    if (window == OperatingWindow.BeforeFirst || window == OperatingWindow.AfterLast) {
        val status = if (live.buses.isNotEmpty()) {
            DashboardArrivalStatus.BusInfo
        } else {
            DashboardArrivalStatus.OffHours
        }
        return DashboardArrival(arrival, status, isLive = false)
    }
    val approaching = arrival is ArrivalState.Arriving || arrival is ArrivalState.OnTheWay
    return DashboardArrival(arrival, DashboardArrivalStatus.ArrivalInfo, isLive = approaching)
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
