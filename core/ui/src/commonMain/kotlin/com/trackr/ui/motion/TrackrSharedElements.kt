package com.trackr.ui.motion

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.SharedTransitionScope.ResizeMode.Companion.RemeasureToBounds
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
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
    //    点击（或按下预激活）时点亮源端那 1 个节点，直到详情页彻底退出（onDispose）才释放，保证前进与返回共享元素均完整触发。
    private var activeAnchorKey by mutableStateOf<TrackrSharedKey.LineBadge?>(null)

    // 3. 已完成布局放置（onPlaced）的活跃锚点：按下阶段预激活并已落位时，点击瞬间可跳过额外等待一帧直接导航。
    private var mountedAnchorKey: TrackrSharedKey.LineBadge? = null

    fun preActivateLineAnchor(key: TrackrSharedKey.LineBadge) {
        if (activeAnchorKey != key) {
            mountedAnchorKey = null
            activeAnchorKey = key
        }
    }

    fun cancelPreActivatedAnchor(key: TrackrSharedKey.LineBadge) {
        if (activeAnchorKey == key && pendingOpenKey != key) {
            activeAnchorKey = null
            if (mountedAnchorKey == key) mountedAnchorKey = null
        }
    }

    fun markAnchorMounted(key: TrackrSharedKey.LineBadge) {
        if (activeAnchorKey == key) mountedAnchorKey = key
    }

    fun markAnchorUnmounted(key: TrackrSharedKey.LineBadge) {
        if (mountedAnchorKey == key) mountedAnchorKey = null
    }

    fun isAnchorMounted(key: TrackrSharedKey.LineBadge): Boolean =
        activeAnchorKey == key && mountedAnchorKey == key

    fun recordLineOpen(key: TrackrSharedKey.LineBadge) {
        pendingOpenKey = key
        if (activeAnchorKey != key) {
            mountedAnchorKey = null
            activeAnchorKey = key
        }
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
        if (key != null && activeAnchorKey == key) {
            activeAnchorKey = null
            if (mountedAnchorKey == key) mountedAnchorKey = null
        }
    }

    fun clear() {
        pendingOpenKey = null
        activeAnchorKey = null
        mountedAnchorKey = null
    }
}

val LocalSharedOriginRegistry = compositionLocalOf<SharedOriginRegistry?> { null }

@Composable
fun rememberSharedOriginRegistry(denseListsEnabled: Boolean = false): SharedOriginRegistry =
    remember(denseListsEnabled) { SharedOriginRegistry(denseListsEnabled) }

/**
 * 按需共享元素启动器：
 * - 新动作到来时（无论新动作是否启用共享元素），统一取消尚未执行的旧动作并释放旧锚点，防止旧操作晚于新操作执行；
 * - 使用递增的 [requestToken] 隔离连续点击，确保过期协程不会误执行或误释放新锚点；
 * - 协程取消、组件离开组合（`DisposableEffect`）或下一帧 [canProceed] 为 false 时，可靠调用 `release()` 清理源端锚点；
 * - 弱动效、关闭共享元素或无共享作用域时直接同步执行 [action]，零额外帧延迟。
 */
@Stable
class OnDemandSharedLauncher internal constructor(
    private val scope: CoroutineScope,
    private val sharedActive: Boolean,
) {
    private var requestToken: Long = 0L
    private var pendingJob: Job? = null
    private var pendingRelease: (() -> Unit)? = null

    fun cancelPending() {
        requestToken++
        val job = pendingJob
        pendingJob = null
        val release = pendingRelease
        pendingRelease = null
        job?.cancel()
        release?.invoke()
    }

    operator fun invoke(
        hasAnchor: Boolean,
        activate: () -> Unit,
        canProceed: () -> Boolean,
        release: () -> Unit,
        action: () -> Unit,
        isAlreadyMounted: () -> Boolean = { false },
    ) {
        if (!canProceed()) return
        // 无论新动作是否带共享元素，先取消并清理任何等待下一帧的旧动作，避免旧操作覆写新操作
        cancelPending()
        if (!hasAnchor || !sharedActive) {
            action()
            return
        }
        // 按下阶段已预激活且源端 sharedBounds 已完成 onPlaced 落位：直接同帧执行导航，消除额外 1 帧等待延迟。
        if (isAlreadyMounted()) {
            activate()
            action()
            return
        }
        val token = ++requestToken
        pendingRelease = release
        activate()
        pendingJob = scope.launch {
            try {
                withFrameNanos { }
                if (token != requestToken) return@launch
                pendingJob = null
                val rel = pendingRelease
                pendingRelease = null
                if (canProceed()) {
                    action()
                } else {
                    rel?.invoke()
                }
            } catch (e: CancellationException) {
                if (token == requestToken) {
                    pendingJob = null
                    val rel = pendingRelease
                    pendingRelease = null
                    rel?.invoke()
                }
                throw e
            }
        }
    }
}

