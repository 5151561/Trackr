package com.trackr.ui.screens.linedetail

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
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
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.domain.math.RouteProjectionMath
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusStop
import com.trackr.core.model.LiveBus
import com.trackr.core.model.sanitizePlateOrFleetNo
import com.trackr.feature.line.resources.Res as LineRes
import com.trackr.feature.line.resources.line_arrived
import com.trackr.feature.line.resources.line_distance_to_station
import com.trackr.feature.line.resources.line_list_approaching
import com.trackr.feature.line.resources.line_list_arrive_at
import com.trackr.feature.line.resources.line_list_back
import com.trackr.feature.line.resources.line_list_count
import com.trackr.feature.line.resources.line_list_current_stop
import com.trackr.feature.line.resources.line_list_empty
import com.trackr.feature.line.resources.line_list_entering
import com.trackr.feature.line.resources.line_list_follow
import com.trackr.feature.line.resources.line_list_kind_at_stop
import com.trackr.feature.line.resources.line_list_kind_moving
import com.trackr.feature.line.resources.line_list_kind_passed
import com.trackr.feature.line.resources.line_list_passed
import com.trackr.feature.line.resources.line_list_passed_stop
import com.trackr.feature.line.resources.line_list_title
import com.trackr.feature.line.resources.line_no_prediction
import com.trackr.ui.motion.BusSharedOriginState
import com.trackr.ui.motion.TrackrSharedKey
import com.trackr.ui.motion.trackrBusOriginSharedBounds
import com.trackr.ui.perf.trackrLayoutTrace
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/**
 * Dashboard 风格全部车辆列表（`BUS_LIST`）：
 * 纯色 Bento 磁贴，无描边线框；最近一班未过站车辆用反色高对比胶囊置顶，其余未过站与已过站分区分层展示。
 */
