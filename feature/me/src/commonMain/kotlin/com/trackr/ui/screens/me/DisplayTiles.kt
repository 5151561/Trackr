package com.trackr.ui.screens.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.TrackrSwitch
import com.trackr.core.designsystem.component.dashboard.*
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.CardLayoutStyle
import com.trackr.core.model.RailMode

@Composable
internal fun DisplayTiles(state: MeUiState, send: (MeEvent) -> Unit) {
    val vertical = state.railMode == RailMode.Vertical
    val tile = TrackrTheme.layout.cardLayout == CardLayoutStyle.BentoTiles
    val appearance = { send(MeEvent.OpenThemeSettings) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DashTile(inverse = true, onClick = appearance) {
            DashRow {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DashRow {
                        SignalDot()
                        InstrumentLabel("THEME & UX", color = LocalContentColor.current.copy(alpha = .7f), size = 11)
                    }
                    DashRow {
                        MatrixMetric(TrackrTheme.resolved.baseStyle.name.uppercase(), 20)
                        val palette = if (TrackrTheme.isDark) "深色" else "浅色"
                        val layout = if (tile) "磁贴" else "列表"
                        InstrumentLabel("$palette$layout · ${if (vertical) "竖向" else "横向"}走向",
                            color = LocalContentColor.current.copy(alpha = .7f), size = 11)
                    }
                }
                DashIcon(Res.drawable.ic_back, "主题与颜色", Modifier.rotate(180f), size = 36, onClick = appearance)
            }
        }
        DashRow(gap = 12) {
            SwitchTile("VERTICAL RAIL", "竖向走向条", vertical, Modifier.weight(1f).testTag("me_rail_tile")) {
                send(MeEvent.SetRailMode(if (it) RailMode.Vertical else RailMode.Horizontal))
            }
            SwitchTile("ELDER MODE", "长辈版", state.elderMode, Modifier.weight(1f).testTag("me_elder_tile")) {
                send(MeEvent.SetElderMode(it))
            }
        }
    }
}

@Composable
private fun SwitchTile(
    label: String, title: String, checked: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit,
) {
    DashTile(modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange), gap = 10) {
        InstrumentLabel(label, size = 11)
        DashTitle(title)
        TrackrSwitch(checked, onCheckedChange = null)
    }
}
