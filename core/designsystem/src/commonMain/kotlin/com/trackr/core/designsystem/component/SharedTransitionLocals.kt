package com.trackr.core.designsystem.component

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.compositionLocalOf

/**
 * 根级共享元素布局作用域：由 `:composeApp` 在 `TrackrRoot` 通过 `SharedTransitionLayout` 下发。
 * 未包裹时为 null，调用方安全退化为普通转场，不影响预览与独立单测。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }

/**
 * 当前所在动画容器（`NavDisplay` 或 `TrackrPanelTransition`）的可见性作用域：
 * - 跨页目的地由 `:composeApp` 桥接 Navigation 3 的 `LocalNavAnimatedContentScope` 提供；
 * - 页内面板由 `TrackrPanelTransition` 内部的 `AnimatedContent` 覆盖提供。
 */
val LocalSharedAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }
