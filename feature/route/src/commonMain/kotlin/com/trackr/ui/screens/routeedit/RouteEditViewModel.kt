package com.trackr.ui.screens.routeedit

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.trackr.core.data.repository.FavoritesRepository
import com.trackr.core.data.repository.RealtimeRepository
import com.trackr.core.data.repository.SettingsRepository
import com.trackr.core.data.repository.UserLocationStore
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
    private var alightJob: Job? = null
    private var nearbyStopsCache: List<NearbyStop> = emptyList()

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
            val result = runCatching {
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
            is RouteEditEvent.ToggleCandidateLine -> toggleCandidateLine(event.lineId)
            RouteEditEvent.ConfirmLinePicker -> confirmLinePicker()
            is RouteEditEvent.RemoveCandidateLine -> removeCandidateLine(event.legIndex, event.lineId)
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
        val legs = _uiState.value.legs
        if (legs.size <= 1 || legIndex !in legs.indices) return
        _uiState.update { it.copy(legs = legs.filterIndexed { i, _ -> i != legIndex }) }
    }

    private fun moveLeg(from: Int, to: Int) {
        val legs = _uiState.value.legs.toMutableList()
        if (from !in legs.indices || to !in legs.indices) return
        val item = legs.removeAt(from)
        legs.add(to, item)
        _uiState.update { it.copy(legs = legs) }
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
        val existingIds = leg.candidateLines.map { it.lineId }.toSet()
        _uiState.update {
            it.copy(
                sheet = RouteEditSheet.LinePicker(
                    legIndex = legIndex,
                    stopName = from.name,
                    isLoading = true,
                    selectedLineIds = existingIds
                )
            )
        }
        stopDetailJob = viewModelScope.launch(ioDispatcher) {
            val city = settings.selectedCity.value
            val result = realtime.getStopDetail(
                city = city,
                stopId = from.stopId.ifBlank { null },
                stopName = from.name.ifBlank { null },
                physicalStId = from.physicalStId,
                namesakeStId = from.namesakeStId,
                stationLat = from.wgsLat.takeIf { it > 0.0 },
                stationLng = from.wgsLng.takeIf { it > 0.0 }
            )
            result.fold(
                onSuccess = { rawStops ->
                    val platforms = rawStops.filterNot { it.isPureSubwayStation }.ifEmpty { rawStops }
                    // 默认选中包含已选线路或 stopId 匹配的站台
                    val defaultIdx = platforms.indexOfFirst { p ->
                        existingIds.isNotEmpty() && p.lines.any { it.line.lineId in existingIds }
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
                    _uiState.update { state ->
                        val cur = state.sheet as? RouteEditSheet.LinePicker ?: return@update state
                        state.copy(
                            sheet = cur.copy(
                                isLoading = false,
                                platforms = platforms,
                                selectedPlatformIndex = defaultIdx,
                                error = if (platforms.isEmpty() || platforms.all { it.lines.isEmpty() }) {
                                    "该站点暂无可选公交线路，请换个站点试试"
                                } else null
                            )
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
        val platform = picker.platforms[platformIndex]
        val platformLineIds = platform.lines.map { it.line.lineId }.toSet()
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
                    selectedLineIds = picker.selectedLineIds.intersect(platformLineIds)
                )
            )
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
        val picked = platform.lines
            .filter { it.line.lineId in picker.selectedLineIds }
            .map { status ->
                CandidateLine(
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
                )
            }
        if (picked.isEmpty()) {
            _uiState.update { it.copy(message = "请至少勾选 1 条线路") }
            return
        }
        _uiState.update { state ->
            val updatedLegs = state.legs.mapIndexed { idx, leg ->
                if (idx != picker.legIndex) leg
                else leg.copy(candidateLines = picked, toStop = null)
            }
            state.copy(legs = updatedLegs, sheet = null)
        }
        // 选完候选线后直接引导选择共同下车站
        openAlightPicker(picker.legIndex)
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
        _uiState.update {
            it.copy(
                sheet = RouteEditSheet.AlightPicker(
                    legIndex = legIndex,
                    isLastLeg = isLastLeg,
                    isLoading = true,
                    currentStopName = leg.toStop?.name.orEmpty()
                )
            )
        }
        alightJob = viewModelScope.launch(ioDispatcher) {
            val city = settings.selectedCity.value
            val details = fetchLineDetails(city, leg.candidateLines)
            val fromName = leg.fromStop?.name.orEmpty()
            val options = computeCommonDownstreamStops(leg.candidateLines, details, fromName)
            // 同时根据线路详情修正每条线的精确 fromStopOrder
            val resolvedFromOrders = resolveFromOrders(leg.candidateLines, details, fromName)
            if (resolvedFromOrders.isNotEmpty()) {
                _uiState.update { state ->
                    val updatedLegs = state.legs.mapIndexed { idx, l ->
                        if (idx != legIndex) l
                        else l.copy(
                            candidateLines = l.candidateLines.map { c ->
                                val order = resolvedFromOrders[c.lineId] ?: c.fromStopOrder
                                c.copy(fromStopOrder = order)
                            }
                        )
                    }
                    state.copy(legs = updatedLegs)
                }
            }
            _uiState.update { state ->
                val cur = state.sheet as? RouteEditSheet.AlightPicker ?: return@update state
                val errorMsg = when {
                    details.isEmpty() -> "未能获取线路站点信息，请稍后重试"
                    options.isEmpty() -> "所选线路在该站后没有共同途经站点，请调整候选线或仅在最后一程选择「不设下车站」"
                    else -> null
                }
                state.copy(
                    sheet = cur.copy(
                        isLoading = false,
                        options = options,
                        error = errorMsg
                    )
                )
            }
        }
    }

    private suspend fun fetchLineDetails(
        city: com.trackr.core.model.TransitCity,
        candidates: List<CandidateLine>
    ): Map<String, BusLineDetail> = coroutineScope {
        val gate = Semaphore(MAX_CONCURRENT_DETAILS)
        candidates.map { c ->
            async {
                gate.withPermit {
                    runCatching {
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
            runCatching {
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
                    if (error is CancellationException) throw error
                    _uiState.update { it.copy(isSaving = false, message = error.message ?: "保存失败，请重试") }
                }
            )
        }
    }

    companion object {
        private const val SEARCH_DEBOUNCE_MS = 250L
        private const val MAX_CONCURRENT_DETAILS = 4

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
