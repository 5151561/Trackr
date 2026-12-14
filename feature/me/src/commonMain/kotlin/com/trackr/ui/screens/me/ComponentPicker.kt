package com.trackr.ui.screens.me

import androidx.compose.foundation.lazy.LazyListScope
import com.trackr.core.designsystem.theme.TrackrComponentKit
import com.trackr.core.model.UxProfile
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.trackr.ui.components.arrival.*
import com.trackr.core.domain.arrival.ArrivalTone
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import com.trackr.core.model.ComponentSlot
import com.trackr.core.model.ComponentStyle
import com.trackr.feature.me.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ComponentPicker(
    slot: ComponentSlot,
    selected: ComponentStyle,
    enabled: Boolean,
    overridden: Boolean,
    onEvent: (ThemeSettingsEvent) -> Unit,
) {
    val label = when (slot) {
        ComponentSlot.Favorites -> Res.string.theme_slot_favorites
        ComponentSlot.Nearby -> Res.string.theme_slot_nearby
        ComponentSlot.HomeHeader -> Res.string.theme_slot_home_header
        ComponentSlot.QuickActions -> Res.string.theme_slot_quick_actions
        ComponentSlot.TransitCode -> Res.string.theme_slot_transit_code
        ComponentSlot.Hero -> Res.string.theme_slot_hero
        ComponentSlot.TopBar -> Res.string.theme_slot_top_bar
        ComponentSlot.ActionBar -> Res.string.theme_slot_action_bar
        ComponentSlot.Capsule -> Res.string.theme_slot_capsule
        ComponentSlot.Switch -> Res.string.theme_slot_switch
        ComponentSlot.StopBoard -> Res.string.theme_slot_stop_board
        ComponentSlot.LinePanel -> Res.string.theme_slot_line_panel
        ComponentSlot.RouteResults -> Res.string.theme_slot_route_results
        ComponentSlot.RouteSearch -> Res.string.theme_slot_route_search
        ComponentSlot.RouteEditor -> Res.string.theme_slot_route_editor
        ComponentSlot.RouteLegs -> Res.string.theme_slot_route_legs
        ComponentSlot.FavoriteEditor -> Res.string.theme_slot_favorite_editor
        ComponentSlot.Display -> Res.string.theme_slot_display
        ComponentSlot.SettingsRows -> Res.string.theme_slot_settings_rows
        ComponentSlot.Schedule -> Res.string.theme_slot_schedule
        ComponentSlot.ReminderForm -> Res.string.theme_slot_reminder_form
        ComponentSlot.CityPicker -> Res.string.theme_slot_city_picker
    }
    Column {
        ComponentChoiceGroup(
            label = stringResource(label),
            options = ComponentStyle.entries,
            selected = selected,
            enabled = enabled,
            tagPrefix = "theme_${slot.name}",
            optionLabel = { style ->
                val tiles = style == ComponentStyle.Bento
                stringResource(when (slot) {
                    ComponentSlot.Favorites, ComponentSlot.Nearby ->
                        if (tiles) Res.string.theme_nothing_tiles else Res.string.theme_material_list
                    ComponentSlot.TransitCode -> if (tiles) Res.string.theme_inline_code else Res.string.theme_float_code
                    ComponentSlot.QuickActions -> if (tiles) Res.string.theme_show else Res.string.theme_hide
                    else -> if (tiles) Res.string.theme_bento else Res.string.theme_classic
                })
            },
            onSelect = { onEvent(ThemeSettingsEvent.SetComponent(slot, it)) },
        )
        if (slot == ComponentSlot.Favorites) {
            val arrival = ArrivalUi("2 分钟", "1 站", ArrivalTone.Go)
            val stop = stringResource(Res.string.theme_preview_stop)
            val direction = stringResource(Res.string.theme_preview_towards)
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow) {
                when (selected) {
                    ComponentStyle.Bento -> Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        FavoriteBusTileContent("M204", stop, direction, arrival, "2 MIN")
                    }
                    ComponentStyle.Classic -> Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        FavoriteBusRowContent("M204", stop, direction, arrival)
                    }
                }
            }
        }
        if (overridden && enabled) {
            TextButton(
                onClick = { onEvent(ThemeSettingsEvent.SetComponent(slot, null)) },
                modifier = androidx.compose.ui.Modifier.align(Alignment.End),
            ) { Text(stringResource(Res.string.theme_default_slot)) }
        }
    }
}


internal fun LazyListScope.ComponentPicker(
    group: ComponentGroup,
    profile: UxProfile,
    kit: TrackrComponentKit,
    enabled: Boolean,
    onEvent: (ThemeSettingsEvent) -> Unit,
) {
    val slots = when (group) {
        ComponentGroup.Home -> listOf(ComponentSlot.Favorites, ComponentSlot.Nearby, ComponentSlot.HomeHeader,
            ComponentSlot.QuickActions, ComponentSlot.TransitCode, ComponentSlot.CityPicker)
        ComponentGroup.Common -> listOf(ComponentSlot.Capsule, ComponentSlot.TopBar, ComponentSlot.ActionBar,
            ComponentSlot.Switch, ComponentSlot.Hero)
        ComponentGroup.Transit -> listOf(ComponentSlot.StopBoard, ComponentSlot.LinePanel, ComponentSlot.RouteSearch,
            ComponentSlot.RouteResults, ComponentSlot.RouteEditor, ComponentSlot.RouteLegs)
        ComponentGroup.More -> listOf(ComponentSlot.SettingsRows, ComponentSlot.Display, ComponentSlot.FavoriteEditor,
            ComponentSlot.Schedule, ComponentSlot.ReminderForm)
    }
    slots.forEach { slot ->
        item(key = "component_${slot.name}", contentType = "component_choice") {
            ComponentPicker(slot, kit[slot], enabled, slot in profile.components, onEvent)
        }
    }
}
