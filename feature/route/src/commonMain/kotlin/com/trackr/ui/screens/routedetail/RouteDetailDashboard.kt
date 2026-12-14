package com.trackr.ui.screens.routedetail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.dashboard.DashChip
import com.trackr.core.designsystem.component.dashboard.DashRow
import com.trackr.core.designsystem.component.dashboard.DashTile
import com.trackr.core.designsystem.component.dashboard.DashTitle
import com.trackr.core.designsystem.component.dashboard.InstrumentLabel
import com.trackr.core.designsystem.component.dashboard.MatrixMetric
import com.trackr.core.designsystem.component.dashboard.SignalDot
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_check
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.resources.ic_plus
import com.trackr.core.designsystem.resources.ic_walk
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.domain.tracking.WatchTogetherRoute
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.CandidateLineRealtimeInfo
import com.trackr.core.model.GroupTrackingSessionState
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg
import com.trackr.feature.route.resources.Res as RouteRes
import com.trackr.feature.route.resources.route_detail_change_alight_stop
import com.trackr.feature.route.resources.route_detail_connecting
import com.trackr.feature.route.resources.route_detail_line_detail
import com.trackr.feature.route.resources.route_detail_more_lines
import com.trackr.feature.route.resources.route_detail_no_candidates
import com.trackr.feature.route.resources.route_detail_no_realtime
import com.trackr.feature.route.resources.route_detail_stops_to
import com.trackr.feature.route.resources.route_detail_waiting
import com.trackr.feature.route.resources.route_detail_watch_ride
import com.trackr.feature.route.resources.route_selected
import com.trackr.feature.route.resources.route_unselected
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

internal fun routeDetailDashboardSubtitle(group: TransitGroup): String {
    if (WatchTogetherRoute.isWatchRoute(group)) {
        val count = group.legs.single().candidateLines.size
        return "WATCH TOGETHER · $count LINES"
    }
    val legs = group.legs.size
    val transfers = (legs - 1).coerceAtLeast(0)
    return buildString {
        append(if (legs == 1) "1 LEG" else "$legs LEGS")
        if (transfers > 0) append(" · $transfers TRANSFER")
    }
}

@Composable
internal fun RouteDetailDashboard(
    group: TransitGroup,
    session: GroupTrackingSessionState?,
    realtimeSummaries: Map<String, String>,
    candidateRealtimeMap: Map<String, CandidateLineRealtimeInfo>,
    selectedLineKeys: Map<String, String>,
    selectedLineIdsByLeg: Map<String, Set<String>>,
    boardChoiceSessionId: String?,
    padding: PaddingValues,
    onEvent: (RouteDetailEvent) -> Unit
) {
    val totalStops = group.legs.sumOf { leg ->
        val legKey = "${group.id}_${leg.legIndex}"
        legStopCount(leg, selectedLineKeys[legKey])
    }
    val firstStop = group.legs.firstOrNull()?.fromStopName.orEmpty()
    val lastStop = group.legs.lastOrNull()?.toStopName.orEmpty()
    val chainLabel = if (firstStop.isNotBlank() && lastStop.isNotBlank()) {
        "$firstStop → $lastStop"
    } else {
        firstStop.ifBlank { group.name }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = padding.calculateTopPadding() + 4.dp,
            end = 16.dp,
            bottom = padding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 顶部路线链摘要条
        item(key = "dash_meta", contentType = "route_meta") {
            DashRow(Modifier.fillMaxWidth().padding(horizontal = 4.dp), gap = 8) {
                Box(
                    Modifier
                        .size(6.dp)
                        .background(MaterialTheme.colorScheme.onSurface, CircleShape)
                )
                InstrumentLabel(
                    text = chainLabel,
                    modifier = Modifier.weight(1f),
                    size = 11
                )
                val rightTag = buildList {
                    if (group.category.displayName.isNotBlank()) add(group.category.displayName)
                    if (totalStops > 0) add("$totalStops STOPS")
                }.joinToString(" · ")
                if (rightTag.isNotBlank()) {
                    InstrumentLabel(text = rightTag, size = 10)
                }
            }
        }

        // 进行中追踪主磁贴（反色 Hero）
        if (session != null) {
            item(key = "dash_tracking", contentType = "route_tracking") {
                RouteTrackingHeroTile(
                    session = session,
                    boardChoiceSessionId = boardChoiceSessionId,
                    onChooseBoardedBus = { sid -> onEvent(RouteDetailEvent.OpenChooseBoardedBus(sid)) }
                )
            }
        }

        // 分段 Bento 磁贴 + 段间圆点换乘连接
        group.legs.forEachIndexed { index, leg ->
            item(key = "dash_leg_${leg.legIndex}", contentType = "route_leg") {
                val legKey = "${group.id}_${leg.legIndex}"
                DashLegTile(
                    leg = leg,
                    index = index,
                    isWatchLeg = WatchTogetherRoute.isWatchLeg(leg),
                    selectedLineId = selectedLineKeys[legKey],
                    selectedLineIds = selectedLineIdsByLeg[legKey],
                    infoOf = { candidate ->
                        candidateRealtimeMap["${group.id}_${leg.legIndex}_${candidate.lineId}"]
                            ?: candidateRealtimeMap["${candidate.lineId}_${candidate.toStopOrder}"]
                    },
                    fallbackEtaOf = { candidate ->
                        realtimeSummaries["${candidate.lineId}_${candidate.toStopOrder}"]
                    },
                    onSelect = { lineId -> onEvent(RouteDetailEvent.SelectLine(leg.legIndex, lineId)) },
                    onAdd = { onEvent(RouteDetailEvent.OpenAddLinePicker(leg.legIndex)) },
                    onChangeAlightStop = { onEvent(RouteDetailEvent.OpenAlightStopPicker(leg.legIndex)) },
                    onOpenLine = { onEvent(RouteDetailEvent.OpenLine(it)) }
                )
            }
            if (index < group.legs.lastIndex) {
                item(key = "dash_transfer_${leg.legIndex}", contentType = "route_walk") {
                    DashTransferDivider(nextLeg = group.legs[index + 1])
                }
            }
        }
    }
}

