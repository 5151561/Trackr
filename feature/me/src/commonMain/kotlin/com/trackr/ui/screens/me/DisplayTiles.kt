package com.trackr.ui.screens.me

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.TrackrSwitch
import com.trackr.core.designsystem.component.dashboard.DashIcon
import com.trackr.core.designsystem.component.dashboard.DashRow
import com.trackr.core.designsystem.component.dashboard.DashTile
import com.trackr.core.designsystem.component.dashboard.DashTitle
import com.trackr.core.designsystem.component.dashboard.InstrumentLabel
import com.trackr.core.designsystem.component.dashboard.MatrixMetric
import com.trackr.core.designsystem.component.dashboard.SignalDot
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_back
import com.trackr.core.designsystem.theme.TrackrTheme

/** 「显示」分组的纯展示模型：文案与状态由宿主一次算完，Classic 与 Bento 共用。 */
@Immutable
internal data class DisplaySectionModel(
    val groupTitle: String,
    val themeTitle: String,
    val themeModeLabel: String,
    val themeSummaryBento: String,
    val railTitle: String,
    val railValueLabel: String,
    val railToggleTitle: String,
    val railVertical: Boolean,
    val elderTitle: String,
    val elderMode: Boolean,
    val onOpenThemeSettings: () -> Unit,
    val onOpenRailDialog: () -> Unit,
    val onSetRailVertical: (Boolean) -> Unit,
    val onSetElderMode: (Boolean) -> Unit,
)

@Composable
internal fun DisplayTiles(model: DisplaySectionModel) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DashTile(inverse = true, onClick = model.onOpenThemeSettings) {
            DashRow {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    DashRow {
                        SignalDot()
                        InstrumentLabel("THEME & UX", color = LocalContentColor.current.copy(alpha = .7f), size = 11)
                    }
                    DashRow {
                        MatrixMetric(TrackrTheme.presetName, 20)
                        InstrumentLabel(
                            model.themeSummaryBento,
                            color = LocalContentColor.current.copy(alpha = .7f),
                            size = 11,
                        )
                    }
                }
                DashIcon(
                    Res.drawable.ic_back,
                    model.themeTitle,
                    Modifier.rotate(180f),
                    size = 36,
                    onClick = model.onOpenThemeSettings,
                )
            }
        }
        DashRow(gap = 12) {
            SwitchTile(
                label = "VERTICAL RAIL",
                title = model.railToggleTitle,
                checked = model.railVertical,
                modifier = Modifier.weight(1f).testTag("me_rail_tile"),
                onChange = model.onSetRailVertical,
            )
            SwitchTile(
                label = "ELDER MODE",
                title = model.elderTitle,
                checked = model.elderMode,
                modifier = Modifier.weight(1f).testTag("me_elder_tile"),
                onChange = model.onSetElderMode,
            )
        }
    }
}

@Composable
private fun SwitchTile(
    label: String,
    title: String,
    checked: Boolean,
    modifier: Modifier,
    onChange: (Boolean) -> Unit,
) {
    DashTile(modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange), gap = 10) {
        InstrumentLabel(label, size = 11)
        DashTitle(title)
        TrackrSwitch(checked, onCheckedChange = null)
    }
}
