package com.trackr.ui.motion

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SharedTransitionScope.ResizeMode.Companion.RemeasureToBounds
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import com.trackr.core.designsystem.component.LocalSharedAnimatedVisibilityScope
import com.trackr.core.designsystem.component.LocalSharedTransitionScope
import com.trackr.core.designsystem.theme.TrackrTheme

/** 跨页共享元素的触发来源，用于同一条线路同时出现在收藏/附近/站点时的锚点消歧。 */
enum class SharedOrigin {
    HomeFavorite,
    HomeNearby,
    StopDetail,
}

/**
 * 强类型消歧共享元素 Key：
 * 禁止裸用 `lineId`，必须携带来源、城市/线路/站点或实例键，避免同线路多处出现时锚点冲突。
 */
@Immutable
sealed interface TrackrSharedKey {
    /** 跨页：首页/站点页线路徽标 ↔ 线路详情顶栏标题 */
    @Immutable
    data class LineBadge(
        val origin: SharedOrigin,
        val cityId: String,
        val lineId: String,
        val stopId: String,
        val instanceKey: String = "",
    ) : TrackrSharedKey

    /** 页内：全部车辆列表行 ↔ 单车跟随头卡锚点 */
    @Immutable
    data class BusItem(
        val lineId: String,
        val busId: String,
    ) : TrackrSharedKey
}

/**
 * 跨页共享元素的轻量来源登记器（纯 UI 瞬态，不参与返回栈序列化）：
 * - 用户从首页收藏、附近站点或站点详情点击线路时登记具体 [TrackrSharedKey.LineBadge]；
 * - 线路详情页按 `(cityId, lineId, stopId)` 匹配该来源；冷启动深链、进程恢复或搜索进入时返回 null，自动退化为普通转场。
 */
@Stable
class SharedOriginRegistry(val denseListsEnabled: Boolean = false) {
    // 1. 单次交接用的待匹配来源：进入详情页后即清空，避免搜索/深链重开同线路误复用。
    private var pendingOpenKey: TrackrSharedKey.LineBadge? = null

    // 2. 当前处于前台/转场中的活跃锚点（Composable State）：
    //    点击时点亮源端那 1 个节点，直到详情页彻底退出（onDispose）才释放，保证前进与返回共享元素均完整触发。
    private var activeAnchorKey by mutableStateOf<TrackrSharedKey.LineBadge?>(null)

    fun recordLineOpen(key: TrackrSharedKey.LineBadge) {
        pendingOpenKey = key
        activeAnchorKey = key
    }

    /** 仅当前被用户点开且仍处于活跃/返回转场的这一条线路徽标挂载 sharedBounds，其余列表项保持零开销。 */
    fun isActiveLineKey(key: TrackrSharedKey.LineBadge): Boolean = activeAnchorKey == key

    fun resolveLineKey(
        cityId: String,
        lineId: String,
        stopId: String,
    ): TrackrSharedKey.LineBadge? {
        val candidate = pendingOpenKey ?: return null
        if (candidate.lineId != lineId) return null
        if (candidate.cityId.isNotBlank() && cityId.isNotBlank() && candidate.cityId != cityId) return null
        if (candidate.stopId.isNotBlank() && stopId.isNotBlank() && candidate.stopId != stopId) return null
        return candidate
    }

    /** 消费单次入场来源（保留 [activeAnchorKey] 以支持返回共享过渡）。 */
    fun clearIfCurrent(key: TrackrSharedKey.LineBadge?) {
        if (pendingOpenKey === key) pendingOpenKey = null
    }

    /** 详情页彻底离开组合后释放活跃锚点。 */
    fun releaseActiveAnchor(key: TrackrSharedKey.LineBadge?) {
        if (key != null && activeAnchorKey == key) activeAnchorKey = null
    }

    fun clear() {
        pendingOpenKey = null
        activeAnchorKey = null
    }
}

val LocalSharedOriginRegistry = compositionLocalOf<SharedOriginRegistry?> { null }

@Composable
fun rememberSharedOriginRegistry(denseListsEnabled: Boolean = false): SharedOriginRegistry =
    remember(denseListsEnabled) { SharedOriginRegistry(denseListsEnabled) }

