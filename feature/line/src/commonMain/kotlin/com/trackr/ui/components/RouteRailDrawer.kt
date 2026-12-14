package com.trackr.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.rail.drawHorizontalTrackSegment
import com.trackr.core.designsystem.rail.drawVerticalTrackSegment
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.busColors
import com.trackr.core.model.RouteRailStyle

/**
 * 实时公交走向条（竖排 / 横排 / 单车跟随）的绘制策略抽象。
 *
 * 按 [RouteRailStyle] 分发，将连续轨道与点阵轨道的 Canvas 绘制及站点节点样式完全收敛在 `:feature:line` 内。
 */
@Immutable
internal interface RouteRailDrawer {

    fun DrawScope.drawVerticalRowTrack(
        isFirst: Boolean,
        isLast: Boolean,
        topTrackColor: Color,
        bottomTrackColor: Color,
        centerXPx: Float,
        strokeWidthPx: Float,
    )

    fun DrawScope.drawVerticalSegment(
        x: Float,
        startY: Float,
        endY: Float,
        color: Color,
        strokeWidthPx: Float,
        hasArrow: Boolean,
        arrowPath: Path,
        arrowStroke: Stroke,
        arrowGap: Float,
        arrowArm: Float,
        arrowSpread: Float,
    )

    fun DrawScope.drawHorizontalSegment(
        startX: Float,
        endX: Float,
        y: Float,
        color: Color,
        strokeWidthPx: Float,
        hasArrow: Boolean,
        arrowPath: Path,
        arrowStroke: Stroke,
        arrowGap: Float,
        arrowArm: Float,
        arrowSpread: Float,
    )

    @Composable
    fun StationNode(
        isSelected: Boolean,
        isPassed: Boolean,
        isConditionStop: Boolean,
        onClick: () -> Unit,
    )
}

internal fun routeRailDrawerFor(style: RouteRailStyle): RouteRailDrawer = when (style) {
    RouteRailStyle.ContinuousLine -> ContinuousLineRailDrawer
    RouteRailStyle.DottedMatrix -> DottedMatrixRailDrawer
}

/** 默认连续实线轨道绘制器（Material 视觉基线）。 */
internal object ContinuousLineRailDrawer : RouteRailDrawer {

    override fun DrawScope.drawVerticalRowTrack(
        isFirst: Boolean,
        isLast: Boolean,
        topTrackColor: Color,
        bottomTrackColor: Color,
        centerXPx: Float,
        strokeWidthPx: Float,
    ) {
        val centerY = size.height / 2f
        val overlap = 1.5f
        if (!isFirst) {
            drawLine(
                color = topTrackColor,
                start = Offset(centerXPx, -overlap),
                end = Offset(centerXPx, centerY),
                strokeWidth = strokeWidthPx,
            )
        }
        if (!isLast) {
            drawLine(
                color = bottomTrackColor,
                start = Offset(centerXPx, centerY),
                end = Offset(centerXPx, size.height + overlap),
                strokeWidth = strokeWidthPx,
            )
        }
    }

    override fun DrawScope.drawVerticalSegment(
        x: Float,
        startY: Float,
        endY: Float,
        color: Color,
        strokeWidthPx: Float,
        hasArrow: Boolean,
        arrowPath: Path,
        arrowStroke: Stroke,
        arrowGap: Float,
        arrowArm: Float,
        arrowSpread: Float,
    ) {
        drawVerticalTrackSegment(
            x = x,
            startY = startY,
            endY = endY,
            color = color,
            strokeWidth = strokeWidthPx,
            hasArrow = hasArrow,
            arrowPath = arrowPath,
            arrowStroke = arrowStroke,
            arrowGap = arrowGap,
            arrowArm = arrowArm,
            arrowSpread = arrowSpread,
        )
    }

    override fun DrawScope.drawHorizontalSegment(
        startX: Float,
        endX: Float,
        y: Float,
        color: Color,
        strokeWidthPx: Float,
        hasArrow: Boolean,
        arrowPath: Path,
        arrowStroke: Stroke,
        arrowGap: Float,
        arrowArm: Float,
        arrowSpread: Float,
    ) {
        drawHorizontalTrackSegment(
            startX = startX,
            endX = endX,
            y = y,
            color = color,
            strokeWidth = strokeWidthPx,
            hasArrow = hasArrow,
            arrowPath = arrowPath,
            arrowStroke = arrowStroke,
            arrowGap = arrowGap,
            arrowArm = arrowArm,
            arrowSpread = arrowSpread,
        )
    }

    @Composable
    override fun StationNode(
        isSelected: Boolean,
        isPassed: Boolean,
        isConditionStop: Boolean,
        onClick: () -> Unit,
    ) {
        val busColors = MaterialTheme.busColors
        Box(
            modifier = Modifier
                .size(24.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (isSelected) {
                SelectedStationPulseHalo()
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                        .border(2.dp, Color.White, CircleShape),
                )
            } else if (isConditionStop) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape)
                        .border(2.dp, busColors.conditionStopBorder, CircleShape),
                )
            } else {
                val dotColor = if (isPassed) busColors.busPassedGray else busColors.routeTrackActive
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(dotColor, CircleShape)
                        .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                )
            }
        }
    }
}

/** 点阵轨道绘制器（Nothing 风格及其他点阵主题复用）。 */
internal object DottedMatrixRailDrawer : RouteRailDrawer {

    override fun DrawScope.drawVerticalRowTrack(
        isFirst: Boolean,
        isLast: Boolean,
        topTrackColor: Color,
        bottomTrackColor: Color,
        centerXPx: Float,
        strokeWidthPx: Float,
    ) {
        val centerY = size.height / 2f
        val dotRadius = strokeWidthPx * 0.52f
        val step = strokeWidthPx * 2.5f
        if (!isFirst) {
            drawVerticalDots(
                x = centerXPx,
                fromY = dotRadius,
                toY = centerY - step * 0.6f,
                color = topTrackColor,
                radius = dotRadius,
                step = step,
            )
        }
        if (!isLast) {
            drawVerticalDots(
                x = centerXPx,
                fromY = centerY + step * 0.6f,
                toY = size.height - dotRadius,
                color = bottomTrackColor,
                radius = dotRadius,
                step = step,
            )
        }
    }

    override fun DrawScope.drawVerticalSegment(
        x: Float,
        startY: Float,
        endY: Float,
        color: Color,
        strokeWidthPx: Float,
        hasArrow: Boolean,
        arrowPath: Path,
        arrowStroke: Stroke,
        arrowGap: Float,
        arrowArm: Float,
        arrowSpread: Float,
    ) {
        val dotRadius = strokeWidthPx * 0.52f
        val step = strokeWidthPx * 2.5f
        if (hasArrow) {
            val midY = (startY + endY) / 2f
            drawVerticalDots(x, startY + dotRadius, midY - arrowGap - dotRadius, color, dotRadius, step)
            arrowPath.rewind()
            arrowPath.moveTo(x - arrowSpread, midY - arrowArm)
            arrowPath.lineTo(x, midY + arrowArm)
            arrowPath.lineTo(x + arrowSpread, midY - arrowArm)
            drawPath(path = arrowPath, color = color, style = arrowStroke)
            drawVerticalDots(x, midY + arrowGap + dotRadius, endY - dotRadius, color, dotRadius, step)
        } else {
            drawVerticalDots(x, startY + dotRadius, endY - dotRadius, color, dotRadius, step)
        }
    }

    override fun DrawScope.drawHorizontalSegment(
        startX: Float,
        endX: Float,
        y: Float,
        color: Color,
        strokeWidthPx: Float,
        hasArrow: Boolean,
        arrowPath: Path,
        arrowStroke: Stroke,
        arrowGap: Float,
        arrowArm: Float,
        arrowSpread: Float,
    ) {
        val dotRadius = strokeWidthPx * 0.52f
        val step = strokeWidthPx * 2.5f
        val nodeClearance = strokeWidthPx * 3.0f
        val innerStart = startX + nodeClearance
        val innerEnd = endX - nodeClearance
        if (innerEnd <= innerStart) return
        if (hasArrow) {
            val midX = (innerStart + innerEnd) / 2f
            drawHorizontalDots(innerStart, midX - arrowGap - dotRadius, y, color, dotRadius, step)
            arrowPath.rewind()
            arrowPath.moveTo(midX - arrowArm, y - arrowSpread)
            arrowPath.lineTo(midX + arrowArm, y)
            arrowPath.lineTo(midX - arrowArm, y + arrowSpread)
            drawPath(path = arrowPath, color = color, style = arrowStroke)
            drawHorizontalDots(midX + arrowGap + dotRadius, innerEnd, y, color, dotRadius, step)
        } else {
            drawHorizontalDots(innerStart, innerEnd, y, color, dotRadius, step)
        }
    }

    @Composable
    override fun StationNode(
        isSelected: Boolean,
        isPassed: Boolean,
        isConditionStop: Boolean,
        onClick: () -> Unit,
    ) {
        val busColors = MaterialTheme.busColors
        Box(
            modifier = Modifier
                .size(24.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                isSelected -> {
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .background(MaterialTheme.colorScheme.surface, CircleShape)
                            .border(1.5.dp, MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(MaterialTheme.colorScheme.secondary, CircleShape),
                        )
                    }
                }
                isConditionStop -> {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .background(MaterialTheme.colorScheme.surface, CircleShape)
                            .border(1.5.dp, busColors.conditionStopBorder, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(3.dp)
                                .background(busColors.conditionStopBorder, CircleShape),
                        )
                    }
                }
                else -> {
                    val dotColor = if (isPassed) busColors.busPassedGray else busColors.routeTrackActive
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .background(dotColor, CircleShape)
                            .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                    )
                }
            }
        }
    }

    private fun DrawScope.drawVerticalDots(
        x: Float,
        fromY: Float,
        toY: Float,
        color: Color,
        radius: Float,
        step: Float,
    ) {
        if (toY < fromY) return
        var y = fromY
        while (y <= toY) {
            drawCircle(color = color, radius = radius, center = Offset(x, y))
            y += step
        }
    }

    private fun DrawScope.drawHorizontalDots(
        fromX: Float,
        toX: Float,
        y: Float,
        color: Color,
        radius: Float,
        step: Float,
    ) {
        if (toX < fromX) return
        var x = fromX
        while (x <= toX) {
            drawCircle(color = color, radius = radius, center = Offset(x, y))
            x += step
        }
    }
}

/**
 * 候车站高亮呼吸脉冲光晕子组件（仅在 isSelected == true 时实例化与运行动画，隔离动画开销）
 */
@Composable
private fun SelectedStationPulseHalo() {
    val motion = TrackrTheme.motion
    val pulseEnabled = motion.transit.pulseEnabled && !motion.reducedMotion
    val pulseScaleState = if (pulseEnabled) {
        val pulseTransition = rememberInfiniteTransition(label = "node_pulse")
        pulseTransition.animateFloat(
            initialValue = 1.0f,
            targetValue = 1.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "pulse_scale",
        )
    } else {
        null
    }

    Box(
        modifier = Modifier
            .size(22.dp)
            .graphicsLayer {
                val scale = pulseScaleState?.value ?: 1.12f
                scaleX = scale
                scaleY = scale
            }
            .background(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                shape = CircleShape,
            ),
    )
}
