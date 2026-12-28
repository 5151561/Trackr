package com.trackr.ui.screens.linedetail

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.BusStop

/** 首次测量直接定位，保留两个上游站。按列表下标滚动，站序可能不连续，行高也随字体变化。 */
@Composable
internal fun <T> rememberFollowStopsState(
    stops: List<T>,
    busOrder: Int,
    orderOf: (T) -> Int,
): LazyListState {
    val target = remember(stops, busOrder) {
        (stops.indexOfFirst { orderOf(it) == busOrder } - 2).coerceAtLeast(0)
    }
    val state = rememberLazyListState(initialFirstVisibleItemIndex = target)
    val animate = !TrackrTheme.motion.reducedMotion
    LaunchedEffect(target, animate) {
        if (state.isScrollInProgress || state.firstVisibleItemIndex == target) return@LaunchedEffect
        if (animate && target == state.firstVisibleItemIndex + 1) {
            state.animateScrollToItem(target)
        } else {
            state.scrollToItem(target)
        }
    }
    return state
}

@Composable
internal fun rememberFollowStopsState(stops: List<BusStop>, order: Int): LazyListState =
    rememberFollowStopsState(stops = stops, busOrder = order, orderOf = { it.order })