@Composable
fun rememberOnDemandSharedLauncher(): OnDemandSharedLauncher {
    val scope = rememberCoroutineScope()
    val motion = TrackrTheme.motion
    val sharedScope = LocalSharedTransitionScope.current
    val sharedActive = sharedScope != null && motion.sharedElementsEnabled && !motion.reducedMotion
    val launcher = remember(scope, sharedActive) {
        OnDemandSharedLauncher(scope = scope, sharedActive = sharedActive)
    }
    DisposableEffect(launcher) {
        onDispose { launcher.cancelPending() }
    }
    return launcher
}

/**
 * 列表源端专用的按需共享边界修饰符：
 * 仅在 [originRegistry] 登记的当前活跃目标等于 [key] 时（最多 1 个节点）挂载 `sharedBounds`，
 * 并通过 [derivedStateOf] 将观察结果收敛为当前节点自身的布尔值，点击 A 时无关行 B/C/D 不触发重组。
 */
@Composable
fun Modifier.trackrLineOriginSharedBounds(
    key: TrackrSharedKey.LineBadge?,
    originRegistry: SharedOriginRegistry?,
    clipShape: Shape? = null,
): Modifier {
    if (key == null || originRegistry == null) return this
    val isActive by remember(key, originRegistry) {
        derivedStateOf { originRegistry.isActiveLineKey(key) }
    }
    if (!isActive) return this
    DisposableEffect(originRegistry, key) {
        onDispose { originRegistry.markAnchorUnmounted(key) }
    }
    return this
        .trackrSharedBounds(key = key, clipShape = clipShape)
        .onPlaced { originRegistry.markAnchorMounted(key) }
}

/**
 * 列表卡片按下阶段预激活共享锚点（不消费触摸事件，不影响滚动、水波纹与无障碍点击）：
 * 手指按下即挂载该 1 个节点的 `sharedBounds`，抬手点击时若已完成 `onPlaced` 落位，
 * [OnDemandSharedLauncher] 可同帧触发导航，省去额外 `withFrameNanos` 等待；滑动或取消按压时自动释放。
 */
@Composable
fun Modifier.trackrPreActivateLineAnchor(
    key: TrackrSharedKey.LineBadge?,
    originRegistry: SharedOriginRegistry?,
): Modifier {
    if (key == null || originRegistry == null) return this
    val motion = TrackrTheme.motion
    if (motion.reducedMotion || !motion.sharedElementsEnabled || LocalSharedTransitionScope.current == null) {
        return this
    }
    return this.pointerInput(key, originRegistry) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            originRegistry.preActivateLineAnchor(key)
            val up = waitForUpOrCancellation(pass = PointerEventPass.Initial)
            if (up == null) {
                originRegistry.cancelPreActivatedAnchor(key)
            }
        }
    }
}

/**
 * 页内车辆列表 ↔ 单车跟随的按需共享元素状态：
 * - 列表静止时为 `null`，N 辆车均不挂载 `sharedBounds`；
 * - 仅在用户点击进入某辆车、以及从单车跟随返回列表的过渡期间激活该 1 辆车；
 * - 快速切车 A → B 时新键覆盖旧键，A 退场释放不会误清 B。
 */
@Stable
class BusSharedOriginState {
    private var activeBusKey by mutableStateOf<TrackrSharedKey.BusItem?>(null)

    fun activate(key: TrackrSharedKey.BusItem?) {
        activeBusKey = key
    }

    fun isActive(key: TrackrSharedKey.BusItem): Boolean = activeBusKey == key

    fun release(key: TrackrSharedKey.BusItem?) {
        if (key != null && activeBusKey == key) activeBusKey = null
    }

    fun clear() {
        activeBusKey = null
    }
}

@Composable
fun rememberBusSharedOriginState(): BusSharedOriginState = remember { BusSharedOriginState() }

/**
 * 车辆列表源端专用的按需共享边界修饰符：
 * 按 [key] 隔离状态订阅，仅当前活跃的那 1 辆车挂载 `sharedBounds`，其余车辆保持零开销。
 */
@Composable
fun Modifier.trackrBusOriginSharedBounds(
    key: TrackrSharedKey.BusItem?,
    originState: BusSharedOriginState?,
    clipShape: Shape? = null,
): Modifier {
    if (key == null || originState == null) return this
    val isActive by remember(key, originState) {
        derivedStateOf { originState.isActive(key) }
    }
    if (!isActive) return this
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
