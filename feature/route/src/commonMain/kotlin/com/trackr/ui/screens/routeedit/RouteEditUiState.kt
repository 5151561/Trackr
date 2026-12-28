package com.trackr.ui.screens.routeedit

import com.trackr.core.model.BusStop
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.FavoriteStation
import com.trackr.core.model.NearbyStop

/** 草稿中的站点信息（坐标统一为 WGS-84） */
data class DraftStop(
    val stopId: String,
    val name: String,
    val physicalStId: String? = null,
    val namesakeStId: String? = null,
    val wgsLat: Double = 0.0,
    val wgsLng: Double = 0.0
)

/** 草稿中的单程段 */
data class DraftLeg(
    val key: String,
    val fromStop: DraftStop? = null,
    val candidateLines: List<CandidateLine> = emptyList(),
    val toStop: DraftStop? = null
)

/** 多条候选线在上车站之后共同途经的下车站选项 */
data class CommonDownstreamStop(
    val stop: BusStop,
    val perLineOrders: Map<String, Int>,
    val minRideStops: Int,
    val maxRideStops: Int
)

/** 编辑页当前展开的底部选单（同一时刻最多一个） */
sealed interface RouteEditSheet {
    /** 选上车站：支持搜索、附近站、收藏站 */
    data class StopPicker(
        val legIndex: Int,
        val query: String = "",
        val isSearching: Boolean = false,
        val searchResults: List<NearbyStop> = emptyList(),
        val nearbyStops: List<NearbyStop> = emptyList(),
        val favoriteStations: List<FavoriteStation> = emptyList(),
        val error: String? = null
    ) : RouteEditSheet

    /** 勾选经停上车站的 1..N 条候选线（支持同名多站台/方向切换；已有下车站时自动筛出可直达线路） */
    data class LinePicker(
        val legIndex: Int,
        val stopName: String,
        val targetAlightStopName: String? = null,
        val filterByAlightStop: Boolean = false,
        val isFilteringDirectLines: Boolean = false,
        /** 可从上车站顺向直达 targetAlightStopName 的线路：lineId -> (fromOrder, toOrder) */
        val directLineOrders: Map<String, Pair<Int, Int>> = emptyMap(),
        val isLoading: Boolean = true,
        val isSwitchingPlatform: Boolean = false,
        val platforms: List<NearbyStop> = emptyList(),
        val platformLabels: List<String> = emptyList(),
        val selectedPlatformIndex: Int = 0,
        val selectedLineIds: Set<String> = emptySet(),
        val error: String? = null
    ) : RouteEditSheet

    /** 选所选候选线的共同下游下车站（最后一程允许不设） */
    data class AlightPicker(
        val legIndex: Int,
        val isLastLeg: Boolean,
        val isLoading: Boolean = true,
        val isReversing: Boolean = false,
        val directionSummary: String = "",
        val canReverseDirection: Boolean = false,
        val options: List<CommonDownstreamStop> = emptyList(),
        val currentStopName: String = "",
        val error: String? = null
    ) : RouteEditSheet
}

/** 自建 / 编辑多段路线页面状态 */
data class RouteEditUiState(
    val isEditing: Boolean = false,
    val routeName: String = "",
    val selectedFavoriteGroupId: String? = null,
    val favoriteGroups: List<FavoriteGroup> = emptyList(),
    val legs: List<DraftLeg> = emptyList(),
    internal val reversingLeg: DraftLeg? = null,
    val sheet: RouteEditSheet? = null,
    val isSaving: Boolean = false,
    val message: String? = null,
    val savedGroupId: String? = null
) {
    // 换向跟随原草稿移动。改站、改线或删除后，旧请求不再代表当前草稿。
    val reversingLegIndex: Int? = reversingLeg?.let { draft ->
        legs.indexOfFirst { it.key == draft.key }.takeIf { it >= 0 && legs[it] == draft }
    }
}

/** 自建 / 编辑多段路线页面事件 */
sealed interface RouteEditEvent {
    data object Back : RouteEditEvent
    data class UpdateName(val name: String) : RouteEditEvent
    data class SelectFavoriteGroup(val groupId: String?) : RouteEditEvent
    data object AddLeg : RouteEditEvent
    data class RemoveLeg(val legIndex: Int) : RouteEditEvent
    data class MoveLegUp(val legIndex: Int) : RouteEditEvent
    data class MoveLegDown(val legIndex: Int) : RouteEditEvent

    data class OpenStopPicker(val legIndex: Int) : RouteEditEvent
    data class UpdateStopQuery(val query: String) : RouteEditEvent
    data class PickBoardStop(val legIndex: Int, val stop: DraftStop) : RouteEditEvent

    data class OpenLinePicker(val legIndex: Int) : RouteEditEvent
    data class SelectPlatform(val platformIndex: Int) : RouteEditEvent
    data class SetLinePickerFilterByAlight(val enabled: Boolean) : RouteEditEvent
    data class ToggleCandidateLine(val lineId: String) : RouteEditEvent
    data object ConfirmLinePicker : RouteEditEvent
    data class RemoveCandidateLine(val legIndex: Int, val lineId: String) : RouteEditEvent
    data class ReverseLegDirection(val legIndex: Int) : RouteEditEvent

    data class OpenAlightPicker(val legIndex: Int) : RouteEditEvent
    data class PickAlightStop(val legIndex: Int, val option: CommonDownstreamStop) : RouteEditEvent
    data class ClearAlightStop(val legIndex: Int) : RouteEditEvent

    data object DismissSheet : RouteEditEvent
    data object Save : RouteEditEvent
    data object ClearMessage : RouteEditEvent
}
