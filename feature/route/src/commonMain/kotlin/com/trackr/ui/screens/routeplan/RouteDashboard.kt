package com.trackr.ui.screens.routeplan

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.dashboard.DashButton
import com.trackr.core.designsystem.component.dashboard.DashChip
import com.trackr.core.designsystem.component.dashboard.DashRow
import com.trackr.core.designsystem.component.dashboard.DashTile
import com.trackr.core.designsystem.component.dashboard.DashTitle
import com.trackr.core.designsystem.component.dashboard.InstrumentLabel
import com.trackr.core.designsystem.component.dashboard.MatrixMetric
import com.trackr.core.designsystem.component.dashboard.SignalDot
import com.trackr.ui.bottombar.LocalBottomBarHeight
import com.trackr.ui.screens.routeplan.panel.TrackingStatusBar

@Composable
internal fun RouteResultTiles(
    model: RouteResultsModel,
    pager: PagerState,
    select: (Int) -> Unit,
) {
    val bottom = LocalBottomBarHeight.current
    // 只滚动方案，短内容贴底，长路线仍给地图和搜索留出空间。
    BoxWithConstraints(
        Modifier.fillMaxWidth().navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = bottom + 12.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = maxHeight * 0.55f).testTag("route_result_tiles"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (model) {
                is RouteResultsModel.Loading -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                is RouteResultsModel.Error -> item {
                    DashTile {
                        Text(model.message, Modifier.testTag("route_plan_error"))
                        DashChip(model.retryLabel, selected = true, onClick = model.onRetry)
                    }
                }
                is RouteResultsModel.Schemes -> {
                    item("tabs") {
                        DashRow(gap = 10) {
                            model.tabs.forEach { tab ->
                                DashTile(
                                    Modifier.weight(1f).testTag("scheme_tab_${tab.index}"),
                                    inverse = pager.currentPage == tab.index,
                                    padding = 12,
                                    gap = 6,
                                    onClick = { select(tab.index) },
                                ) {
                                    val muted = LocalContentColor.current.copy(alpha = .72f)
                                    InstrumentLabel(tab.bentoLabel, color = muted)
                                    MatrixMetric(tab.bentoDurationText, 24)
                                    InstrumentLabel(tab.bentoMetaText, color = muted)
                                }
                            }
                        }
                    }
                    item("panel") {
                        HorizontalPager(pager, Modifier.fillMaxWidth().testTag("bottom_route_sheet"), pageSpacing = 12.dp) { page ->
                            val tab = model.tabs.getOrNull(page) ?: return@HorizontalPager
                            DashTile(gap = 14) {
                                val legs = tab.legs
                                val colors = MaterialTheme.colorScheme
                                DashRow(if (legs.size > 3) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth()) {
                                    legs.forEach { leg ->
                                        if (leg.legIndex > 0) InstrumentLabel("••")
                                        val width = if (legs.size > 3) Modifier.width(90.dp) else Modifier.weight(1f)
                                        Box(
                                            width.background(
                                                if (leg.legIndex == 0) colors.inverseSurface else colors.surfaceVariant,
                                                CircleShape
                                            ).padding(6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            InstrumentLabel(
                                                leg.primaryBadgeText,
                                                color = if (leg.legIndex == 0) colors.inverseOnSurface else colors.onSurface,
                                                size = 12
                                            )
                                        }
                                    }
                                }
                                legs.forEach { leg ->
                                    val primary = leg.primaryLine
                                    DashRow(
                                        Modifier.fillMaxWidth().clickable(enabled = primary != null) {
                                            primary?.onClick?.invoke()
                                        }
                                    ) {
                                        SignalDot(
                                            if (leg.legIndex == 0) MaterialTheme.colorScheme.secondary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Column(Modifier.weight(1f)) {
                                            DashTitle(leg.primaryLineTitle, size = 14)
                                            InstrumentLabel(leg.stopsSubtitle, size = 11)
                                        }
                                        leg.rideStops?.let { stops ->
                                            MatrixMetric("$stops", 18)
                                            InstrumentLabel(leg.rideStopsUnit)
                                        }
                                    }
                                    if (leg.otherLines.isNotEmpty()) {
                                        DashRow(Modifier.horizontalScroll(rememberScrollState())) {
                                            leg.otherLines.forEach { other ->
                                                DashChip(other.lineName, onClick = other.onClick)
                                            }
                                        }
                                    }
                                }
                                tab.tracking?.let { tracking -> TrackingStatusBar(model = tracking) }
                                DashRow {
                                    Box(
                                        Modifier.weight(1f).clip(CircleShape).background(MaterialTheme.colorScheme.background)
                                            .testTag("btn_save_favorite").clickable(onClick = model.onSaveFavorite)
                                            .heightIn(min = 44.dp),
                                        Alignment.Center
                                    ) {
                                        DashTitle(model.saveBentoLabel, size = 13)
                                    }
                                    if (tab.tracking == null) {
                                        DashButton(
                                            model.startTrackingLabel,
                                            Modifier.weight(1f).testTag("btn_start_tracking"),
                                            height = 44,
                                            dot = false,
                                            onClick = tab.onStartTracking
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
