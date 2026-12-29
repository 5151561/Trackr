package com.trackr.ui.screens.favoritesedit

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.trackr.core.designsystem.theme.TrackrTheme
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** 拖动中的一次手势：从 [fromIndex] 抓起，手指走到 [offsetPx] */
private data class DragSession(
    val id: String,
    val fromIndex: Int,
    val offsetPx: Float,
    val rowHeightPx: Float,
    val lastIndex: Int
) {
    /** 夹在列表范围内：拖到第一行 / 最后一行就不动了，别整行飞出卡片 */
    private val clampedOffsetPx: Float
        get() = offsetPx.coerceIn(-fromIndex * rowHeightPx, (lastIndex - fromIndex) * rowHeightPx)

    /** 现在松手会落在哪一行 */
    val targetIndex: Int
        get() = (fromIndex + (clampedOffsetPx / rowHeightPx).roundToInt()).coerceIn(0, lastIndex)

    /** 被拖那一行画在哪：跟手指走（夹过边界） */
    val visualOffsetPx: Float
        get() = clampedOffsetPx
}

/** 松手后的这一小段：视觉已经按新顺序站好，只剩被拖那行的零头要补间，等仓库回写后撤掉 */
private data class PendingReorder(
    /** 松手前的顺序：仓库还没回写时画出来的还是它 */
    val before: List<String>,
    /** 松手后的顺序：松手那一帧就按它画 */
    val order: List<String>,
    /** 被拖的那行，这时候只有它还有位移 */
    val id: String,
    /** 静态位置和手指位置还差多少 px（半行以内），补间到 0 */
    val residualPx: Float
)

/**
 * 一行在拖动中要往哪挪（px）。
 *
 * 被拖的那行跟手指走；夹在起止之间的行各让出一格，看着就是「实时插进去」。
 * 行高取第一行的高度（这一页的行都是单行 / 两行小字，高度一致）。
 */
internal fun dragShiftPx(
    index: Int,
    fromIndex: Int,
    toIndex: Int,
    dragging: Boolean,
    dragOffsetPx: Float,
    rowHeightPx: Float
): Float = when {
    dragging -> dragOffsetPx
    fromIndex < index && index <= toIndex -> -rowHeightPx
    toIndex <= index && index < fromIndex -> rowHeightPx
    else -> 0f
}

/**
 * 松手时手指离落点还差多少（px，半行以内）。
 *
 * 松手那一帧列表的静态顺序就换成新顺序了：让过位的行静态位置正好落在落点上（位移直接归零），
 * 只有被拖那行还差「手指停在两个格子中间」的那点零头，从它补间回 0 就是一次干净的落位。
 * 别让其它行再补间一次 —— 它们的位移目标从 ±一行变成 0 的这 130ms，看着就是「松手后又插了一次」。
 */
internal fun dropResidualPx(offsetPx: Float, fromIndex: Int, toIndex: Int, rowHeightPx: Float): Float =
    offsetPx - (toIndex - fromIndex) * rowHeightPx

/** 让位 / 落位的动画时长：短一点才跟得上手指 */
private const val REORDER_ANIM_MS = 130

/** 落位动画走完再撤 pending 的余量，免得抬起的样子在落位途中掉下去 */
private const val SETTLE_HOLD_MS = REORDER_ANIM_MS + 32

/** 离边缘多近开始自动翻页，以及最慢 / 最快每帧滚多少（以 dp 给，按屏幕密度换算） */
private val AUTO_SCROLL_EDGE = 72.dp
private val AUTO_SCROLL_MAX_STEP = 15.dp

/**
 * 手指离视口上下边缘有多近 → 这一帧该滚多少（px，正 = 往下翻）。
 * 越靠边越快，中间是 0；[viewportBottom] 不合法时（还没布局）不动。
 */
