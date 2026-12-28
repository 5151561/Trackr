package com.trackr.ui.screens.linedetail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.TrackrExpandableSection
import com.trackr.core.designsystem.component.dashboard.DashChip
import com.trackr.core.designsystem.component.dashboard.DashRow
import com.trackr.core.designsystem.component.dashboard.DashTile
import com.trackr.core.designsystem.component.dashboard.DashTitle
import com.trackr.core.designsystem.component.dashboard.InstrumentLabel
import com.trackr.core.designsystem.component.dashboard.MatrixMetric
import com.trackr.core.designsystem.component.dashboard.SignalDot
import com.trackr.ui.perf.trackrLayoutTrace

/** Bento 线路看板薄渲染壳：只消费预计算的 [LineDashboardModel] 与回调 */
@Composable
internal fun LineDashboard(
    model: LineDashboardModel,
    modifier: Modifier = Modifier,
) {
    Column(modifier.trackrLayoutTrace("line_dashboard"), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LineDashboardHeroTile(
            statusLabel = model.statusLabel,
            showLive = model.showLive,
            collapsed = model.collapsed,
            eta = model.eta,
            headline = model.headline,
            detail = model.detail,
            stopsAway = model.stopsAway,
            stopName = model.stopName,
            plateDistance = model.plateDistance,
            nextMinutes = model.nextMinutes,
            liveBusCount = model.liveBusCount,
            onToggle = model.onToggle,
            onPickStop = model.onPickStop,
            onOpenBusList = model.onOpenBusList,
        )
        TrackrExpandableSection(expanded = !model.collapsed, label = "line_dashboard_metrics") {
            LineDashboardMetaPill(
                hoursText = model.hoursText,
                fareText = model.fareText,
                stopCountLabel = model.stopCountLabel,
                timetableLabel = model.timetableLabel,
                onOpenTimetable = model.onOpenTimetable,
            )
        }
    }
}

/** 动态到站主卡：仅消费到站读数、下一班与全线车数，避免与静态运营信息耦合在同一重组边界。 */
@Composable
private fun LineDashboardHeroTile(
    statusLabel: String,
    showLive: Boolean,
    collapsed: Boolean,
    eta: String,
    headline: String,
    detail: String,
    stopsAway: Int?,
    stopName: String,
    plateDistance: String,
    nextMinutes: List<Int>,
    liveBusCount: Int,
    onToggle: () -> Unit,
    onPickStop: () -> Unit,
    onOpenBusList: () -> Unit,
) {
    val ink = MaterialTheme.colorScheme.inverseOnSurface
    val muted = remember(ink) { ink.copy(alpha = .68f) }
    val dividerColor = remember(ink) { ink.copy(alpha = .14f) }
    val chipBg = remember(ink) { ink.copy(alpha = .1f) }
    DashTile(inverse = true, padding = 16, gap = 10, onClick = onToggle) {
        DashRow {
            if (showLive) SignalDot(modifier = Modifier.testTag("line_live_indicator"))
            InstrumentLabel(
                text = statusLabel,
                color = if (showLive) ink else muted,
                size = 11,
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                InstrumentLabel(
                    text = if (collapsed) eta else plateDistance,
                    color = muted,
                    size = 11,
                )
            }
        }
        TrackrExpandableSection(expanded = !collapsed, label = "line_dashboard_hero_body") {
            Column {
                DashRow {
                    Box(
                        modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        MatrixMetric(eta, 40, Modifier.fillMaxWidth(), headline)
                    }
                    Column(Modifier.weight(1f).clickable(onClick = onPickStop), horizontalAlignment = Alignment.End) {
                        DashTitle(stopName)
                        if (stopsAway == null) {
                            Text(detail, fontSize = 11.sp, lineHeight = 15.sp, color = muted)
                        } else {
                            InstrumentLabel(
                                text = if (stopsAway == 1) "1 STOP AWAY" else "$stopsAway STOPS AWAY",
                                modifier = Modifier.padding(top = 4.dp),
                                color = muted,
                                size = 11,
                            )
                        }
                    }
                }
                TrackrExpandableSection(
                    expanded = liveBusCount > 0,
                    label = "line_dashboard_hero_footer",
                ) {
                    Column {
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = dividerColor)
                        Spacer(Modifier.height(10.dp))
                        DashRow {
                            Row(
                                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                nextMinutes.forEachIndexed { i, minutes ->
                                    DashChip(
                                        label = if (i == 0) "NEXT ${minutes}M" else "${minutes}M",
                                        background = chipBg,
                                        ink = muted,
                                    )
                                }
                            }
                            InstrumentLabel(
                                text = "ALL $liveBusCount BUSES →",
                                modifier = Modifier.clickable(onClick = onOpenBusList).padding(vertical = 5.dp),
                                color = ink,
                                size = 11,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 静态运营信息单行胶囊（运营时间 · 票价 · 站数 + 时刻表入口）：仅依赖基础类型参数，实时车辆轮询时完整跳过重组。 */
@Composable
private fun LineDashboardMetaPill(
    hoursText: String,
    fareText: String,
    stopCountLabel: String,
    timetableLabel: String,
    onOpenTimetable: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(colors.surface)
            .clickable(onClick = onOpenTimetable)
            .testTag("line_meta_pill")
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            InstrumentLabel(hoursText, color = colors.onSurface, size = 11)
            InstrumentLabel("·", color = colors.onSurfaceVariant, size = 11)
            InstrumentLabel(fareText, color = colors.onSurfaceVariant, size = 11)
            InstrumentLabel("·", color = colors.onSurfaceVariant, size = 11)
            InstrumentLabel(stopCountLabel, color = colors.onSurfaceVariant, size = 11)
        }
        InstrumentLabel(timetableLabel, color = colors.onSurfaceVariant, size = 10)
    }
}

@Composable
internal fun TimelineLabel(horizontal: Boolean) {
    InstrumentLabel(
        text = if (horizontal) "ROUTE TIMELINE · HORIZONTAL" else "ROUTE TIMELINE · VERTICAL",
        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp),
        size = 11,
    )
}