@Composable
private fun RouteTrackingHeroTile(
    session: GroupTrackingSessionState,
    boardChoiceSessionId: String?,
    onChooseBoardedBus: (String) -> Unit
) {
    val ink = MaterialTheme.colorScheme.inverseOnSurface
    val muted = ink.copy(alpha = 0.68f)
    val state = session.trackingSessionState
    val etaMinutes = state?.etaSeconds?.takeIf { it > 0 }?.let { (it + 59) / 60 }
    val metric = when {
        etaMinutes != null -> "$etaMinutes MIN"
        state?.stopsRemaining == 0 -> "NOW"
        else -> stringResource(RouteRes.string.route_detail_waiting)
    }

    DashTile(inverse = true, padding = 18, gap = 10) {
        DashRow {
            SignalDot(TrackrTheme.colors.inverseAccent)
            InstrumentLabel(
                text = "LEG ${(session.activeLegIndex + 1).toString().padStart(2, '0')} · TRACKING",
                color = ink,
                size = 11
            )
            Spacer(Modifier.weight(1f))
            InstrumentLabel(
                text = "${session.activeLegIndex + 1} / ${session.totalLegs}",
                color = muted,
                size = 10
            )
        }
        DashRow(gap = 12) {
            MatrixMetric(value = metric, size = 36, modifier = Modifier.weight(1f), color = ink)
            Column(horizontalAlignment = Alignment.End) {
                if (state != null && state.stopsRemaining >= 0) {
                    DashTitle(
                        text = state.boardStopName.ifBlank { state.targetStopName },
                        size = 14,
                        color = ink
                    )
                    InstrumentLabel(
                        text = stringResource(
                            RouteRes.string.route_detail_stops_to,
                            state.stopsRemaining,
                            state.boardStopName.ifBlank { state.targetStopName }
                        ),
                        color = muted,
                        size = 10
                    )
                }
            }
        }
        val summary = state?.statusSummary ?: stringResource(RouteRes.string.route_detail_connecting)
        HorizontalDivider(color = ink.copy(alpha = 0.14f))
        InstrumentLabel(text = summary, color = muted, size = 11)
        if (boardChoiceSessionId != null) {
            Button(
                onClick = { onChooseBoardedBus(boardChoiceSessionId) },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("多辆车同时到站，选择上了哪辆")
            }
        }
    }
}

