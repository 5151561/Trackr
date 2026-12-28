package com.trackr.ui.screens.routeedit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.dashboard.DashChip
import com.trackr.core.designsystem.component.dashboard.DashIcon
import com.trackr.core.designsystem.component.dashboard.DashRow
import com.trackr.core.designsystem.component.dashboard.DashTile
import com.trackr.core.designsystem.component.dashboard.DashTitle
import com.trackr.core.designsystem.component.dashboard.InstrumentLabel
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.resources.ic_close
import com.trackr.core.designsystem.resources.ic_delete
import com.trackr.core.designsystem.resources.ic_swap
import com.trackr.core.designsystem.theme.groupAccentColor
import org.jetbrains.compose.resources.vectorResource

@Composable
internal fun RouteDraft(model: RouteEditorModel, padding: PaddingValues) {
    val colors = MaterialTheme.colorScheme
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding(),
            bottom = padding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            DashTile {
                InstrumentLabel(model.routeNameBentoLabel, size = 11)
                DashRow(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.background)
                        .heightIn(min = 44.dp).padding(horizontal = 14.dp)
                ) {
                    BasicTextField(
                        value = model.routeName,
                        onValueChange = model.onUpdateName,
                        modifier = Modifier.weight(1f).testTag("input_route_name"),
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                        cursorBrush = SolidColor(colors.onSurface)
                    ) { field ->
                        if (model.routeName.isEmpty()) InstrumentLabel(model.routeNamePlaceholder, size = 13)
                        field()
                    }
                    if (model.routeName.isNotEmpty()) {
                        DashIcon(
                            Res.drawable.ic_close,
                            model.clearNameDescription,
                            size = 32,
                            color = Color.Transparent,
                            onClick = model.onClearName,
                        )
                    }
                }
                InstrumentLabel(model.groupSectionBentoLabel, size = 11)
                DashRow(Modifier.horizontalScroll(rememberScrollState())) {
                    model.groups.forEach { group ->
                        DashChip(
                            group.name,
                            selected = group.selected,
                            dot = group.color?.let { groupAccentColor(it) },
                            onClick = group.onClick,
                        )
                    }
                }
            }
        }
        itemsIndexed(model.legs, key = { _, leg -> leg.key }) { _, leg ->
            DashTile(Modifier.testTag("draft_leg_${leg.index}"), gap = 12) {
                DashRow(gap = 5) {
                    DashChip(leg.legCode, selected = leg.isFirst)
                    InstrumentLabel(leg.bentoRoleLabel, Modifier.weight(1f), size = 9)
                    val onReverse = leg.onReverseDirection
                    if (leg.showBentoReverse && onReverse != null) {
                        DashIcon(
                            Res.drawable.ic_swap,
                            leg.reverseLabel,
                            Modifier.testTag("btn_reverse_direction_${leg.index}"),
                            size = 28,
                            color = colors.background,
                            onClick = onReverse,
                        )
                    }
                    leg.onMoveUp?.let { onMoveUp ->
                        DashIcon(
                            Res.drawable.ic_chevron_right,
                            leg.moveUpLabel,
                            Modifier.rotate(-90f),
                            size = 28,
                            color = colors.background,
                            onClick = onMoveUp,
                        )
                    }
                    leg.onMoveDown?.let { onMoveDown ->
                        DashIcon(
                            Res.drawable.ic_chevron_right,
                            leg.moveDownLabel,
                            Modifier.rotate(90f),
                            size = 28,
                            color = colors.background,
                            onClick = onMoveDown,
                        )
                    }
                    leg.onRemoveLeg?.let { onRemoveLeg ->
                        DashIcon(
                            Res.drawable.ic_delete,
                            leg.removeLegDescription,
                            size = 28,
                            color = colors.background,
                            onClick = onRemoveLeg,
                        )
                    }
                }
                DraftField(leg.boardStop)
                DashRow(Modifier.horizontalScroll(rememberScrollState())) {
                    leg.candidateLines.forEach { line ->
                        DashChip(
                            "${line.lineName} ×",
                            Modifier.semantics { contentDescription = line.removeDescription },
                            selected = true,
                            onClick = line.onRemove,
                        )
                    }
                    if (leg.showBentoPickLines) {
                        DashChip(
                            leg.pickLinesBentoLabel,
                            Modifier.testTag("btn_pick_lines_${leg.index}"),
                            background = colors.surfaceVariant,
                            onClick = leg.onPickLines,
                        )
                    } else {
                        InstrumentLabel(leg.bentoLinesEmptyHint)
                    }
                }
                DraftField(leg.alightStop)
            }
        }
        model.inlineAddLeg?.let { addTransferLeg(it) }
    }
}

@Composable
private fun DraftField(field: RouteEditFieldModel) {
    DashRow(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.background)
            .clickable(enabled = field.enabled, onClick = field.onClick)
            .testTag(field.tag)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Column(Modifier.weight(1f)) {
            InstrumentLabel(field.bentoLabel)
            DashTitle(field.bentoValue, size = 14)
        }
        Icon(vectorResource(Res.drawable.ic_chevron_right), null, Modifier.size(16.dp))
    }
}

internal fun LazyListScope.addTransferLeg(add: RouteEditInlineAddModel) {
    item("add_transfer") {
        val colors = MaterialTheme.colorScheme
        Box(
            Modifier.fillMaxWidth().clip(CircleShape).background(colors.surfaceVariant)
                .clickable(onClick = add.onClick).testTag("btn_add_leg").heightIn(min = 48.dp),
            Alignment.Center
        ) {
            InstrumentLabel(add.label, color = colors.onSurface, size = 12)
        }
    }
}
