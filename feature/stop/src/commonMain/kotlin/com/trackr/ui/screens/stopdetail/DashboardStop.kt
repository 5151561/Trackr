package com.trackr.ui.screens.stopdetail

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.TrackrProximityDots
import com.trackr.core.designsystem.component.dashboard.DashButton
import com.trackr.core.designsystem.component.dashboard.DashChip
import com.trackr.core.designsystem.component.dashboard.DashFooter
import com.trackr.core.designsystem.component.dashboard.DashIcon
import com.trackr.core.designsystem.component.dashboard.DashRow
import com.trackr.core.designsystem.component.dashboard.DashTile
import com.trackr.core.designsystem.component.dashboard.DashTitle
import com.trackr.core.designsystem.component.dashboard.DashTop
import com.trackr.core.designsystem.component.dashboard.InstrumentLabel
import com.trackr.core.designsystem.component.dashboard.MatrixMetric
import com.trackr.core.designsystem.component.dashboard.SignalDot
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_favorite
import com.trackr.core.designsystem.resources.action_unfavorite
import com.trackr.core.designsystem.resources.ic_qr_code
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.domain.arrival.ArrivalDisplay
import com.trackr.core.domain.arrival.ArrivalTone
import com.trackr.feature.stop.resources.Res as StopRes
import com.trackr.feature.stop.resources.stop_exit_select
import com.trackr.feature.stop.resources.stop_no_lines
import com.trackr.feature.stop.resources.stop_pick_lines
import com.trackr.feature.stop.resources.stop_selected_count
import com.trackr.ui.components.common.FavoriteStarIcon
import com.trackr.ui.components.sort.LineSortToggle
import com.trackr.ui.components.sort.LineSortToggleTags
import com.trackr.ui.icons.TrackrIcons
import com.trackr.ui.layout.trackrAnimateItemPlacement
import com.trackr.ui.motion.LocalSharedOriginRegistry
import com.trackr.ui.motion.SharedOrigin
import com.trackr.ui.motion.TrackrSharedKey
import com.trackr.ui.motion.trackrLineOriginSharedBounds
import org.jetbrains.compose.resources.stringResource

private val TransferTileShape = RoundedCornerShape(20.dp)

@Composable
internal fun StopTop(state: StopDetailUiState, send: (StopDetailEvent) -> Unit) {
    if (state.selecting) {
        val colors = MaterialTheme.colorScheme
        val subtitle = listOf(state.stopName, state.selectedPlatformLabel)
            .filter { it.isNotBlank() }
            .joinToString(" · ")
        DashRow(
            Modifier.fillMaxWidth()
                .background(colors.background)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.surface)
                    .clickable(role = Role.Button) { send(StopDetailEvent.CancelSelecting) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    TrackrIcons.Close,
                    contentDescription = stringResource(StopRes.string.stop_exit_select),
                    modifier = Modifier.size(20.dp),
                    tint = colors.onSurface,
                )
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                DashTitle(stringResource(StopRes.string.stop_selected_count, state.selectedLineKeys.size), size = 18)
                if (subtitle.isNotBlank()) {
                    InstrumentLabel(subtitle, Modifier.padding(top = 3.dp), size = 11)
                }
            }
            Spacer(Modifier.size(44.dp))
        }
        return
    }
    val stop = state.stops.getOrNull(state.selectedStopIndex)
    val info = listOfNotNull(
        stop?.distanceMeters?.takeIf { it >= 0 }?.let { "${it}M" },
        stop?.lines?.let { "${it.size} LINES" },
        stop?.subwayLineNames?.firstOrNull()
    ).joinToString(" · ")
    DashTop(state.stopName, info, { send(StopDetailEvent.Back) }) {
        if (stop != null) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .testTag(StopDetailTags.STATION_FAVORITE)
                    .clickable(role = Role.Button) { send(StopDetailEvent.ToggleStationFavorite) },
                contentAlignment = Alignment.Center,
            ) {
                FavoriteStarIcon(
                    isFavorite = state.isStationFavorite,
                    contentDescription = if (state.isStationFavorite) "取消收藏整站" else "收藏整站",
                    activeTint = MaterialTheme.colorScheme.primary,
                    inactiveTint = MaterialTheme.colorScheme.onSurface,
                    size = 20.dp,
                )
            }
            Box(
                Modifier.size(44.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
                    .testTag(StopDetailTags.NAVIGATE)
                    .clickable(role = Role.Button) { send(StopDetailEvent.OpenExternalMap) },
                Alignment.Center
            ) {
                Icon(TrackrIcons.Navigation, "导航到此站", Modifier.size(20.dp))
            }
        } else {
            // 加载期间预留与右侧两个圆钮相同的占位宽，避免数据返回后站点标题向左跳动
            Spacer(Modifier.size(44.dp))
            Spacer(Modifier.size(44.dp))
        }
    }
}

