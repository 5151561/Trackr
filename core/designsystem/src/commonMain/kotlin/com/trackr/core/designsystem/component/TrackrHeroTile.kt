package com.trackr.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.specs.HeroStyle

/**
 * 纯视觉 5 槽位主信息磁贴 / 追踪卡片。
 *
 * 根据 [TrackrTheme.layout].heroStyle 在设计系统内部选择呈现形态，业务层零皮肤判断：
 * - [HeroStyle.Standard]：标准 M3 `primaryContainer` 卡片；
 * - [HeroStyle.Matrix]：Nothing 风格高对比反色纯黑/纯白磁贴（大圆角 + 顶部元信息 + 居中大数字 + 底部点阵进度）。
 */
@Composable
fun TrackrHeroTile(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    header: @Composable () -> Unit,
    action: (@Composable () -> Unit)? = null,
    metric: @Composable () -> Unit,
    supporting: (@Composable () -> Unit)? = null,
    progress: (@Composable () -> Unit)? = null,
) {
    when (TrackrTheme.layout.heroStyle) {
        HeroStyle.Standard -> StandardHeroTile(
            onClick = onClick,
            modifier = modifier,
            header = header,
            action = action,
            metric = metric,
            supporting = supporting,
            progress = progress,
        )
        HeroStyle.Matrix -> MatrixHeroTile(
            onClick = onClick,
            modifier = modifier,
            header = header,
            action = action,
            metric = metric,
            supporting = supporting,
            progress = progress,
        )
    }
}

@Composable
private fun StandardHeroTile(
    onClick: () -> Unit,
    modifier: Modifier,
    header: @Composable () -> Unit,
    action: (@Composable () -> Unit)?,
    metric: @Composable () -> Unit,
    supporting: (@Composable () -> Unit)?,
    progress: (@Composable () -> Unit)?,
) {
    val dimens = TrackrTheme.dimens
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(
                start = dimens.cardPadding,
                end = dimens.spaceXs,
                top = dimens.spaceM,
                bottom = dimens.spaceM,
            ),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { header() }
                action?.invoke()
            }
            Column(modifier = Modifier.padding(end = dimens.spaceM)) {
                metric()
                supporting?.invoke()
                if (progress != null) {
                    Spacer(Modifier.height(dimens.spaceS))
                    progress()
                }
            }
        }
    }
}

@Composable
private fun MatrixHeroTile(
    onClick: () -> Unit,
    modifier: Modifier,
    header: @Composable () -> Unit,
    action: (@Composable () -> Unit)?,
    metric: @Composable () -> Unit,
    supporting: (@Composable () -> Unit)?,
    progress: (@Composable () -> Unit)?,
) {
    val dimens = TrackrTheme.dimens
    val surfaceSpec = TrackrTheme.specs.surface
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(surfaceSpec.cardCornerRadius),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = dimens.cardPadding + 2.dp,
                vertical = dimens.cardPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(dimens.spaceS),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) { header() }
                action?.invoke()
            }
            metric()
            if (supporting != null || progress != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box(Modifier.weight(1f)) { supporting?.invoke() }
                    progress?.invoke()
                }
            }
        }
    }
}
