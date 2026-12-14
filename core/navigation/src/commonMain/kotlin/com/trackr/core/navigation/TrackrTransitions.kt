package com.trackr.core.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Immutable
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.scene.Scene
import kotlin.math.roundToInt

/** 导航转场风格（由 `:composeApp` 从主题动效规格桥接，保持 `:core:navigation` 不依赖 `:core:designsystem`）。 */
enum class NavTransitionStyle {
    SharedAxis,
    SnappySlide,
    FadeOnly,
    Instant,
}

/** 导航转场具体参数。 */
@Immutable
data class NavTransitionConfig(
    val style: NavTransitionStyle = NavTransitionStyle.SharedAxis,
    val tabFadeThroughMillis: Int = 220,
    val tabEnterScale: Float = 0.96f,
    val pushDurationMillis: Int = 280,
    val pushEnterFraction: Float = 0.28f,
    val pushParallaxFraction: Float = 0.14f,
)

/** 纯函数判别出的最终转场类别。 */
enum class NavTransitionKind {
    Forward,
    Backward,
    FadeThrough,
    Instant,
}

/** `NavDisplay` 所需的三组转场回调集合。 */
data class TrackrTransitionSpecs(
    val push: AnimatedContentTransitionScope<Scene<NavKey>>.() -> ContentTransform,
    val pop: AnimatedContentTransitionScope<Scene<NavKey>>.() -> ContentTransform,
    val predictivePop: AnimatedContentTransitionScope<Scene<NavKey>>.(Int) -> ContentTransform,
)

/**
 * 导航转场关系纯函数判别器：综合「动作来源 + 回调方向 + 转场风格」决定实际动效，
 * 不依赖 `Scene.key` 内部字符串格式。
 */
fun classifyNavTransition(
    action: NavigationAction,
    isPopCallback: Boolean,
    style: NavTransitionStyle,
): NavTransitionKind {
    if (style == NavTransitionStyle.Instant) return NavTransitionKind.Instant
    return when (action) {
        NavigationAction.DeepLinkCold,
        NavigationAction.TabsChanged,
        NavigationAction.None,
        -> NavTransitionKind.Instant

        NavigationAction.SelectTab,
        NavigationAction.ShowInTab,
        -> NavTransitionKind.FadeThrough

        NavigationAction.Back,
        NavigationAction.ReselectTab,
        -> NavTransitionKind.Backward

        NavigationAction.Open,
        NavigationAction.DeepLinkWarm,
        -> if (isPopCallback) NavTransitionKind.Backward else NavTransitionKind.Forward
    }
}

/**
 * 页面转场工厂：按导航动作来源与主题参数输出分级转场。
 */
object TrackrTransitions {
    private val defaultSpecs = specs(
        config = NavTransitionConfig(),
        actionProvider = { NavigationAction.Open },
    )

    val push: AnimatedContentTransitionScope<Scene<NavKey>>.() -> ContentTransform = defaultSpecs.push
    val pop: AnimatedContentTransitionScope<Scene<NavKey>>.() -> ContentTransform = {
        transformFor(NavTransitionKind.Backward, NavTransitionConfig())
    }
    val predictivePop: AnimatedContentTransitionScope<Scene<NavKey>>.(Int) -> ContentTransform = { _ ->
        transformFor(NavTransitionKind.Backward, NavTransitionConfig())
    }

    fun specs(
        config: NavTransitionConfig,
        actionProvider: () -> NavigationAction,
    ): TrackrTransitionSpecs = TrackrTransitionSpecs(
        push = {
            val kind = classifyNavTransition(
                action = actionProvider(),
                isPopCallback = false,
                style = config.style,
            )
            transformFor(kind, config)
        },
        pop = {
            val kind = classifyNavTransition(
                action = actionProvider(),
                isPopCallback = true,
                style = config.style,
            )
            transformFor(kind, config)
        },
        predictivePop = { _ ->
            val kind = if (config.style == NavTransitionStyle.Instant) {
                NavTransitionKind.Instant
            } else {
                NavTransitionKind.Backward
            }
            transformFor(kind, config)
        },
    )

    private fun transformFor(
        kind: NavTransitionKind,
        config: NavTransitionConfig,
    ): ContentTransform = when (kind) {
        NavTransitionKind.Instant -> EnterTransition.None togetherWith ExitTransition.None
        NavTransitionKind.FadeThrough -> fadeThrough(config)
        NavTransitionKind.Forward -> forward(config)
        NavTransitionKind.Backward -> backward(config)
    }

    private fun fadeThrough(config: NavTransitionConfig): ContentTransform {
        val total = config.tabFadeThroughMillis.coerceAtLeast(0)
        if (total == 0) return EnterTransition.None togetherWith ExitTransition.None
        val outMillis = (total * 0.35f).roundToInt().coerceAtLeast(1)
        val inMillis = (total - outMillis).coerceAtLeast(1)
        val enter = fadeIn(animationSpec = tween(durationMillis = inMillis, delayMillis = outMillis)) +
            if (config.tabEnterScale < 1f) {
                scaleIn(
                    initialScale = config.tabEnterScale,
                    animationSpec = tween(durationMillis = inMillis, delayMillis = outMillis),
                )
            } else {
                EnterTransition.None
            }
        val exit = fadeOut(animationSpec = tween(durationMillis = outMillis))
        return enter togetherWith exit
    }

    private fun forward(config: NavTransitionConfig): ContentTransform {
        val duration = config.pushDurationMillis.coerceAtLeast(0)
        if (duration == 0) return EnterTransition.None togetherWith ExitTransition.None
        if (config.style == NavTransitionStyle.FadeOnly) {
            return fadeIn(tween(duration)) togetherWith fadeOut(tween((duration * 0.7f).roundToInt().coerceAtLeast(1)))
        }
        val enterFraction = config.pushEnterFraction.coerceIn(0f, 1f)
        val parallax = config.pushParallaxFraction.coerceIn(0f, 1f)
        return (slideInHorizontally(
            initialOffsetX = { (it * enterFraction).roundToInt() },
            animationSpec = tween(duration),
        ) + fadeIn(animationSpec = tween(duration))) togetherWith
            (slideOutHorizontally(
                targetOffsetX = { -(it * parallax).roundToInt() },
                animationSpec = tween(duration),
            ) + fadeOut(animationSpec = tween(duration)))
    }

    private fun backward(config: NavTransitionConfig): ContentTransform {
        val duration = config.pushDurationMillis.coerceAtLeast(0)
        if (duration == 0) return EnterTransition.None togetherWith ExitTransition.None
        if (config.style == NavTransitionStyle.FadeOnly) {
            return fadeIn(tween(duration)) togetherWith fadeOut(tween((duration * 0.7f).roundToInt().coerceAtLeast(1)))
        }
        val exitFraction = config.pushEnterFraction.coerceIn(0f, 1f)
        val parallax = config.pushParallaxFraction.coerceIn(0f, 1f)
        return (slideInHorizontally(
            initialOffsetX = { -(it * parallax).roundToInt() },
            animationSpec = tween(duration),
        ) + fadeIn(animationSpec = tween(duration))) togetherWith
            (slideOutHorizontally(
                targetOffsetX = { (it * exitFraction).roundToInt() },
                animationSpec = tween(duration),
            ) + fadeOut(animationSpec = tween(duration)))
    }
}
