package com.trackr.feature.bus.home

import com.trackr.core.domain.arrival.ArrivalDisplay
import com.trackr.core.domain.arrival.ArrivalState
import com.trackr.core.domain.arrival.ArrivalText
import com.trackr.core.domain.arrival.ArrivalTone
import com.trackr.core.domain.math.RouteProjectionMath
import com.trackr.core.model.FavoriteItem
import com.trackr.core.model.FavoriteStationLine
import com.trackr.core.model.LegPhase
import com.trackr.core.model.NearbyStop
import com.trackr.core.model.NearbyStopLineStatus
import com.trackr.core.model.ProvinceCityCatalog
import com.trackr.core.model.TrackingSession
import com.trackr.core.model.TrackingTarget
import com.trackr.core.model.TransitCity
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.WatchedLine
import com.trackr.core.model.displayLineName
import com.trackr.ui.components.arrival.ArrivalUi

/**
 * 首页数据 → 扁平 UI 模型（纯函数，单测直接测）。
 *
 * 路线方向「始发 → 终点」；首页卡片的方向只写「→ 终点」（始发站太长放不下）；
 * 没车时有下一班发车时间就写「下一班 07:20 · 从 X 发车」，
 * 数据源给了状态字就照写，都没有才写「暂无在途车辆」。
 */
internal object BusHomeMapper {

    /** 重新算 UI 模型；和 [old] 相等的行沿用旧实例，列表没变就沿用旧列表（强跳过靠 ===） */
    fun derive(old: BusHomeUiState, new: BusHomeUiState): BusHomeUiState {
        // 轮询只刷新发生变化的分区。输入与 UI 派生值保持在同一次 StateFlow 更新内。
        val cards = if (old.trackingSessions == new.trackingSessions &&
            (old.trackingSessions.isEmpty() || old.trackingCards.isNotEmpty())
        ) old.trackingCards else reuseList(old.trackingCards, trackingCards(new.trackingSessions), TrackingCardUi::key)
        val sameLibrary = old.favoriteItems == new.favoriteItems && old.currentCity == new.currentCity
        val sameSelection = sameLibrary && old.derived &&
            old.favoriteGroups == new.favoriteGroups && old.selectedGroupId == new.selectedGroupId &&
            old.favoritesCurrentCityOnly == new.favoritesCurrentCityOnly
        val rows = when {
            !sameSelection -> reuseList(old.favoriteRows, favoriteRows(new), FavoriteRowUi::key)
            old.favoritesRealtime == new.favoritesRealtime && old.favoriteFailures == new.favoriteFailures -> old.favoriteRows
            else -> favoriteRows(new, old)
        }
        val hasOtherCity = if (sameLibrary && old.derived) old.hasOtherCityFavorites
            else new.favoriteItems.any { !matchesCity(it, new.currentCity) }
        val nearby = if (old.nearbyCards.isNotEmpty() && old.currentCity.cityId == new.currentCity.cityId &&
            old.sortNearbyByArrival == new.sortNearbyByArrival && old.nearbyStops == new.nearbyStops
        ) old.nearbyCards else reuseList(old.nearbyCards, nearbyCards(new), NearbyStopUi::key)
        return new.copy(
            trackingCards = cards,
            favoriteRows = rows,
            hasOtherCityFavorites = hasOtherCity,
            nearbyCards = nearby,
            derived = true
        )
    }

    // ---- 追踪卡 ----

    /**
     * 每一项追踪一张卡；一起等等车时**每条线各一张**（这样每张都能点进自己那条线的线路页，
     * 「结束」也只去掉这一条）。
     */
    fun trackingCards(sessions: List<TrackingSession>): List<TrackingCardUi> =
        sessions.flatMap { cardsOf(it) }