@Composable
internal fun StopFooter(state: StopDetailUiState, watch: WatchTogetherUi?, send: (StopDetailEvent) -> Unit) {
    if (state.stops.isEmpty() && watch == null) return
    DashFooter {
        when {
            state.selecting -> {
                val count = state.selectedLineKeys.size
                DashButton("收藏", primary = false, enabled = count > 0) { send(StopDetailEvent.SaveSelectionAsRoute) }
                DashButton("一起等 $count 条", Modifier.weight(1f), enabled = count > 0) { send(StopDetailEvent.StartWatching) }
            }
            watch != null && !watch.isOnBoard -> {
                DashButton("I BOARDED · 我上车了", Modifier.weight(1f), dot = false) { send(StopDetailEvent.ConfirmBoarded) }
                DashButton("结束", Modifier.widthIn(min = 72.dp), primary = false) { send(StopDetailEvent.StopWatching) }
            }
            watch != null -> DashButton("结束追踪", Modifier.weight(1f)) { send(StopDetailEvent.StopWatching) }
            else -> DashButton("选几条一起等", Modifier.weight(1f)) { send(StopDetailEvent.StartSelecting) }
        }
        if (!state.selecting && state.showTransitCodeButton && (watch == null || watch.isOnBoard)) {
            DashIcon(Res.drawable.ic_qr_code, "乘车码", size = 56) { send(StopDetailEvent.OpenTransitCode) }
        }
    }
}