@Composable
private fun DashLegTile(
    leg: TransitLeg,
    index: Int,
    isWatchLeg: Boolean,
    selectedLineId: String?,
    selectedLineIds: Set<String>?,
    infoOf: (CandidateLine) -> CandidateLineRealtimeInfo?,
    fallbackEtaOf: (CandidateLine) -> String?,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onChangeAlightStop: () -> Unit,
    onOpenLine: (CandidateLine) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val stopsCount = legStopCount(leg, selectedLineId)
    val legCode = "LEG ${(index + 1).toString().padStart(2, '0')}"

    DashTile(padding = 16, gap = 12) {
        // 顶部段号点阵胶囊 + 角色 + 站数
        DashRow(gap = 8) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (index == 0) colors.inverseSurface else colors.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                MatrixMetric(
                    value = legCode,
                    size = 13,
                    color = if (index == 0) colors.inverseOnSurface else colors.onSurface
                )
            }
            InstrumentLabel(
                text = when {
                    isWatchLeg -> "WATCH · 一起等"
                    index == 0 -> "BOARDING · 上车站"
                    else -> "TRANSFER · 换乘上车"
                },
                modifier = Modifier.weight(1f),
                size = 10
            )
            if (stopsCount > 0) {
                InstrumentLabel(text = "$stopsCount STOPS", size = 10)
            }
        }

        // 上车站名
        DashRow(gap = 10, modifier = Modifier.padding(horizontal = 2.dp)) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .border(2.5.dp, colors.onSurface, CircleShape)
            )
            DashTitle(text = leg.fromStopName, size = 16, modifier = Modifier.weight(1f))
        }

        // 候选线路列表
        if (leg.candidateLines.isEmpty()) {
            InstrumentLabel(text = stringResource(RouteRes.string.route_detail_no_candidates), size = 12)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                leg.candidateLines.forEach { candidate ->
                    val info = infoOf(candidate)
                    val selected = when {
                        isWatchLeg -> true
                        selectedLineIds != null -> candidate.lineId in selectedLineIds
                        else -> candidate.lineId == selectedLineId
                    }
                    DashCandidateRow(
                        candidate = candidate,
                        info = info,
                        fallbackEta = fallbackEtaOf(candidate),
                        selected = selected,
                        onClick = { if (isWatchLeg) onOpenLine(candidate) else onSelect(candidate.lineId) },
                        onOpenLine = { onOpenLine(candidate) }
                    )
                }
            }
        }

        // 添加候选线胶囊
        DashRow(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.surfaceVariant)
                .clickable(role = Role.Button, onClick = onAdd)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            gap = 4
        ) {
            Icon(
                imageVector = vectorResource(Res.drawable.ic_plus),
                contentDescription = null,
                tint = colors.onSurface,
                modifier = Modifier.size(14.dp)
            )
            InstrumentLabel(
                text = stringResource(RouteRes.string.route_detail_more_lines),
                color = colors.onSurface,
                size = 11
            )
        }

        // 下车站凹槽条 + 换下车站胶囊
        DashRow(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.background)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            gap = 10
        ) {
            Column(modifier = Modifier.weight(1f)) {
                val alightHeader = when {
                    isWatchLeg -> "WATCH · 一起等"
                    stopsCount > 0 -> "ALIGHT · 坐 $stopsCount 站下车"
                    else -> "ALIGHT · 下车站"
                }
                InstrumentLabel(text = alightHeader, size = 9)
                Spacer(Modifier.height(2.dp))
                DashTitle(
                    text = if (isWatchLeg) {
                        stringResource(RouteRes.string.route_detail_watch_ride)
                    } else {
                        leg.toStopName.ifBlank { "未设下车站" }
                    },
                    size = 13,
                    color = colors.onSurface
                )
            }
            if (!isWatchLeg && leg.candidateLines.isNotEmpty()) {
                DashChip(
                    label = stringResource(RouteRes.string.route_detail_change_alight_stop),
                    modifier = Modifier.testTag("btn_change_alight_${leg.legIndex}"),
                    size = 11,
                    background = colors.surface,
                    ink = colors.onSurface,
                    onClick = onChangeAlightStop
                )
            }
        }
    }
}

