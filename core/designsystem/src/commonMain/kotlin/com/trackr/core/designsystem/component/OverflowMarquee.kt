package com.trackr.core.designsystem.component

import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** 单行文字溢出时缓慢滚动，短文本保持静止。 */
fun Modifier.overflowMarquee(): Modifier = basicMarquee(
    initialDelayMillis = 900,
    repeatDelayMillis = 1400,
    velocity = 36.dp,
    // 滚回开头时隔一小段，别让尾巴和开头挤在一起像两段文字
    spacing = MarqueeSpacing(24.dp)
)
