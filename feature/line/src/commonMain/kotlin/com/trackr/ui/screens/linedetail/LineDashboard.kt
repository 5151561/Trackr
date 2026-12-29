package com.trackr.ui.screens.linedetail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
            stopsAwayLabel = model.stopsAwayLabel,
            stopName = model.stopName,
            plateDistance = model.plateDistance,
            nextChips = model.nextChips,
            canOpenBusList = model.canOpenBusList,
            allBusesLabel = model.allBusesLabel,
            onToggle = model.onToggle,
            onPickStop = model.onPickStop,
            onOpenBusList = model.onOpenBusList,
        )
        TrackrExpandableSection(expanded = !model.collapsed, label = "line_dashboard_metrics") {
            LineDashboardMetaPill(meta = model.meta)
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
    stopsAwayLabel: String?,
    stopName: String,
    plateDistance: String,
    nextChips: List<String>,
    canOpenBusList: Boolean,
    allBusesLabel: String,
    onToggle: () -> Unit,
    onPickStop: () -> Unit,
    onOpenBusList: () -> Unit,
) {
    val ink = MaterialTheme.colorScheme.inverseOnSurface
    val muted = remember(ink) { ink.copy(alpha = .68f) }
    val dividerColor = remember(ink) { ink.copy(alpha = .14f) }
    val chipBg = remember(ink) { ink.copy(alpha = .1f) }
    var exitAllBusesLabel by remember { mutableStateOf(allBusesLabel) }
    var exitNextChips by remember { mutableStateOf(nextChips) }
    if (canOpenBusList) {
        SideEffect {
            exitAllBusesLabel = allBusesLabel
            exitNextChips = nextChips
        }
    }
    val displayedAllBusesLabel = if (canOpenBusList) allBusesLabel else exitAllBusesLabel
    val displayedNextChips = if (canOpenBusList) nextChips else exitNextChips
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
                        if (stopsAwayLabel == null) {
                            Text(detail, fontSize = 11.sp, lineHeight = 15.sp, color = muted)
                        } else {
                            InstrumentLabel(
                                text = stopsAwayLabel,
                                modifier = Modifier.padding(top = 4.dp),
                                color = muted,
                                size = 11,
                            )
                        }
                    }
                }
                TrackrExpandableSection(
                    expanded = canOpenBusList,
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
                                displayedNextChips.forEach { chipLabel ->
                                    DashChip(
                                        label = chipLabel,
                                        background = chipBg,
                                        ink = muted,
                                    )
                                }
                            }
                            InstrumentLabel(
                                text = displayedAllBusesLabel,
                                modifier = Modifier
                                    .clickable(enabled = canOpenBusList, onClick = onOpenBusList)
                                    .padding(vertical = 5.dp),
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

/** 先为时刻表留出空间，运营信息按实际宽度换行。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LineDashboardMetaPill(
    meta: LineMetaModel,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(colors.surface)
            .clickable(onClick = meta.onOpenTimetable)
            .testTag("line_meta_pill")
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        FlowRow(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            InstrumentLabel(meta.bentoHoursText, color = colors.onSurface, size = 11, maxLines = Int.MAX_VALUE)
            InstrumentLabel(meta.bentoFareText, size = 11, maxLines = Int.MAX_VALUE)
            InstrumentLabel(meta.bentoStopCountLabel, size = 11, maxLines = Int.MAX_VALUE)
        }
        InstrumentLabel(meta.bentoTimetableLabel, color = colors.onSurfaceVariant, size = 10)
    }
}

@Composable
internal fun TimelineLabel(label: String) {
    InstrumentLabel(
        text = label,
        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp),
        size = 11,
    )
}