internal fun edgeScrollStepPx(
    pointerY: Float,
    viewportTop: Float,
    viewportBottom: Float,
    edgePx: Float,
    maxStepPx: Float
): Float {
    if (viewportBottom <= viewportTop || edgePx <= 0f) return 0f
    val topZoneEnd = viewportTop + edgePx
    val bottomZoneStart = viewportBottom - edgePx
    return when {
        pointerY < topZoneEnd ->
            -maxStepPx * ((topZoneEnd - pointerY) / edgePx).coerceIn(0f, 1f)
        pointerY > bottomZoneStart ->
            maxStepPx * ((pointerY - bottomZoneStart) / edgePx).coerceIn(0f, 1f)
        else -> 0f
    }
}

/**
 * 拖动时的边缘自动翻页：按速度逐帧 [LazyListState.scrollBy]，再把**实际滚了多少**回调出去。
 *
 * 回调很重要：列表往上滚了 5px，被拖的那行在内容里也要往下挪 5px，不然就从手指底下溜走了。
 *
 * [stepPx] 为 0 时外面不会起这个循环（空闲时一帧都不占）：拖到列表头尾滚不动了也会自己停下。
 */
@Stable
internal class EdgeAutoScroller(private val listState: LazyListState) {

    /** 每帧滚多少 px（正 = 往下翻），拖动时按手指离边缘的远近算出来 */
    var stepPx by mutableStateOf(0f)
        private set

    /** 实际滚了多远（px），拖动那边拿去补 offset */
    var onScrolled: ((Float) -> Unit)? = null

    fun drive(step: Float) {
        if (stepPx != step) stepPx = step
    }

    fun stop() {
        if (stepPx != 0f) stepPx = 0f
    }

    suspend fun run() {
        var lastFrameNanos = 0L
        while (stepPx != 0f) {
            val now = withFrameNanos { it }
            val step = stepPx
            if (step == 0f) break
            // 按真实帧间隔折算，掉帧时不会滚得忽快忽慢
            val dtMs = if (lastFrameNanos == 0L) 16f else ((now - lastFrameNanos) / 1_000_000f).coerceIn(1f, 32f)
            lastFrameNanos = now
            val consumed = listState.scrollBy(step * dtMs / 16f)
            // 已经到顶 / 到底：别再空转
            if (consumed == 0f) {
                stop()
                break
            }
            onScrolled?.invoke(consumed)
        }
    }
}

@Composable
internal fun rememberEdgeAutoScroller(listState: LazyListState): EdgeAutoScroller {
    val scroller = remember(listState) { EdgeAutoScroller(listState) }
    // 只有真的要滚的时候才起循环：平时（包括空闲的编辑页）不占帧
    val running = scroller.stepPx != 0f
    LaunchedEffect(scroller, running) {
        if (running) scroller.run()
    }
    return scroller
}

/** 非可观察可变引用：仅在事件回调中读写的布局坐标容器，避免触发无效重组 */
internal class MutableRef<T>(var value: T)

/**
 * 一列可拖动排序的行（支持实时让位）。
 *
 * 拖动时只有被拖的那行跟手指走，其余行立刻挪开一格（带 130ms 动画），松手才把新顺序交出去。
 *
 * 松手那一帧**就按新顺序画**（[order] 取 `pending.order`）：让过位的行静态位置正好落在落点上，
 * 位移直接归零；只有被拖那行还差「手指停在两格之间」的零头（[dropResidualPx]），补间回 0。
 * 等仓库把 `ids` 换成这个顺序、落位也走完了，再撤掉 pending —— 两边的顺序已经一样，画面一丝不动。
 *
 * 注意位移和动画状态必须按行（[key] + `remember`）走：以前挂在「第几行」上，顺序一变，
 * 残留的位移就套到了别人头上，松手后看着又插了一次。
 */