internal fun LazyListScope.dashboardStopItems(
    state: StopDetailUiState,
    watch: WatchTogetherUi?,
    send: (StopDetailEvent) -> Unit,
) {
    if (state.platformLabels.size > 1) item(key = "platforms", contentType = "platforms") {
        DashRow(
            Modifier.fillMaxWidth()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(4.dp)
                .then(if (state.platformLabels.size > 2) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
        ) {
            state.platformLabels.forEachIndexed { i, label ->
                val active = state.selectedStopIndex == i
                Box(
                    (if (state.platformLabels.size > 2) Modifier.widthIn(min = 136.dp) else Modifier.weight(1f))
                        .clip(CircleShape)
                        .background(if (active) MaterialTheme.colorScheme.inverseSurface else Color.Transparent)
                        .clickable { send(StopDetailEvent.SelectPlatform(i)) }
                        .heightIn(min = 40.dp)
                        .padding(horizontal = 8.dp),
                    Alignment.Center
                ) {
                    InstrumentLabel(
                        label,
                        color = if (active) MaterialTheme.colorScheme.inverseOnSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        size = 13
                    )
                }
            }
        }
    }
    if (watch == null || watch.isOnBoard) {
        if (watch != null) item(key = "watch_boarded", contentType = "watch_hero") {
            DashTile(inverse = true, padding = 20, gap = 8) {
                DashRow {
                    SignalDot()
                    InstrumentLabel("ON BOARD · 已上车", color = LocalContentColor.current.copy(alpha = 0.85f), size = 11)
                }
                DashTitle(watch.boardedTitle, size = 20)
                if (watch.boardedDetail.isNotBlank()) {
                    Text(
                        watch.boardedDetail,
                        style = MaterialTheme.typography.bodyMedium,
                        color = LocalContentColor.current.copy(alpha = 0.72f),
                    )
                }
            }
        }
        dashboardLineItems(state = state, send = send, sectionUnderWatch = false)
        return
    }
    item(key = "watch_count", contentType = "watch_header") {
        DashRow(Modifier.padding(vertical = 6.dp)) {
            SignalDot()
            InstrumentLabel("WATCHING ${watch.lineCount} LINES", Modifier.weight(1f), LocalContentColor.current, 12)
            DashChip("+ 加一条", background = MaterialTheme.colorScheme.surface) { send(StopDetailEvent.AddLine) }
        }
    }
    val ordered = watch.lines.sortedBy {
        when {
            it.arrival.value == "到站了" -> 0
            it.arrival.unit == "分钟" -> it.arrival.value.toIntOrNull() ?: Int.MAX_VALUE
            else -> Int.MAX_VALUE
        }
    }
    fun open(line: WatchLineUi): (() -> Unit)? = state.rows.firstOrNull { it.lineId == line.lineId && it.lineId.isNotBlank() }
        ?.let { row -> { send(StopDetailEvent.OpenLine(row)) } }
    ordered.firstOrNull()?.let { first ->
        item(key = "watch_hero", contentType = "watch_hero") {
            DashTile(inverse = true, padding = 20, gap = 15, onClick = open(first)) {
                val muted = LocalContentColor.current.copy(alpha = .7f)
                DashRow {
                    SignalDot()
                    InstrumentLabel("FIRST TO ARRIVE", Modifier.weight(1f), LocalContentColor.current, 11)
                    InstrumentLabel(first.plate, color = muted, size = 11)
                }
                DashRow {
                    MatrixMetric(first.eta(), 40, Modifier.weight(1f), first.arrival.headline)
                    Column(Modifier.weight(.8f), horizontalAlignment = Alignment.End) {
                        DashChip(first.lineName, size = 13, background = MaterialTheme.colorScheme.surface)
                        InstrumentLabel("→ ${first.endStop}", Modifier.padding(top = 6.dp), muted, 11)
                    }
                }
                HorizontalDivider(color = muted.copy(alpha = .16f))
                DashRow {
                    TrackrProximityDots(first.stopsAway?.let { (6 - it).coerceIn(1, 5) } ?: 0, dotSize = 8.dp)
                    Spacer(Modifier.weight(1f))
                    InstrumentLabel(first.remaining(), color = muted, size = 11)
                }
            }
        }
    }
    ordered.drop(1).chunked(2).forEachIndexed { index, pair ->
        item(key = "watch_pair_$index", contentType = "watch_pair") {
            DashRow(Modifier.padding(vertical = 2.dp), 12) {
                pair.forEach { line ->
                    DashTile(Modifier.weight(1f), gap = 15, onClick = open(line)) {
                        DashRow {
                            DashChip(line.lineName, selected = true)
                            Spacer(Modifier.weight(1f))
                            InstrumentLabel(line.remaining())
                        }
                        InstrumentLabel("→ ${line.endStop}", size = 12)
                        MatrixMetric(line.eta(), 22, description = line.arrival.headline)
                    }
                }
                if (pair.size < 2) Spacer(Modifier.weight(1f))
            }
        }
    }
    item(key = "watch_status", contentType = "watch_status") {
        DashRow(
            Modifier.fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape)
                .padding(horizontal = 14.dp, vertical = 6.dp)
        ) {
            TrackrTheme.icons.Bus(null, size = 18.dp)
            InstrumentLabel("自动判定上车 · 也可手动确认", Modifier.weight(1f), MaterialTheme.colorScheme.onSurface, 12)
            if (state.showTransitCodeButton) DashIcon(Res.drawable.ic_qr_code, "乘车码", size = 36) {
                send(StopDetailEvent.OpenTransitCode)
            }
        }
    }
    // 一起等下方直接接本站全部线路列表（与 06_stop_detail 设计稿及标准版交互一致）
    dashboardLineItems(state = state, send = send, sectionUnderWatch = true)
}