    private fun cardsOf(session: TrackingSession): List<TrackingCardUi> {
        val state = session.state
        if (!state.isActive) return emptyList()
        val watch = session.watchTarget
        val watched = session.watchedLines
        // 等车阶段一起等的每条线各一张卡（上车后 watchedLines 清空了，只剩坐上的那辆）
        if (watch != null && watched.isNotEmpty()) {
            return watched.map { line -> watchCard(session, watch, line) }
        }

        val open = LineTarget(
            cityId = state.cityId.ifBlank { session.leg.cityId },
            cityName = session.leg.cityName,
            mygolbsCityCode = session.leg.mygolbsCityCode,
            lineId = state.lineId.ifBlank { session.leg.lineId },
            targetOrder = state.targetOrder,
            stopId = state.targetStopId,
            source = session.leg.source,
            lineName = state.lineName
        )
        val sessionState = ArrivalText.stateForSession(state)
        val display = ArrivalText.format(sessionState)
        val loadingDetail = if (state.stopsRemaining < 0) state.statusSummary.ifBlank { display.detail } else display.detail
        val group = session.group
        val key = session.sessionId
        return when {
            watch != null -> listOf(
                TrackingCardUi(
                    key = key,
                    sessionId = session.sessionId,
                    // 一起等上车后只追坐上的那辆，到终点结束
                    title = joinDot("一起等 · 已上 ${state.lineName}", watch.stopName),
                    arrival = ArrivalUi.of(display),
                    detail = joinDot("坐到 ${state.targetStopName}", loadingDetail),
                    open = open,
                    direction = terminalText(state.endStopName),
                    stopsRemaining = state.stopsRemaining,
                    showJourneyContext = true
                )
            )
            group != null -> {
                val routeName = routeTitle(group)
                val legText = if (group.legs.size > 1) "第 ${state.currentLegIndex + 1} 程，共 ${group.legs.size} 程" else ""
                val watchSummary = if (session.isMultiLineWaiting) {
                    "一起等 ${watched.size} 条"
                } else ""
                val phaseText = when {
                    state.legPhase == LegPhase.ON_BOARD -> "已上 ${state.lineName} · 到 ${state.targetStopName}下车"
                    session.isMultiLineWaiting -> {
                        val names = watched.joinToString("、") { it.line.lineName }
                        "${state.boardStopName.ifBlank { state.targetStopName }}上车 · $names"
                    }
                    else -> "${state.lineName} · ${state.boardStopName.ifBlank { state.targetStopName }}上车"
                }
                listOf(
                    TrackingCardUi(
                        key = key,
                        sessionId = session.sessionId,
                        title = joinDot("路线 $routeName", joinDot(legText, watchSummary)),
                        arrival = ArrivalUi.of(display),
                        detail = joinDot(phaseText, loadingDetail),
                        open = open,
                        direction = terminalText(state.endStopName),
                        stopsRemaining = state.stopsRemaining,
                        showJourneyContext = true,
                        // 车上（等下车）不读「快去上车」那套
                        spoken = if (state.legPhase == LegPhase.ON_BOARD) {
                            ""
                        } else {
                            ArrivalText.spoken(
                                sessionState,
                                lineName = state.lineName,
                                stopName = state.boardStopName.ifBlank { state.targetStopName },
                                towards = state.endStopName
                            )
                        }
                    )
                )
            }
            else -> {
                val followUpName = (session.target as? TrackingTarget.SingleLine)
                    ?.takeIf { it.nextTarget != null }
                    ?.nextTargetName
                    ?.takeIf { it.isNotBlank() }
                val singleDetail = if (followUpName != null) {
                    joinDot(loadingDetail, "下车后追踪 $followUpName")
                } else {
                    loadingDetail
                }
                listOf(
                    TrackingCardUi(
                        key = key,
                        sessionId = session.sessionId,
                        title = joinDot("追踪 ${state.lineName}", state.targetStopName),
                        arrival = ArrivalUi.of(display),
                        detail = singleDetail,
                        stopName = state.targetStopName,
                        plate = state.pinnedPlate,
                        direction = terminalText(state.endStopName),
                        stopsRemaining = state.stopsRemaining,
                        showJourneyContext = followUpName != null || state.isSignalLost,
                        open = open,
                        spoken = ArrivalText.spoken(
                            sessionState,
                            lineName = state.lineName,
                            stopName = state.targetStopName,
                            towards = state.endStopName
                        )
                    )
                )
            }
        }
    }

