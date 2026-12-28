package com.trackr.ui.screens.linedetail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.busColors
import com.trackr.core.designsystem.theme.monoLabel
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.LiveBus
import com.trackr.ui.components.StationNode
import com.trackr.ui.components.common.BusArrivalBadge
import com.trackr.ui.components.drawVerticalTrackLine
import com.trackr.ui.motion.TrackrSharedKey
import com.trackr.ui.motion.trackrSharedBounds
import com.trackr.ui.screens.linedetail.BusFollowPanelModel
import com.trackr.ui.screens.linedetail.BusFollowTrackModel
import com.trackr.ui.screens.linedetail.rememberBusFollowPanelModel
import com.trackr.ui.screens.linedetail.rememberFollowStopsState
import org.jetbrains.compose.resources.vectorResource

/**
 * 单车跟随底部「追这辆车」（issue #52 下车提醒）的三种样子；[stopName] 是当前候车站（可以是下车站）。
 */
sealed interface FollowTrackAction {
    val stopName: String

    /** 还没追：点了只追这一辆到 [stopName] */
    data class Available(override val stopName: String) : FollowTrackAction

    /** 正在只追这一辆：点了结束 */
    data class Tracking(override val stopName: String) : FollowTrackAction

    /** 车已开过 [stopName]：不能追 */
    data class Passed(override val stopName: String) : FollowTrackAction
}

/**
 * 状态 3：单车跟随行程轴内容 (`BUS_FOLLOW`)，兼容外部与测试直接传入领域模型。
 */
@Composable
fun BusFollowContent(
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
    BusFollowContent(model = model, modifier = modifier)
}

/**
 * Classic 单车跟随薄渲染壳：与 `BusFollowDashboard` 共享 [BusFollowPanelModel]。
 */
@Composable
internal fun BusFollowContent(
    model: BusFollowPanelModel,
    modifier: Modifier = Modifier,
) {
    val busColors = MaterialTheme.busColors

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = model.onBack, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = vectorResource(Res.drawable.ic_back),
                    contentDescription = model.backContentDescription,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                val busSharedKey = model.busId?.takeIf { it.isNotBlank() }?.let {
                    TrackrSharedKey.BusItem(model.lineId, it)
                }
                Text(
                    text = model.title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.trackrSharedBounds(key = busSharedKey)
                )
                Text(
                    text = model.heading,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (model.busId == null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = model.goneText,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 13.sp
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(model.toTerminusLabel, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(model.stopsLeftText, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                    }
                    model.speedValueText?.let { speed ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(model.speedLabel, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(speed, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(model.etaLabel, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        BusArrivalBadge(
                            text = model.etaText,
                            isHighlighted = model.hasEta
                        )
                    }
                }
            }

            model.distanceToWaitText?.let { distance ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = distance,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = model.stopsFlowHeader,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                state = rememberFollowStopsState(
                    stops = model.stops,
                    busOrder = model.busOrder,
                    orderOf = { it.order },
                ),
                modifier = Modifier.fillMaxWidth().height(240.dp),
            ) {
                items(model.stops) { stop ->
                    val topTrackColor = if (stop.order <= model.busOrder) {
                        busColors.busPassedGray.copy(alpha = 0.35f)
                    } else {
                        busColors.routeTrackActive
                    }
                    val bottomTrackColor = if (stop.order < model.busOrder) {
                        busColors.busPassedGray.copy(alpha = 0.35f)
                    } else {
                        busColors.routeTrackActive
                    }

                    val railStyle = TrackrTheme.specs.layout.routeRail
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .drawVerticalTrackLine(
                                isFirst = stop.isFirst,
                                isLast = stop.isLast,
                                topTrackColor = topTrackColor,
                                bottomTrackColor = bottomTrackColor,
                                centerX = 14.dp,
                                railStyle = railStyle,
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.width(28.dp), contentAlignment = Alignment.Center) {
                            if (stop.isCurrent) {
                                Box(
                                    modifier = Modifier
                                        .size(20.dp)
                                        .background(busColors.busArrivingAmber, CircleShape)
                                        .border(2.dp, busColors.busArrivedContent, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    TrackrTheme.icons.Bus(
                                        contentDescription = null,
                                        tint = busColors.busArrivedContent,
                                        size = 12.dp,
                                    )
                                }
                            } else {
                                StationNode(
                                    isSelected = false,
                                    isPassed = stop.isPassed,
                                    isConditionStop = stop.isConditionStop
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(6.dp))

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 36.dp)
                                .padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stop.orderLabel,
                                style = MaterialTheme.typography.monoLabel,
                                color = when {
                                    stop.isCurrent -> busColors.busArrivingAmber
                                    stop.isPassed -> busColors.busPassedGray.copy(alpha = 0.6f)
                                    else -> busColors.routeTrackActive
                                },
                                modifier = Modifier.width(22.dp)
                            )

                            Text(
                                text = stop.name,
                                fontSize = if (stop.isCurrent) 14.sp else 13.sp,
                                fontWeight = if (stop.isCurrent) FontWeight.Bold else if (!stop.isPassed) FontWeight.Medium else FontWeight.Normal,
                                color = when {
                                    stop.isCurrent -> busColors.busArrivingAmber
                                    stop.isPassed -> busColors.busPassedGray
                                    else -> MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.weight(1f)
                            )

                            val statusLabel = stop.statusLabel
                            if (statusLabel != null) {
                                when {
                                    stop.isCurrent -> BusArrivalBadge(text = statusLabel, isHighlighted = true)
                                    stop.isNext -> BusArrivalBadge(text = statusLabel, isHighlighted = false)
                                    stop.isPassed -> Text(
                                        text = statusLabel,
                                        fontSize = 11.sp,
                                        color = busColors.busPassedGray.copy(alpha = 0.5f),
                                        modifier = Modifier.padding(end = 4.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        model.track?.let { track ->
            Spacer(modifier = Modifier.height(12.dp))
            FollowTrackButton(track = track)
        }
    }
}

@Composable
private fun FollowTrackButton(track: BusFollowTrackModel) {
    Column(modifier = Modifier.fillMaxWidth()) {
        when (track.action) {
            is FollowTrackAction.Available -> track.buttonText?.let { text ->
                Button(
                    onClick = track.onToggleTrackBus,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text(text = text, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }

            is FollowTrackAction.Tracking -> track.buttonText?.let { text ->
                OutlinedButton(
                    onClick = track.onToggleTrackBus,
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text(text = text, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }

            is FollowTrackAction.Passed -> Unit
        }
        if (track.showFollowUp) {
            Spacer(modifier = Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = track.onOpenFollowUpPicker)
                    .testTag("row_follow_up_route")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = track.followUpLabel,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = track.followUpValue,
                        fontSize = 13.sp,
                        fontWeight = if (track.followUpSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (track.followUpSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = vectorResource(Res.drawable.ic_chevron_right),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = track.hintText,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
