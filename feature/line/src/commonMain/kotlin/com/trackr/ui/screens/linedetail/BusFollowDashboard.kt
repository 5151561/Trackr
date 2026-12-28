package com.trackr.ui.screens.linedetail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.dashboard.DashButton
import com.trackr.core.designsystem.component.dashboard.DashChip
import com.trackr.core.designsystem.component.dashboard.DashRow
import com.trackr.core.designsystem.component.dashboard.DashTile
import com.trackr.core.designsystem.component.dashboard.InstrumentLabel
import com.trackr.core.designsystem.component.dashboard.MatrixMetric
import com.trackr.core.designsystem.component.dashboard.SignalDot
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.LiveBus
import com.trackr.ui.motion.TrackrSharedKey
import com.trackr.ui.motion.trackrSharedBounds
import com.trackr.ui.perf.trackrLayoutTrace
import com.trackr.ui.screens.linedetail.components.FollowTrackAction
import org.jetbrains.compose.resources.vectorResource

/** 兼容测试与外部直接传入领域模型的入口：内部统一走 [rememberBusFollowPanelModel] */
@Composable
internal fun BusFollowDashboard(
    lineDetail: BusLineDetail,
    followedBus: LiveBus?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    trackAction: FollowTrackAction? = null,
    onToggleTrackBus: () -> Unit = {},
    followUpRouteName: String? = null,
    hasFollowUpRoutes: Boolean = false,
    onOpenFollowUpPicker: () -> Unit = {}
) {
    val model = rememberBusFollowPanelModel(
        lineDetail = lineDetail,
        followedBus = followedBus,
        onBack = onBack,
        trackAction = trackAction,
        onToggleTrackBus = onToggleTrackBus,
        followUpRouteName = followUpRouteName,
        hasFollowUpRoutes = hasFollowUpRoutes,
        onOpenFollowUpPicker = onOpenFollowUpPicker,
    )
    BusFollowDashboard(model = model, modifier = modifier)
}

/**
 * Dashboard 风格单车跟随薄渲染壳（`BUS_FOLLOW`）：只消费预计算的 [BusFollowPanelModel] 与回调。
 */