    /** 一起等等车时一条线一张卡：大字是这条线自己到站情况，点进去是这条线的线路页 */
    private fun watchCard(
        session: TrackingSession,
        watch: TrackingTarget.WatchTogether,
        line: WatchedLine
    ): TrackingCardUi {
        val arrival = watchedLineState(line)
        val display = ArrivalText.format(arrival)
        val inChoice = session.boardChoice?.options?.any { it.lineId == line.line.lineId } == true
        val detail = when {
            inChoice -> joinDot("都在 ${watch.stopName}", "选一下上了哪辆")
            line.isArrived -> "到站了，快去上车"
            else -> display.detail
        }
        return TrackingCardUi(
            key = "${session.sessionId}:${line.line.lineId}",
            sessionId = session.sessionId,
            title = joinDot("追踪 ${line.line.lineName}", watch.stopName),
            arrival = ArrivalUi.of(display),
            detail = detail,
            open = LineTarget(
                cityId = watch.cityId,
                cityName = watch.cityName,
                mygolbsCityCode = watch.mygolbsCityCode,
                lineId = line.line.lineId,
                targetOrder = line.line.stopOrder,
                stopId = line.line.stopIdOnLine.ifBlank { watch.stopId },
                source = line.line.source,
                lineName = line.line.lineName
            ),
            spoken = ArrivalText.spoken(
                arrival,
                lineName = line.line.lineName,
                stopName = watch.stopName,
                towards = line.line.endStopName
            ),
            stopName = watch.stopName,
            plate = line.plate,
            direction = terminalText(line.line.endStopName),
            stopsRemaining = line.stopsRemaining,
            showJourneyContext = inChoice,
            watchLineId = line.line.lineId
        )
    }

    /** 一起等里一条线此刻的到站状态 */
    fun watchedLineState(line: WatchedLine): ArrivalState = when {
        !line.hasData -> ArrivalState.NoService(line.statusText.ifBlank { "暂无数据" })
        line.busId == null -> ArrivalState.NoService(line.statusText.ifBlank { "暂无在途车辆" })
        line.isArrived -> ArrivalState.Arriving()
        else -> ArrivalState.OnTheWay(
            stopsAway = line.stopsRemaining.takeIf { it >= 0 },
            minutes = ArrivalText.minutesOf(line.etaSeconds)
        )
    }

    // ---- 收藏 ----

    fun favoriteRows(state: BusHomeUiState): List<FavoriteRowUi> = favoriteRows(state, null)

    /** 只有列表、分组与筛选都没变才传 previous；在格式化、站内排序之前复用未变化的行。 */
    private fun favoriteRows(state: BusHomeUiState, previous: BusHomeUiState?): List<FavoriteRowUi> {
        val groupId = state.selectedGroupId
        val colorOf = state.favoriteGroups.mapNotNull { group -> group.color?.let { group.id to it } }.toMap()
        return state.favoriteItems
            .filter { (!state.favoritesCurrentCityOnly || matchesCity(it, state.currentCity)) && (groupId == null || it.groupId == groupId) }
            .mapIndexed { index, item ->
                val key = if (item is FavoriteItem.Stop) item.stop.id else item.key
                val stop = state.favoritesRealtime[key]
                val warning = state.favoriteFailures[key]
                val old = previous?.favoriteRows?.getOrNull(index)
                if (old != null && old.key == item.key && previous.favoritesRealtime[key] == stop &&
                    previous.favoriteFailures[key] == warning) return@mapIndexed old
                val color = item.groupId?.let(colorOf::get)
                when (item) {
                    is FavoriteItem.Stop -> {
                        val row = stopRow(item, stop)
                        val arrival = when {
                            warning == null -> row.arrival
                            stop == null -> ArrivalUi(warning, "", ArrivalTone.Warn)
                            else -> row.arrival.copy(small = warning, tone = ArrivalTone.Warn)
                        }
                        row.copy(
                            groupColor = color,
                            arrival = arrival,
                            warning = warning.takeIf { stop != null },
                            isFailed = stop == null && warning != null,
                            spoken = warning?.let { "${row.lineName}，$it" } ?: row.spoken
                        )
                    }
                    is FavoriteItem.Route -> routeRow(item).copy(groupColor = color)
                    is FavoriteItem.Station -> {
                        val row = stationRow(item, stop)
                        val failed = stop == null && warning != null
                        row.copy(groupColor = color, warning = warning,
                            status = if (failed) StationStatus.Failed else row.status,
                            arrival = if (failed) null else row.arrival,
                            spoken = warning?.let { "${row.title}，$it" } ?: row.spoken)
                    }
                }
            }
    }

    /** 判断一条收藏是否属于 [currentCity]（兼容不同数据源的城市 ID、区划码与城市名） */
    fun matchesCity(item: FavoriteItem, currentCity: TransitCity): Boolean = when (item) {
        is FavoriteItem.Stop -> matchesCity(
            cityId = item.stop.cityId,
            cityName = item.stop.cityName,
            mygolbsCityCode = item.stop.mygolbsCityCode,
            currentCity = currentCity
        )
        is FavoriteItem.Station -> matchesCity(
            cityId = item.station.cityId,
            cityName = item.station.cityName,
            mygolbsCityCode = item.station.mygolbsCityCode,
            currentCity = currentCity
        )
        is FavoriteItem.Route -> {
            val primary = item.route.legs.firstNotNullOfOrNull { it.primaryLine }
            if (primary == null) {
                true
            } else {
                matchesCity(
                    cityId = primary.cityId,
                    cityName = primary.cityName,
                    mygolbsCityCode = primary.mygolbsCityCode,
                    currentCity = currentCity
                )
            }
        }
    }

