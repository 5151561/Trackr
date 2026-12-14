package com.trackr.core.designsystem.theme

import androidx.compose.runtime.Composable

/** 读取系统级「移除动画 / 减弱动态效果」无障碍设置。 */
@Composable
expect fun rememberSystemReducedMotion(): Boolean