@Composable
private fun DashCandidateRow(
    candidate: CandidateLine,
    info: CandidateLineRealtimeInfo?,
    fallbackEta: String?,
    selected: Boolean,
    onClick: () -> Unit,
    onOpenLine: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val container = if (selected) colors.inverseSurface else colors.background
    val ink = if (selected) colors.inverseOnSurface else colors.onSurface
    val muted = if (selected) colors.inverseOnSurface.copy(alpha = 0.68f) else colors.onSurfaceVariant
    val checkDescription = if (selected) {
        stringResource(RouteRes.string.route_selected)
    } else {
        stringResource(RouteRes.string.route_unselected)
    }

    val etaMinutes = info?.estimatedMinutes?.takeIf { it in 1 until Int.MAX_VALUE }
    val stopsAway = info?.stopsAway?.takeIf { it in 0 until Int.MAX_VALUE }
    val isApproaching = stopsAway != null && stopsAway <= 2
    val rawEta = info?.shortChipEta?.takeIf { it.isNotBlank() }
        ?: info?.etaText?.takeIf { it.isNotBlank() }
        ?: fallbackEta
        ?: stringResource(RouteRes.string.route_detail_no_realtime)
    val matrixMetric = when {
        stopsAway == 0 -> "NOW"
        etaMinutes != null -> "$etaMinutes MIN"
        else -> null
    }
    val subStatus = when {
        stopsAway != null && stopsAway > 0 && matrixMetric != null -> "$stopsAway 站"
        matrixMetric == null -> rawEta
        else -> if (stopsAway == 0) "即将进站" else ""
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(container)
            .clickable(onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 14.dp, vertical = if (selected) 12.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 勾选指示圆
        if (selected) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .background(ink, CircleShape)
                    .semantics { contentDescription = checkDescription },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = vectorResource(Res.drawable.ic_check),
                    contentDescription = null,
                    tint = container,
                    modifier = Modifier.size(13.dp)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .border(1.5.dp, colors.outline, CircleShape)
                    .semantics { contentDescription = checkDescription }
            )
        }

        // 线路名
        Text(
            text = candidate.lineName,
            fontSize = if (selected) 15.sp else 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // 中间实时副状态（即将进站配信号红点）
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (isApproaching) {
                SignalDot(
                    color = if (selected) TrackrTheme.colors.inverseAccent else colors.secondary
                )
            }
            if (subStatus.isNotBlank()) {
                InstrumentLabel(text = subStatus, color = muted, size = 11)
            }
        }

        // 右侧点阵倒计时 + 详情箭头
        if (matrixMetric != null) {
            MatrixMetric(
                value = matrixMetric,
                size = if (selected) 17 else 15,
                color = ink
            )
        }
        Icon(
            imageVector = vectorResource(Res.drawable.ic_chevron_right),
            contentDescription = stringResource(RouteRes.string.route_detail_line_detail),
            tint = muted,
            modifier = Modifier
                .size(18.dp)
                .clickable(onClick = onOpenLine)
        )
    }
}

@Composable
private fun DashTransferDivider(nextLeg: TransitLeg) {
    val colors = MaterialTheme.colorScheme
    val meters = nextLeg.walkingDistanceMeters
    val label = if (meters > 0) "TRANSFER · 步行 ${meters}M 换乘" else "TRANSFER · 同站换乘"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TransferDots()
        DashRow(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.surfaceVariant)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            gap = 5
        ) {
            Icon(
                imageVector = vectorResource(Res.drawable.ic_walk),
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(13.dp)
            )
            InstrumentLabel(text = label, color = colors.onSurfaceVariant, size = 10)
        }
        TransferDots()
    }
}

@Composable
private fun TransferDots() {
    val dotColor = MaterialTheme.colorScheme.outline
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) {
            Box(Modifier.size(4.dp).background(dotColor, CircleShape))
        }
    }
}

private fun legStopCount(leg: TransitLeg, selectedLineId: String?): Int {
    val line = leg.candidateLines.firstOrNull { it.lineId == selectedLineId } ?: leg.primaryLine ?: return 0
    return (line.toStopOrder - line.fromStopOrder + 1).coerceAtLeast(0)
}
