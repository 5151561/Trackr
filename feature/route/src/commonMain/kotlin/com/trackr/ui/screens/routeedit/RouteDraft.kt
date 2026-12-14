package com.trackr.ui.screens.routeedit

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.dashboard.*
import com.trackr.core.designsystem.resources.*
import com.trackr.core.model.*
import org.jetbrains.compose.resources.vectorResource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.SolidColor
import com.trackr.core.designsystem.theme.groupAccentColor

@Composable
internal fun RouteDraft(state: RouteEditUiState, padding: PaddingValues, inlineAdd: Boolean, send: (RouteEditEvent) -> Unit) {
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
                InstrumentLabel("ROUTE NAME · 路线名称", size = 11)
                DashRow(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.background)
                    .heightIn(min = 44.dp).padding(horizontal = 14.dp)) {
                    BasicTextField(state.routeName, { send(RouteEditEvent.UpdateName(it)) },
                        Modifier.weight(1f).testTag("input_route_name"), singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                        cursorBrush = SolidColor(colors.onSurface)) { field ->
                        if (state.routeName.isEmpty()) InstrumentLabel("留空自动命名", size = 13)
                        field()
                    }
                    if (state.routeName.isNotEmpty()) DashIcon(Res.drawable.ic_close, "清空", size = 32, color = Color.Transparent) {
                        send(RouteEditEvent.UpdateName(""))
                    }
                }
                InstrumentLabel("FAVORITE GROUP · 所属分组", size = 11)
                DashRow(Modifier.horizontalScroll(rememberScrollState())) {
                    DashChip("不分组", selected = state.selectedFavoriteGroupId == null) { send(RouteEditEvent.SelectFavoriteGroup(null)) }
                    state.favoriteGroups.forEach { group ->
                        DashChip(group.name, selected = state.selectedFavoriteGroupId == group.id,
                            dot = group.color?.let { groupAccentColor(it) }) { send(RouteEditEvent.SelectFavoriteGroup(group.id)) }
                    }
                }
            }
        }
        itemsIndexed(state.legs, key = { _, leg -> leg.key }) { i, leg ->
            val last = i == state.legs.lastIndex
            val reversing = i == state.reversingLegIndex
            DashTile(Modifier.testTag("draft_leg_$i"), gap = 12) {
                DashRow(gap = 5) {
                    DashChip("LEG ${(i + 1).toString().padStart(2, '0')}", selected = i == 0)
                    InstrumentLabel(if (reversing) "换向中…" else if (i > 0) "TRANSFER · 换乘段"
                        else "${leg.candidateLines.size} CANDIDATE LINES", Modifier.weight(1f), size = 9)
                    if (leg.candidateLines.isNotEmpty() && !reversing) {
                        DashIcon(Res.drawable.ic_swap, "换向", Modifier.testTag("btn_reverse_direction_$i"),
                            size = 28, color = colors.background) { send(RouteEditEvent.ReverseLegDirection(i)) }
                    }
                    if (i > 0) DashIcon(Res.drawable.ic_chevron_right, "上移", Modifier.rotate(-90f),
                        size = 28, color = colors.background) { send(RouteEditEvent.MoveLegUp(i)) }
                    if (!last) DashIcon(Res.drawable.ic_chevron_right, "下移", Modifier.rotate(90f),
                        size = 28, color = colors.background) { send(RouteEditEvent.MoveLegDown(i)) }
                    if (state.legs.size > 1) DashIcon(Res.drawable.ic_delete, "删除此程", size = 28, color = colors.background) {
                        send(RouteEditEvent.RemoveLeg(i))
                    }
                }
                DraftField("BOARDING · 上车站", leg.fromStop?.name ?: "选择上车站", "btn_pick_board_$i") {
                    send(RouteEditEvent.OpenStopPicker(i))
                }
                DashRow(Modifier.horizontalScroll(rememberScrollState())) {
                    leg.candidateLines.forEach { line ->
                        DashChip("${line.lineName} ×", Modifier.semantics { contentDescription = "移除 ${line.lineName}" },
                            selected = true) { send(RouteEditEvent.RemoveCandidateLine(i, line.lineId)) }
                    }
                    if (leg.fromStop != null && !reversing) DashChip("+ 选线路", Modifier.testTag("btn_pick_lines_$i"),
                        background = colors.surfaceVariant) { send(RouteEditEvent.OpenLinePicker(i)) }
                    else InstrumentLabel(if (reversing) "换向中…" else "请先选上车站")
                }
                DraftField(if (last) "ALIGHT · 下车站（可选）" else "ALIGHT · 换乘下车站",
                    leg.toStop?.name ?: "选择下车站", "btn_pick_alight_$i", leg.candidateLines.isNotEmpty()) {
                    send(RouteEditEvent.OpenAlightPicker(i))
                }
            }
        }
        if (inlineAdd) addTransferLeg(send)
    }
}

@Composable
private fun DraftField(label: String, value: String, tag: String, enabled: Boolean = true, click: () -> Unit) {
    DashRow(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.background)
        .clickable(enabled = enabled, onClick = click).testTag(tag).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Column(Modifier.weight(1f)) {
            InstrumentLabel(label)
            DashTitle(value, size = 14)
        }
        Icon(vectorResource(Res.drawable.ic_chevron_right), null, Modifier.size(16.dp))
    }
}


internal fun LazyListScope.addTransferLeg(send: (RouteEditEvent) -> Unit) {
    item("add_transfer") {
        val colors = MaterialTheme.colorScheme
        Box(Modifier.fillMaxWidth().clip(CircleShape).background(colors.surfaceVariant)
            .clickable { send(RouteEditEvent.AddLeg) }.testTag("btn_add_leg").heightIn(min = 48.dp), Alignment.Center) {
            InstrumentLabel("+ ADD TRANSFER LEG · 添加换乘段", color = colors.onSurface, size = 12)
        }
    }
}
