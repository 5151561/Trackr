package com.trackr.ui.screens.linedetail

import com.trackr.core.model.BusLineDirection
import com.trackr.core.model.BusStop
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.LineOperatingState
import com.trackr.core.model.LineTimetable
import com.trackr.core.model.LiveBus
import com.trackr.core.model.RailMode
import com.trackr.core.model.TrackingSessionState
import com.trackr.core.model.TransitCodeProvider

/**
 * 主卡的三种内容
 */
enum class PanelMode {
    STATION_CARD, // 站点到站
    BUS_LIST,     // 到本站的全部车辆
    BUS_FOLLOW    // 单车跟随
}

/**
 * 几乎不变的静态部分（按变化频率拆分）：线路、反向线路、站表。
 * 内容没变时沿用旧实例，头部和走向条的站序不跟着轮询重组。
 */
data class LineStatic(
    val line: BusLineDirection,
    val reverseDirection: BusLineDirection?,
    val stops: List<BusStop>
)

/**
 * 每 3 秒变的部分：车辆、运营状态、下一班。
 * @param fallbackNextDeparture 实时接口没给下一班时，从时刻表补的下一班始发时间（HH:mm）
 */
data class LineLive(
    val buses: List<LiveBus>,
    val operatingState: LineOperatingState = LineOperatingState.RUNNING,
    val statusDescription: String = "",
    val nextDepartureFromStart: String? = null,
    val updatedAtMillis: Long = 0L,
    val fallbackNextDeparture: String? = null
)

/**
 * 一次性提示（提示条），页面显示后调 [LineDetailViewModel.onMessageShown]。
 * @param action 提示条上的按钮；null = 没有按钮
 */
data class LineUserMessage(
    val id: Long,
    val text: String,
    val action: Action? = null
) {
    enum class Action(val label: String) {
        /** 「换分组」：打开分组选择 */
        CHANGE_GROUP("换分组")
    }
}

/** 单车跟随「下车后自动追踪」可选的收藏路线 / 一起等（issue #79） */
data class FollowUpRouteOption(
    val id: String,
    val name: String,
    val subtitle: String,
    val isWatchTogether: Boolean
)

/**
 * 线路详情页 UI 状态。高频部分只在 [live] 里。
 */
data class LineDetailUiState(
    val supportsAutoStartReminders: Boolean = true,
    /** 进页面时带来的线路名（数据回来前顶栏先显示它） */
    val lineNameHint: String = "",
    /** 进页面时带来的站序（从某个站点点进来才有）；页面据此把走向条直接滚到那一站 */
    val entryStopOrder: Int? = null,
    /** 第一次网络请求还没回来 */
    val isLoading: Boolean = true,
    /** 有请求在进行（轮询、选站、手动刷新）；不用来画下拉圈 */
    val isRefreshing: Boolean = false,
    /** 用户下拉触发的刷新还没完成（只有它画下拉圈） */
    val isPullRefreshing: Boolean = false,
    /** 换向请求进行中：底栏换向钮转圈并禁用，避免连点改两次线路 */
    val isSwitchingDirection: Boolean = false,
    val static: LineStatic? = null,
    val live: LineLive? = null,
    val selectedStop: BusStop? = null,
    val panelMode: PanelMode = PanelMode.STATION_CARD,
    val followedBusId: String? = null,
    /** 单车跟随时返回到哪一级：从车辆列表进来回列表，从走向条点车进来回站点卡 */
    val followBackTo: PanelMode = PanelMode.STATION_CARD,
    val timetable: LineTimetable? = null,
    val isTimetableSheetOpen: Boolean = false,
    val errorMessage: String? = null,
    val isFavorite: Boolean = false,
    /** 收藏分组（「换分组」弹层用） */
    val favoriteGroups: List<FavoriteGroup> = emptyList(),
    /** 当前「线路 + 候车站」收藏所在分组；null = 不分组或没收藏 */
    val favoriteGroupId: String? = null,
    val isGroupPickerOpen: Boolean = false,
    val isReminderDialogOpen: Boolean = false,
    val preferredTransitCodeProvider: TransitCodeProvider = TransitCodeProvider.ASK_ALWAYS,
    val isTransitCodeSheetOpen: Boolean = false,
    /** 底栏「乘车码」圆钮显不显示（「我的」里的开关，和首页悬浮按钮同一个） */
    val showTransitCodeButton: Boolean = true,
    /** 走向条样式（「我的」全局设置）：横排只有横条，竖排是时间轴列表 */
    val railMode: RailMode = RailMode.Horizontal,
    /** 当前追踪会话（页面据此判断「本站是否正在追踪」） */
    val trackingSession: TrackingSessionState = TrackingSessionState(),
    /** 下车后可衔接的收藏路线 / 一起等（issue #79） */
    val followUpRoutes: List<FollowUpRouteOption> = emptyList(),
    /** 当前选中的下车后自动追踪路线 id；null = 不衔接 */
    val selectedFollowUpRouteId: String? = null,
    val isFollowUpPickerOpen: Boolean = false,
    val userMessages: List<LineUserMessage> = emptyList()
) {
    /** 当前选中的下车后自动追踪路线名；未选为 null */
    val selectedFollowUpRouteName: String?
        get() = followUpRoutes.firstOrNull { it.id == selectedFollowUpRouteId }?.name

    /** 正在追踪的就是这条线的这个候车站 */
    val isTrackingThisStop: Boolean
        get() = trackingSession.isActive &&
            static != null &&
            trackingSession.lineId == static.line.lineId &&
            trackingSession.targetOrder == selectedStop?.order

    /** 这个候车站正在「只追一辆车」时那辆车的 busId（issue #52）；没在追或没指定车为 null */
    val trackedPinnedBusId: String?
        get() = if (isTrackingThisStop) trackingSession.pinnedBusId else null

    /** 单车跟随里正在看的这辆车还能不能「追这辆车」：要有候车站，且车还没开过它 */
    val canTrackFollowedBus: Boolean
        get() {
            val stop = selectedStop ?: return false
            val bus = live?.buses?.firstOrNull { it.busId == followedBusId } ?: return false
            return bus.order <= stop.order
        }
}
