package com.trackr.ui.screens.linedetail.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.busColors
import com.trackr.core.model.BusLineDetail
import com.trackr.core.model.BusStop
import com.trackr.core.model.LiveBus
import com.trackr.ui.components.common.BusArrivalBadge
import com.trackr.ui.motion.BusSharedOriginState
import com.trackr.ui.motion.TrackrSharedKey
import com.trackr.ui.motion.trackrBusOriginSharedBounds
import com.trackr.ui.screens.linedetail.BusListPanelModel
import com.trackr.ui.screens.linedetail.BusListRowModel
import com.trackr.ui.screens.linedetail.rememberBusListPanelModel
import org.jetbrains.compose.resources.vectorResource

/**
 * 状态 2：车辆列表内容 (`BUS_LIST`)，兼容外部与测试直接传入领域模型。
 */
@Composable
fun BusListContent(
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
    BusListContent(
        model = model,
        modifier = modifier,
        useLazyList = useLazyList,
        busSharedOrigin = busSharedOrigin,
    )
}

/**
 * Classic 车辆列表薄渲染壳：与 `BusListDashboard` 共享 [BusListPanelModel]。
 */
@Composable
internal fun BusListContent(
    model: BusListPanelModel,
    modifier: Modifier = Modifier,
    useLazyList: Boolean = false,
    busSharedOrigin: BusSharedOriginState? = null,
) {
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
            Text(
                text = model.title,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = model.countText,
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (model.rows.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = model.emptyText,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 14.sp
                )
            }
        } else if (useLazyList) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(
                    items = model.rows,
                    key = { it.stableKey },
                    contentType = { "bus_list_row" },
                ) { item ->
                    BusListItemRow(
                        item = item,
                        busSharedOrigin = busSharedOrigin,
                        onSelectBus = model.onSelectBus,
                    )
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                model.rows.forEach { item ->
                    key(item.stableKey) {
                        BusListItemRow(
                            item = item,
                            busSharedOrigin = busSharedOrigin,
                            onSelectBus = model.onSelectBus,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BusListItemRow(
    item: BusListRowModel,
    busSharedOrigin: BusSharedOriginState?,
    onSelectBus: (LiveBus) -> Unit,
) {
    val busColors = MaterialTheme.busColors
    val isPassed = item.isPassed

    Surface(
        onClick = { onSelectBus(item.bus) },
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = if (isPassed) busColors.busPassedGray.copy(alpha = 0.2f) else busColors.busChipContainer,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    TrackrTheme.icons.Bus(
                        contentDescription = null,
                        tint = if (isPassed) busColors.busPassedGray else busColors.busChipContent,
                        size = 20.dp,
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.displayPlate,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (isPassed) busColors.busPassedGray else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .trackrBusOriginSharedBounds(
                                key = item.bus.busId
                                    .takeIf { item.allowSharedAnchor }
                                    ?.let { TrackrSharedKey.BusItem(item.lineId, it) },
                                originState = busSharedOrigin,
                            )
                    )
                    item.speedLabel?.let { speed ->
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = speed,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = item.subText,
                    fontSize = 12.sp,
                    color = if (isPassed) busColors.busPassedGray else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                BusArrivalBadge(
                    text = item.statusText,
                    isHighlighted = item.isHighlighted
                )
                item.expectedArrivalText?.let { arrivalText ->
                    Text(
                        text = arrivalText,
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = vectorResource(Res.drawable.ic_chevron_right),
                contentDescription = item.followContentDescription,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
