package com.trackr.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.theme.TrackrTheme

/**
 * 通用卡片容器，完全由当前主题的 [com.trackr.core.designsystem.theme.specs.SurfaceSpec] 驱动。
 * 业务页面无需按皮肤判断圆角、边框或阴影。
 */
@Composable
fun TrackrSurfaceCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor: Color = contentColorFor(containerColor),
    contentPadding: PaddingValues = PaddingValues(TrackrTheme.dimens.cardPadding),
    content: @Composable ColumnScope.() -> Unit,
) {
    val surfaceSpec = TrackrTheme.specs.surface
    val shape = RoundedCornerShape(surfaceSpec.cardCornerRadius)
    val border = if (surfaceSpec.cardBorderWidth > 0.dp) {
        BorderStroke(surfaceSpec.cardBorderWidth, MaterialTheme.colorScheme.outlineVariant)
    } else null

    if (onClick != null) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier,
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            tonalElevation = surfaceSpec.tonalElevation,
            border = border,
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    } else {
        Surface(
            modifier = modifier,
            shape = shape,
            color = containerColor,
            contentColor = contentColor,
            tonalElevation = surfaceSpec.tonalElevation,
            border = border,
        ) {
            Column(modifier = Modifier.padding(contentPadding), content = content)
        }
    }
}
