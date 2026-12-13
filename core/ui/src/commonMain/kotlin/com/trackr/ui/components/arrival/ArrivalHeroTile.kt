package com.trackr.ui.components.arrival

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import com.trackr.core.designsystem.component.TrackrHeroTile
import com.trackr.core.designsystem.component.TrackrProximityDots
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.eta
import com.trackr.core.domain.arrival.ArrivalTone

/**
 * 带公交实时到站语义的 Hero 追踪卡片（放在 `:core:ui`，把领域到站状态映射到 `:core:designsystem` 的 [TrackrHeroTile]）。
 *
 * 反色磁贴（如 Nothing 风格）上自动保证文字对比度：紧急/即将到站使用主题强调红，其余使用高对比反色文字。
 */
@Composable
fun ArrivalHeroTile(
    title: String,
    arrival: ArrivalUi,
    detail: String,
    onOpen: () -> Unit,
    actionLabel: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    actionModifier: Modifier = Modifier,
    proximityDots: Int? = null,
) {
    val isInvertedHero = TrackrTheme.specs.surface.useInvertedHeroSurface
    TrackrHeroTile(
        onClick = onOpen,
        modifier = modifier,
        header = {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        action = {
            TextButton(onClick = onAction, modifier = actionModifier) {
                Text(
                    text = actionLabel,
                    color = if (isInvertedHero) TrackrTheme.colors.inverseAccent else MaterialTheme.colorScheme.error,
                )
            }
        },
        metric = {
            val metricColor: Color = if (isInvertedHero) {
                when (arrival.tone) {
                    ArrivalTone.Go -> TrackrTheme.colors.inverseAccent
                    ArrivalTone.Normal -> LocalContentColor.current
                    ArrivalTone.Warn -> TrackrTheme.colors.inverseWarn
                    ArrivalTone.Mute -> LocalContentColor.current.copy(alpha = 0.65f)
                }
            } else {
                arrivalToneColor(arrival.tone)
            }
            Text(
                text = arrival.big,
                style = MaterialTheme.typography.eta,
                color = metricColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        supporting = if (detail.isNotBlank()) {
            {
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else null,
        progress = if (isInvertedHero && proximityDots != null) {
            {
                TrackrProximityDots(
                    filledCount = proximityDots,
                    accentColor = TrackrTheme.colors.inverseAccent,
                    highlightLastActive = arrival.tone == ArrivalTone.Go,
                )
            }
        } else null,
    )
}