@Composable
internal fun BusFollowDashboard(
    model: BusFollowPanelModel,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val ink = colors.inverseOnSurface
    val muted = ink.copy(alpha = 0.68f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .trackrLayoutTrace("bus_follow_dashboard")
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (model.busId == null) {
            DashTile(inverse = true, padding = 18, gap = 12) {
                DashRow {
                    SignalDot(muted)
                    InstrumentLabel("BUS FOLLOW", Modifier.weight(1f), color = ink, size = 11)
                    FollowBackPill(
                        contentDescription = model.backContentDescription,
                        label = model.backShortLabel,
                        onBack = model.onBack,
                    )
                }
                Text(
                    text = model.goneText,
                    color = muted,
                    fontSize = 13.sp
                )
            }
            return@Column
        }

        val busSharedKey = model.busId.takeIf { it.isNotBlank() }?.let {
            TrackrSharedKey.BusItem(model.lineId, it)
        }
        DashTile(inverse = true, padding = 18, gap = 14) {
            DashRow(gap = 8) {
                SignalDot(TrackrTheme.colors.inverseAccent)
                InstrumentLabel(
                    text = "BUS FOLLOW · ${model.plate}",
                    modifier = Modifier.weight(1f).trackrSharedBounds(busSharedKey),
                    color = ink,
                    size = 11
                )
                FollowBackPill(
                    contentDescription = model.backContentDescription,
                    label = model.backShortLabel,
                    onBack = model.onBack,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    InstrumentLabel(text = model.etaTerminusLabel, color = muted, size = 10)
                    Spacer(Modifier.height(4.dp))
                    MatrixMetric(value = model.etaMetric, size = 38, color = ink)
                }
                Column(horizontalAlignment = Alignment.End) {
                    InstrumentLabel(text = "REMAINING", color = muted, size = 10)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MatrixMetric(value = "${model.stopsLeft}", size = 26, color = ink)
                        InstrumentLabel(text = "STOPS", color = muted, size = 10)
                    }
                }
            }

            model.extraFactsLabel?.let { facts ->
                InstrumentLabel(text = facts, color = muted, size = 10)
            }

            HorizontalDivider(color = ink.copy(alpha = 0.14f))

            DashRow(gap = 8) {
                TrackrTheme.icons.Bus(contentDescription = null, tint = ink, size = 15.dp)
                InstrumentLabel(
                    text = model.currentLocationLabel,
                    modifier = Modifier.weight(1f),
                    color = ink,
                    size = 11
                )
                model.nextStopChipLabel?.let { nextChip ->
                    DashChip(
                        label = nextChip,
                        size = 10,
                        background = ink.copy(alpha = 0.12f),
                        ink = ink
                    )
                }
            }
        }

        val flowScrollState = rememberFollowStopsState(
            stops = model.stops,
            busOrder = model.busOrder,
            orderOf = { it.order },
        )
        DashTile(padding = 18, gap = 12) {
            DashRow {
                InstrumentLabel(text = model.bentoFlowHeader, modifier = Modifier.weight(1f), size = 11)
                InstrumentLabel(text = model.progressLabel, size = 10)
            }

            LazyColumn(
                state = flowScrollState,
                modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
            ) {
                items(model.stops) { stop ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = if (stop.isCurrent) 42.dp else 32.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.width(26.dp), contentAlignment = Alignment.Center) {
                            when {
                                stop.isCurrent -> Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .background(colors.inverseSurface, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    TrackrTheme.icons.Bus(
                                        contentDescription = null,
                                        tint = colors.inverseOnSurface,
                                        size = 13.dp
                                    )
                                }

                                stop.isNext -> Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .background(colors.secondary.copy(alpha = 0.2f), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(8.dp)
                                            .background(colors.secondary, CircleShape)
                                    )
                                }

                                stop.isPassed -> Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(colors.outlineVariant, CircleShape)
                                )

                                else -> Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(colors.onSurface, CircleShape)
                                )
                            }
                        }

                        Spacer(Modifier.width(12.dp))

                        InstrumentLabel(
                            text = stop.orderLabel,
                            modifier = Modifier.width(22.dp),
                            color = when {
                                stop.isCurrent || stop.isNext -> colors.onSurface
                                stop.isPassed -> colors.onSurfaceVariant.copy(alpha = 0.5f)
                                else -> colors.onSurfaceVariant
                            },
                            size = 11
                        )

                        Spacer(Modifier.width(4.dp))

                        Text(
                            text = stop.name,
                            fontSize = when {
                                stop.isCurrent -> 16.sp
                                stop.isNext -> 15.sp
                                else -> 14.sp
                            },
                            fontWeight = when {
                                stop.isCurrent -> FontWeight.SemiBold
                                stop.isNext -> FontWeight.Medium
                                else -> FontWeight.Normal
                            },
                            color = if (stop.isPassed) colors.onSurfaceVariant.copy(alpha = 0.55f) else colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        Spacer(Modifier.width(8.dp))

                        val statusLabel = stop.statusLabel
                        if (statusLabel != null) {
                            when {
                                stop.isCurrent -> DashChip(
                                    label = statusLabel,
                                    selected = true,
                                    size = 10,
                                    dot = TrackrTheme.colors.inverseAccent
                                )

                                stop.isNext -> DashChip(
                                    label = statusLabel,
                                    size = 10,
                                    background = colors.background,
                                    ink = colors.onSurface
                                )

                                stop.isPassed -> InstrumentLabel(
                                    text = statusLabel,
                                    color = colors.onSurfaceVariant.copy(alpha = 0.5f),
                                    size = 10
                                )
                            }
                        }
                    }

                    if (!stop.isLast) {
                        val dotColor = if (stop.order < model.busOrder) colors.outlineVariant else colors.onSurface
                        Box(
                            modifier = Modifier
                                .width(26.dp)
                                .padding(vertical = 2.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(Modifier.size(4.dp).background(dotColor, CircleShape))
                                Box(Modifier.size(4.dp).background(dotColor, CircleShape))
                            }
                        }
                    }
                }
            }
        }

        model.track?.let { track ->
            DashTile(padding = 16, gap = 10) {
                track.buttonText?.let { buttonText ->
                    DashButton(
                        text = buttonText,
                        modifier = Modifier.fillMaxWidth(),
                        primary = track.action is FollowTrackAction.Available,
                        height = 48,
                        dot = true,
                        onClick = track.onToggleTrackBus
                    )
                }

                if (track.showFollowUp) {
                    DashRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.background)
                            .clickable(onClick = track.onOpenFollowUpPicker)
                            .testTag("row_follow_up_route")
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        gap = 8
                    ) {
                        InstrumentLabel(text = "FOLLOW-UP", size = 10)
                        Text(
                            text = track.followUpLabel,
                            fontSize = 13.sp,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        InstrumentLabel(
                            text = track.followUpValue,
                            color = if (track.followUpSelected) colors.onSurface else colors.onSurfaceVariant,
                            size = 11
                        )
                        Icon(
                            imageVector = vectorResource(Res.drawable.ic_chevron_right),
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                Text(
                    text = track.hintText,
                    fontSize = 11.sp,
                    color = colors.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FollowBackPill(
    contentDescription: String,
    label: String,
    onBack: () -> Unit,
) {
    val ink = MaterialTheme.colorScheme.inverseOnSurface
    DashRow(
        modifier = Modifier
            .clip(CircleShape)
            .background(ink.copy(alpha = 0.14f))
            .clickable(role = Role.Button, onClick = onBack)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        gap = 4
    ) {
        Icon(
            imageVector = vectorResource(Res.drawable.ic_back),
            contentDescription = contentDescription,
            tint = ink,
            modifier = Modifier.size(13.dp)
        )
        InstrumentLabel(text = label, color = ink, size = 10)
    }
}
