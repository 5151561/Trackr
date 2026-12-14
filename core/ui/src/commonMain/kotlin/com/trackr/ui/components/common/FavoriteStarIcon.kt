package com.trackr.ui.components.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.snap
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_star
import com.trackr.core.designsystem.resources.ic_star_filled
import com.trackr.core.designsystem.theme.TrackrTheme
import org.jetbrains.compose.resources.vectorResource

/**
 * 收藏星标微交互图标：
 * - 仅在用户主动切换收藏态时触发轻量弹簧缩放与颜色过渡，首次组合不播放动画；
 * - 弱动效或关闭微动效时退化为即时切换。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FavoriteStarIcon(
    isFavorite: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    activeTint: Color = MaterialTheme.colorScheme.primary,
    inactiveTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    size: Dp = 24.dp,
) {
    val motion = TrackrTheme.motion
    val animateMicro = motion.microMotionEnabled && !motion.reducedMotion
    val spatialSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()

    val scale = remember { Animatable(1f) }
    var previousFavorite by remember { mutableStateOf(isFavorite) }
    LaunchedEffect(isFavorite, animateMicro) {
        val changed = previousFavorite != isFavorite
        previousFavorite = isFavorite
        if (!changed || !animateMicro) {
            scale.snapTo(1f)
            return@LaunchedEffect
        }
        val peak = if (isFavorite) 1.24f else 0.88f
        scale.animateTo(peak, animationSpec = spatialSpec)
        scale.animateTo(1f, animationSpec = spatialSpec)
    }

    val tintState = animateColorAsState(
        targetValue = if (isFavorite) activeTint else inactiveTint,
        animationSpec = if (animateMicro) effectsSpec else snap(),
        label = "favorite_star_tint",
    )

    FavoriteStarGlyph(
        isFavorite = isFavorite,
        contentDescription = contentDescription,
        tintProvider = { tintState.value },
        modifier = modifier
            .size(size)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
    )
}

@Composable
private fun FavoriteStarGlyph(
    isFavorite: Boolean,
    contentDescription: String?,
    tintProvider: () -> Color,
    modifier: Modifier,
) {
    Icon(
        imageVector = vectorResource(if (isFavorite) Res.drawable.ic_star_filled else Res.drawable.ic_star),
        contentDescription = contentDescription,
        tint = tintProvider(),
        modifier = modifier,
    )
}