@Composable
internal fun ReorderableColumn(
    ids: List<String>,
    onReorder: (List<String>) -> Unit,
    autoScroll: EdgeAutoScroller,
    viewportProvider: () -> Rect,
    row: @Composable (id: String, handle: Modifier, lifted: Boolean) -> Unit
) {
    val density = LocalDensity.current
    var rowHeightPx by remember { mutableFloatStateOf(with(density) { 56.dp.toPx() }) }
    var drag by remember { mutableStateOf<DragSession?>(null) }
    var pending by remember { mutableStateOf<PendingReorder?>(null) }
    val edgePx = with(density) { AUTO_SCROLL_EDGE.toPx() }
    val maxStepPx = with(density) { AUTO_SCROLL_MAX_STEP.toPx() }
    val dragElevation = with(density) { 6.dp.toPx() }

    // 画出来的顺序：松手那一帧就换成新顺序，各行静态位置立刻到位
    val order = pending?.order ?: ids

    // 仓库回写了（或者数据被别处改过）：等落位动画走完再撤 pending，抬起的样子不会中途掉下去
    LaunchedEffect(ids, pending) {
        val reorder = pending ?: return@LaunchedEffect
        when (ids) {
            reorder.order -> {
                delay(SETTLE_HOLD_MS.toLong())
                if (pending === reorder) pending = null
            }
            // 还没回写：先按落位画着，别闪回旧顺序
            reorder.before -> Unit
            // 数据被别处改过（比如同时删了一条）：这次落位作废，回到数据里的顺序
            else -> pending = null
        }
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        order.forEachIndexed { index, itemId ->
            // 拆成独立 Composable 隔离重组作用域：拖动时只有正在拖的那 1 行和正在让位的 1 行重组，
            // ReorderableColumn 与其余静止行在像素级拖动期间 0 重组。
            key(itemId) {
                ReorderableItemBox(
                    itemId = itemId,
                    index = index,
                    order = order,
                    dragProvider = { drag },
                    pendingProvider = { pending },
                    rowHeightPxProvider = { rowHeightPx },
                    onMeasureFirstRowHeight = { h -> rowHeightPx = h },
                    dragElevation = dragElevation,
                    edgePx = edgePx,
                    maxStepPx = maxStepPx,
                    autoScroll = autoScroll,
                    viewportProvider = viewportProvider,
                    onDragStart = { startIndex, startOrder ->
                        pending = null
                        drag = DragSession(
                            id = itemId,
                            fromIndex = startIndex,
                            offsetPx = 0f,
                            rowHeightPx = rowHeightPx,
                            lastIndex = startOrder.lastIndex
                        )
                        autoScroll.stop()
                        autoScroll.onScrolled = { consumed ->
                            drag = drag?.let { it.copy(offsetPx = it.offsetPx + consumed) }
                        }
                    },
                    onDragDelta = { dy ->
                        drag = drag?.let { it.copy(offsetPx = it.offsetPx + dy) }
                    },
                    onDragEnd = { currentOrder ->
                        autoScroll.stop()
                        autoScroll.onScrolled = null
                        val ended = drag
                        drag = null
                        if (ended == null) return@ReorderableItemBox
                        val to = ended.targetIndex
                        val next = currentOrder.toMutableList()
                            .apply { add(to, removeAt(ended.fromIndex)) }
                        pending = PendingReorder(
                            before = currentOrder,
                            order = next,
                            id = ended.id,
                            residualPx = dropResidualPx(
                                offsetPx = ended.visualOffsetPx,
                                fromIndex = ended.fromIndex,
                                toIndex = to,
                                rowHeightPx = ended.rowHeightPx
                            )
                        )
                        if (to != ended.fromIndex) onReorder(next)
                    },
                    onDragCancel = {
                        autoScroll.stop()
                        autoScroll.onScrolled = null
                        drag = null
                    },
                    row = row
                )
            }
        }
    }
}

