package com.trackr.ui.screens.linedetail.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.overflowMarquee
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_arrow_drop_down
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.busColors
import com.trackr.core.designsystem.theme.eta
import com.trackr.core.designsystem.theme.extendedColors
import com.trackr.core.domain.arrival.ArrivalDisplay
import com.trackr.core.domain.arrival.ArrivalText
import com.trackr.core.domain.math.RouteProjectionMath
import com.trackr.core.model.BusStop
import com.trackr.core.model.LiveBus
import com.trackr.core.model.sanitizePlateOrFleetNo
import com.trackr.feature.line.resources.Res as LineRes
import com.trackr.feature.line.resources.line_station_collapse_card
import com.trackr.feature.line.resources.line_station_expand_card
import com.trackr.feature.line.resources.line_station_order
import com.trackr.feature.line.resources.line_station_tracking
import com.trackr.ui.components.common.arrivalToneColor
import com.trackr.ui.screens.linedetail.LineLive
import com.trackr.ui.screens.linedetail.LineStatic
import com.trackr.ui.screens.linedetail.StationArrivalModel
import com.trackr.ui.screens.linedetail.rememberStationArrivalModel
import kotlinx.datetime.LocalTime
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/** 主卡内的测试标签 */
internal object StationArrivalTags {
    const val PICK_STOP = "line_stop_pick_chip"
}

/**
 * 主卡：站点到站 hero（便捷入口，供测试与外部调用，内部统一走 [rememberStationArrivalModel]）。
 *
 * 候车站胶囊（站名）→ 大字（[ArrivalText] 8 种状态）→ 小字 + 距离 / 车牌 / 车速 → 分隔线 →「下一辆 …」+「全线 N 辆车在途 · 查看」。
 * 全部车过站时只给下一班始发发车时间，不估到站；实时没给下一班就用时刻表补的 [LineLive.fallbackNextDeparture]。
 * 实时还没回来（[live] 为 null，站表来自缓存）时显示「正在查车…」。
 *
 * @param onPickStop 点候车站胶囊：滚到走向条上这一站，在那儿换站
 * @param now 判运营时段与「已过末班」用的本地时刻；默认取这次数据的刷新时刻
 * @param collapsed 收起主卡：只留一行「候车站 + 到站 + 展开」
 * @param onToggleCollapsed 收起 / 展开；null = 不显示按钮（长辈版或测试）
 */
@Composable
fun StationArrivalContent(
    static: LineStatic,
    live: LineLive?,
    selectedStop: BusStop?,
    isTrackingActive: Boolean,
    onPickStop: () -> Unit,
    onOpenBusList: () -> Unit,
    modifier: Modifier = Modifier,
    now: LocalTime? = null,
    collapsed: Boolean = false,
    onToggleCollapsed: (() -> Unit)? = null
) {
    val model = rememberStationArrivalModel(
        static = static,
        live = live,
        selectedStop = selectedStop,
        isTrackingActive = isTrackingActive,
        onPickStop = onPickStop,
        onOpenBusList = onOpenBusList,
        now = now,
        onToggleCollapsed = onToggleCollapsed,
    )
    StationArrivalContent(
        model = model,
        collapsed = collapsed,
        modifier = modifier,
    )
}

/**
 * Classic 站点到站薄渲染壳：与 Bento `LineDashboard` 共用预计算的 [StationArrivalModel]。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StationArrivalContent(
    model: StationArrivalModel,
    collapsed: Boolean,
    modifier: Modifier = Modifier,
) {
    val arrival = model.display
    val onToggleCollapsed = model.onToggleCollapsed

    // 收起：只留一行「候车站 + 到站」，把高度让给走向条
    if (collapsed) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StopPickChip(stopName = model.stopName, onClick = model.onPickStop)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = arrival.short,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = arrivalToneColor(arrival.tone),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
            if (model.isTrackingActive) {
                Spacer(modifier = Modifier.width(6.dp))
                TrackingBadge()
            }
            if (onToggleCollapsed != null) {
                Spacer(modifier = Modifier.width(4.dp))
                CollapseButton(expanded = false, onClick = onToggleCollapsed)
            }
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 站名太长时先压缩站名胶囊宽度（内部跑马灯滚动），别把右边的「追踪中 / 第 N 站」和收起按钮挤出卡片
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StopPickChip(
                    stopName = model.stopName,
                    onClick = model.onPickStop,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (!model.stopStatusNote.isNullOrEmpty()) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.busColors.conditionStopBorder.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = model.stopStatusNote,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.busColors.conditionStopBorder,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            if (model.isTrackingActive) {
                TrackingBadge()
            } else if (model.hasSelectedStop) {
                Text(
                    text = stringResource(LineRes.string.line_station_order, model.stopOrder),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (onToggleCollapsed != null) {
                CollapseButton(expanded = true, onClick = onToggleCollapsed)
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        ArrivalHeadline(
            arrival = arrival,
            color = arrivalToneColor(arrival.tone),
            transitionKey = model.transitionKey,
        )

        // 小字：「还有 2 站」· 距离 · 车牌 · 车速（各自一段，信息多时换行；#68）
        val busFacts = model.busFacts
        if (arrival.detail.isNotBlank() || busFacts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (arrival.detail.isNotBlank()) {
                    Text(
                        text = arrival.detail,
                        fontSize = 13.sp,
                        color = if (arrival.detailIsWarning) {
                            MaterialTheme.extendedColors.warning
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                busFacts.forEachIndexed { index, fact ->
                    if (index > 0 || arrival.detail.isNotBlank()) {
                        Text(text = "·", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = fact,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = model.followingText.orEmpty(),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (model.canOpenBusList) {
                TextButton(onClick = model.onOpenBusList) {
                    Text(
                        text = model.classicBusListLabel,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Text(
                    text = model.classicBusListLabel,
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/**
 * 候车站胶囊：只写站名。
 *
 * 以前是「XX站上车」，遇上「人民东路学海路（南汇大学城）」这种长站名，主卡一行就被挤满了（#23）；
 * 上车点是主卡本身的意思，不必每个字都写出来，点它仍可以换站。
 *
 * 站名长到装不下时不打省略号，而是在胶囊里慢慢滚过去（见 [overflowMarquee]），
 * 这样多长的站名都能看全，也不会顶掉右边的「追踪中 / 第 N 站」。
 */