    private fun matchesCity(
        cityId: String,
        cityName: String,
        mygolbsCityCode: String?,
        currentCity: TransitCity
    ): Boolean {
        val id = cityId.trim()
        val name = cityName.trim()
        val mgCode = mygolbsCityCode?.trim().orEmpty()
        if (id.isEmpty() && name.isEmpty() && mgCode.isEmpty()) return true

        val curId = currentCity.cityId.trim()
        val curMg = currentCity.mygolbsCityCode?.trim().orEmpty()
        if (id.isNotEmpty() && (id == curId || (curMg.isNotEmpty() && id == curMg))) {
            return true
        }
        if (mgCode.isNotEmpty() && (mgCode == curMg || (curId.isNotEmpty() && mgCode == curId))) {
            return true
        }
        val cleanItem = ProvinceCityCatalog.cleanCityName(name)
        val cleanCurrent = ProvinceCityCatalog.cleanCityName(currentCity.cityName)
        if (cleanItem.isNotEmpty() && cleanCurrent.isNotEmpty()) {
            return cleanItem == cleanCurrent
        }
        return false
    }

    private fun stopRow(item: FavoriteItem.Stop, realtime: NearbyStop?): FavoriteRowUi.Stop {
        val fav = item.stop
        val status = realtime?.lines?.firstOrNull { it.line.lineId == fav.lineId } ?: realtime?.lines?.firstOrNull()
        // 收藏里可能没存到名字（数据源给了空名字、或者是旧版本存的）：先用实时数据里这条线的名字补，
        // 再退回线路号，免得首页只剩一个空徽标（issue #20）
        val lineName = fav.displayLineName.ifBlank { status?.line?.displayLineName.orEmpty() }
        val display = if (status == null) {
            ArrivalText.format(ArrivalState.Loading, lineName = lineName, stopName = fav.targetStopName, towards = fav.endStop)
        } else {
            arrivalDisplayFor(
                status,
                nextDepartureIsFromStart = true,
                lineName = lineName,
                stopName = fav.targetStopName,
                towards = fav.endStop
            )
        }
        return FavoriteRowUi.Stop(
            key = item.key,
            lineName = lineName,
            stopName = fav.targetStopName,
            direction = terminalText(fav.endStop, fav.startStop),
            arrival = ArrivalUi.of(display),
            open = lineTargetOf(fav, lineName),
            spoken = display.spoken
        )
    }

    /** 收藏的站首页列几条线（按到站先后） */
    const val STATION_PREVIEW_LINES = 3

    /**
     * 收藏的站（issue #47）。[platform] 是 `refreshFavoritesRealtime` 找回的默认站台：null = 还没查到（正在查车），
     * 没有线路 = 查不到这个站（可能临时改道）。
     */
    fun stationRow(item: FavoriteItem.Station, platform: NearbyStop?): FavoriteRowUi.Station {
        val fav = item.station
        val title = joinDot(fav.stopName, fav.platformLabel)
        val open = StopTarget(
            cityId = fav.cityId,
            stopId = fav.stopId,
            stopName = fav.stopName,
            physicalStId = fav.physicalStId,
            namesakeStId = fav.namesakeStId,
            lat = fav.wgsLat,
            lng = fav.wgsLng
        )
        if (platform == null || platform.lines.isEmpty()) {
            return FavoriteRowUi.Station(
                key = item.key,
                title = title,
                lines = emptyList(),
                lineCount = 0,
                status = if (platform == null) StationStatus.Loading else StationStatus.NotFound,
                arrival = if (platform == null) ArrivalUi.of(ArrivalText.format(ArrivalState.Loading)) else null,
                open = open
            )
        }
        // 站点接口给的线：按到站先后排，先到的在前；同样先后时保持接口顺序
        val ranked = platform.lines
            .filter { it.line.lineId.isNotBlank() || it.line.displayLineName.isNotBlank() }
            .map { status ->
                val lineName = status.line.displayLineName
                val display = arrivalDisplayFor(
                    status,
                    nextDepartureIsFromStart = false,
                    lineName = lineName,
                    stopName = fav.stopName,
                    towards = status.line.endStop
                )
                Triple(status, display, arrivalRank(status))
            }
            .withIndex()
            .sortedWith(compareBy({ it.value.third }, { it.index }))
            .map { it.value }
        val lines = ranked.take(STATION_PREVIEW_LINES).map { (status, display, _) ->
            StationLineUi(
                lineName = status.line.displayLineName,
                direction = terminalText(status.line.endStop, status.line.startStop),
                short = display.short,
                arrival = ArrivalUi.of(display)
            )
        }
        val first = ranked.firstOrNull()
        return FavoriteRowUi.Station(
            key = item.key,
            title = title,
            lines = lines,
            lineCount = ranked.size,
            status = StationStatus.Ready,
            arrival = first?.second?.let { ArrivalUi.of(it).copy(small = "${ranked.size} 条线") },
            open = open,
            spoken = first?.second?.spoken.orEmpty()
        )
    }