@Composable
private fun ReorderableItemBox(
    itemId: String,
    index: Int,
    order: List<String>,
    dragProvider: () -> DragSession?,
    pendingProvider: () -> PendingReorder?,
    rowHeightPxProvider: () -> Float,
    onMeasureFirstRowHeight: (Float) -> Unit,
    dragElevation: Float,
    edgePx: Float,
    maxStepPx: Float,
    autoScroll: EdgeAutoScroller,
    viewportProvider: () -> Rect,
    onDragStart: (index: Int, order: List<String>) -> Unit,
    onDragDelta: (Float) -> Unit,
    onDragEnd: (order: List<String>) -> Unit,
    onDragCancel: () -> Unit,
    row: @Composable (id: String, handle: Modifier, lifted: Boolean) -> Unit
) {
    // 每行独立的把手坐标容器，非可观察，避免布局回调触发重组
    val handleCoordsRef = remember { MutableRef<LayoutCoordinates?>(null) }
    val dragging by remember(itemId) { derivedStateOf { dragProvider()?.id == itemId } }
    val settling by remember(itemId) {
        derivedStateOf { if (dragProvider() == null) pendingProvider()?.takeIf { it.id == itemId } else null }
    }
    val lettingWay by remember(itemId, index) {
        derivedStateOf {
            val session = dragProvider()
            if (session != null && session.id != itemId) {
                dragShiftPx(
                    index = index,
                    fromIndex = session.fromIndex,
                    toIndex = session.targetIndex,
                    dragging = false,
                    dragOffsetPx = 0f,
                    rowHeightPx = rowHeightPxProvider()
                )
            } else {
                0f
            }
        }
    }
    // 让位走 130ms 缓动，才看得出「插进去了」；松手后这套位移就作废，不看它
    val lettingWayShift = remember { Animatable(0f) }
    LaunchedEffect(lettingWay) {
        lettingWayShift.animateTo(lettingWay, tween(REORDER_ANIM_MS))
    }

    // 落位进度 0 -> 1：0 是松手那一帧（位移 = 零头），1 是站好（位移 0）。
    val settleProgress = remember { Animatable(0f) }
    LaunchedEffect(settling) {
        settleProgress.snapTo(0f)
        if (settling != null) settleProgress.animateTo(1f, tween(REORDER_ANIM_MS))
    }

    val isActiveDrag by remember { derivedStateOf { dragProvider() != null } }
    val shift = when {
        settling != null -> settling!!.residualPx * (1f - settleProgress.value)
        !isActiveDrag -> 0f
        dragging -> dragProvider()?.visualOffsetPx ?: 0f
        else -> lettingWayShift.value
    }
    val isBento = TrackrTheme.componentStyle == com.trackr.core.model.ComponentStyle.Bento
    val dragShape = if (isBento) androidx.compose.foundation.shape.RoundedCornerShape(24.dp) else androidx.compose.ui.graphics.RectangleShape
    val dragContainer = if (isBento) Color.Transparent else androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainerHigh
    val lifted = dragging || settling != null
    val currentIndex by rememberUpdatedState(index)
    val currentOrder by rememberUpdatedState(order)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onSizeChanged {
                if (index == 0 && it.height > 0) onMeasureFirstRowHeight(it.height.toFloat())
            }
            .zIndex(if (lifted) 1f else 0f)
            // graphicsLayer 要在 background 外面：拖动时底色和内容一起走
            .graphicsLayer {
                translationY = shift
                shadowElevation = if (lifted) dragElevation else 0f
                shape = dragShape
            }
            .background(
                if (lifted) dragContainer else Color.Transparent
            )
    ) {
        row(
            itemId,
            Modifier
                .onGloballyPositioned { handleCoordsRef.value = it }
                .pointerInput(itemId) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { onDragStart(currentIndex, currentOrder) },
                        onDrag = { change, dragAmount: Offset ->
                            change.consume()
                            onDragDelta(dragAmount.y)
                            // 靠近上下边缘就开着自动翻页，越靠边越快
                            val viewport = viewportProvider()
                            val y = handleCoordsRef.value?.localToWindow(change.position)?.y
                            autoScroll.drive(
                                if (y == null) {
                                    0f
                                } else {
                                    edgeScrollStepPx(
                                        pointerY = y,
                                        viewportTop = viewport.top,
                                        viewportBottom = viewport.bottom,
                                        edgePx = edgePx,
                                        maxStepPx = maxStepPx
                                    )
                                }
                            )
                        },
                        onDragEnd = { onDragEnd(currentOrder) },
                        onDragCancel = onDragCancel
                    )
                },
            lifted
        )
    }
}