@Composable
private fun StopPickChip(stopName: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier.testTag(StationArrivalTags.PICK_STOP)
    ) {
        Text(
            text = stopName,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .overflowMarquee()
        )
    }
}

/** 「● 追踪中」 */
@Composable
private fun TrackingBadge() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = stringResource(LineRes.string.line_station_tracking),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/** 收起 / 展开主卡的小三角：展开时朝上（收起），收起时朝下（展开） */
@Composable
private fun CollapseButton(expanded: Boolean, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = Modifier.size(32.dp)) {
        Icon(
            imageVector = vectorResource(Res.drawable.ic_arrow_drop_down),
            contentDescription = stringResource(
                if (expanded) LineRes.string.line_station_collapse_card else LineRes.string.line_station_expand_card
            ),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(22.dp)
                .rotate(if (expanded) 180f else 0f)
        )
    }
}

private data class ArrivalHeadlineSnapshot(
    val value: String,
    val unit: String?,
    val color: Color,
)

/**
 * 到站大字（[ArrivalText] 的输出）：
 * - 后台轮询更新同一站（[transitionKey] 不变）时静默立即替换数字，不触发交叉动画；
 * - 主动切换站点或方向（[transitionKey] 变化）时执行淡入淡出，退场层读取旧站快照保留原数字与颜色，离组合后立即释放快照。
 */
@Composable
private fun ArrivalHeadline(
    arrival: ArrivalDisplay,
    color: Color,
    transitionKey: String,
) {
    val etaStyle = MaterialTheme.typography.eta
    val motion = TrackrTheme.motion
    val transitionDuration = motion.panel.durationMillis
    val renderValue: @Composable (String, String?, Color) -> Unit = { value, unit, valueColor ->
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = value,
                style = if (unit != null) etaStyle else etaStyle.copy(fontSize = 28.sp, lineHeight = 34.sp),
                color = valueColor
            )
            if (unit != null) {
                Text(
                    text = unit,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = valueColor,
                    modifier = Modifier.padding(start = 4.dp, bottom = 6.dp)
                )
            }
        }
    }
    if (motion.reducedMotion || !motion.microMotionEnabled || transitionDuration <= 0) {
        renderValue(arrival.value, arrival.unit, color)
        return
    }
    val snapshots = remember { mutableMapOf<String, ArrivalHeadlineSnapshot>() }
    val activeSnapshot = ArrivalHeadlineSnapshot(arrival.value, arrival.unit, color)
    snapshots[transitionKey] = activeSnapshot
    val latestKey by rememberUpdatedState(transitionKey)
    val latestSnapshot by rememberUpdatedState(activeSnapshot)

    AnimatedContent(
        targetState = transitionKey,
        transitionSpec = {
            fadeIn(tween(transitionDuration)) togetherWith
                fadeOut(tween((transitionDuration * 0.65f).toInt().coerceAtLeast(80)))
        },
        label = "arrival_headline"
    ) { renderedKey ->
        DisposableEffect(renderedKey) {
            onDispose {
                if (renderedKey != latestKey) snapshots.remove(renderedKey)
            }
        }
        val displayed = if (renderedKey == latestKey) {
            latestSnapshot
        } else {
            snapshots[renderedKey] ?: latestSnapshot
        }
        renderValue(displayed.value, displayed.unit, displayed.color)
    }
}

/**
 * 最近那辆车的距离、车牌、车速（拿不到的不显示；#68）。
 *
 * 主卡大字已经展示预估到站时间，这里不再重复预计到达时间；距离优先于车牌且不带「距本站」前缀，减少换行。
 */
internal fun busFacts(bus: LiveBus): List<String> {
    val distanceText = RouteProjectionMath.formatDistanceText(bus.distanceToTargetMeters)
    return listOfNotNull(
        distanceText.takeIf { it.isNotBlank() },
        sanitizePlateOrFleetNo(bus.plateOrFleetNo).takeIf { it.isNotBlank() },
        bus.speedKmh.takeIf { it > 0 }?.let { "${it.toInt()} km/h" }
    )
}

/** 「下一辆 12 分钟 · 5 站」 */
internal fun followingBusText(targetOrder: Int, bus: LiveBus): String {
    val minutes = ArrivalText.minutesOf(bus.etaSeconds)
    val stops = (targetOrder - bus.order).takeIf { bus.order > 0 && it >= 0 }
    return when {
        minutes != null && stops != null -> "下一辆 $minutes 分钟 · $stops 站"
        minutes != null -> "下一辆 $minutes 分钟"
        stops != null -> "下一辆还有 $stops 站"
        else -> "后面还有车"
    }
}