    /** 站里一条线的先后，见 [ArrivalText.arrivalRank]；和 [arrivalDisplayFor] 选的是同一辆车 */
    private fun arrivalRank(status: NearbyStopLineStatus): Int =
        ArrivalText.arrivalRank(status.targetOrder, status.approachingBuses, status.statusText)

    private fun routeRow(item: FavoriteItem.Route): FavoriteRowUi.Route {
        val route = item.route
        val lines = route.legs.mapNotNull { it.primaryLine?.lineName?.takeIf(String::isNotBlank) }
        val transfers = route.legs.size - 1
        val linesText = joinDot(
            lines.joinToString(" › "),
            if (transfers > 0) "换乘 $transfers 次" else ""
        )
        return FavoriteRowUi.Route(
            key = item.key,
            routeId = route.id,
            title = routeTitle(route),
            linesText = linesText,
            lines = lines,
            legCount = route.legs.size
        )
    }

    fun routeTitle(route: TransitGroup): String {
        val ends = directionText(route.originStopName, route.destinationStopName)
        return route.name.trim().ifBlank { ends }
    }

    fun lineTargetOf(fav: FavoriteStationLine, lineName: String = fav.displayLineName): LineTarget = LineTarget(
        cityId = fav.cityId,
        cityName = fav.cityName,
        mygolbsCityCode = fav.mygolbsCityCode,
        lineId = fav.lineId,
        targetOrder = fav.targetOrder,
        stopId = fav.targetStopId,
        source = fav.source,
        lineName = lineName
    )

    // ---- 附近 ----

    fun nearbyCards(state: BusHomeUiState): List<NearbyStopUi> {
        val cityId = state.currentCity.cityId
        return state.nearbyStops.map { stop ->
            // 排序切换开着时先到的线在前（issue #56），同样先后时保持接口顺序；关着按接口顺序
            val lines = if (state.sortNearbyByArrival) stop.lines.sortedBy { arrivalRank(it) } else stop.lines
            NearbyStopUi(
                key = nearbyKey(stop),
                distanceMeters = stop.distanceMeters?.takeIf { it >= 0 },
                subway = stop.subwayLineNames.firstOrNull().orEmpty(),
                name = stop.name,
                meta = joinDot(
                    RouteProjectionMath.formatDistanceText(stop.distanceMeters),
                    if (stop.lines.isNotEmpty()) "${stop.lines.size} 条线" else "",
                    stop.subwayLineNames.firstOrNull().orEmpty()
                ),
                lines = lines.mapIndexed { index, status ->
                    NearbyLineUi(
                        key = "${status.line.lineId}_${status.targetOrder}_$index",
                        lineName = status.line.displayLineName,
                        direction = terminalText(status.line.endStop, status.line.startStop),
                        arrival = arrivalFor(status, nextDepartureIsFromStart = false),
                        open = LineTarget(
                            cityId = cityId,
                            lineId = status.line.lineId,
                            targetOrder = status.targetOrder,
                            stopId = stop.stopId,
                            source = status.line.source,
                            lineName = status.line.displayLineName
                        )
                    )
                },
                open = StopTarget(
                    cityId = cityId,
                    stopId = stop.stopId,
                    stopName = stop.name,
                    physicalStId = stop.physicalStId.orEmpty(),
                    namesakeStId = stop.namesakeStId.orEmpty(),
                    lat = stop.wgsLat,
                    lng = stop.wgsLng
                )
            )
        }
    }

