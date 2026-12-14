package com.trackr.ui.screens.linedetail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import com.trackr.core.model.LiveBus

/**
 * 线路详情面板过渡的最小稳定动画身份：
 * 仅包含决定过渡的离散字段，不包含实时车辆对象或轮询数据，防止后台轮询反复重启面板动画。
 */
@Immutable
internal data class LinePanelKey(
    val mode: PanelMode,
    val collapsed: Boolean = false,
    val followedBusId: String? = null,
)

/** 线路详情面板层级深度：到站卡(0) → 全部车辆(1) → 单车跟随(2)。 */
internal fun linePanelDepth(mode: PanelMode): Int = when (mode) {
    PanelMode.STATION_CARD -> 0
    PanelMode.BUS_LIST -> 1
    PanelMode.BUS_FOLLOW -> 2
}

/**
 * 按 `followedBusId` 隔离的退出只读快照持有器：
 * - 当前活跃的 `BUS_FOLLOW` 帧始终读取最新实时数据（车辆真正消失时正常降级，并清除对应缓存，避免退出时复活旧车）；
 * - 正在退场的旧 `BUS_FOLLOW` 帧按自身的 `renderedKey.followedBusId` 读取对应快照，连续切车（A 退场同时进入 B）互不串味；
 * - 退场帧离开组合时经 [ReleaseExitSnapshot] 释放该 `busId` 的只读快照，防止长期驻留。
 */
@Stable
internal class FollowedBusTransitionState {
    private val exitSnapshots = mutableMapOf<String, LiveBus>()
    private var activeMode: PanelMode = PanelMode.STATION_CARD
    private var activeBusId: String? = null
    private var activeBus: LiveBus? = null

    fun sync(mode: PanelMode, busId: String?, bus: LiveBus?) {
        activeMode = mode
        activeBusId = busId
        activeBus = bus
        if (mode == PanelMode.BUS_FOLLOW && busId != null) {
            if (bus != null) {
                exitSnapshots[busId] = bus
            } else {
                // 活跃期间车辆确实已消失，移除旧缓存，避免随后返回时短暂复活已消失的车辆
                exitSnapshots.remove(busId)
            }
        }
    }

    fun busFor(renderedKey: LinePanelKey): LiveBus? {
        if (renderedKey.mode != PanelMode.BUS_FOLLOW) return null
        val keyBusId = renderedKey.followedBusId
        val isActiveRendered = activeMode == PanelMode.BUS_FOLLOW && keyBusId == activeBusId
        return if (isActiveRendered) {
            activeBus
        } else {
            keyBusId?.let { exitSnapshots[it] }
        }
    }

    fun release(busId: String?) {
        if (busId != null && !(activeMode == PanelMode.BUS_FOLLOW && activeBusId == busId)) {
            exitSnapshots.remove(busId)
        }
    }
}

@Composable
internal fun rememberFollowedBusTransitionState(
    activeMode: PanelMode,
    activeFollowedBusId: String?,
    activeFollowedBus: LiveBus?,
): FollowedBusTransitionState {
    val holder = remember { FollowedBusTransitionState() }
    holder.sync(activeMode, activeFollowedBusId, activeFollowedBus)
    return holder
}

/** 绑定到渲染中的 [LinePanelKey] 生命周期：当该退场帧彻底离开组合时释放其只读快照。 */
@Composable
internal fun FollowedBusTransitionState.ReleaseExitSnapshotOnDispose(
    renderedKey: LinePanelKey,
    onBusFollowDisposed: ((String) -> Unit)? = null,
) {
    val keyBusId = renderedKey.followedBusId
    if (renderedKey.mode == PanelMode.BUS_FOLLOW && keyBusId != null) {
        DisposableEffect(keyBusId) {
            onDispose {
                release(keyBusId)
                onBusFollowDisposed?.invoke(keyBusId)
            }
        }
    }
}

/**
 * 车辆列表单行的稳定展示身份：
 * - [stableKey]：Compose `key()` 用的全局唯一键；
 * - [allowSharedAnchor]：仅当 `busId` 非空且在**整份车辆列表**（跨未过站/已过站分区）中全局唯一时为 true，
 *   避免异常重复 `busId` 同时激活两个共享锚点或从错误车牌发起动画。
 */
internal data class KeyedLiveBus(
    val stableKey: String,
    val bus: LiveBus,
    val allowSharedAnchor: Boolean,
)

internal fun busesForStop(buses: List<LiveBus>, currentOrder: Int): List<KeyedLiveBus> =
    assignStableBusKeys(buses.sortedWith(
        compareBy<LiveBus> { it.order > currentOrder }
            .thenBy { if (it.etaSeconds > 0) it.etaSeconds else Int.MAX_VALUE }
            .thenBy { currentOrder - it.order }
    ))

/**
 * 为整份车辆列表一次性分配稳定组合身份与共享元素资格（Standard 与 Dashboard 共用）。
 */
internal fun assignStableBusKeys(buses: List<LiveBus>): List<KeyedLiveBus> {
    val busIdCounts = HashMap<String, Int>(buses.size)
    for (bus in buses) {
        if (bus.busId.isNotBlank()) {
            busIdCounts[bus.busId] = (busIdCounts[bus.busId] ?: 0) + 1
        }
    }
    val seen = HashMap<String, Int>(buses.size)
    return buses.map { bus ->
        val base = when {
            bus.busId.isNotBlank() -> "id:${bus.busId}"
            bus.plateOrFleetNo.isNotBlank() -> "plate:${bus.plateOrFleetNo}:${bus.order}"
            else -> "anon:${bus.order}:${bus.etaSeconds}"
        }
        val count = seen[base] ?: 0
        seen[base] = count + 1
        val uniqueKey = if (count == 0) base else "$base#$count"
        KeyedLiveBus(
            stableKey = uniqueKey,
            bus = bus,
            allowSharedAnchor = bus.busId.isNotBlank() && busIdCounts[bus.busId] == 1,
        )
    }
}
