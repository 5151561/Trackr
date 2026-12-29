package com.trackr.ui.screens.routedetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackr.core.data.repository.RealtimeRepository
import com.trackr.core.data.repository.SettingsRepository
import com.trackr.core.data.repository.TrackingRepository
import com.trackr.core.data.route.RouteAlignmentService
import com.trackr.core.domain.arrival.ArrivalState
import com.trackr.core.domain.arrival.ArrivalText
import com.trackr.core.domain.coroutines.suspendRunCatching
import com.trackr.core.domain.math.CoordTransform
import com.trackr.core.domain.math.RouteProjectionMath
import com.trackr.core.domain.platform.TrackingController
import com.trackr.core.domain.tracking.WatchTogetherRoute
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusStop
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.CandidateLineRealtimeInfo
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.GroupCategory
import com.trackr.core.model.GroupTrackingSessionState
import com.trackr.core.model.LineOperatingState
import com.trackr.core.model.NearbyStop
import com.trackr.core.model.NearbyStopLineStatus
import com.trackr.core.model.ScheduledReminder
import com.trackr.core.model.TrackingSession
import com.trackr.core.model.TrackingTarget
import com.trackr.core.model.TransitCity
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg
import com.trackr.core.model.isPureSubwayStation
import com.trackr.data.repository.IRouteGroupRepository
import com.trackr.data.repository.IScheduledReminderRepository
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** 路线详情「修改某一程下车站」弹窗状态（issue #63） */
data class AlightStopPickerState(
    val groupId: String,
    val legIndex: Int,
    val lineName: String,
    val currentStopName: String,
    val currentStopOrder: Int,
    val isLoading: Boolean = true,
    val stops: List<BusStop> = emptyList(),
    val error: String? = null
)

/** 自动检测到的同程可直达候选线路 */
data class SuggestedCandidateLine(
    val candidate: CandidateLine,
    val directionEndStop: String = "",
    val rideStops: Int = 0
)

/** 路线详情「还可以坐别的线」弹窗状态：自动检测同起终点可直达线路，同时保留手动输入 */
data class AddLinePickerState(
    val groupId: String,
    val legIndex: Int,
    val fromStopName: String,
    val toStopName: String,
    val isLoading: Boolean = true,
    val suggestions: List<SuggestedCandidateLine> = emptyList(),
    val selectedLineIds: Set<String> = emptySet(),
    val error: String? = null
)

/**
 * 路线的实时到站与追踪：
 * 分组 ETA 刷新（路线变化后防抖 500 ms、新一轮取消旧一轮）、每程候选线的实时信息与「选中的线」、
 * 给某一程加候选线、开始 / 我上车了 / 下一程 / 结束追踪、临时追踪的路线。
 *
 * 由规划页和路线详情页共用一个应用级实例，保持追踪状态和选中候选线一致。
 */