    /** 附近站的列表 key：数据源 + 站 id，没有 id 时用名字和坐标 */
    fun nearbyKey(stop: NearbyStop): String =
        "${stop.source.name}_${stop.stopId.ifBlank { "${stop.name}_${stop.wgsLat}_${stop.wgsLng}" }}"

    // ---- 到站文字 ----

    /**
     * 一条线在某站的到站文字。
     *
     * 有车：按最近那辆算（[ArrivalText]）。没车：
     * - [nextDepartureIsFromStart] 为 true 时（收藏走的是线路详情接口，`preArrivalTime` 是始发站下一班发车时间）
     *   写「下一班 07:20 · 从 X 发车」；
     * - 数据源给了状态字（「等待发车」「末班已过」「预计 07:31 到达」）就照写；
     * - 都没有写「暂无在途车辆」。
     */
    fun arrivalFor(status: NearbyStopLineStatus, nextDepartureIsFromStart: Boolean): ArrivalUi =
        ArrivalUi.of(arrivalDisplayFor(status, nextDepartureIsFromStart))

    /** 同 [arrivalFor]，带朗读整句（长辈版「读给我听」）；[lineName]、[stopName]、[towards] 只用于朗读 */
    fun arrivalDisplayFor(
        status: NearbyStopLineStatus,
        nextDepartureIsFromStart: Boolean,
        lineName: String = "",
        stopName: String = "",
        towards: String = ""
    ): ArrivalDisplay {
        fun format(state: ArrivalState) = ArrivalText.format(state, lineName = lineName, stopName = stopName, towards = towards)
        // 不能直接拿列表第一条：收藏走的是线路详情接口，车是按出场顺序给的，第一辆可能是刚出场的头班车
        // （还有几十站，算出「89 分钟」），和线路页「最近那辆」的 7 分钟对不上（issue #33）。
        // 这里和线路页 / 小组件用同一个口径：开到本站之前的车里「站序 + 站间进度」最大的那辆。
        val bus = ArrivalText.nearestBus(status.targetOrder, status.approachingBuses)
            ?: status.approachingBuses.firstOrNull()
        if (bus != null) {
            return format(ArrivalText.stateForBus(status.targetOrder, bus))
        }
        val next = status.preArrivalTime?.takeIf { nextDepartureIsFromStart && ArrivalText.parseClock(it) != null }
        if (next != null && !isEndedText(status.statusText)) {
            return format(
                ArrivalState.AllPassed(nextDeparture = next, startStop = status.line.startStop, lastTime = status.line.lastTime)
            )
        }
        val text = status.statusText.trim()
        if (text.isNotEmpty()) {
            val tone = if (isEndedText(text)) ArrivalTone.Warn else ArrivalTone.Mute
            // 数据源的状态字照写照读
            return ArrivalDisplay(
                value = text,
                unit = null,
                detail = "",
                short = text,
                tone = tone,
                spoken = format(ArrivalState.NoService(text)).spoken
            )
        }
        return format(ArrivalState.NoService("暂无在途车辆"))
    }

    private fun isEndedText(text: String): Boolean =
        END_WORDS.any { text.contains(it) }

    private val END_WORDS = listOf("末班已过", "停运", "不在运营", "未开通", "暂停")

    // ---- 小工具 ----

    /**
     * 首页卡片的方向只写「→ 终点」，不写始发站：部分线路始发站名较长，和到站文字挤一行放不下。
     * 没有终点时退回始发站。
     */
    fun terminalText(end: String, start: String = ""): String {
        val e = end.trim()
        return if (e.isNotEmpty()) "→ $e" else start.trim()
    }

    /** 「始发 → 终点」；没有始发站时只写「→ 终点」（路线标题用，首页卡片用 [terminalText]） */
    fun directionText(start: String, end: String): String {
        val s = start.trim()
        val e = end.trim()
        return when {
            s.isNotEmpty() && e.isNotEmpty() -> "$s → $e"
            e.isNotEmpty() -> "→ $e"
            else -> s
        }
    }

    /** 用「 · 」连起非空的几段 */
    fun joinDot(vararg parts: String): String = parts.filter { it.isNotBlank() }.joinToString(" · ")

    private fun <T : Any> reuseList(old: List<T>, new: List<T>, key: (T) -> String): List<T> {
        if (old == new) return old
        val oldByKey = old.associateBy(key)
        return new.map { item -> oldByKey[key(item)]?.takeIf { it == item } ?: item }
    }
}
