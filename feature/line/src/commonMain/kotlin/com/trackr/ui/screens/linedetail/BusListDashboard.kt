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
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusStop
import com.trackr.core.model.LiveBus
import com.trackr.ui.motion.BusSharedOriginState
import com.trackr.ui.motion.TrackrSharedKey
import com.trackr.ui.motion.trackrBusOriginSharedBounds
import com.trackr.ui.perf.trackrLayoutTrace
import org.jetbrains.compose.resources.vectorResource

/** 兼容测试与外部直接传入领域模型的入口：内部统一走 [rememberBusListPanelModel] */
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
    val model = rememberBusListPanelModel(
        lineDetail = lineDetail,
        selectedStop = selectedStop,
        onBack = onBack,
        onSelectBus = onSelectBus,
    )
    BusListDashboard(
        model = model,
        modifier = modifier,
        useLazyList = useLazyList,
        busSharedOrigin = busSharedOrigin,
    )
}

/**
 * Dashboard 风格全部车辆列表薄渲染壳（`BUS_LIST`）：只消费预计算的 [BusListPanelModel] 与回调。
 */
@Composable
internal fun BusListDashboard(
    model: BusListPanelModel,
    modifier: Modifier = Modifier,
    useLazyList: Boolean = false,
    busSharedOrigin: BusSharedOriginState? = null,
) {
    val colors = MaterialTheme.colorScheme

    DashTile(modifier = modifier.trackrLayoutTrace("bus_list_dashboard"), padding = 16, gap = 12) {
        DashRow(gap = 8) {
            Column(modifier = Modifier.weight(1f)) {
                DashRow(gap = 6) {
                    if (model.incoming.isNotEmpty()) SignalDot(colors.secondary)
                    InstrumentLabel(text = model.bentoHeaderLabel, size = 10)
                }
                Spacer(Modifier.height(2.dp))
                DashTitle(text = model.title, size = 16)
            }
            DashRow(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(colors.background)
                    .clickable(role = Role.Button, onClick = model.onBack)
                    .padding(horizontal = 11.dp, vertical = 6.dp),
                gap = 4
            ) {
                Icon(
                    imageVector = vectorResource(Res.drawable.ic_back),
                    contentDescription = model.backContentDescription,
                    tint = colors.onSurface,
                    modifier = Modifier.size(13.dp)
                )
                InstrumentLabel(text = model.backShortLabel, color = colors.onSurface, size = 10)
            }
        }

        if (model.rows.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                contentAlignment = Alignment.Center
            ) {
                InstrumentLabel(text = model.emptyText, size = 12)
            }
            return@DashTile
        }

        if (useLazyList) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(
                    items = model.incoming,
                    key = { _, item -> item.stableKey },
                    contentType = { idx, _ -> if (idx == 0) "dash_bus_hero" else "dash_bus_incoming" },
                ) { _, item ->
                    DashBusRow(
                        item = item,
                        busSharedOrigin = busSharedOrigin,
                        onClick = { model.onSelectBus(item.bus) }
                    )
                }
                if (model.passed.isNotEmpty()) {
                    item(key = "passed_header", contentType = "dash_bus_passed_header") {
                        DashRow(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp)) {
                            InstrumentLabel(text = model.passedHeaderLabel, modifier = Modifier.weight(1f), size = 10)
                            InstrumentLabel(
                                text = model.passedCountLabel,
                                color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                                size = 10
                            )
                        }
                    }
                    items(
                        items = model.passed,
                        key = { it.stableKey },
                        contentType = { "dash_bus_passed" },
                    ) { item ->
                        DashBusRow(
                            item = item,
                            busSharedOrigin = busSharedOrigin,
                            onClick = { model.onSelectBus(item.bus) }
                        )
                    }
                }
            }
        } else {
            if (model.incoming.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    model.incoming.forEach { item ->
                        key(item.stableKey) {
                            DashBusRow(
                                item = item,
                                busSharedOrigin = busSharedOrigin,
                                onClick = { model.onSelectBus(item.bus) }
                            )
                        }
                    }
                }
            }

            if (model.passed.isNotEmpty()) {
                DashRow(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    InstrumentLabel(text = model.passedHeaderLabel, modifier = Modifier.weight(1f), size = 10)
                    InstrumentLabel(
                        text = model.passedCountLabel,
                        color = colors.onSurfaceVariant.copy(alpha = 0.7f),
                        size = 10
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    model.passed.forEach { item ->
                        key(item.stableKey) {
                            DashBusRow(
                                item = item,
                                busSharedOrigin = busSharedOrigin,
                                onClick = { model.onSelectBus(item.bus) }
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
    item: BusListRowModel,
    busSharedOrigin: BusSharedOriginState?,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val isPrimaryHero = item.isPrimaryHero
    val isPassed = item.isPassed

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

        Column(modifier = Modifier.weight(1f)) {
            DashRow(gap = 6) {
                Text(
                    text = item.displayPlate,
                    fontSize = if (isPrimaryHero) 15.sp else 14.sp,
                    fontWeight = if (isPrimaryHero) FontWeight.SemiBold else FontWeight.Medium,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false).trackrBusOriginSharedBounds(
                        key = item.bus.busId.takeIf { item.allowSharedAnchor && it.isNotBlank() }
                            ?.let { TrackrSharedKey.BusItem(item.lineId, it) },
                        originState = busSharedOrigin,
                    )
                )
                item.speedLabelUpper?.let { speed ->
                    InstrumentLabel(text = speed, color = muted, size = 10)
                }
            }
            Spacer(Modifier.height(2.dp))
            DashRow(gap = 5) {
                if (item.showLiveDot) {
                    SignalDot(if (isPrimaryHero) TrackrTheme.colors.inverseAccent else colors.secondary)
                }
                InstrumentLabel(text = item.subText, color = muted, size = 10)
            }
        }

        Column(horizontalAlignment = Alignment.End) {
            if (item.matrixMetric != null) {
                MatrixMetric(
                    value = item.matrixMetric,
                    size = if (isPrimaryHero) 22 else 17,
                    color = ink
                )
            } else {
                DashChip(
                    label = item.statusText,
                    size = 10,
                    background = if (isPrimaryHero) colors.inverseOnSurface.copy(alpha = 0.14f) else colors.surfaceVariant,
                    ink = if (isPrimaryHero) ink else muted
                )
            }
            item.expectedArrivalText?.let { arrivalText ->
                Spacer(Modifier.height(2.dp))
                InstrumentLabel(text = arrivalText, color = muted, size = 10)
            }
        }

        Icon(
            imageVector = vectorResource(Res.drawable.ic_chevron_right),
            contentDescription = item.followContentDescription,
            tint = muted,
            modifier = Modifier.size(18.dp)
        )
    }
}