@OptIn(FlowPreview::class)
class RouteDetailViewModel(
    private val groupRepository: IRouteGroupRepository,
    private val settings: SettingsRepository,
    private val realtime: RealtimeRepository,
    private val alignment: RouteAlignmentService,
    /** 追踪会话（换乘组视图、临时追踪卡读它） */
    private val trackingRepository: TrackingRepository,
    /** 追踪命令入口（开始 / 我已上车 / 下一程 / 结束） */
    private val trackingController: TrackingController,
    /** 定时提醒仓库（issue #79：收藏的一起等与路线定时提醒） */
    private val reminderRepository: IScheduledReminderRepository? = null,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    enableAutoRefresh: Boolean = true
) : ViewModel() {

    val supportsAutoStartReminders: Boolean
        get() = reminderRepository?.supportsAutoStart ?: true

    val trackingSessions: StateFlow<List<TrackingSession>> = trackingRepository.sessions

    companion object {
        /** 路线变化触发实时刷新的防抖 */
        const val ETA_REFRESH_DEBOUNCE_MS = 500L
        /** 路线详情 ETA 与对齐请求的最大并发数 */
        const val ETA_REFRESH_CONCURRENCY = 4
        /** 自动检测同程直达候选线时最多探测的经停线路数 */
        private const val MAX_DETECT_PROBE_LINES = 24

        internal fun normalizeLineName(name: String): String =
            name.trim().lowercase().removeSuffix("路")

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
    }

    val groups: StateFlow<List<TransitGroup>> = groupRepository.groups

    /** 正在追的换乘路线（同时追多项时取列表里第一份路线会话） */
    val activeGroupSession: StateFlow<GroupTrackingSessionState?> = trackingRepository.sessions
        .map { sessions -> groupSessionOf(sessions)?.toGroupSessionState() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * 正在追踪、但不在已保存列表里的路线（如规划页"开始追踪"的临时方案）。
     */
    val temporaryTrackingGroup: StateFlow<TransitGroup?> = combine(
        trackingRepository.sessions,
        groups
    ) { sessions, savedGroups ->
        // 中断待恢复的会话当作没在追踪
        val active = groupSessionOf(sessions) ?: return@combine null
        val group = active.group ?: return@combine null
        val session = active.toGroupSessionState() ?: return@combine null
        group.takeIf {
            !session.isCompleted && session.groupId == group.id && savedGroups.none { saved -> saved.id == group.id }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** 同时追多项时，路线相关的命令都作用在列表里第一份路线会话上 */
    private fun groupSessionOf(sessions: List<TrackingSession>): TrackingSession? =
        sessions.firstOrNull { !it.interrupted && it.group != null }

    private val groupSessionId: String?
        get() = groupSessionOf(trackingRepository.sessions.value)?.sessionId

    /** 找到对应某条路线（普通路线或收藏的一起等）的原始活跃追踪会话 */
    fun activeTrackingSessionForGroup(
        group: TransitGroup?,
        sessions: List<TrackingSession> = trackingRepository.sessions.value
    ): TrackingSession? = group?.let { matchingSessionFor(it, sessions) }

    /** 找到对应某条路线（普通路线或收藏的一起等）的活跃追踪会话 */
    fun activeSessionForGroup(group: TransitGroup?, sessions: List<TrackingSession> = trackingRepository.sessions.value): GroupTrackingSessionState? {
        if (group == null) return null
        val matched = matchingSessionFor(group, sessions) ?: return null
        return matched.toGroupSessionState() ?: GroupTrackingSessionState(
            groupId = group.id,
            groupName = group.name,
            activeLegIndex = 0,
            totalLegs = group.legs.size.coerceAtLeast(1),
            currentLeg = group.legs.firstOrNull(),
            trackingSessionState = matched.state,
            isCompleted = false
        )
    }

    private fun matchingSessionFor(group: TransitGroup, sessions: List<TrackingSession>): TrackingSession? {
        val live = sessions.filter { !it.interrupted && it.state.isActive }
        live.firstOrNull { it.group?.id == group.id }?.let { return it }
        if (!WatchTogetherRoute.isWatchRoute(group)) return null
        live.firstOrNull { it.watchTarget?.routeGroupId == group.id }?.let { return it }
        val expected = WatchTogetherRoute.watchTargetOf(group) ?: return null
        val expectedLines = expected.lines.map { it.lineId }.toSet()
        return live.firstOrNull { candidate ->
            val watch = candidate.watchTarget ?: return@firstOrNull false
            val sameStop = (expected.stopId.isNotBlank() && watch.stopId == expected.stopId) ||
                (expected.stopName.isNotBlank() && watch.stopName == expected.stopName)
            sameStop && watch.lines.map { it.lineId }.toSet() == expectedLines
        }
    }

    private fun sessionIdFor(group: TransitGroup?): String? =
        group?.let { matchingSessionFor(it, trackingRepository.sessions.value)?.sessionId } ?: groupSessionId

    private val _legRealtimeSummary = MutableStateFlow<Map<String, String>>(emptyMap())
    val legRealtimeSummary: StateFlow<Map<String, String>> = _legRealtimeSummary.asStateFlow()

    private val _candidateRealtimeMap = MutableStateFlow<Map<String, CandidateLineRealtimeInfo>>(emptyMap())
    val candidateRealtimeMap: StateFlow<Map<String, CandidateLineRealtimeInfo>> = _candidateRealtimeMap.asStateFlow()

    private val _userSelectedLines = MutableStateFlow<Map<String, String>>(emptyMap())

    /** 用户取消勾选的候选线（key = "${groupId}_${legIndex}" -> 被取消的 lineId 集合）；默认空 = 该程全部候选线一起等 */
    private val _excludedLinesByLeg = MutableStateFlow<Map<String, Set<String>>>(emptyMap())

    /** 每程参与一起等的候选线集合（key = "${groupId}_${legIndex}" -> 勾选的 lineId 集合；默认全选） */
    val selectedLineIdsByLeg: StateFlow<Map<String, Set<String>>> = combine(
        groups,
        _excludedLinesByLeg
    ) { groupList, excludedMap ->
        buildMap {
            for (group in groupList) {
                for (leg in group.legs) {
                    val legKey = "${group.id}_${leg.legIndex}"
                    val allIds = leg.candidateLines.map { it.lineId }.toSet()
                    val excluded = excludedMap[legKey].orEmpty()
                    val active = allIds - excluded
                    put(legKey, active.ifEmpty { allIds })
                }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val selectedLineKeys: StateFlow<Map<String, String>> = combine(
        groups,
        _candidateRealtimeMap,
        _userSelectedLines
    ) { groupList, realtimeMap, userSelected ->
        val result = mutableMapOf<String, String>()
        for (group in groupList) {
            for (leg in group.legs) {
                val legKey = "${group.id}_${leg.legIndex}"
                val userChoice = userSelected[legKey]
                if (userChoice != null && leg.candidateLines.any { it.lineId == userChoice }) {
                    result[legKey] = userChoice
                } else {
                    val fastestLine = leg.candidateLines
                        .mapNotNull { line ->
                            val info = realtimeMap["${group.id}_${leg.legIndex}_${line.lineId}"]
                                ?: realtimeMap["${line.lineId}_${line.toStopOrder}"]
                            if (info != null && info.stopsAway < Int.MAX_VALUE) line to info.stopsAway else null
                        }
                        .minByOrNull { it.second }?.first
                    result[legKey] = fastestLine?.lineId ?: leg.primaryLine?.lineId.orEmpty()
                }
            }
        }
        result
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** 实时刷新任务：新一轮开始时取消旧的一轮，避免旧结果覆盖新结果 */
    private var etaRefreshJob: Job? = null

    /** 修改下车站弹窗（issue #63） */
    private var alightStopsJob: Job? = null
    private var alightPickerResolvedCandidate: CandidateLine? = null
    private val _alightStopPicker = MutableStateFlow<AlightStopPickerState?>(null)
    val alightStopPicker: StateFlow<AlightStopPickerState?> = _alightStopPicker.asStateFlow()

    /** 「还可以坐别的线」弹窗：自动检测同起终点可直达线路 */
    private var addLineDetectJob: Job? = null
    private val _addLinePicker = MutableStateFlow<AddLinePickerState?>(null)
    val addLinePicker: StateFlow<AddLinePickerState?> = _addLinePicker.asStateFlow()

    /** 追踪相关的一次性提示（如未能对齐真实站序时） */
    private val _trackingMessage = MutableStateFlow<String?>(null)
    val trackingMessage: StateFlow<String?> = _trackingMessage.asStateFlow()

    /** 正在删除中的路线 id 集合，防止同一条路线并发重复删除 */
    private val _deletingGroupIds = MutableStateFlow<Set<String>>(emptySet())
    val deletingGroupIds: StateFlow<Set<String>> = _deletingGroupIds.asStateFlow()

    /** 路线删除成功的一次性事件（发出已删除的 groupId），无 replay 避免串到其他详情页 */
    private val _deletedGroupEvents = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val deletedGroupEvents: SharedFlow<String> = _deletedGroupEvents.asSharedFlow()

    fun clearTrackingMessage() {
        _trackingMessage.value = null
    }

    /**
     * 收藏分组（详情页「改分组」和「收藏」弹层用）。
     *
     * 必须在 [init] 之前初始化：`viewModelScope.launch` 跑在 `Dispatchers.Main.immediate` 上，
     * 构造期间就可能同步跑到用它（同 issue #20 线路页那次 NPE）。
     */
    val favoriteGroups: StateFlow<List<FavoriteGroup>> = groupRepository.favoriteGroups

    init {
        if (enableAutoRefresh) {
            viewModelScope.launch {
                // 防抖合并连续变更；新一轮开始时取消旧一轮（refreshRealtimeEta 内部也会取消上一个任务）
                groups.debounce(ETA_REFRESH_DEBOUNCE_MS).collectLatest { groupList ->
                    refreshRealtimeEta(groupList).join()
                }
            }
            // 换乘引擎的下车站定位辅助判定需要精度与定位时刻，由拿到 Location 的地方直接调用
            // TrackingController.updateUserFix；仓库里的纯经纬度不再转发（无法判断是否过期）
        }
    }

    fun selectCandidateLine(groupId: String, legIndex: Int, lineId: String) {
        _userSelectedLines.value = _userSelectedLines.value + ("${groupId}_${legIndex}" to lineId)
    }

    /** 切换某一程某条候选线是否参与一起等（至少保留 1 条） */
    fun toggleCandidateLine(groupId: String, legIndex: Int, lineId: String) {
        val group = groups.value.firstOrNull { it.id == groupId } ?: return
        val leg = group.legs.firstOrNull { it.legIndex == legIndex } ?: return
        val legKey = "${groupId}_${legIndex}"
        val allIds = leg.candidateLines.map { it.lineId }.toSet()
        if (lineId !in allIds) return
        val currentExcluded = _excludedLinesByLeg.value[legKey].orEmpty()
        val isCurrentlySelected = lineId !in currentExcluded
        if (isCurrentlySelected) {
            val remaining = allIds - currentExcluded - lineId
            if (remaining.isEmpty()) {
                _trackingMessage.value = "每一程至少保留 1 条候选线路"
                return
            }
            _excludedLinesByLeg.value = _excludedLinesByLeg.value + (legKey to (currentExcluded + lineId))
        } else {
            val nextExcluded = currentExcluded - lineId
            _excludedLinesByLeg.value = if (nextExcluded.isEmpty()) {
                _excludedLinesByLeg.value - legKey
            } else {
                _excludedLinesByLeg.value + (legKey to nextExcluded)
            }
        }
    }

    /**
     * 打开某一程的「修改下车站」弹窗（issue #63）：拉取当前选中线路的完整站表，过滤出上车站之后的站点供选择。
     */
    fun openAlightStopPicker(group: TransitGroup, legIndex: Int) {
        val leg = group.legs.firstOrNull { it.legIndex == legIndex } ?: return
        val selectedId = selectedLineKeys.value["${group.id}_${leg.legIndex}"]
        val candidate = leg.candidateLines.firstOrNull { it.lineId == selectedId } ?: leg.primaryLine
        if (candidate == null) {
            _trackingMessage.value = "这一程还没有候选线路，无法修改下车站"
            return
        }

        alightStopsJob?.cancel()
        alightPickerResolvedCandidate = candidate
        _alightStopPicker.value = AlightStopPickerState(
            groupId = group.id,
            legIndex = leg.legIndex,
            lineName = candidate.lineName,
            currentStopName = leg.toStopName,
            currentStopOrder = candidate.toStopOrder,
            isLoading = true
        )

        alightStopsJob = viewModelScope.launch(ioDispatcher) {
            val city = alignment.resolveCandidateCity(candidate, settings.selectedCity.value)
            val resolved = if (isSyntheticLine(candidate)) {
                alignment.findRealtimeLineMatch(
                    city = city,
                    lineName = candidate.lineName,
                    fromStopName = leg.fromStopName,
                    toStopName = leg.toStopName,
                    preferredDirection = candidate.direction
                ) ?: candidate
            } else {
                candidate
            }
            alightPickerResolvedCandidate = resolved

            val detail = suspendRunCatching {
                realtime.getLineDetail(
                    city = city,
                    lineId = resolved.lineId,
                    targetOrder = resolved.fromStopOrder.takeIf { it > 0 },
                    source = resolved.source,
                    lineNameHint = resolved.lineName,
                    directionHint = resolved.direction
                ).getOrNull()
            }.getOrNull()

            val allStops = detail?.stops.orEmpty().sortedBy { it.order }
            val fromOrder = resolved.fromStopOrder.takeIf { it > 0 }
                ?: allStops.firstOrNull {
                    RouteProjectionMath.coreStopName(it.name) == RouteProjectionMath.coreStopName(leg.fromStopName)
                }?.order
                ?: 0
            val selectableStops = allStops.filter { it.order > fromOrder }.ifEmpty { allStops }
            val currentOrder = selectableStops.firstOrNull {
                RouteProjectionMath.coreStopName(it.name) == RouteProjectionMath.coreStopName(leg.toStopName)
            }?.order ?: resolved.toStopOrder

            _alightStopPicker.value = AlightStopPickerState(
                groupId = group.id,
                legIndex = leg.legIndex,
                lineName = resolved.lineName,
                currentStopName = leg.toStopName,
                currentStopOrder = currentOrder,
                isLoading = false,
                stops = selectableStops,
                error = if (selectableStops.isEmpty()) "未获取到该线路的途经站点，请稍后重试" else null
            )
        }
    }

    fun dismissAlightStopPicker() {
        alightStopsJob?.cancel()
        alightPickerResolvedCandidate = null
        _alightStopPicker.value = null
    }

    /**
     * 更新某一程的下车站（issue #63）：只改本程的 `toStopName` / `toStopOrder` 及坐标，
     * 不改动后续换乘程的安排；改完后写回仓库并刷新 ETA。
     */
    fun updateLegAlightStop(groupId: String, legIndex: Int, stop: BusStop) {
        val resolvedCandidate = alightPickerResolvedCandidate
        dismissAlightStopPicker()

        viewModelScope.launch(ioDispatcher) {
            val group = groupRepository.getGroupById(groupId) ?: return@launch
            val selectedId = selectedLineKeys.value["${group.id}_$legIndex"]
            val updatedLegs = group.legs.map { leg ->
                if (leg.legIndex != legIndex) {
                    leg
                } else {
                    val targetLineId = selectedId ?: leg.primaryLine?.lineId
                    val updatedCandidates = leg.candidateLines.map { candidate ->
                        if (candidate.lineId == targetLineId) {
                            val base = resolvedCandidate ?: candidate
                            base.copy(
                                toStopOrder = stop.order,
                                endStopName = stop.name
                            )
                        } else {
                            candidate.copy(endStopName = stop.name)
                        }
                    }
                    val (gcjLat, gcjLng) = if (stop.wgsLat != 0.0 || stop.wgsLng != 0.0) {
                        CoordTransform.wgs84ToGcj02(stop.wgsLat, stop.wgsLng)
                    } else {
                        leg.toStopLat to leg.toStopLng
                    }
                    leg.copy(
                        toStopName = stop.name,
                        toStopId = stop.stopId,
                        toStopLat = gcjLat,
                        toStopLng = gcjLng,
                        candidateLines = updatedCandidates
                    )
                }
            }
            val updatedGroup = group.copy(legs = updatedLegs)
            suspendRunCatching { groupRepository.updateGroup(updatedGroup) }
                .onSuccess { refreshRealtimeEta(groupRepository.groups.value) }
                .onFailure { _trackingMessage.value = "下车站保存失败，请重试" }
        }
    }

    /**
     * 打开「还可以坐别的线」弹窗并自动检测可从本程上车站直达下车站的其他线路；
     * 若本程无下车站（一起等），则列出经停同一上车站的其他线路。
     */
    fun openAddLinePicker(group: TransitGroup, legIndex: Int) {
        val leg = group.legs.firstOrNull { it.legIndex == legIndex } ?: return
        addLineDetectJob?.cancel()
        _addLinePicker.value = AddLinePickerState(
            groupId = group.id,
            legIndex = leg.legIndex,
            fromStopName = leg.fromStopName,
            toStopName = leg.toStopName,
            isLoading = true
        )

        if (leg.fromStopId.isBlank() && leg.fromStopName.isBlank()) {
            _addLinePicker.value = _addLinePicker.value?.copy(isLoading = false)
            return
        }

        addLineDetectJob = viewModelScope.launch(ioDispatcher) {
            try {
                val city = leg.primaryLine?.let {
                    alignment.resolveCandidateCity(it, settings.selectedCity.value)
                } ?: settings.selectedCity.value

                val existingIds = leg.candidateLines.map { it.lineId }.filter { it.isNotBlank() }.toSet()
                val existingNames = leg.candidateLines.map { normalizeLineName(it.lineName) }.filter { it.isNotBlank() }.toSet()

                val platformsResult = fetchBoardingStopPlatforms(city, leg)
                val platforms = platformsResult.getOrNull().orEmpty()
                if (platforms.isEmpty()) {
                    _addLinePicker.value = _addLinePicker.value?.copy(
                        isLoading = false,
                        error = platformsResult.exceptionOrNull()?.message
                    )
                    return@launch
                }

                // 优先排包含已有候选线的物理站台（同侧同向），其余站台随后兜底
                val orderedPlatforms = platforms.sortedByDescending { platform ->
                    platform.lines.any { status ->
                        status.line.lineId in existingIds ||
                            normalizeLineName(status.line.name) in existingNames
                    }
                }

                val suggestions = if (leg.toStopName.isBlank()) {
                    val matchedPlatform = orderedPlatforms.firstOrNull { platform ->
                        platform.lines.any { status ->
                            status.line.lineId in existingIds ||
                                normalizeLineName(status.line.name) in existingNames
                        }
                    }
                    val sourcePlatforms = if (matchedPlatform != null) listOf(matchedPlatform) else orderedPlatforms
                    collectUniqueLineStatuses(sourcePlatforms, existingIds, existingNames).map { status ->
                        SuggestedCandidateLine(
                            candidate = CandidateLine(
                                cityId = city.cityId,
                                cityName = city.cityName,
                                lineId = status.line.lineId,
                                lineName = status.line.name,
                                source = status.line.source,
                                direction = status.line.direction,
                                fromStopOrder = status.targetOrder.coerceAtLeast(1),
                                toStopOrder = 0,
                                startStopName = status.line.startStop,
                                endStopName = status.line.endStop,
                                mygolbsCityCode = status.line.mygolbsCityCode.ifBlank { city.mygolbsCityCode }
                            ),
                            directionEndStop = status.line.endStop,
                            rideStops = 0
                        )
                    }
                } else {
                    detectDirectLinesBetweenStops(
                        city = city,
                        fromStopName = leg.fromStopName,
                        toStopName = leg.toStopName,
                        candidates = collectUniqueLineStatuses(orderedPlatforms, existingIds, existingNames)
                            .take(MAX_DETECT_PROBE_LINES)
                    )
                }

                _addLinePicker.value = _addLinePicker.value?.copy(
                    isLoading = false,
                    suggestions = suggestions,
                    error = null
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                _addLinePicker.value = _addLinePicker.value?.copy(
                    isLoading = false,
                    error = e.message
                )
            }
        }
    }

    fun toggleSuggestedLine(lineId: String) {
        val current = _addLinePicker.value ?: return
        val next = if (lineId in current.selectedLineIds) {
            current.selectedLineIds - lineId
        } else {
            current.selectedLineIds + lineId
        }
        _addLinePicker.value = current.copy(selectedLineIds = next)
    }

    fun dismissAddLinePicker() {
        addLineDetectJob?.cancel()
        _addLinePicker.value = null
    }

    /** 批量添加已对齐的自动检测候选线（无需再逐条按线路名重新搜索对齐） */
    fun addCandidateLinesToLeg(groupId: String, legIndex: Int, candidates: List<CandidateLine>) {
        if (candidates.isEmpty()) return
        viewModelScope.launch(ioDispatcher) {
            var addedAny = false
            var failed = false
            for (candidate in candidates) {
                suspendRunCatching {
                    groupRepository.addCandidateLineToLeg(groupId, legIndex, candidate)
                }.onSuccess {
                    addedAny = true
                }.onFailure {
                    failed = true
                }
            }
            if (addedAny) {
                refreshRealtimeEta(groupRepository.groups.value)
            }
            if (failed) {
                _trackingMessage.value = "添加候选线路失败，请重试"
            }
        }
    }

    private suspend fun fetchBoardingStopPlatforms(
        city: TransitCity,
        leg: TransitLeg
    ): Result<List<NearbyStop>> {
        val (fromWgsLat, fromWgsLng) = if (leg.fromStopLat != 0.0 && leg.fromStopLng != 0.0) {
            CoordTransform.gcj02ToWgs84(leg.fromStopLat, leg.fromStopLng)
        } else {
            0.0 to 0.0
        }
        val first = realtime.getStopDetail(
            city = city,
            stopId = leg.fromStopId.ifBlank { null },
            stopName = leg.fromStopName.ifBlank { null },
            stationLat = fromWgsLat.takeIf { it != 0.0 },
            stationLng = fromWgsLng.takeIf { it != 0.0 }
        )
        val firstStops = first.getOrNull().orEmpty()
            .filterNot { it.isPureSubwayStation }
            .ifEmpty { first.getOrNull().orEmpty() }
        if (firstStops.any { it.lines.isNotEmpty() }) {
            return Result.success(firstStops)
        }
        // 高德规划写入的 stopId 可能不被自定义实时源识别，回退按站名查一次
        if (leg.fromStopId.isNotBlank() && leg.fromStopName.isNotBlank()) {
            val fallback = realtime.getStopDetail(
                city = city,
                stopId = null,
                stopName = leg.fromStopName,
                stationLat = fromWgsLat.takeIf { it != 0.0 },
                stationLng = fromWgsLng.takeIf { it != 0.0 }
            )
            val fallbackStops = fallback.getOrNull().orEmpty()
                .filterNot { it.isPureSubwayStation }
                .ifEmpty { fallback.getOrNull().orEmpty() }
            if (fallbackStops.isNotEmpty()) {
                return Result.success(fallbackStops)
            }
        }
        return first.map { raw -> raw.filterNot { it.isPureSubwayStation }.ifEmpty { raw } }
    }

    private fun collectUniqueLineStatuses(
        platforms: List<NearbyStop>,
        existingIds: Set<String>,
        existingNames: Set<String>
    ): List<NearbyStopLineStatus> {
        val seenIds = mutableSetOf<String>()
        val result = mutableListOf<NearbyStopLineStatus>()
        for (platform in platforms) {
            for (status in platform.lines) {
                val id = status.line.lineId
                if (id.isBlank() || id in existingIds || !seenIds.add(id)) continue
                val normName = normalizeLineName(status.line.name)
                if (normName.isNotBlank() && normName in existingNames) continue
                result += status
            }
        }
        return result
    }

    private suspend fun detectDirectLinesBetweenStops(
        city: TransitCity,
        fromStopName: String,
        toStopName: String,
        candidates: List<NearbyStopLineStatus>
    ): List<SuggestedCandidateLine> = coroutineScope {
        if (candidates.isEmpty()) return@coroutineScope emptyList()
        val fromCore = RouteProjectionMath.coreStopName(fromStopName)
        val toCore = RouteProjectionMath.coreStopName(toStopName)
        if (fromCore.isBlank() || toCore.isBlank()) return@coroutineScope emptyList()

        val gate = Semaphore(ETA_REFRESH_CONCURRENCY)
        val matched = candidates.map { status ->
            async {
                val detail = gate.withPermit {
                    suspendRunCatching {
                        realtime.getLineDetail(
                            city = city,
                            lineId = status.line.lineId,
                            targetOrder = status.targetOrder.takeIf { it > 0 },
                            source = status.line.source,
                            lineNameHint = status.line.name,
                            directionHint = status.line.direction
                        ).getOrNull()
                    }.getOrNull()
                } ?: return@async null

                val stops = detail.stops.sortedBy { it.order }
                if (stops.isEmpty()) return@async null
                val matchedFrom = matchStopInList(stops, fromCore, preferredOrder = status.targetOrder)
                    ?: return@async null
                val downstream = stops.filter { it.order > matchedFrom.order }
                val matchedTo = matchStopInList(downstream, toCore)
                    ?: return@async null

                val lineId = detail.line.lineId.ifBlank { status.line.lineId }
                val lineName = detail.line.name.ifBlank { status.line.name }
                val directionEndStop = detail.line.endStop.ifBlank {
                    status.line.endStop.ifBlank { stops.lastOrNull()?.name.orEmpty() }
                }
                val rideStops = (matchedTo.order - matchedFrom.order).coerceAtLeast(1)
                SuggestedCandidateLine(
                    candidate = CandidateLine(
                        cityId = city.cityId,
                        cityName = city.cityName,
                        lineId = lineId,
                        lineName = lineName,
                        source = detail.line.source,
                        direction = detail.line.direction,
                        fromStopOrder = matchedFrom.order,
                        toStopOrder = matchedTo.order,
                        startStopName = matchedFrom.name,
                        endStopName = matchedTo.name,
                        mygolbsCityCode = detail.line.mygolbsCityCode
                            .ifBlank { status.line.mygolbsCityCode }
                            .ifBlank { city.mygolbsCityCode }
                    ),
                    directionEndStop = directionEndStop,
                    rideStops = rideStops
                )
            }
        }.awaitAll().filterNotNull()

        // 同一条线若因环线/多站台命中多次，保留站数更短的那条
        matched
            .sortedWith(compareBy<SuggestedCandidateLine> { it.rideStops }.thenBy { it.candidate.lineName })
            .distinctBy { normalizeLineName(it.candidate.lineName).ifBlank { it.candidate.lineId } }
    }

    fun addCandidateLineToLeg(groupId: String, legIndex: Int, candidateLine: CandidateLine) {
        viewModelScope.launch {
            val group = groupRepository.getGroupById(groupId)
            val leg = group?.legs?.getOrNull(legIndex)
            val alignedLine = if (leg != null) {
                val city = alignment.resolveCandidateCity(candidateLine, settings.selectedCity.value)
                val matched = alignment.findRealtimeLineMatch(
                    city = city,
                    lineName = candidateLine.lineName,
                    fromStopName = leg.fromStopName,
                    toStopName = leg.toStopName,
                    preferredDirection = candidateLine.direction
                )
                matched ?: candidateLine
            } else candidateLine

            suspendRunCatching {
                groupRepository.addCandidateLineToLeg(groupId, legIndex, alignedLine)
            }.onSuccess {
                refreshRealtimeEta(groupRepository.groups.value)
            }.onFailure {
                _trackingMessage.value = "添加候选线路失败，请重试"
            }
        }
    }

    /**
     * 启动整组全程自动换乘追踪。
     *
     * 启动前：
     * 1. 若候选线路为合成的（lineId 以 line_ 开头 / fromStopOrder>=toStopOrder / fromStopOrder<=0），
     *    先调用 [RouteAlignmentService.findRealtimeLineMatch] 对齐并把结果写回仓库（[IRouteGroupRepository.updateGroup]）；
     *    匹配不到则保持未对齐并通过 [trackingMessage] 提示，不使用假站序启动追踪。
     * 2. 追踪使用用户在卡片上选中的候选线路（[selectedLineIdsByLeg]）。
     */
    fun startGroupTracking(group: TransitGroup, startingLegIndex: Int = 0): Job =
        viewModelScope.launch {
            val alertThreshold = settings.alertThresholdStops.value
            // 收藏的一起等（1 程无下车站）：直接按一起等启动，不走单程合成线路对齐（issue #79）
            if (WatchTogetherRoute.isWatchRoute(group)) {
                val watchTarget = WatchTogetherRoute.watchTargetOf(group, alertThreshold)
                if (watchTarget == null) {
                    _trackingMessage.value = "【${group.name}】缺少有效候选线路，暂无法开启一起等。"
                    return@launch
                }
                startTracking(watchTarget)
                return@launch
            }

            val alignedGroup = ensureGroupAligned(group)

            // 若对齐后仍存在合成/无效站序的要追踪线路，则不启动，给出提示
            val selectedMulti = resolveSelectedLineIdsByLeg(alignedGroup)
            val startLeg = alignedGroup.legs.getOrNull(startingLegIndex.coerceIn(0, alignedGroup.legs.lastIndex))
            val startActiveIds = startLeg?.let { selectedMulti[it.legIndex] }.orEmpty().toSet()
            val startCandidates = startLeg?.candidateLines.orEmpty()
                .filter { startActiveIds.isEmpty() || it.lineId in startActiveIds }
                .ifEmpty { startLeg?.candidateLines.orEmpty() }
            val hasValidStartLine = startCandidates.any { line ->
                if (startLeg != null && WatchTogetherRoute.isWatchLeg(startLeg)) {
                    !line.lineId.startsWith("line_") && line.fromStopOrder > 0
                } else {
                    !isSyntheticLine(line)
                }
            }
            if (startCandidates.isEmpty() || !hasValidStartLine) {
                _trackingMessage.value = "未能对齐【${group.name}】的真实线路站序，暂无法开启追踪，请稍后重试或检查候选线路。"
                return@launch
            }

            startTracking(
                TrackingTarget.Route(
                    group = alignedGroup,
                    startLeg = startingLegIndex,
                    selectedLinesByLeg = selectedMulti,
                    alertThresholdStops = alertThreshold
                )
            )
        }

    private fun startTracking(target: TrackingTarget) {
        if (!trackingController.start(target)) {
            _trackingMessage.value = "没能开始追踪，请再试一次"
        }
    }

    /** 保存路线 / 一起等收藏的定时提醒（issue #79） */
    @OptIn(ExperimentalUuidApi::class)
    fun saveReminder(
        group: TransitGroup,
        hour: Int,
        minute: Int,
        daysOfWeek: Set<Int>,
        autoStartTracking: Boolean,
        endHour: Int? = null,
        endMinute: Int? = null
    ) {
        val repo = reminderRepository ?: return
        repo.unavailableReason?.let { _trackingMessage.value = it; return }
        val firstLeg = group.legs.firstOrNull() ?: return
        val primary = firstLeg.primaryLine
        val city = settings.selectedCity.value
        val isWatch = WatchTogetherRoute.isWatchRoute(group)
        val summaryEnd = if (isWatch) {
            firstLeg.candidateLines.joinToString("、") { it.lineName }
        } else {
            group.destinationStopName.ifBlank { primary?.endStopName.orEmpty() }
        }
        val reminder = ScheduledReminder(
            id = Uuid.random().toString(),
            hour = hour,
            minute = minute,
            daysOfWeek = daysOfWeek,
            cityId = primary?.cityId?.ifBlank { city.cityId } ?: city.cityId,
            cityName = primary?.cityName?.ifBlank { city.cityName } ?: city.cityName,
            lineId = primary?.lineId.orEmpty(),
            lineName = group.name.ifBlank { primary?.lineName.orEmpty() },
            direction = primary?.direction ?: 0,
            endStopName = summaryEnd,
            targetStopId = firstLeg.fromStopId,
            targetStopName = firstLeg.fromStopName,
            targetOrder = primary?.fromStopOrder ?: 0,
            totalStops = primary?.toStopOrder?.takeIf { it > 0 } ?: (primary?.fromStopOrder ?: 0),
            dataSourceType = primary?.source ?: DataSourceType.CUSTOM,
            mygolbsCityCode = primary?.mygolbsCityCode ?: city.mygolbsCityCode,
            autoStartLiveTracking = autoStartTracking,
            routeGroupId = group.id,
            endHour = if (autoStartTracking) endHour else null,
            endMinute = if (autoStartTracking) endMinute else null
        )
        viewModelScope.launch {
            try {
                repo.saveReminder(reminder)
                _trackingMessage.value = "已设好定时提醒：${reminder.formatTimeRange()}（${reminder.formatRepeatSummary()}）"
            } catch (error: Exception) {
                if (error is kotlinx.coroutines.CancellationException) throw error
                _trackingMessage.value = error.message ?: "提醒保存失败，请重试"
            }
        }
    }

    /** 手动确认“我已上车”，跳过等车阶段 */
    fun confirmBoarded(group: TransitGroup? = null) {
        trackingController.confirmBoarded(sessionIdFor(group))
    }

    /** 手动跳到下一程（乘车阶段使用） */
    fun switchToNextLeg(group: TransitGroup? = null) {
        trackingController.switchToNextLeg(sessionIdFor(group))
    }

    /** 判断候选线路是否为合成/未对齐（合成 id / 非法站序）。和对齐时的判断不同（多一条 fromStopOrder <= 0），原样保留 */
    private fun isSyntheticLine(line: CandidateLine): Boolean =
        line.lineId.startsWith("line_") || line.fromStopOrder <= 0 || line.fromStopOrder >= line.toStopOrder

    /**
     * 对齐该组内所有合成线路；仅当该组已保存在仓库时才写回（临时追踪的方案只在内存里，不能借此写进收藏）。
     * 若无需对齐则原样返回。
     */
    private suspend fun ensureGroupAligned(group: TransitGroup): TransitGroup {
        val needsAlign = group.legs.any { leg -> leg.candidateLines.any { isSyntheticLine(it) } }
        if (!needsAlign) return group
        val aligned = alignment.alignTransitGroupWithRealtimeSource(group)
        val isSaved = groupRepository.groups.value.any { it.id == group.id }
        if (aligned != group && isSaved) {
            suspendRunCatching { groupRepository.updateGroup(aligned) }
        }
        return aligned
    }

    /** 从 selectedLineIdsByLeg 解析每程参与一起等的候选线列表（legIndex -> lineIds） */
    private fun resolveSelectedLineIdsByLeg(group: TransitGroup): Map<Int, List<String>> {
        val multi = selectedLineIdsByLeg.value
        val result = mutableMapOf<Int, List<String>>()
        for (leg in group.legs) {
            val legKey = "${group.id}_${leg.legIndex}"
            val allowed = multi[legKey]
            val picked = if (!allowed.isNullOrEmpty()) {
                leg.candidateLines.filter { it.lineId in allowed }.map { it.lineId }
            } else {
                leg.candidateLines.map { it.lineId }
            }
            if (picked.isNotEmpty()) {
                result[leg.legIndex] = picked
            }
        }
        return result
    }

    /** 从 selectedLineKeys 解析每程选中的 lineId（legIndex -> lineId） */
    private fun resolveSelectedLineIds(group: TransitGroup): Map<Int, String> {
        val keys = selectedLineKeys.value
        val result = mutableMapOf<Int, String>()
        for (leg in group.legs) {
            val chosen = keys["${group.id}_${leg.legIndex}"]
            if (chosen != null && leg.candidateLines.any { it.lineId == chosen }) {
                result[leg.legIndex] = chosen
            }
        }
        return result
    }

    /**
     * 停止换乘追踪
     */
    fun stopGroupTracking(group: TransitGroup? = null) {
        // 没有正在追的路线时什么都不做，别把别的追踪一起停掉
        trackingController.stopTracking(sessionIdFor(group) ?: return)
    }

    // ---- 路线详情页：改名、改分组、生成返程、删除、临时方案存成收藏 ----

    /** 改路线名 */
    fun renameGroup(groupId: String, name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch(ioDispatcher) {
            val group = groupRepository.getGroupById(groupId) ?: return@launch
            if (group.name == trimmed) return@launch
            suspendRunCatching {
                groupRepository.updateGroup(group.copy(name = trimmed))
            }.onFailure {
                _trackingMessage.value = "保存失败，请重试"
            }
        }
    }

    /** 放到某个收藏分组；null = 不分组 */
    fun moveGroupToFavoriteGroup(groupId: String, favoriteGroupId: String?) {
        viewModelScope.launch(ioDispatcher) {
            val group = groupRepository.getGroupById(groupId) ?: return@launch
            if (group.customGroupId == favoriteGroupId) return@launch
            suspendRunCatching {
                groupRepository.updateGroup(
                    group.copy(
                        customGroupId = favoriteGroupId,
                        category = if (favoriteGroupId == null) GroupCategory.CUSTOM else group.category
                    )
                )
            }.onFailure {
                _trackingMessage.value = "分组修改失败，请重试"
            }
        }
    }

    /** 地图临时方案存成收藏（可同时改名字、放到分组） */
    fun saveTemporaryGroup(groupId: String, name: String, favoriteGroupId: String?) {
        viewModelScope.launch(ioDispatcher) {
            suspendRunCatching {
                groupRepository.saveOrConvertTemporaryGroup(
                    groupId = groupId,
                    newName = name.trim().ifEmpty { null },
                    customGroupId = favoriteGroupId
                )
            }.onFailure {
                _trackingMessage.value = "保存收藏失败，请重试"
            }
        }
    }

    fun deleteGroup(groupId: String) {
        while (true) {
            val current = _deletingGroupIds.value
            if (groupId in current) return
            if (_deletingGroupIds.compareAndSet(current, current + groupId)) break
        }
        viewModelScope.launch(ioDispatcher) {
            try {
                suspendRunCatching {
                    groupRepository.deleteGroup(groupId)
                }.onSuccess {
                    _trackingMessage.value = null
                    _deletedGroupEvents.emit(groupId)
                }.onFailure {
                    _trackingMessage.value = "删除失败，请重试"
                }
            } finally {
                _deletingGroupIds.update { it - groupId }
            }
        }
    }

    fun createReverseGroup(group: TransitGroup) {
        viewModelScope.launch(ioDispatcher) {
            val targetGroupId = when (group.customGroupId) {
                "commute" -> "home"
                "home" -> "commute"
                else -> group.customGroupId ?: if (group.category == GroupCategory.COMMUTE) "home" else null
            }
            val reversed = alignment.buildReverseTransitGroup(group, targetGroupId)
            suspendRunCatching {
                groupRepository.addGroup(reversed)
            }.onFailure {
                _trackingMessage.value = "生成返程失败，请重试"
            }
        }
    }

    /**
     * 刷新路线中所有候选线路在途车辆实时状态并聚合计算最先到站线路。
     * 新一轮刷新会取消上一轮尚未完成的刷新，避免旧结果覆盖新结果。
     */
    fun refreshRealtimeEta(groupList: List<TransitGroup> = groups.value): Job {
        etaRefreshJob?.cancel()
        val job = viewModelScope.launch(ioDispatcher) {
            refreshRealtimeEtaInternal(groupList)
        }
        etaRefreshJob = job
        return job
    }

    private suspend fun refreshRealtimeEtaInternal(groupList: List<TransitGroup>): Unit = coroutineScope {
            val gate = Semaphore(ETA_REFRESH_CONCURRENCY)
            val alignmentTasks = buildList {
                for (group in groupList) {
                    if (WatchTogetherRoute.isWatchRoute(group)) continue
                    for (leg in group.legs) {
                        for (candidate in leg.candidateLines) {
                            if (candidate.lineId.startsWith("line_") || candidate.fromStopOrder >= candidate.toStopOrder) {
                                val key = "${group.id}_${leg.legIndex}_${candidate.lineId}"
                                add(async {
                                    key to gate.withPermit { alignment.alignSyntheticCandidateCached(leg, candidate) }
                                })
                            }
                        }
                    }
                }
            }
            val candidateAlignmentMap = alignmentTasks.awaitAll()
                .mapNotNull { (key, matched) -> matched?.let { key to it } }
                .toMap()

            val allCandidates = groupList
                .flatMap { g ->
                    g.legs.flatMap { leg ->
                        leg.candidateLines.map { c ->
                            candidateAlignmentMap["${g.id}_${leg.legIndex}_${c.lineId}"] ?: c
                        }
                    }
                }

            if (allCandidates.isEmpty()) return@coroutineScope

            data class QueryKey(
                val cityId: String,
                val cityName: String,
                val lineId: String,
                val targetOrder: Int,
                val source: DataSourceType,
                val lineName: String,
                val direction: Int
            )

            val uniqueQueries = allCandidates.map { candidate ->
                val targetOrder = if (candidate.fromStopOrder > 0) candidate.fromStopOrder else candidate.toStopOrder
                QueryKey(
                    cityId = candidate.cityId,
                    cityName = candidate.cityName,
                    lineId = candidate.lineId,
                    targetOrder = targetOrder,
                    source = candidate.source,
                    lineName = candidate.lineName,
                    direction = candidate.direction
                )
            }.distinctBy { "${it.lineId}_${it.targetOrder}" }

            val detailResults = uniqueQueries.map { query ->
                async {
                    val city = TransitCity(cityId = query.cityId, cityName = query.cityName)
                    // 只走 realtime 一条路径，限流并发避免请求风暴
                    val detail: BusLineDetail? = gate.withPermit {
                        suspendRunCatching {
                            realtime.getLineDetail(
                                city = city,
                                lineId = query.lineId,
                                targetOrder = query.targetOrder,
                                source = query.source,
                                lineNameHint = query.lineName,
                                directionHint = query.direction
                            ).getOrNull()
                        }.getOrNull()
                    }
                    "${query.lineId}_${query.targetOrder}" to detail
                }
            }.awaitAll().toMap()

            val fullRefresh = groupList.size >= groups.value.size
            val updatedCandidateMap = if (fullRefresh) mutableMapOf() else _candidateRealtimeMap.value.toMutableMap()
            val updatedSummaryMap = if (fullRefresh) mutableMapOf() else _legRealtimeSummary.value.toMutableMap()

            for (group in groupList) {
                for (leg in group.legs) {
                    val legCandidates = leg.candidateLines
                    if (legCandidates.isEmpty()) continue

                    val parsedInfos = legCandidates.map { candidate ->
                        val effectiveCandidate = candidateAlignmentMap["${group.id}_${leg.legIndex}_${candidate.lineId}"] ?: candidate
                        val targetOrder = if (effectiveCandidate.fromStopOrder > 0) effectiveCandidate.fromStopOrder else effectiveCandidate.toStopOrder
                        val detail = detailResults["${effectiveCandidate.lineId}_${targetOrder}"]

                        val rideStops = (effectiveCandidate.toStopOrder - effectiveCandidate.fromStopOrder).coerceAtLeast(0)
                        val directionText = detail?.line?.endStop?.takeIf { it.isNotBlank() }?.let { "${it}方向" }
                            ?: effectiveCandidate.endStopName.takeIf { it.isNotBlank() }?.let { "${it}方向" }
                            ?: ""

                        if (detail != null) {
                            val candidateBuses = detail.buses.filter { it.order <= targetOrder }
                            val nearest = candidateBuses.maxByOrNull { it.order.toFloat() + it.segmentProgress }
                            if (nearest != null) {
                                val stopsLeft = (targetOrder - nearest.order).coerceAtLeast(0)
                                // 到站口径统一走 ArrivalRules（ETA 1..45 秒、坐标缺失不信插值），文字走 ArrivalText
                                val arrivalState = ArrivalText.stateForBus(targetOrder, nearest)
                                val isArrived = arrivalState is ArrivalState.Arriving
                                val etaMinutes = ArrivalText.minutesOf(nearest.etaSeconds) ?: (stopsLeft * 2).coerceAtLeast(1)
                                val etaText = ArrivalText.format(arrivalState).short
                                val shortChipEta = if (isArrived) "已到站" else "${stopsLeft}站"

                                CandidateLineRealtimeInfo(
                                    lineId = candidate.lineId,
                                    lineName = candidate.lineName,
                                    etaText = etaText,
                                    shortChipEta = shortChipEta,
                                    stopsAway = stopsLeft,
                                    estimatedMinutes = etaMinutes,
                                    directionText = directionText,
                                    vehiclePlate = nearest.friendlyPlate,
                                    rideStopsCount = rideStops,
                                    isFastest = false
                                )
                            } else {
                                // 没车时按线路的运营状态写，别一律写成「等待发车」：
                                // 末班之后统一显示「末班已过」。
                                val serviceText = when (detail.operatingState) {
                                    LineOperatingState.ENDED -> "末班已过"
                                    LineOperatingState.WAITING -> "等待发车"
                                    LineOperatingState.SUSPENDED -> "暂停运营"
                                    LineOperatingState.NO_REALTIME -> "未开通实时"
                                    LineOperatingState.RUNNING ->
                                        detail.statusDescription.ifBlank { "暂无在途车辆" }
                                }
                                val chipText = when (detail.operatingState) {
                                    LineOperatingState.ENDED -> "末班已过"
                                    LineOperatingState.WAITING -> "等待发车"
                                    LineOperatingState.SUSPENDED -> "暂停运营"
                                    LineOperatingState.NO_REALTIME -> "未开通"
                                    LineOperatingState.RUNNING -> "等待发车"
                                }
                                CandidateLineRealtimeInfo(
                                    lineId = candidate.lineId,
                                    lineName = candidate.lineName,
                                    etaText = serviceText,
                                    shortChipEta = chipText,
                                    stopsAway = Int.MAX_VALUE,
                                    estimatedMinutes = Int.MAX_VALUE,
                                    directionText = directionText,
                                    vehiclePlate = "",
                                    rideStopsCount = rideStops,
                                    isFastest = false
                                )
                            }
                        } else {
                            CandidateLineRealtimeInfo(
                                lineId = candidate.lineId,
                                lineName = candidate.lineName,
                                etaText = "等待调度发车",
                                shortChipEta = "等待发车",
                                stopsAway = Int.MAX_VALUE,
                                estimatedMinutes = Int.MAX_VALUE,
                                directionText = directionText,
                                vehiclePlate = "",
                                rideStopsCount = rideStops,
                                isFastest = false
                            )
                        }
                    }

                    val minStops = parsedInfos
                        .filter { it.stopsAway < Int.MAX_VALUE }
                        .minOfOrNull { it.stopsAway }

                    val fastestLineId = if (minStops != null) {
                        parsedInfos.find { it.stopsAway == minStops }?.lineId
                    } else null

                    parsedInfos.forEachIndexed { idx, info ->
                        val candidate = legCandidates[idx]
                        val effective = candidateAlignmentMap["${group.id}_${leg.legIndex}_${candidate.lineId}"] ?: candidate
                        val isFastest = (info.lineId == fastestLineId)
                        val finalInfo = info.copy(isFastest = isFastest)

                        val candidateLegKey = "${group.id}_${leg.legIndex}_${candidate.lineId}"
                        val candidateLineKey = "${candidate.lineId}_${candidate.toStopOrder}"
                        val sameLine = candidate.lineId == effective.lineId
                        val sameOrder = candidate.toStopOrder == effective.toStopOrder

                        // 始终保留原始 key，UI 侧会按原始候选项查询
                        updatedCandidateMap[candidateLegKey] = finalInfo
                        updatedCandidateMap[candidateLineKey] = finalInfo
                        updatedSummaryMap[candidateLineKey] = finalInfo.etaText

                        // 对齐后的 key 仅在真正不同时才额外写入，避免同 key 重复赋值
                        if (!sameLine) {
                            updatedCandidateMap["${group.id}_${leg.legIndex}_${effective.lineId}"] = finalInfo
                        }
                        if (!sameLine || !sameOrder) {
                            updatedCandidateMap["${effective.lineId}_${effective.toStopOrder}"] = finalInfo
                            updatedSummaryMap["${effective.lineId}_${effective.toStopOrder}"] = finalInfo.etaText
                        }
                    }
                }
            }

            _candidateRealtimeMap.value = updatedCandidateMap
            _legRealtimeSummary.value = updatedSummaryMap
        }
}
