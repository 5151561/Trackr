package com.trackr.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 5 颗圆点进度/接近度指示器（纯视觉组件，不耦合业务模型）。
 *
 * @param filledCount 亮起圆点数量（0..[totalDots]），通常表示接近程度。
 * @param highlightLastActive 当全部亮起或接近阈值时是否用主题强调色点亮最新一颗。
 */
@Composable
fun TrackrProximityDots(
    filledCount: Int,
    modifier: Modifier = Modifier,
    totalDots: Int = 5,
    dotSize: Dp = 7.dp,
    activeColor: Color = LocalContentColor.current,
    accentColor: Color = MaterialTheme.colorScheme.secondary,
    inactiveColor: Color = LocalContentColor.current.copy(alpha = 0.24f),
    highlightLastActive: Boolean = filledCount >= totalDots,
) {
    val clamped = filledCount.coerceIn(0, totalDots)
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until totalDots) {
            val isActive = i < clamped
            val color = when {
                isActive && highlightLastActive && i == clamped - 1 -> accentColor
                isActive -> activeColor
                else -> inactiveColor
            }
            Box(
                modifier = Modifier
                    .size(dotSize)
                    .clip(CircleShape)
                    .background(color),
            )
        }
    }
}
