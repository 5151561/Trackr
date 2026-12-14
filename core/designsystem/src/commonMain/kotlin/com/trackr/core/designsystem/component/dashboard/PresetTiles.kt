package com.trackr.core.designsystem.component.dashboard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.theme.LocalTrackrTypography
import com.trackr.core.designsystem.theme.ThemePack
import com.trackr.core.model.VisualStyle
import org.jetbrains.compose.resources.stringResource

@Composable
fun PresetTiles(
    packs: List<ThemePack>,
    current: VisualStyle,
    enabled: Boolean,
    onSelect: (VisualStyle) -> Unit,
) {
    val ordered = remember(packs, current) { packs.sortedByDescending { it.style == current } }
    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
        // 两侧各 16dp 内边距，给标题和说明留出随字号缩放的宽度。
        val minTileWidth = 32.dp + 112.dp * LocalDensity.current.fontScale
        val columns = if (maxWidth >= minTileWidth * 2 + 12.dp) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ordered.chunked(columns).forEach { row ->
                DashRow(Modifier.fillMaxWidth().height(IntrinsicSize.Min), gap = 12) {
                    row.forEach { pack ->
                        val active = pack.style == current
                        val name = stringResource(pack.displayName)
                        DashTile(
                            modifier = Modifier.weight(1f).fillMaxHeight().testTag("theme_visual_${pack.style.name}")
                                .semantics { selected = active; role = Role.RadioButton; if (!enabled) disabled() },
                            inverse = active,
                            onClick = if (enabled) ({ onSelect(pack.style) }) else null,
                        ) {
                            val muted = LocalContentColor.current.copy(alpha = .7f)
                            DashRow {
                                SignalDot(pack.badge.accent)
                                Spacer(Modifier.weight(1f))
                                InstrumentLabel(if (active) "ACTIVE" else "DEFAULT", color = muted, size = 9)
                            }
                            Box(Modifier.heightIn(min = 22.dp), contentAlignment = Alignment.CenterStart) {
                                if (pack.badge.matrixTitle) {
                                    CompositionLocalProvider(LocalTrackrTypography provides pack.tokens.rememberTrackrTypography()) {
                                        MatrixMetric(name.uppercase(), 18, description = name)
                                    }
                                } else {
                                    DashTitle(name)
                                }
                            }
                            InstrumentLabel(stringResource(pack.badge.caption), color = muted, size = 11)
                        }
                    }
                }
            }
        }
    }
}
