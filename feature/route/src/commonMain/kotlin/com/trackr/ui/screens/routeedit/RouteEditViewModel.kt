package com.trackr.ui.screens.routeedit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackr.core.data.repository.FavoritesRepository
import com.trackr.core.data.repository.RealtimeRepository
import com.trackr.core.data.repository.SettingsRepository
import com.trackr.core.data.repository.UserLocationStore
import com.trackr.core.domain.coroutines.suspendRunCatching
import com.trackr.core.domain.math.CoordTransform
import com.trackr.core.domain.math.RouteProjectionMath
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusStop
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.GroupCategory
import com.trackr.core.model.NearbyStop
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg
import com.trackr.core.model.isPureSubwayStation
import com.trackr.data.repository.IRouteGroupRepository
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * 自建 / 编辑多段路线 ViewModel（全在 commonMain）。
 *
 * 搭建流：选上车站（搜索 / 附近站 / 收藏站）→ 勾选 1..N 条经过该站的候选线 → 选共同下游下车站（最后一程可选不设）；
 * 添加下一程时自动把上一程下车站预填为新程上车站（支持改选步行换乘站）。
 */
@OptIn(ExperimentalUuidApi::class)
class RouteEditViewModel(
    private val editingGroupId: String?,
    private val groupRepository: IRouteGroupRepository,
    private val favoritesRepository: FavoritesRepository,
    private val realtime: RealtimeRepository,
    private val settings: SettingsRepository,
    private val userLocationStore: UserLocationStore,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {

    private var legSeq = 0
    private fun nextLegKey(): String = "draft_leg_${legSeq++}"

    private val initialGroup: TransitGroup? = editingGroupId?.let { groupRepository.getGroupById(it) }

    private val _uiState = MutableStateFlow(buildInitialState())
    val uiState: StateFlow<RouteEditUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null
    private var stopDetailJob: Job? = null
    private var directLineFilterJob: Job? = null
    private var alightJob: Job? = null
    private var reverseJob: Job? = null
    private var nearbyStopsCache: List<NearbyStop> = emptyList()
    /** 从选站列表中记住的同站其他站台（避免某些数据源 getStopDetail 按 stopId 只返回单侧站台时丢失另一方向） */
    private val siblingPlatformsByLegKey = mutableMapOf<String, List<NearbyStop>>()
    /** 已拉取过的线路详情缓存，供「换向」直接读取 reverseDirection */
    private val lineDetailsCache = mutableMapOf<String, BusLineDetail>()

    init {
        viewModelScope.launch {
            groupRepository.favoriteGroups.collect { groups ->
                _uiState.update { it.copy(favoriteGroups = groups) }
            }
        }
        prefetchNearbyStops()
    }

    private fun buildInitialState(): RouteEditUiState {
        val existing = initialGroup
        val legs = if (existing != null && existing.legs.isNotEmpty()) {
            existing.legs.map { leg ->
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
        } else {
            listOf(DraftLeg(key = nextLegKey()))
        }
        return RouteEditUiState(
            isEditing = existing != null,
            routeName = existing?.name.orEmpty(),
            selectedFavoriteGroupId = existing?.customGroupId,
            favoriteGroups = groupRepository.favoriteGroups.value,
            legs = legs
        )
    }

    private fun prefetchNearbyStops() {
        val loc = userLocationStore.userLocation.value ?: return
        val city = settings.selectedCity.value
        if (city.cityId.isBlank()) return
        viewModelScope.launch(ioDispatcher) {
            val result = suspendRunCatching {
                realtime.getNearbyStops(city = city, wgsLat = loc.first, wgsLng = loc.second, limit = 8).getOrNull()
            }.getOrNull().orEmpty().filterNot { it.isPureSubwayStation }
            nearbyStopsCache = result
            _uiState.update { state ->
                val picker = state.sheet as? RouteEditSheet.StopPicker ?: return@update state
                state.copy(sheet = picker.copy(nearbyStops = result))
            }
        }
    }

    fun onEvent(event: RouteEditEvent) {
        when (event) {
            RouteEditEvent.Back -> Unit
            is RouteEditEvent.UpdateName -> _uiState.update { it.copy(routeName = event.name) }
            is RouteEditEvent.SelectFavoriteGroup -> _uiState.update { it.copy(selectedFavoriteGroupId = event.groupId) }
            RouteEditEvent.AddLeg -> addLeg()
            is RouteEditEvent.RemoveLeg -> removeLeg(event.legIndex)
            is RouteEditEvent.MoveLegUp -> moveLeg(event.legIndex, event.legIndex - 1)
            is RouteEditEvent.MoveLegDown -> moveLeg(event.legIndex, event.legIndex + 1)
            is RouteEditEvent.OpenStopPicker -> openStopPicker(event.legIndex)
            is RouteEditEvent.UpdateStopQuery -> updateStopQuery(event.query)
            is RouteEditEvent.PickBoardStop -> pickBoardStop(event.legIndex, event.stop)
            is RouteEditEvent.OpenLinePicker -> openLinePicker(event.legIndex)
            is RouteEditEvent.SelectPlatform -> selectPlatform(event.platformIndex)
            is RouteEditEvent.SetLinePickerFilterByAlight -> setLinePickerFilterByAlight(event.enabled)
            is RouteEditEvent.ToggleCandidateLine -> toggleCandidateLine(event.lineId)
            RouteEditEvent.ConfirmLinePicker -> confirmLinePicker()
            is RouteEditEvent.RemoveCandidateLine -> removeCandidateLine(event.legIndex, event.lineId)
            is RouteEditEvent.ReverseLegDirection -> reverseLegDirection(event.legIndex)
            is RouteEditEvent.OpenAlightPicker -> openAlightPicker(event.legIndex)
            is RouteEditEvent.PickAlightStop -> pickAlightStop(event.legIndex, event.option)
            is RouteEditEvent.ClearAlightStop -> clearAlightStop(event.legIndex)
            RouteEditEvent.DismissSheet -> dismissSheet()
            RouteEditEvent.Save -> save()
            RouteEditEvent.ClearMessage -> _uiState.update { it.copy(message = null) }
        }
    }

    private fun addLeg() {
        val currentLegs = _uiState.value.legs
        val last = currentLegs.lastOrNull()
        if (last != null && last.toStop == null) {
            _uiState.update { it.copy(message = "请先为第 ${currentLegs.size} 程选择换乘下车站，再添加下一程") }
            if (last.candidateLines.isNotEmpty()) {
                openAlightPicker(currentLegs.lastIndex)
            }
            return
        }
        val inheritedStop = last?.toStop
        val newLeg = DraftLeg(key = nextLegKey(), fromStop = inheritedStop)
        val newIndex = currentLegs.size
        _uiState.update { it.copy(legs = it.legs + newLeg) }
        if (inheritedStop != null) {
            openLinePicker(newIndex)
        } else {
            openStopPicker(newIndex)
        }
    }

    private fun removeLeg(legIndex: Int) {
        _uiState.update { state ->
            if (state.legs.size <= 1 || legIndex !in state.legs.indices) return@update state
            state.copy(legs = state.legs.filterIndexed { i, _ -> i != legIndex })
        }
    }

    private fun moveLeg(from: Int, to: Int) {
        _uiState.update { state ->
            if (from !in state.legs.indices || to !in state.legs.indices) return@update state
            val legs = state.legs.toMutableList()
            legs.add(to, legs.removeAt(from))
            state.copy(legs = legs)
        }
    }

    private fun openStopPicker(legIndex: Int) {
        searchJob?.cancel()
        val cityId = settings.selectedCity.value.cityId
        val favStations = favoritesRepository.favoriteStations.value.filter {
            cityId.isBlank() || it.cityId == cityId
        }
        _uiState.update {
            it.copy(
                sheet = RouteEditSheet.StopPicker(
                    legIndex = legIndex,
                    nearbyStops = nearbyStopsCache,
                    favoriteStations = favStations
                )
            )
        }
    }

    private fun updateStopQuery(query: String) {
        val picker = _uiState.value.sheet as? RouteEditSheet.StopPicker ?: return
        _uiState.update { it.copy(sheet = picker.copy(query = query, error = null)) }
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { state ->
                val cur = state.sheet as? RouteEditSheet.StopPicker ?: return@update state
                state.copy(sheet = cur.copy(isSearching = false, searchResults = emptyList(), error = null))
            }
            return
        }
        searchJob = viewModelScope.launch(ioDispatcher) {
            delay(SEARCH_DEBOUNCE_MS)
            _uiState.update { state ->
                val cur = state.sheet as? RouteEditSheet.StopPicker ?: return@update state
                state.copy(sheet = cur.copy(isSearching = true, error = null))
            }
            val city = settings.selectedCity.value
            val loc = userLocationStore.userLocation.value
            val result = realtime.search(city, trimmed, loc?.first, loc?.second)
            result.fold(
                onSuccess = { res ->
                    val stops = res.stops.filterNot { it.isPureSubwayStation }
                    _uiState.update { state ->
                        val cur = state.sheet as? RouteEditSheet.StopPicker ?: return@update state
                        state.copy(
                            sheet = cur.copy(
                                isSearching = false,
                                searchResults = stops,
                                error = if (stops.isEmpty()) "未找到相关公交站，试试换个关键词" else null
                            )
                        )
                    }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _uiState.update { state ->
                        val cur = state.sheet as? RouteEditSheet.StopPicker ?: return@update state
                        state.copy(
                            sheet = cur.copy(
                                isSearching = false,
                                searchResults = emptyList(),
                                error = error.message ?: "搜索失败，请重试"
                            )
                        )
                    }
                }
            )
        }
    }

    private fun pickBoardStop(legIndex: Int, stop: DraftStop) {
        val currentPicker = _uiState.value.sheet as? RouteEditSheet.StopPicker
        val legKey = _uiState.value.legs.getOrNull(legIndex)?.key
        if (legKey != null && currentPicker != null) {
            val pool = currentPicker.searchResults + currentPicker.nearbyStops
            val targetCore = RouteProjectionMath.coreStopName(stop.name)
            val siblings = pool.filter { candidate ->
                (!stop.namesakeStId.isNullOrBlank() && candidate.namesakeStId == stop.namesakeStId) ||
                    (targetCore.isNotBlank() && RouteProjectionMath.coreStopName(candidate.name) == targetCore)
            }.distinctBy { "${it.physicalStId.orEmpty()}|${it.stopId}" }
            if (siblings.size > 1) {
                siblingPlatformsByLegKey[legKey] = siblings
            } else {
                siblingPlatformsByLegKey.remove(legKey)
            }
        }
        _uiState.update { state ->
            val updatedLegs = state.legs.mapIndexed { idx, leg ->
                if (idx != legIndex) leg
                else leg.copy(fromStop = stop, candidateLines = emptyList(), toStop = null)
            }
            state.copy(legs = updatedLegs, sheet = null)
        }
        openLinePicker(legIndex)
    }

    private fun openLinePicker(legIndex: Int) {
        val leg = _uiState.value.legs.getOrNull(legIndex) ?: return
        val from = leg.fromStop
        if (from == null) {
            openStopPicker(legIndex)
            return
        }
        stopDetailJob?.cancel()
        directLineFilterJob?.cancel()
        val existingIds = leg.candidateLines.map { it.lineId }.toSet()
        val targetAlightName = leg.toStop?.name?.takeIf { it.isNotBlank() }
        _uiState.update {
            it.copy(
                sheet = RouteEditSheet.LinePicker(
                    legIndex = legIndex,
                    stopName = from.name,
                    targetAlightStopName = targetAlightName,
                    filterByAlightStop = targetAlightName != null,
                    isFilteringDirectLines = targetAlightName != null,
                    isLoading = true,
                    selectedLineIds = existingIds
                )
            )
        }
        stopDetailJob = viewModelScope.launch(ioDispatcher) {
            val city = settings.selectedCity.value
            val loc = userLocationStore.userLocation.value
            val result = realtime.getStopDetail(
                city = city,
                stopId = from.stopId.ifBlank { null },
                stopName = from.name.ifBlank { null },
                physicalStId = from.physicalStId,
                namesakeStId = from.namesakeStId,
                stationLat = from.wgsLat.takeIf { it > 0.0 },
                stationLng = from.wgsLng.takeIf { it > 0.0 },
                userLat = loc?.first,
                userLng = loc?.second
            )
            result.fold(
                onSuccess = { rawStops ->
                    val filtered = rawStops.filterNot { it.isPureSubwayStation }.ifEmpty { rawStops }
                    val siblings = siblingPlatformsByLegKey[leg.key].orEmpty()
                    val platforms = mergePlatforms(filtered, siblings)
                    // 默认选中包含已选线路或 physicalStId / stopId 匹配的站台
                    val defaultIdx = platforms.indexOfFirst { p ->
                        existingIds.isNotEmpty() && p.lines.any { it.line.lineId in existingIds }
                    }.takeIf { it >= 0 }
                        ?: platforms.indexOfFirst {
                            !from.physicalStId.isNullOrBlank() && it.physicalStId == from.physicalStId
                        }.takeIf { it >= 0 }
                        ?: platforms.indexOfFirst { from.stopId.isNotBlank() && it.stopId == from.stopId }.takeIf { it >= 0 }
                        ?: 0
                    val firstPlatform = platforms.getOrNull(defaultIdx)
                    // 顺便补齐上车站的 stopId 与坐标
                    if (firstPlatform != null) {
                        _uiState.update { state ->
                            val updatedLegs = state.legs.mapIndexed { idx, l ->
                                if (idx != legIndex) l
                                else l.copy(
                                    fromStop = (l.fromStop ?: from).copy(
                                        stopId = firstPlatform.stopId.ifBlank { from.stopId },
                                        physicalStId = firstPlatform.physicalStId ?: from.physicalStId,
                                        namesakeStId = firstPlatform.namesakeStId ?: from.namesakeStId,
                                        wgsLat = firstPlatform.wgsLat.takeIf { it > 0.0 } ?: from.wgsLat,
                                        wgsLng = firstPlatform.wgsLng.takeIf { it > 0.0 } ?: from.wgsLng
                                    )
                                )
                            }
                            state.copy(legs = updatedLegs)
                        }
                    }
                    val labels = platformLabels(platforms)
                    _uiState.update { state ->
                        val cur = state.sheet as? RouteEditSheet.LinePicker ?: return@update state
                        state.copy(
                            sheet = cur.copy(
                                isLoading = false,
                                isSwitchingPlatform = false,
                                platforms = platforms,
                                platformLabels = labels,
                                selectedPlatformIndex = defaultIdx,
                                error = if (platforms.isEmpty() || platforms.all { it.lines.isEmpty() }) {
                                    "该站点暂无可选公交线路，请换个站点试试"
                                } else null
                            )
                        )
                    }
                    if (targetAlightName != null) {
                        launchDirectLineFilter(
                            legIndex = legIndex,
                            fromStopName = from.name,
                            toStopName = targetAlightName,
                            platform = firstPlatform
                        )
                    }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _uiState.update { state ->
                        val cur = state.sheet as? RouteEditSheet.LinePicker ?: return@update state
                        state.copy(
                            sheet = cur.copy(
                                isLoading = false,
                                isSwitchingPlatform = false,
                                isFilteringDirectLines = false,
                                error = error.message ?: "获取站点线路失败，请重试"
                            )
                        )
                    }
                }
            )
        }
    }

    private fun selectPlatform(platformIndex: Int) {
        val picker = _uiState.value.sheet as? RouteEditSheet.LinePicker ?: return
        if (platformIndex !in picker.platforms.indices) return
        val changed = platformIndex != picker.selectedPlatformIndex
        val platform = picker.platforms[platformIndex]
        val platformLineIds = platform.lines.map { it.line.lineId }.filter { it.isNotBlank() }.toSet()
        val lacksLines = platform.lines.isEmpty() || platform.lines.all { it.line.lineId.isBlank() }
        val needsFetch = changed || lacksLines

        val targetAlightName = picker.targetAlightStopName
        directLineFilterJob?.cancel()

        _uiState.update { state ->
            val updatedLegs = state.legs.mapIndexed { idx, leg ->
                if (idx != picker.legIndex) leg
                else leg.copy(
                    fromStop = leg.fromStop?.copy(
                        stopId = platform.stopId.ifBlank { leg.fromStop.stopId },
                        physicalStId = platform.physicalStId ?: leg.fromStop.physicalStId,
                        namesakeStId = platform.namesakeStId ?: leg.fromStop.namesakeStId,
                        wgsLat = platform.wgsLat.takeIf { it > 0.0 } ?: leg.fromStop.wgsLat,
                        wgsLng = platform.wgsLng.takeIf { it > 0.0 } ?: leg.fromStop.wgsLng
                    )
                )
            }
            state.copy(
                legs = updatedLegs,
                sheet = picker.copy(
                    selectedPlatformIndex = platformIndex,
                    selectedLineIds = if (changed) emptySet() else picker.selectedLineIds.intersect(platformLineIds),
                    isSwitchingPlatform = needsFetch && lacksLines,
                    directLineOrders = if (changed) emptyMap() else picker.directLineOrders,
                    isFilteringDirectLines = targetAlightName != null && (changed || picker.directLineOrders.isEmpty()),
                    error = null
                )
            )
        }

        if (!needsFetch) {
            if (targetAlightName != null) {
                launchDirectLineFilter(
                    legIndex = picker.legIndex,
                    fromStopName = picker.stopName,
                    toStopName = targetAlightName,
                    platform = platform
                )
            }
            return
        }

        // 其他物理站台的线路可能未随首次请求返回（或仅为空壳），切换后以该站台为主查询立即刷新
        stopDetailJob?.cancel()
        stopDetailJob = viewModelScope.launch(ioDispatcher) {
            val city = settings.selectedCity.value
            val loc = userLocationStore.userLocation.value
            val result = realtime.getStopDetail(
                city = city,
                stopId = platform.stopId.ifBlank { null },
                stopName = platform.name.ifBlank { picker.stopName }.ifBlank { null },
                physicalStId = platform.physicalStId,
                namesakeStId = platform.namesakeStId,
                stationLat = platform.wgsLat.takeIf { it > 0.0 },
                stationLng = platform.wgsLng.takeIf { it > 0.0 },
                userLat = loc?.first,
                userLng = loc?.second
            )
            result.fold(
                onSuccess = { rawStops ->
                    val incoming = rawStops.filterNot { it.isPureSubwayStation }.ifEmpty { rawStops }
                    _uiState.update { state ->
                        val cur = state.sheet as? RouteEditSheet.LinePicker ?: return@update state
                        val merged = mergePlatforms(cur.platforms, incoming)
                        val resolvedIndex = merged.indexOfFirst { samePlatform(it, platform) }
                            .takeIf { it >= 0 }
                            ?: cur.selectedPlatformIndex.coerceIn(0, (merged.size - 1).coerceAtLeast(0))
                        val resolvedPlatform = merged.getOrNull(resolvedIndex)
                        val updatedLegs = if (resolvedPlatform != null) {
                            state.legs.mapIndexed { idx, leg ->
                                if (idx != cur.legIndex) leg
                                else leg.copy(
                                    fromStop = leg.fromStop?.copy(
                                        stopId = resolvedPlatform.stopId.ifBlank { leg.fromStop.stopId },
                                        physicalStId = resolvedPlatform.physicalStId ?: leg.fromStop.physicalStId,
                                        namesakeStId = resolvedPlatform.namesakeStId ?: leg.fromStop.namesakeStId,
                                        wgsLat = resolvedPlatform.wgsLat.takeIf { it > 0.0 } ?: leg.fromStop.wgsLat,
                                        wgsLng = resolvedPlatform.wgsLng.takeIf { it > 0.0 } ?: leg.fromStop.wgsLng
                                    )
                                )
                            }
                        } else state.legs
                        val activeLines = resolvedPlatform?.lines.orEmpty()
                        state.copy(
                            legs = updatedLegs,
                            sheet = cur.copy(
                                isSwitchingPlatform = false,
                                platforms = merged,
                                platformLabels = platformLabels(merged),
                                selectedPlatformIndex = resolvedIndex,
                                error = if (activeLines.isEmpty()) "该方向站台暂无可选公交线路" else null
                            )
                        )
                    }
                    if (targetAlightName != null) {
                        val latest = _uiState.value.sheet as? RouteEditSheet.LinePicker
                        val activePlatform = latest?.platforms?.getOrNull(latest.selectedPlatformIndex)
                        launchDirectLineFilter(
                            legIndex = picker.legIndex,
                            fromStopName = picker.stopName,
                            toStopName = targetAlightName,
                            platform = activePlatform
                        )
                    }
                },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    _uiState.update { state ->
                        val cur = state.sheet as? RouteEditSheet.LinePicker ?: return@update state
                        val curLines = cur.platforms.getOrNull(cur.selectedPlatformIndex)?.lines.orEmpty()
                        state.copy(
                            sheet = cur.copy(
                                isSwitchingPlatform = false,
                                isFilteringDirectLines = false,
                                error = if (curLines.isEmpty()) error.message ?: "获取该方向线路失败，请重试" else null
                            )
                        )
                    }
                }
            )
        }
    }

    private fun setLinePickerFilterByAlight(enabled: Boolean) {
        val picker = _uiState.value.sheet as? RouteEditSheet.LinePicker ?: return
        _uiState.update { it.copy(sheet = picker.copy(filterByAlightStop = enabled)) }
    }

    /**
     * 已有下车站时，探测当前站台经停线路的站表，筛出能从 [fromStopName] 顺向直达 [toStopName] 的线路。
     */
    private fun launchDirectLineFilter(
        legIndex: Int,
        fromStopName: String,
        toStopName: String,
        platform: NearbyStop?
    ) {
        directLineFilterJob?.cancel()
        val lines = platform?.lines.orEmpty()
            .filter { it.line.lineId.isNotBlank() }
            .distinctBy { it.line.lineId }
            .take(MAX_DIRECT_PROBE_LINES)
        if (lines.isEmpty()) {
            _uiState.update { state ->
                val cur = state.sheet as? RouteEditSheet.LinePicker ?: return@update state
                if (cur.legIndex != legIndex) return@update state
                state.copy(sheet = cur.copy(isFilteringDirectLines = false, directLineOrders = emptyMap()))
            }
            return
        }
        val fromCore = RouteProjectionMath.coreStopName(fromStopName)
        val toCore = RouteProjectionMath.coreStopName(toStopName)
        if (fromCore.isBlank() || toCore.isBlank()) {
            _uiState.update { state ->
                val cur = state.sheet as? RouteEditSheet.LinePicker ?: return@update state
                if (cur.legIndex != legIndex) return@update state
                state.copy(sheet = cur.copy(isFilteringDirectLines = false, directLineOrders = emptyMap()))
            }
            return
        }

        directLineFilterJob = viewModelScope.launch(ioDispatcher) {
            try {
                val city = settings.selectedCity.value
                val gate = Semaphore(MAX_CONCURRENT_DETAILS)
                val details = coroutineScope {
                    lines.map { status ->
                        async {
                            val lineId = status.line.lineId
                            val cached = lineDetailsCache[lineId]
                            if (cached != null) {
                                lineId to cached
                            } else {
                                gate.withPermit {
                                    suspendRunCatching {
                                        realtime.getLineDetail(
                                            city = city,
                                            lineId = lineId,
                                            targetOrder = status.targetOrder.takeIf { it > 0 },
                                            source = status.line.source,
                                            lineNameHint = status.line.name,
                                            directionHint = status.line.direction
                                        ).getOrNull()
                                    }.getOrNull()?.let { lineId to it }
                                }
                            }
                        }
                    }.awaitAll().filterNotNull().toMap()
                }
                lineDetailsCache.putAll(details)

                val directOrders = LinkedHashMap<String, Pair<Int, Int>>()
                for (status in lines) {
                    val detail = details[status.line.lineId] ?: continue
                    val stops = detail.stops.sortedBy { it.order }
                    if (stops.isEmpty()) continue
                    val matchedFrom = matchStopInList(stops, fromCore, preferredOrder = status.targetOrder)
                        ?: continue
                    val downstream = stops.filter { it.order > matchedFrom.order }
                    val matchedTo = matchStopInList(downstream, toCore) ?: continue
                    directOrders[status.line.lineId] = matchedFrom.order to matchedTo.order
                }

                _uiState.update { state ->
                    val cur = state.sheet as? RouteEditSheet.LinePicker ?: return@update state
                    if (cur.legIndex != legIndex) return@update state
                    state.copy(
                        sheet = cur.copy(
                            isFilteringDirectLines = false,
                            directLineOrders = directOrders
                        )
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _uiState.update { state ->
                    val cur = state.sheet as? RouteEditSheet.LinePicker ?: return@update state
                    if (cur.legIndex != legIndex) return@update state
                    state.copy(sheet = cur.copy(isFilteringDirectLines = false))
                }
            }
        }
    }

    private fun toggleCandidateLine(lineId: String) {
        val picker = _uiState.value.sheet as? RouteEditSheet.LinePicker ?: return
        val next = if (lineId in picker.selectedLineIds) {
            picker.selectedLineIds - lineId
        } else {
            picker.selectedLineIds + lineId
        }
        _uiState.update { it.copy(sheet = picker.copy(selectedLineIds = next)) }
    }

    private fun confirmLinePicker() {
        val picker = _uiState.value.sheet as? RouteEditSheet.LinePicker ?: return
        val platform = picker.platforms.getOrNull(picker.selectedPlatformIndex) ?: return
        val city = settings.selectedCity.value
        val existingToStop = _uiState.value.legs.getOrNull(picker.legIndex)?.toStop
        val rawPicked = platform.lines
            .filter { it.line.lineId in picker.selectedLineIds }
        if (rawPicked.isEmpty()) {
            _uiState.update { it.copy(message = "请至少勾选 1 条线路") }
            return
        }
        // 若已有下车站且所有勾选线路都已确认可顺向直达该下车站，直接保留下车站并写入精确站序，不必重选下车站
        val keepExistingToStop = existingToStop != null &&
            rawPicked.all { it.line.lineId in picker.directLineOrders }

        val picked = rawPicked.map { status ->
            val orders = if (keepExistingToStop) picker.directLineOrders[status.line.lineId] else null
            CandidateLine(
                cityId = city.cityId,
                cityName = city.cityName,
                lineId = status.line.lineId,
                lineName = status.line.name,
                source = status.line.source,
                direction = status.line.direction,
                fromStopOrder = orders?.first ?: status.targetOrder.coerceAtLeast(1),
                toStopOrder = orders?.second ?: 0,
                startStopName = status.line.startStop,
                endStopName = status.line.endStop,
                mygolbsCityCode = status.line.mygolbsCityCode.ifBlank { city.mygolbsCityCode }
            )
        }
        _uiState.update { state ->
            val updatedLegs = state.legs.mapIndexed { idx, leg ->
                if (idx != picker.legIndex) leg
                else leg.copy(
                    candidateLines = picked,
                    toStop = if (keepExistingToStop) existingToStop else null
                )
            }
            state.copy(legs = updatedLegs, sheet = null)
        }
        if (!keepExistingToStop) {
            // 选完候选线后直接引导选择共同下车站
            openAlightPicker(picker.legIndex)
        }
    }

    private fun removeCandidateLine(legIndex: Int, lineId: String) {
        _uiState.update { state ->
            val updatedLegs = state.legs.mapIndexed { idx, leg ->
                if (idx != legIndex) leg
                else leg.copy(candidateLines = leg.candidateLines.filterNot { it.lineId == lineId })
            }
            state.copy(legs = updatedLegs)
        }
    }

    private fun openAlightPicker(legIndex: Int) {
        val legs = _uiState.value.legs
        val leg = legs.getOrNull(legIndex) ?: return
        if (leg.candidateLines.isEmpty()) {
            _uiState.update { it.copy(message = "请先为第 ${legIndex + 1} 程勾选候选线路") }
            return
        }
        alightJob?.cancel()
        val isLastLeg = legIndex == legs.lastIndex
        val initialDirectionSummary = buildDirectionSummary(leg.candidateLines)
        _uiState.update {
            it.copy(
                sheet = RouteEditSheet.AlightPicker(
                    legIndex = legIndex,
                    isLastLeg = isLastLeg,
                    isLoading = true,
                    directionSummary = initialDirectionSummary,
                    currentStopName = leg.toStop?.name.orEmpty()
                )
            )
        }
        alightJob = viewModelScope.launch(ioDispatcher) {
            val city = settings.selectedCity.value
            val details = fetchLineDetails(city, leg.candidateLines)
            val fromName = leg.fromStop?.name.orEmpty()
            val options = computeCommonDownstreamStops(leg.candidateLines, details, fromName)
            // 同时根据线路详情修正每条线的精确 fromStopOrder 与起终点方向名
            val resolvedFromOrders = resolveFromOrders(leg.candidateLines, details, fromName)
            val enrichedCandidates = leg.candidateLines.map { c ->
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
            if (enrichedCandidates != leg.candidateLines) {
                _uiState.update { state ->
                    val updatedLegs = state.legs.mapIndexed { idx, l ->
                        if (idx != legIndex) l else l.copy(candidateLines = enrichedCandidates)
                    }
                    state.copy(legs = updatedLegs)
                }
            }
            val canReverse = enrichedCandidates.any {
                details[it.lineId]?.reverseDirection?.lineId?.isNotBlank() == true
            }
            val dirSummary = buildDirectionSummary(enrichedCandidates)
            _uiState.update { state ->
                val cur = state.sheet as? RouteEditSheet.AlightPicker ?: return@update state
                val errorMsg = when {
                    details.isEmpty() -> "未能获取线路站点信息，请稍后重试"
                    options.isEmpty() -> "所选线路在该站后没有共同途经站点，可尝试「换向」、调整候选线，或仅在最后一程选择「不设下车站」"
                    else -> null
                }
                state.copy(
                    sheet = cur.copy(
                        isLoading = false,
                        isReversing = false,
                        directionSummary = dirSummary,
                        canReverseDirection = canReverse,
                        options = options,
                        error = errorMsg
                    )
                )
            }
        }
    }

    /**
     * 将第 [legIndex] 程的全部候选线切换为反方向（依赖各线路详情里的 reverseDirection）。
     * 若当前正打开该程的下车站选单，换向后原地刷新共同下游站点；否则在卡片上原地更新并提示重选下车站。
     */
    private fun reverseLegDirection(legIndex: Int) {
        val stateBefore = _uiState.value
        val leg = stateBefore.legs.getOrNull(legIndex) ?: return
        if (leg.candidateLines.isEmpty() || stateBefore.reversingLegIndex != null) return
        alightJob?.cancel()
        reverseJob?.cancel()

        _uiState.update { state ->
            val sheet = state.sheet as? RouteEditSheet.AlightPicker
            val updatedSheet = if (sheet != null && sheet.legIndex == legIndex) {
                sheet.copy(isReversing = true, error = null)
            } else {
                state.sheet
            }
            state.copy(reversingLeg = leg, sheet = updatedSheet)
        }

        reverseJob = viewModelScope.launch(ioDispatcher) {
            try {
                val city = settings.selectedCity.value
                val cached = leg.candidateLines.mapNotNull { c ->
                    lineDetailsCache[c.lineId]?.let { c.lineId to it }
                }.toMap()
                val missing = leg.candidateLines.filter { it.lineId !in cached }
                val fetched = if (missing.isNotEmpty()) fetchLineDetails(city, missing) else emptyMap()
                val currentDetails = cached + fetched

                var reversedCount = 0
                val provisionalReversed = leg.candidateLines.map { c ->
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

                if (reversedCount == 0) {
                    finishReverse(leg) { state, currentIndex ->
                        val sheet = state.sheet as? RouteEditSheet.AlightPicker
                        val updatedSheet = if (sheet != null && sheet.legIndex == currentIndex) {
                            sheet.copy(isReversing = false, canReverseDirection = false)
                        } else {
                            state.sheet
                        }
                        state.copy(
                            sheet = updatedSheet,
                            message = "当前线路为单向线或数据源未提供反方向"
                        )
                    }
                    return@launch
                }

                val reversedDetails = fetchLineDetails(city, provisionalReversed)
                val fromName = leg.fromStop?.name.orEmpty()
                val resolvedFromOrders = resolveFromOrders(provisionalReversed, reversedDetails, fromName)
                val finalCandidates = provisionalReversed.map { c ->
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

                // 若反向线路站表里有同名上车站，同步更新上车站的物理站台/坐标（避免仍指向马路对面）
                val matchedFromBusStop = finalCandidates.firstNotNullOfOrNull { c ->
                    val order = resolvedFromOrders[c.lineId] ?: return@firstNotNullOfOrNull null
                    reversedDetails[c.lineId]?.stops?.firstOrNull { it.order == order }
                }
                val updatedFromStop = leg.fromStop?.let { curFrom ->
                    if (matchedFromBusStop != null &&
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

                val options = computeCommonDownstreamStops(finalCandidates, reversedDetails, fromName)
                val canReverseAgain = finalCandidates.any {
                    reversedDetails[it.lineId]?.reverseDirection?.lineId?.isNotBlank() == true
                }
                val dirSummary = buildDirectionSummary(finalCandidates)

                finishReverse(leg) { state, currentIndex ->
                    val updatedLegs = state.legs.mapIndexed { idx, l ->
                        if (idx != currentIndex) l
                        else l.copy(fromStop = updatedFromStop, candidateLines = finalCandidates, toStop = null)
                    }
                    val sheet = state.sheet as? RouteEditSheet.AlightPicker
                    if (sheet != null && sheet.legIndex == currentIndex) {
                        val errorMsg = when {
                            reversedDetails.isEmpty() -> "未能获取反方向线路站点信息，请稍后重试"
                            options.isEmpty() -> "反方向在该站后没有共同途经站点，可再次换向、调整候选线，或仅在最后一程选择「不设下车站」"
                            else -> null
                        }
                        state.copy(
                            legs = updatedLegs,
                            sheet = sheet.copy(
                                isLoading = false,
                                isReversing = false,
                                directionSummary = dirSummary,
                                canReverseDirection = canReverseAgain,
                                options = options,
                                currentStopName = "",
                                error = errorMsg
                            )
                        )
                    } else {
                        val hint = if (dirSummary.isNotBlank()) {
                            "已换向（$dirSummary），请重新选择下车站"
                        } else {
                            "已切换方向，请重新选择下车站"
                        }
                        state.copy(
                            legs = updatedLegs,
                            message = hint
                        )
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                finishReverse(leg) { state, currentIndex ->
                    val sheet = state.sheet as? RouteEditSheet.AlightPicker
                    val updatedSheet = if (sheet != null && sheet.legIndex == currentIndex) {
                        sheet.copy(isReversing = false)
                    } else {
                        state.sheet
                    }
                    state.copy(
                        sheet = updatedSheet,
                        message = e.message ?: "换向失败，请稍后重试"
                    )
                }
            }
        }
    }

    private fun finishReverse(leg: DraftLeg, apply: (RouteEditUiState, Int) -> RouteEditUiState) {
        _uiState.update { state ->
            if (state.reversingLeg != leg) return@update state
            val index = state.reversingLegIndex
            val finished = state.copy(reversingLeg = null)
            if (index == null) finished else apply(finished, index)
        }
    }

    private suspend fun fetchLineDetails(
        city: com.trackr.core.model.TransitCity,
        candidates: List<CandidateLine>
    ): Map<String, BusLineDetail> = coroutineScope {
        val gate = Semaphore(MAX_CONCURRENT_DETAILS)
        val fetched = candidates.map { c ->
            async {
                gate.withPermit {
                    suspendRunCatching {
                        realtime.getLineDetail(
                            city = city,
                            lineId = c.lineId,
                            targetOrder = c.fromStopOrder.takeIf { it > 0 },
                            source = c.source,
                            lineNameHint = c.lineName,
                            directionHint = c.direction
                        ).getOrNull()
                    }.getOrNull()?.let { c.lineId to it }
                }
            }
        }.awaitAll().filterNotNull().toMap()
        lineDetailsCache.putAll(fetched)
        fetched
    }

    private fun pickAlightStop(legIndex: Int, option: CommonDownstreamStop) {
        val stop = option.stop
        val draftStop = DraftStop(
            stopId = stop.stopId,
            name = stop.name,
            physicalStId = stop.physicalStId,
            namesakeStId = stop.namesakeStId,
            wgsLat = stop.wgsLat,
            wgsLng = stop.wgsLng
        )
        _uiState.update { state ->
            val updatedLegs = state.legs.mapIndexed { idx, leg ->
                if (idx != legIndex) leg
                else leg.copy(
                    toStop = draftStop,
                    candidateLines = leg.candidateLines.map { c ->
                        val toOrder = option.perLineOrders[c.lineId] ?: stop.order
                        c.copy(toStopOrder = toOrder)
                    }
                )
            }
            state.copy(legs = updatedLegs, sheet = null)
        }
    }

    private fun clearAlightStop(legIndex: Int) {
        _uiState.update { state ->
            val updatedLegs = state.legs.mapIndexed { idx, leg ->
                if (idx != legIndex) leg
                else leg.copy(
                    toStop = null,
                    candidateLines = leg.candidateLines.map { it.copy(toStopOrder = 0) }
                )
            }
            state.copy(legs = updatedLegs, sheet = null)
        }
    }

    private fun dismissSheet() {
        searchJob?.cancel()
        stopDetailJob?.cancel()
        directLineFilterJob?.cancel()
        alightJob?.cancel()
        _uiState.update { it.copy(sheet = null) }
    }

    private fun save() {
        val state = _uiState.value
        if (state.isSaving) return
        val legs = state.legs
        if (legs.isEmpty()) {
            _uiState.update { it.copy(message = "请至少添加 1 程") }
            return
        }
        legs.forEachIndexed { index, leg ->
            if (leg.fromStop == null) {
                _uiState.update { it.copy(message = "请为第 ${index + 1} 程选择上车站") }
                return
            }
            if (leg.candidateLines.isEmpty()) {
                _uiState.update { it.copy(message = "请为第 ${index + 1} 程勾选至少 1 条候选线路") }
                return
            }
            if (index < legs.lastIndex && leg.toStop == null) {
                _uiState.update { it.copy(message = "第 ${index + 1} 程需要换乘，请先选择下车站") }
                return
            }
        }

        val transitLegs = legs.mapIndexed { index, leg ->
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

        val autoName = buildAutoRouteName(transitLegs)
        val finalName = state.routeName.trim().ifBlank { autoName }
        val existing = initialGroup
        val group = if (existing != null) {
            existing.copy(
                name = finalName,
                legs = transitLegs,
                isTemporary = false,
                customGroupId = state.selectedFavoriteGroupId
            )
        } else {
            TransitGroup(
                id = "custom_${Uuid.random()}",
                name = finalName,
                category = GroupCategory.CUSTOM,
                legs = transitLegs,
                isTemporary = false,
                customGroupId = state.selectedFavoriteGroupId
            )
        }

        _uiState.update { it.copy(isSaving = true) }
        viewModelScope.launch(ioDispatcher) {
            suspendRunCatching {
                if (existing != null) {
                    groupRepository.updateGroup(group)
                } else {
                    groupRepository.addGroup(group)
                }
            }.fold(
                onSuccess = {
                    _uiState.update { it.copy(isSaving = false, savedGroupId = group.id) }
                },
                onFailure = { error ->
                    _uiState.update { it.copy(isSaving = false, message = error.message ?: "保存失败，请重试") }
                }
            )
        }
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 250L
        private const val MAX_CONCURRENT_DETAILS = 4
        private const val MAX_DIRECT_PROBE_LINES = 24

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
    }
}
