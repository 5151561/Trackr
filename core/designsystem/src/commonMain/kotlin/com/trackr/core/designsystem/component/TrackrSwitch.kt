package com.trackr.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.theme.TrackrTheme

/**
 * 通用开关组件，由 [com.trackr.core.designsystem.theme.specs.ControlSpec] 驱动。
 *
 * - Material / 长辈版：直接使用原生 M3 [Switch]；
 * - Nothing 等自定义风格：渲染胶囊轨 + 白球 + 标志红芯，并完整保留
 *   [minimumInteractiveComponentSize]（标准 48dp / 长辈 64dp）与 [Role.Switch] 无障碍语义。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TrackrSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val controls = TrackrTheme.specs.controls
    val minTouch = TrackrTheme.dimens.minTouchTarget
    if (controls.useNativeMaterialSwitch) {
        if (minTouch > 48.dp && onCheckedChange != null) {
            Box(
                modifier = modifier
                    .sizeIn(minWidth = minTouch, minHeight = minTouch)
                    .toggleable(
                        value = checked,
                        enabled = enabled,
                        role = Role.Switch,
                        onValueChange = onCheckedChange,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Switch(
                    checked = checked,
                    onCheckedChange = null,
                    enabled = enabled,
                )
            }
        } else {
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = modifier,
                enabled = enabled,
            )
        }
        return
    }

    val trackWidth = controls.switchTrackWidth
    val trackHeight = controls.switchTrackHeight
    val thumbSize = trackHeight - 8.dp
    val maxOffset = trackWidth - thumbSize - 8.dp
    val reducedMotion = TrackrTheme.motion.reducedMotion
    val thumbOffsetState = animateDpAsState(
        targetValue = if (checked) maxOffset else 0.dp,
        animationSpec = if (reducedMotion) snap() else MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "trackrSwitchThumbOffset",
    )
    val trackColorState = animateColorAsState(
        targetValue = if (checked) {
            MaterialTheme.colorScheme.inverseSurface
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = if (reducedMotion) snap() else MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "trackrSwitchTrackColor",
    )
    val thumbColor = if (checked) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.surface
    val accentDotColor = MaterialTheme.colorScheme.secondary

    val interactionSource = remember { MutableInteractionSource() }
    val toggleModifier = if (onCheckedChange != null) {
        Modifier.toggleable(
            value = checked,
            interactionSource = interactionSource,
            indication = ripple(bounded = false, radius = 24.dp),
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onCheckedChange,
        )
    } else {
        Modifier
    }

    Box(
        modifier = modifier
            .sizeIn(minWidth = minTouch, minHeight = minTouch)
            .minimumInteractiveComponentSize()
            .then(toggleModifier)
            .alpha(if (enabled) 1f else 0.38f),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(width = trackWidth, height = trackHeight)
                .clip(CircleShape)
                .drawBehind { drawRect(trackColorState.value) }
                .border(
                    width = 1.dp,
                    color = if (checked) Color.Transparent else MaterialTheme.colorScheme.outline,
                    shape = CircleShape,
                ),
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .offset { IntOffset((4.dp + thumbOffsetState.value).roundToPx(), 0) }
                    .size(thumbSize)
                    .clip(CircleShape)
                    .background(thumbColor),
                contentAlignment = Alignment.Center,
            ) {
                if (checked && controls.switchAccentDot) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(accentDotColor),
                    )
                }
            }
        }
    }
}