/**
 * 列表源端专用的按需共享边界修饰符：
 * 仅在 [originRegistry] 登记的当前活跃目标等于 [key] 时（最多 1 个节点）挂载 `sharedBounds`，
 * 避免长列表滚动与预取阶段为所有未点击卡片实例化 `SharedElement` 与读取作用域。
 */
@Composable
fun Modifier.trackrLineOriginSharedBounds(
    key: TrackrSharedKey.LineBadge?,
    originRegistry: SharedOriginRegistry?,
    clipShape: Shape? = null,
): Modifier {
    if (key == null || originRegistry == null || !originRegistry.isActiveLineKey(key)) return this
    return trackrSharedBounds(key = key, clipShape = clipShape)
}

/**
 * 安全共享边界修饰符（默认使用 [RemeasureToBounds]，避免不同字号/字体跨页拉伸模糊）：
 * - 弱动效、长辈版（`sharedElementsEnabled == false`）、缺少作用域或 `key == null` 时安全退化为 no-op；
 * - 过渡时长与当前主题的导航/面板动效时长严格对齐，避免弹簧尾帧拖慢整次转场和释放退场页。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.trackrSharedBounds(
    key: TrackrSharedKey?,
    clipShape: Shape? = null,
    enabled: Boolean = true,
): Modifier {
    if (!enabled || key == null) return this
    val motion = TrackrTheme.motion
    if (motion.reducedMotion || !motion.sharedElementsEnabled) return this
    val durationMillis = when (key) {
        is TrackrSharedKey.LineBadge -> motion.navigation.pushDurationMillis
        is TrackrSharedKey.BusItem -> motion.panel.durationMillis
    }
    if (durationMillis <= 0) return this
    val sharedScope = LocalSharedTransitionScope.current ?: return this
    val animatedScope = LocalSharedAnimatedVisibilityScope.current ?: return this
    val boundsSpec = remember(durationMillis) {
        tween<Rect>(durationMillis = durationMillis, easing = FastOutSlowInEasing)
    }
    return with(sharedScope) {
        val state = rememberSharedContentState(key = key)
        if (clipShape != null) {
            this@trackrSharedBounds.sharedBounds(
                sharedContentState = state,
                animatedVisibilityScope = animatedScope,
                boundsTransform = { _, _ -> boundsSpec },
                resizeMode = RemeasureToBounds,
                clipInOverlayDuringTransition = OverlayClip(clipShape),
            )
        } else {
            this@trackrSharedBounds.sharedBounds(
                sharedContentState = state,
                animatedVisibilityScope = animatedScope,
                boundsTransform = { _, _ -> boundsSpec },
                resizeMode = RemeasureToBounds,
            )
        }
    }
}

/**
 * 安全共享元素修饰符（适用于同形态图标/徽标等位图一致的锚点）。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.trackrSharedElement(
    key: TrackrSharedKey?,
    clipShape: Shape? = null,
    enabled: Boolean = true,
): Modifier {
    if (!enabled || key == null) return this
    val motion = TrackrTheme.motion
    if (motion.reducedMotion || !motion.sharedElementsEnabled) return this
    val durationMillis = when (key) {
        is TrackrSharedKey.LineBadge -> motion.navigation.pushDurationMillis
        is TrackrSharedKey.BusItem -> motion.panel.durationMillis
    }
    if (durationMillis <= 0) return this
    val sharedScope = LocalSharedTransitionScope.current ?: return this
    val animatedScope = LocalSharedAnimatedVisibilityScope.current ?: return this
    val boundsSpec = remember(durationMillis) {
        tween<Rect>(durationMillis = durationMillis, easing = FastOutSlowInEasing)
    }
    return with(sharedScope) {
        val state = rememberSharedContentState(key = key)
        if (clipShape != null) {
            this@trackrSharedElement.sharedElement(
                sharedContentState = state,
                animatedVisibilityScope = animatedScope,
                boundsTransform = { _, _ -> boundsSpec },
                clipInOverlayDuringTransition = OverlayClip(clipShape),
            )
        } else {
            this@trackrSharedElement.sharedElement(
                sharedContentState = state,
                animatedVisibilityScope = animatedScope,
                boundsTransform = { _, _ -> boundsSpec },
            )
        }
    }
}