private fun LazyListScope.dashboardLineItems(
    state: StopDetailUiState,
    send: (StopDetailEvent) -> Unit,
    sectionUnderWatch: Boolean,
) {
    if (state.rows.isNotEmpty()) {
        item(key = "lines_header", contentType = "lines_header") {
            DashboardStopLinesHeader(
                rowCount = state.rows.size,
                selecting = state.selecting,
                underWatch = sectionUnderWatch,
                sortByArrival = state.sortByArrival,
                onSortChange = { send(StopDetailEvent.SetSortByArrival(it)) },
            )
        }
    }
    if (state.rows.isEmpty()) {
        item(key = "empty", contentType = "empty") {
            DashTile(padding = 20, gap = 6) {
                InstrumentLabel("NO LINES · 暂无线路", size = 11)
                Text(
                    stringResource(StopRes.string.stop_no_lines),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    } else {
        items(items = state.rows, key = { it.key }, contentType = { if (state.selecting) "dash_line_select" else "dash_line_row" }) { row ->
            DashboardStopLineRow(
                row = row,
                selecting = state.selecting,
                checked = row.key in state.selectedLineKeys,
                send = send,
                modifier = trackrAnimateItemPlacement(),
            )
        }
    }
    if (!state.selecting) {
        state.transferText?.let { text ->
            item(key = "transfer", contentType = "transfer") {
                DashboardTransferTile(text)
            }
        }
    }
}

@Composable
private fun DashboardStopLinesHeader(
    rowCount: Int,
    selecting: Boolean,
    underWatch: Boolean,
    sortByArrival: Boolean,
    onSortChange: (Boolean) -> Unit,
) {
    DashRow(
        Modifier.fillMaxWidth().padding(top = if (underWatch) 8.dp else 4.dp, bottom = 2.dp)
    ) {
        if (selecting) {
            SignalDot()
            InstrumentLabel(
                "PICK LINES · 点击勾选",
                Modifier.weight(1f),
                MaterialTheme.colorScheme.onSurface,
                size = 11
            )
        } else {
            InstrumentLabel(
                if (underWatch) "ALL LINES · 本站全部线路" else "LINES · $rowCount 条线路",
                Modifier.weight(1f),
                MaterialTheme.colorScheme.onSurfaceVariant,
                size = 11
            )
        }
        if (rowCount > 1) {
            LineSortToggle(sortByArrival, onSortChange) { label, openMenu ->
                InstrumentLabel(
                    if (sortByArrival) "SORT · ARRIVAL" else "SORT · DEFAULT",
                    Modifier.clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable(onClick = openMenu)
                        .testTag(LineSortToggleTags.TRIGGER)
                        .semantics { contentDescription = label }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    MaterialTheme.colorScheme.onSurface,
                    size = 10
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DashboardStopLineRow(
    row: StopLineRowUi,
    selecting: Boolean,
    checked: Boolean,
    send: (StopDetailEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val trackrColors = TrackrTheme.colors
    val cornerRadius = TrackrTheme.specs.surface.cardCornerRadius
    val cardShape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val originRegistry = LocalSharedOriginRegistry.current
    val sharedKey = row.lineId.takeIf { originRegistry?.denseListsEnabled == true && it.isNotBlank() }?.let { lineId ->
        TrackrSharedKey.LineBadge(
            origin = SharedOrigin.StopDetail,
            cityId = "",
            lineId = lineId,
            stopId = row.stopId,
            instanceKey = row.key,
        )
    }
    val onClick: (() -> Unit)? = when {
        selecting -> if (row.selectable) ({ send(StopDetailEvent.ToggleLine(row.key)) }) else null
        row.lineId.isNotBlank() -> ({ send(StopDetailEvent.OpenLine(row, sharedKey)) })
        else -> null
    }
    val onLongClick: (() -> Unit)? = if (selecting) null else ({ send(StopDetailEvent.StartSelectingWith(row.key)) })

    val inverted = selecting && checked
    val disabledSelect = selecting && !row.selectable
    val containerColor = when {
        inverted -> colors.inverseSurface
        disabledSelect -> colors.surfaceVariant
        else -> colors.surface
    }
    val contentColor = if (inverted) colors.inverseOnSurface else colors.onSurface
    val secondaryColor = if (inverted) colors.inverseOnSurface.copy(alpha = 0.7f) else colors.onSurfaceVariant
    val rowAlpha = when {
        disabledSelect -> 0.62f
        !selecting && row.arrival.tone == ArrivalTone.Warn -> 0.78f
        else -> 1f
    }

    // Nothing 主题线路号牌统一走高对比反色 token：浅色黑底白字、深色白底黑字；
    // 整张卡反色（选中态）时翻转回 surface/onSurface，避免夜间无车时退化成低对比灰色。
    val badgeBg = when {
        inverted -> colors.surface
        disabledSelect -> colors.surface
        else -> colors.inverseSurface
    }
    val badgeInk = when {
        inverted -> colors.onSurface
        disabledSelect -> colors.onSurfaceVariant
        else -> colors.inverseOnSurface
    }

    val metricText = row.arrival.dashReadout()
    val isNow = metricText == "NOW"
    val metricColor = when {
        inverted -> colors.inverseOnSurface
        isNow -> colors.onSurface
        row.arrival.tone == ArrivalTone.Go -> trackrColors.go
        row.arrival.tone == ArrivalTone.Warn -> trackrColors.warn
        row.arrival.tone == ArrivalTone.Mute -> colors.onSurfaceVariant
        else -> colors.onSurface
    }
    val detailColor = when {
        inverted -> secondaryColor
        row.arrival.detailIsWarning -> trackrColors.warn
        row.arrival.tone == ArrivalTone.Go -> trackrColors.go
        else -> secondaryColor
    }

    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .alpha(rowAlpha)
                .clip(cardShape)
                .background(containerColor)
                .then(
                    if (onClick != null || onLongClick != null) {
                        Modifier.combinedClickable(
                            onClick = { onClick?.invoke() },
                            onLongClickLabel = stringResource(StopRes.string.stop_pick_lines),
                            onLongClick = onLongClick,
                        )
                    } else {
                        Modifier
                    }
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (selecting) {
                SelectIndicatorCircle(checked = checked, enabled = row.selectable)
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // 第一行：胶囊号牌 + 方向 +（非选线模式）收藏星标
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (row.lineName.isNotBlank()) {
                        DashChip(
                            label = row.lineName,
                            size = 12,
                            background = badgeBg,
                            ink = badgeInk,
                            modifier = Modifier
                                .widthIn(max = 160.dp)
                                .trackrLineOriginSharedBounds(
                                    key = sharedKey,
                                    originRegistry = originRegistry,
                                    clipShape = CircleShape,
                                ),
                        )
                    }
                    Text(
                        text = if (row.endStop.isNotBlank()) "→ ${row.endStop}" else row.lineName,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = if (disabledSelect) colors.onSurfaceVariant else contentColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (!selecting) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable(
                                    enabled = row.lineId.isNotBlank(),
                                    role = Role.Button,
                                ) { send(StopDetailEvent.ToggleFavorite(row.key)) },
                            contentAlignment = Alignment.Center,
                        ) {
                            FavoriteStarIcon(
                                isFavorite = row.isFavorite,
                                contentDescription = if (row.isFavorite) {
                                    stringResource(Res.string.action_unfavorite)
                                } else {
                                    stringResource(Res.string.action_favorite)
                                },
                                activeTint = colors.onSurface,
                                inactiveTint = colors.onSurfaceVariant,
                                size = 18.dp,
                            )
                        }
                    }
                }
                // 第二行：运营时间 / 站距细节 + 右侧点阵到站读数
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        if (!selecting && row.hours.isNotBlank()) {
                            InstrumentLabel(row.hours, color = secondaryColor, size = 10)
                        }
                        val sub = when {
                            disabledSelect -> "缺站序 · 暂不可一起等"
                            row.arrival.detail.isNotBlank() -> row.arrival.detail
                            else -> ""
                        }
                        if (sub.isNotBlank()) {
                            InstrumentLabel(sub, color = detailColor, size = 10)
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (isNow) SignalDot()
                        MatrixMetric(
                            value = metricText,
                            size = if (selecting) 22 else 24,
                            description = row.arrival.headline,
                            color = metricColor,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SelectIndicatorCircle(checked: Boolean, enabled: Boolean) {
    val colors = MaterialTheme.colorScheme
    when {
        checked -> Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(colors.inverseOnSurface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                TrackrIcons.Check,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = colors.inverseSurface,
            )
        }
        enabled -> Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .border(1.5.dp, colors.outlineVariant, CircleShape)
        )
        else -> Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .border(1.5.dp, colors.onSurfaceVariant.copy(alpha = 0.45f), CircleShape)
        )
    }
}

@Composable
private fun DashboardTransferTile(text: String) {
    val colors = MaterialTheme.colorScheme
    DashRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp)
            .clip(TransferTileShape)
            .background(colors.surfaceVariant)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        gap = 10,
    ) {
        DashChip(
            label = "TRANSFER",
            selected = true,
            size = 9,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp, lineHeight = 16.sp),
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
    }
}

private fun ArrivalDisplay.dashReadout(): String = when {
    value == "到站了" -> "NOW"
    value == "—" -> detail.ifBlank { headline }
    unit == "分钟" -> "$value MIN"
    else -> headline
}

private fun WatchLineUi.eta() = arrival.dashReadout()

private fun WatchLineUi.remaining() = when (stopsAway) {
    null -> arrival.detail
    0 -> "NOW"
    1 -> "1 STOP AWAY"
    else -> "$stopsAway STOPS"
}
