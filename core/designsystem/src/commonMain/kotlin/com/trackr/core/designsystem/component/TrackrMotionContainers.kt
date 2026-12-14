package com.trackr.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.trackr.core.designsystem.theme.TrackrTheme
import kotlin.math.roundToInt

/**
 * 通用可折叠区块容器，统一消费 `TrackrTheme.motion.panel` 与系统弱动效策略。
 *
 * 系统开启弱动效或当前主题禁用尺寸动画时，直接按条件渲染内容，零额外过渡开销。
 */
@Composable
fun TrackrExpandableSection(
    expanded: Boolean,
    modifier: Modifier = Modifier,
    label: String = "trackr_expandable_section",
    content: @Composable () -> Unit,
) {
    val motion = TrackrTheme.motion
    val panel = motion.panel
    if (motion.reducedMotion || !panel.animateSize || panel.durationMillis <= 0) {
        if (expanded) {
            Box(modifier = modifier) { content() }
        }
        return
    }
    val enterDuration = panel.durationMillis
    val exitDuration = (enterDuration * 0.7f).roundToInt().coerceAtLeast(1)
    AnimatedVisibility(
        visible = expanded,
        modifier = modifier,
        enter = expandVertically(animationSpec = panel.sizeSpring()) + fadeIn(tween(enterDuration)),
        exit = shrinkVertically(animationSpec = panel.sizeSpring()) + fadeOut(tween(exitDuration)),
        label = label,
    ) {
        content()
    }
}

/**
 * 通用方向性面板切换容器：按 [depthOf] 判定前进/返回/同层关系，统一消费 `TrackrTheme.motion.panel`。
 *
 * 设计系统仅提供过渡机制，不耦合任何具体业务状态枚举；调用方应只传入最小稳定动画身份作为 [targetState]，
 * 避免实时轮询数据变化反复触发面板过渡。
 */
@Composable
fun <T> TrackrPanelTransition(
    targetState: T,
    depthOf: (T) -> Int,
    modifier: Modifier = Modifier,
    contentAlignment: Alignment = Alignment.TopCenter,
    animateSize: Boolean = true,
    provideSharedAnimatedScope: Boolean = true,
    label: String = "trackr_panel_transition",
    content: @Composable (T) -> Unit,
) {
    val motion = TrackrTheme.motion
    val panel = motion.panel
    if (motion.reducedMotion || panel.durationMillis <= 0) {
        Box(modifier = modifier, contentAlignment = contentAlignment) {
            if (provideSharedAnimatedScope) {
                CompositionLocalProvider(LocalSharedAnimatedVisibilityScope provides null) {
                    content(targetState)
                }
            } else {
                content(targetState)
            }
        }
        return
    }
    val duration = panel.durationMillis
    val exitDuration = (duration * 0.7f).roundToInt().coerceAtLeast(1)
    val enterDelay = (duration * 0.18f).roundToInt().coerceAtMost(50)
    AnimatedContent(
        targetState = targetState,
        transitionSpec = {
            val initialDepth = depthOf(initialState)
            val targetDepth = depthOf(targetState)
            val slideFraction = if (initialDepth == targetDepth) 0f else panel.slideFraction.coerceIn(0f, 0.5f)
            val forward = targetDepth >= initialDepth
            val enter = fadeIn(tween(durationMillis = duration, delayMillis = enterDelay)) +
                if (slideFraction > 0f) {
                    slideInHorizontally(
                        initialOffsetX = { width ->
                            val delta = (width * slideFraction).roundToInt()
                            if (forward) delta else -delta
                        },
                        animationSpec = tween(durationMillis = duration),
                    )
                } else {
                    androidx.compose.animation.EnterTransition.None
                }
            val exit = fadeOut(tween(durationMillis = exitDuration)) +
                if (slideFraction > 0f) {
                    slideOutHorizontally(
                        targetOffsetX = { width ->
                            val delta = (width * slideFraction).roundToInt()
                            if (forward) -delta else delta
                        },
                        animationSpec = tween(durationMillis = exitDuration),
                    )
                } else {
                    androidx.compose.animation.ExitTransition.None
                }
            val transform = enter togetherWith exit
            if (animateSize && panel.animateSize) {
                transform using SizeTransform(
                    clip = false,
                    sizeAnimationSpec = { _, _ -> panel.sizeSpring() },
                )
            } else {
                transform using null
            }
        },
        contentAlignment = contentAlignment,
        label = label,
        modifier = modifier,
    ) { state ->
        if (provideSharedAnimatedScope) {
            CompositionLocalProvider(LocalSharedAnimatedVisibilityScope provides this) {
                content(state)
            }
        } else {
            content(state)
        }
    }
}