@Composable
internal fun BusListDashboard(
    lineDetail: BusLineDetail,
    selectedStop: BusStop?,
    onBack: () -> Unit,
    onSelectBus: (LiveBus) -> Unit,
    modifier: Modifier = Modifier,
    useLazyList: Boolean = false,
    busSharedOrigin: BusSharedOriginState? = null,
) {
    val colors = MaterialTheme.colorScheme
    val currentOrder = selectedStop?.order ?: 1
    val keyedBuses = remember(lineDetail.buses, currentOrder) {
        val sorted = lineDetail.buses.sortedWith(
            compareBy<LiveBus> { it.order > currentOrder }
                .thenBy { if (it.etaSeconds > 0) it.etaSeconds else Int.MAX_VALUE }
                .thenBy { currentOrder - it.order }
        )
        assignStableBusKeys(sorted)
    }
    val incoming = remember(keyedBuses, currentOrder) {
        keyedBuses.filter { it.bus.order <= currentOrder }
    }
    val passed = remember(keyedBuses, currentOrder) {
        keyedBuses.filter { it.bus.order > currentOrder }
    }

    DashTile(modifier = modifier.trackrLayoutTrace("bus_list_dashboard"), padding = 16, gap = 12) {
        // 顶栏：状态标签 + 站名标题 + 返回胶囊
        DashRow(gap = 8) {
            Column(modifier = Modifier.weight(1f)) {
                DashRow(gap = 6) {
                    if (incoming.isNotEmpty()) SignalDot(colors.secondary)
                    InstrumentLabel(
                        text = "ALL BUSES · ${stringResource(LineRes.string.line_list_count, lineDetail.buses.size)}",
                        size = 10
                    )
                }
                Spacer(Modifier.height(2.dp))
                DashTitle(
                    text = stringResource(
                        LineRes.string.line_list_title,
                        selectedStop?.name ?: stringResource(LineRes.string.line_list_current_stop)
                    ),
                    size = 16
                )
            }
            DashRow(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.background)
                    .clickable(role = Role.Button, onClick = onBack)
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                gap = 4
            ) {
                Icon(
                    imageVector = vectorResource(Res.drawable.ic_back),
                    contentDescription = stringResource(LineRes.string.line_list_back),
                    tint = colors.onSurface,
                    modifier = Modifier.size(13.dp)
                )
                InstrumentLabel(text = "返回", color = colors.onSurface, size = 10)
            }
        }

        if (keyedBuses.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                InstrumentLabel(
                    text = stringResource(LineRes.string.line_list_empty),
                    size = 12
                )
            }
            return@DashTile
        }

        if (useLazyList) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(
                    items = incoming,
                    key = { _, item -> item.stableKey },
                    contentType = { idx, _ -> if (idx == 0) "dash_bus_hero" else "dash_bus_incoming" },
                ) { idx, item ->
                    DashBusRow(
                        lineId = lineDetail.line.lineId,
                        bus = item.bus,
                        allowSharedAnchor = item.allowSharedAnchor,
                        currentOrder = currentOrder,
                        isPassed = false,
                        isPrimaryHero = idx == 0,
                        busSharedOrigin = busSharedOrigin,
                        onClick = { onSelectBus(item.bus) }
                    )
                }
                if (passed.isNotEmpty()) {
                    item(key = "passed_header", contentType = "dash_bus_passed_header") {
                        DashRow(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp)) {
                            InstrumentLabel(
                                text = "PASSED · 已过本站",
                                modifier = Modifier.weight(1f),
                                size = 10
                            )
                            InstrumentLabel(
                                text = "${passed.size} BUSES",
                                color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                                size = 10
                            )
                        }
                    }
                    items(
                        items = passed,
                        key = { it.stableKey },
                        contentType = { "dash_bus_passed" },
                    ) { item ->
                        DashBusRow(
                            lineId = lineDetail.line.lineId,
                            bus = item.bus,
                            allowSharedAnchor = item.allowSharedAnchor,
                            currentOrder = currentOrder,
                            isPassed = true,
                            isPrimaryHero = false,
                            busSharedOrigin = busSharedOrigin,
                            onClick = { onSelectBus(item.bus) }
                        )
                    }
                }
            }
        } else {
            // 未过站车辆：首班用反色主胶囊突出，其余用柔和凹槽
            if (incoming.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    incoming.forEachIndexed { idx, item ->
                        key(item.stableKey) {
                            DashBusRow(
                                lineId = lineDetail.line.lineId,
                                bus = item.bus,
                                allowSharedAnchor = item.allowSharedAnchor,
                                currentOrder = currentOrder,
                                isPassed = false,
                                isPrimaryHero = idx == 0,
                                busSharedOrigin = busSharedOrigin,
                                onClick = { onSelectBus(item.bus) }
                            )
                        }
                    }
                }
            }

            // 已过站分区
            if (passed.isNotEmpty()) {
                DashRow(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    InstrumentLabel(
                        text = "PASSED · 已过本站",
                        modifier = Modifier.weight(1f),
                        size = 10
                    )
                    InstrumentLabel(
                        text = "${passed.size} BUSES",
                        color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                        size = 10
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    passed.forEach { item ->
                        key(item.stableKey) {
                            DashBusRow(
                                lineId = lineDetail.line.lineId,
                                bus = item.bus,
                                allowSharedAnchor = item.allowSharedAnchor,
                                currentOrder = currentOrder,
                                isPassed = true,
                                isPrimaryHero = false,
                                busSharedOrigin = busSharedOrigin,
                                onClick = { onSelectBus(item.bus) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DashBusRow(
    lineId: String,
    bus: LiveBus,
    allowSharedAnchor: Boolean,
    currentOrder: Int,
    isPassed: Boolean,
    isPrimaryHero: Boolean,
    busSharedOrigin: BusSharedOriginState?,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val isAtStop = bus.order == currentOrder && bus.isArrived
    val stopsLeft = (currentOrder - bus.order).coerceAtLeast(0)

    val container = if (isPrimaryHero) colors.inverseSurface else colors.background
    val ink = when {
        isPrimaryHero -> colors.inverseOnSurface
        isPassed -> colors.onSurfaceVariant
        else -> colors.onSurface
    }
    val muted = when {
        isPrimaryHero -> colors.inverseOnSurface.copy(alpha = 0.68f)
        isPassed -> colors.onSurfaceVariant.copy(alpha = 0.72f)
        else -> colors.onSurfaceVariant
    }
    val iconContainer = when {
        isPrimaryHero -> colors.inverseOnSurface.copy(alpha = 0.12f)
        isPassed -> colors.surfaceVariant
        else -> colors.surface
    }

    val cleanPlate = sanitizePlateOrFleetNo(bus.plateOrFleetNo)
    val displayPlate = cleanPlate.ifBlank {
        when {
            isPassed -> stringResource(LineRes.string.line_list_kind_passed)
            isAtStop -> stringResource(LineRes.string.line_list_kind_at_stop)
            else -> stringResource(LineRes.string.line_list_kind_moving)
        }
    }
    val subText = when {
        isPassed -> stringResource(LineRes.string.line_list_passed_stop)
        isAtStop -> stringResource(LineRes.string.line_arrived)
        stopsLeft > 0 -> stringResource(LineRes.string.line_list_approaching, stopsLeft, bus.order)
        else -> stringResource(LineRes.string.line_list_entering)
    }

    val etaMinutes = bus.etaSeconds.takeIf { it > 0 }?.let { (it + 59) / 60 }
    val distanceText = RouteProjectionMath.formatDistanceText(if (isPassed) null else bus.distanceToTargetMeters)
    val matrixMetric = when {
        isPassed -> null
        isAtStop -> "NOW"
        etaMinutes != null -> "$etaMinutes MIN"
        else -> null
    }
    val fallbackBadge = when {
        isPassed -> stringResource(LineRes.string.line_list_passed)
        isAtStop -> stringResource(LineRes.string.line_arrived)
        distanceText.isNotBlank() -> stringResource(LineRes.string.line_distance_to_station, distanceText)
        else -> stringResource(LineRes.string.line_no_prediction)
    }

    val rowShape = RoundedCornerShape(if (isPrimaryHero) 20.dp else 18.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = if (isPrimaryHero) 14.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 像素公交图标圆标
        Box(
            modifier = Modifier
                .size(if (isPrimaryHero) 40.dp else 36.dp)
                .background(iconContainer, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            TrackrTheme.icons.Bus(
                contentDescription = null,
                tint = if (isPassed) muted else ink,
                size = if (isPrimaryHero) 18.dp else 16.dp
            )
        }

        // 车牌 + 速度 + 位置状态
        Column(modifier = Modifier.weight(1f)) {
            DashRow(gap = 6) {
                Text(
                    text = displayPlate,
                    fontSize = if (isPrimaryHero) 15.sp else 14.sp,
                    fontWeight = if (isPrimaryHero) FontWeight.SemiBold else FontWeight.Medium,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).trackrBusOriginSharedBounds(
                        key = bus.busId.takeIf { allowSharedAnchor && it.isNotBlank() }?.let { TrackrSharedKey.BusItem(lineId, it) },
                        originState = busSharedOrigin,
                    )
                )
                if (bus.speedKmh > 0 && !isPassed) {
                    InstrumentLabel(text = "${bus.speedKmh.toInt()} KM/H", color = muted, size = 10)
                }
            }
            Spacer(Modifier.height(2.dp))
            DashRow(gap = 5) {
                if (!isPassed && (isPrimaryHero || stopsLeft <= 1)) {
                    SignalDot(if (isPrimaryHero) TrackrTheme.colors.inverseAccent else colors.secondary)
                }
                InstrumentLabel(text = subText, color = muted, size = 10)
            }
        }

        // 右侧点阵 ETA / 已过站胶囊 + 预计到达时刻
        Column(horizontalAlignment = Alignment.End) {
            if (matrixMetric != null) {
                MatrixMetric(
                    value = matrixMetric,
                    size = if (isPrimaryHero) 22 else 17,
                    color = ink
                )
            } else {
                DashChip(
                    label = fallbackBadge,
                    size = 10,
                    background = if (isPrimaryHero) colors.inverseOnSurface.copy(alpha = 0.14f) else colors.surfaceVariant,
                    ink = if (isPrimaryHero) ink else muted
                )
            }
            if (!isPassed && !bus.expectedArrivalTimeText.isNullOrEmpty()) {
                Spacer(Modifier.height(2.dp))
                InstrumentLabel(
                    text = stringResource(LineRes.string.line_list_arrive_at, bus.expectedArrivalTimeText.toString()),
                    color = muted,
                    size = 10
                )
            }
        }

        Icon(
            imageVector = vectorResource(Res.drawable.ic_chevron_right),
            contentDescription = stringResource(LineRes.string.line_list_follow),
            tint = muted,
            modifier = Modifier.size(18.dp)
        )
    }
}
