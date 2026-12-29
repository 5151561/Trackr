package com.trackr.ui.screens.stopdetail

import com.trackr.core.domain.arrival.ArrivalKind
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

/** Bento 站点看板薄渲染壳：只消费预计算的 [StopBoardModel] 与回调 */
internal fun LazyListScope.dashboardStopItems(model: StopBoardModel) {
    if (model.platforms.size > 1) item(key = "platforms", contentType = "platforms") {
        DashRow(
            Modifier.fillMaxWidth()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(4.dp)
                .then(if (model.platforms.size > 2) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
        ) {
            model.platforms.forEach { platform ->
                Box(
                    (if (model.platforms.size > 2) Modifier.widthIn(min = 136.dp) else Modifier.weight(1f))
                        .clip(CircleShape)
                        .background(if (platform.selected) MaterialTheme.colorScheme.inverseSurface else Color.Transparent)
                        .clickable(onClick = platform.onClick)
                        .heightIn(min = 40.dp)
                        .padding(horizontal = 8.dp),
                    Alignment.Center
                ) {
                    InstrumentLabel(
                        platform.label,
                        color = if (platform.selected) MaterialTheme.colorScheme.inverseOnSurface
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        size = 13
                    )
                }
            }
        }
    }
    val watch = model.watch
    if (watch == null || watch.isOnBoard) {
        if (watch != null) item(key = "watch_boarded", contentType = "watch_hero") {
            DashTile(inverse = true, padding = 20, gap = 8) {
                DashRow {
                    SignalDot()
                    InstrumentLabel(watch.onBoardBadge, color = LocalContentColor.current.copy(alpha = 0.85f), size = 11)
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
        dashboardLineItems(model = model)
        return
    }
    item(key = "watch_count", contentType = "watch_header") {
        DashRow(Modifier.padding(vertical = 6.dp)) {
            SignalDot()
            InstrumentLabel("WATCHING ${watch.lineCount} LINES", Modifier.weight(1f), LocalContentColor.current, 12)
            DashChip(watch.addLineChipLabel, background = MaterialTheme.colorScheme.surface, onClick = watch.onAddLine)
        }
    }
    // 与首页共用领域层的到站顺序，避免从本地化文案反推 ETA。
    val ordered = watch.orderedLines
    ordered.firstOrNull()?.let { first ->
        item(key = "watch_hero", contentType = "watch_hero") {
            DashTile(inverse = true, padding = 20, gap = 15, onClick = first.onOpen) {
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
                    DashTile(Modifier.weight(1f), gap = 15, onClick = line.onOpen) {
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
            InstrumentLabel(watch.autoBoardStatusLabel, Modifier.weight(1f), MaterialTheme.colorScheme.onSurface, 12)
            if (watch.showTransitCodeButton) {
                DashIcon(Res.drawable.ic_qr_code, watch.transitCodeLabel, size = 36, onClick = watch.onOpenTransitCode)
            }
        }
    }
    // 一起等下方直接接本站全部线路列表（与 06_stop_detail 设计稿及标准版交互一致）
    dashboardLineItems(model = model)
}

private fun LazyListScope.dashboardLineItems(model: StopBoardModel) {
    model.linesHeader?.let { header ->
        item(key = "lines_header", contentType = "lines_header") {
            DashboardStopLinesHeader(header)
        }
    }
    if (model.rows.isEmpty()) {
        item(key = "empty", contentType = "empty") {
            DashTile(padding = 20, gap = 6) {
                InstrumentLabel(model.emptyBadgeLabel, size = 11)
                Text(
                    model.emptyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    } else {
        items(
            items = model.rows,
            key = { it.row.key },
            contentType = { if (it.selecting) "dash_line_select" else "dash_line_row" },
        ) { item ->
            DashboardStopLineRow(
                item = item,
                modifier = trackrAnimateItemPlacement(),
            )
        }
    }
    model.transferText?.let { text ->
        item(key = "transfer", contentType = "transfer") {
            DashboardTransferTile(text)
        }
    }
}

@Composable
private fun DashboardStopLinesHeader(header: StopLinesHeaderModel) {
    DashRow(
        Modifier.fillMaxWidth().padding(top = if (header.underWatch) 8.dp else 4.dp, bottom = 2.dp)
    ) {
        if (header.selecting) {
            SignalDot()
            InstrumentLabel(
                header.headerLabel,
                Modifier.weight(1f),
                MaterialTheme.colorScheme.onSurface,
                size = 11
            )
        } else {
            InstrumentLabel(
                header.headerLabel,
                Modifier.weight(1f),
                MaterialTheme.colorScheme.onSurfaceVariant,
                size = 11
            )
        }
        if (header.showSort) {
            LineSortToggle(header.sortByArrival, header.onSortChange) { label, openMenu ->
                InstrumentLabel(
                    if (header.sortByArrival) "SORT · ARRIVAL" else "SORT · DEFAULT",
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
    item: StopLineItemModel,
    modifier: Modifier = Modifier,
) {
    val row = item.row
    val selecting = item.selecting
    val checked = item.checked
    val colors = MaterialTheme.colorScheme
    val trackrColors = TrackrTheme.colors
    val cornerRadius = TrackrTheme.specs.surface.cardCornerRadius
    val cardShape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val originRegistry = LocalSharedOriginRegistry.current

    val inverted = selecting && checked
    val disabledSelect = selecting && !row.selectable
    val containerColor = when {
        inverted -> colors.inverseSurface
        disabledSelect -> colors.surfaceVariant
        else -> colors.surfaceContainer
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
                    if (item.onClick != null || item.onLongClick != null) {
                        Modifier.combinedClickable(
                            onClick = { item.onClick?.invoke() },
                            onLongClickLabel = item.longClickLabel,
                            onLongClick = item.onLongClick,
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
                                    key = item.sharedKey,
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
                                    onClick = item.onToggleFavorite,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            FavoriteStarIcon(
                                isFavorite = row.isFavorite,
                                contentDescription = item.favoriteContentDescription,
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
                            disabledSelect -> item.disabledSelectHint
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

private fun ArrivalDisplay.dashReadout(): String = when (kind) {
    ArrivalKind.Arriving -> "NOW"
    ArrivalKind.Loading -> detail.ifBlank { headline }
    ArrivalKind.Minutes -> minutes?.let { "$it MIN" } ?: headline
    ArrivalKind.Other -> headline
}

private fun StopWatchLineModel.eta() = arrival.dashReadout()

private fun StopWatchLineModel.remaining() = when (stopsAway) {
    null -> arrival.detail
    0 -> "NOW"
    1 -> "1 STOP AWAY"
    else -> "$stopsAway STOPS"
}
