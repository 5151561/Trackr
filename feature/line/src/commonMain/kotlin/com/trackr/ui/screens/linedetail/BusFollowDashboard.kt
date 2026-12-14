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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import com.trackr.core.designsystem.resources.action_back
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.domain.math.RouteProjectionMath
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.LiveBus
import com.trackr.core.model.sanitizePlateOrFleetNo
import com.trackr.feature.line.resources.Res as LineRes
import com.trackr.feature.line.resources.line_follow_approaching
import com.trackr.feature.line.resources.line_follow_at_stop
import com.trackr.feature.line.resources.line_follow_gone
import com.trackr.feature.line.resources.line_follow_next
import com.trackr.feature.line.resources.line_follow_next_label
import com.trackr.feature.line.resources.line_follow_next_none
import com.trackr.feature.line.resources.line_follow_passed
import com.trackr.feature.line.resources.line_follow_track_bus
import com.trackr.feature.line.resources.line_follow_track_bus_hint
import com.trackr.feature.line.resources.line_follow_track_passed
import com.trackr.feature.line.resources.line_follow_tracking_bus
import com.trackr.feature.line.resources.line_follow_tracking_bus_hint
import com.trackr.feature.line.resources.line_follow_unknown_plate
import com.trackr.feature.line.resources.line_no_prediction
import com.trackr.ui.screens.linedetail.components.FollowTrackAction
import com.trackr.ui.motion.TrackrSharedKey
import com.trackr.ui.motion.trackrSharedBounds
import com.trackr.ui.perf.trackrLayoutTrace
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/**
 * Dashboard 风格单车跟随视图（`BUS_FOLLOW`）：
 * 纯黑反色遥测 Hero 磁贴 + 圆点行程流 Bento 磁贴 + 下车提醒与衔接磁贴。
 */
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
        if (followedBus == null) {
            DashTile(inverse = true, padding = 18, gap = 12) {
                DashRow {
                    SignalDot(muted)
                    InstrumentLabel("BUS FOLLOW", Modifier.weight(1f), color = ink, size = 11)
                    FollowBackPill(onBack = onBack)
                }
                Text(
                    text = stringResource(LineRes.string.line_follow_gone),
                    color = muted,
                    fontSize = 13.sp
                )
            }
            return@Column
        }

        val plate = sanitizePlateOrFleetNo(followedBus.plateOrFleetNo)
            .ifBlank { stringResource(LineRes.string.line_follow_unknown_plate) }
        val stopsLeft = (lineDetail.stops.size - followedBus.order).coerceAtLeast(0)
        val etaMinutes = followedBus.etaSeconds.takeIf { it > 0 }?.let { (it + 59) / 60 }
        val etaMetric = etaMinutes?.let { "$it MIN" } ?: stringResource(LineRes.string.line_no_prediction)
        val currentStop = lineDetail.stops.firstOrNull { it.order == followedBus.order }
        val nextStop = lineDetail.stops.firstOrNull { it.order == followedBus.order + 1 }
        val distanceText = RouteProjectionMath.formatDistanceText(followedBus.distanceToTargetMeters)
            .replace("公里", "KM")
            .replace("米", "M")

        // 1. 单车遥测反色 Hero 磁贴
        val busSharedKey = followedBus.busId.takeIf { it.isNotBlank() }?.let {
            TrackrSharedKey.BusItem(lineDetail.line.lineId, it)
        }
        DashTile(
            inverse = true,
            padding = 18,
            gap = 14,
        ) {
            DashRow(gap = 8) {
                SignalDot(TrackrTheme.colors.inverseAccent)
                InstrumentLabel(
                    text = "BUS FOLLOW · $plate",
                    modifier = Modifier.weight(1f).trackrSharedBounds(busSharedKey),
                    color = ink,
                    size = 11
                )
                FollowBackPill(onBack = onBack)
            }

            // 双栏点阵读数：到终点预测 + 距终点站数
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    InstrumentLabel(
                        text = "ETA TO TERMINUS · 到终点预测",
                        color = muted,
                        size = 10
                    )
                    Spacer(Modifier.height(4.dp))
                    MatrixMetric(value = etaMetric, size = 38, color = ink)
                }
                Column(horizontalAlignment = Alignment.End) {
                    InstrumentLabel(text = "REMAINING", color = muted, size = 10)
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        MatrixMetric(value = "$stopsLeft", size = 26, color = ink)
                        InstrumentLabel(text = "STOPS", color = muted, size = 10)
                    }
                }
            }

            // 速度 / 距离补充遥测（有时才画，保留 #58 约束）
            val extraFacts = buildList {
                if (followedBus.speedKmh > 0) add("${followedBus.speedKmh.toInt()} KM/H")
                if (distanceText.isNotBlank()) add("距候车站 $distanceText")
            }
            if (extraFacts.isNotEmpty()) {
                InstrumentLabel(text = extraFacts.joinToString(" · "), color = muted, size = 10)
            }

            HorizontalDivider(color = ink.copy(alpha = 0.14f))

            // 底部当前位置 + 下一站胶囊
            DashRow(gap = 8) {
                TrackrTheme.icons.Bus(
                    contentDescription = null,
                    tint = ink,
                    size = 15.dp
                )
                val statusPrefix = if (followedBus.isArrived) "停靠" else "接近"
                InstrumentLabel(
                    text = currentStop?.let { "$statusPrefix · ${it.name}" } ?: statusPrefix,
                    modifier = Modifier.weight(1f),
                    color = ink,
                    size = 11
                )
                if (nextStop != null) {
                    DashChip(
                        label = "NEXT · ${nextStop.name}",
                        size = 10,
                        background = ink.copy(alpha = 0.12f),
                        ink = ink
                    )
                }
            }
        }

        // 2. 全线行程流 Bento 磁贴
        val flowScrollState = rememberFollowStopsState(lineDetail.stops, followedBus.order)
        DashTile(padding = 18, gap = 12) {
            DashRow {
                InstrumentLabel(
                    text = "STOP FLOW · 全线行程流",
                    modifier = Modifier.weight(1f),
                    size = 11
                )
                InstrumentLabel(
                    text = "${followedBus.order} / ${lineDetail.stops.size}",
                    size = 10
                )
            }

            LazyColumn(
                state = flowScrollState,
                modifier = Modifier.fillMaxWidth().heightIn(max = 280.dp),
            ) {
                itemsIndexed(lineDetail.stops) { index, stop ->
                    val isPassed = stop.order < followedBus.order
                    val isCurrent = stop.order == followedBus.order
                    val isNext = stop.order == followedBus.order + 1
                    val isLast = index == lineDetail.stops.lastIndex

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = if (isCurrent) 42.dp else 32.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 左侧节点
                        Box(
                            modifier = Modifier.width(26.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isCurrent -> Box(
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

                                isNext -> Box(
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

                                isPassed -> Box(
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

                        // 站序
                        InstrumentLabel(
                            text = stop.order.toString().padStart(2, '0'),
                            modifier = Modifier.width(22.dp),
                            color = when {
                                isCurrent || isNext -> colors.onSurface
                                isPassed -> colors.onSurfaceVariant.copy(alpha = 0.5f)
                                else -> colors.onSurfaceVariant
                            },
                            size = 11
                        )

                        Spacer(Modifier.width(4.dp))

                        // 站名
                        Text(
                            text = stop.name,
                            fontSize = when {
                                isCurrent -> 16.sp
                                isNext -> 15.sp
                                else -> 14.sp
                            },
                            fontWeight = when {
                                isCurrent -> FontWeight.SemiBold
                                isNext -> FontWeight.Medium
                                else -> FontWeight.Normal
                            },
                            color = if (isPassed) colors.onSurfaceVariant.copy(alpha = 0.55f) else colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )

                        Spacer(Modifier.width(8.dp))

                        // 右侧状态胶囊（零绿色，纯黑白 + 信号红）
                        when {
                            isCurrent -> DashChip(
                                label = if (followedBus.isArrived) {
                                    stringResource(LineRes.string.line_follow_at_stop)
                                } else {
                                    stringResource(LineRes.string.line_follow_approaching)
                                },
                                selected = true,
                                size = 10,
                                dot = TrackrTheme.colors.inverseAccent
                            )

                            isNext -> DashChip(
                                label = stringResource(LineRes.string.line_follow_next),
                                size = 10,
                                background = colors.background,
                                ink = colors.onSurface
                            )

                            isPassed -> InstrumentLabel(
                                text = stringResource(LineRes.string.line_follow_passed),
                                color = colors.onSurfaceVariant.copy(alpha = 0.5f),
                                size = 10
                            )
                        }
                    }

                    // 站间双圆点虚线连接
                    if (!isLast) {
                        val dotColor = if (stop.order < followedBus.order) {
                            colors.outlineVariant
                        } else {
                            colors.onSurface
                        }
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

        // 3. 下车提醒 & 下车后衔接 Bento 磁贴
        if (trackAction != null) {
            DashTile(padding = 16, gap = 10) {
                when (trackAction) {
                    is FollowTrackAction.Available -> DashButton(
                        text = stringResource(LineRes.string.line_follow_track_bus, trackAction.stopName),
                        modifier = Modifier.fillMaxWidth(),
                        primary = true,
                        height = 48,
                        dot = true,
                        onClick = onToggleTrackBus
                    )

                    is FollowTrackAction.Tracking -> DashButton(
                        text = stringResource(LineRes.string.line_follow_tracking_bus),
                        modifier = Modifier.fillMaxWidth(),
                        primary = false,
                        height = 48,
                        dot = true,
                        onClick = onToggleTrackBus
                    )

                    is FollowTrackAction.Passed -> Unit
                }

                if (hasFollowUpRoutes && trackAction !is FollowTrackAction.Passed) {
                    DashRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.background)
                            .clickable(onClick = onOpenFollowUpPicker)
                            .testTag("row_follow_up_route")
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        gap = 8
                    ) {
                        InstrumentLabel(text = "FOLLOW-UP", size = 10)
                        Text(
                            text = stringResource(LineRes.string.line_follow_next_label),
                            fontSize = 13.sp,
                            color = colors.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        InstrumentLabel(
                            text = followUpRouteName ?: stringResource(LineRes.string.line_follow_next_none),
                            color = if (followUpRouteName != null) colors.onSurface else colors.onSurfaceVariant,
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
                    text = when (trackAction) {
                        is FollowTrackAction.Available -> stringResource(LineRes.string.line_follow_track_bus_hint, trackAction.stopName)
                        is FollowTrackAction.Tracking -> stringResource(LineRes.string.line_follow_tracking_bus_hint, trackAction.stopName)
                        is FollowTrackAction.Passed -> stringResource(LineRes.string.line_follow_track_passed, trackAction.stopName)
                    },
                    fontSize = 11.sp,
                    color = colors.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun FollowBackPill(onBack: () -> Unit) {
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
            contentDescription = stringResource(Res.string.action_back),
            tint = ink,
            modifier = Modifier.size(13.dp)
        )
        InstrumentLabel(text = "返回", color = ink, size = 10)
    }
}
