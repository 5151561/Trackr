package com.trackr.feature.bus.citypicker

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.TrackrBottomSheet
import com.trackr.core.designsystem.component.dashboard.DashChip
import com.trackr.core.designsystem.component.dashboard.DashIcon
import com.trackr.core.designsystem.component.dashboard.DashRow
import com.trackr.core.designsystem.component.dashboard.DashTile
import com.trackr.core.designsystem.component.dashboard.DashTitle
import com.trackr.core.designsystem.component.dashboard.InstrumentLabel
import com.trackr.core.designsystem.component.dashboard.MatrixMetric
import com.trackr.core.designsystem.component.dashboard.SignalDot
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_close
import com.trackr.core.designsystem.resources.ic_my_location
import com.trackr.core.designsystem.resources.ic_search
import org.jetbrains.compose.resources.vectorResource

/** Bento 城市目录渲染壳：只消费预计算的 [CityPickerModel] 与回调 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CityDirectory(
    model: CityPickerModel,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme

    @Composable
    fun City(item: CityPickerItemModel, region: Boolean = false) {
        val fg = if (item.isCurrent) colors.inverseOnSurface else colors.onSurface
        DashRow(
            Modifier.padding(start = if (item.isCounty) 12.dp else 0.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(if (item.isCurrent) colors.inverseSurface else colors.surfaceContainer)
                .clickable(onClick = item.onClick)
                .heightIn(min = 50.dp)
                .padding(horizontal = 14.dp, vertical = 8.dp),
            5,
        ) {
            if (item.isCurrent) SignalDot()
            Text(
                item.city.cityName,
                Modifier.weight(1f),
                color = fg,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                lineHeight = 19.sp,
            )
            if (item.isUnreachable) DashChip(model.offlineBadge, size = 9, ink = colors.error)
            if (item.isCurrent || item.isLocated) {
                if (item.isCurrent) DashChip(model.currentBadge, size = 9, background = fg.copy(alpha = .1f), ink = fg)
                if (item.isLocated) DashChip(model.locatedBadge, size = 9, background = fg.copy(alpha = .1f), ink = fg)
            } else if (!item.isUnreachable) {
                InstrumentLabel(
                    if (region) item.regionLabel else item.city.pinyin.uppercase(),
                    Modifier.widthIn(max = 96.dp),
                )
            }
        }
    }

    TrackrBottomSheet(
        onDismissRequest = model.onDismiss,
        modifier = modifier,
        containerColor = colors.background,
        dragHandle = {
            Box(
                Modifier.padding(vertical = 12.dp)
                    .size(40.dp, 4.dp)
                    .background(colors.onSurfaceVariant.copy(alpha = .3f), CircleShape)
            )
        },
    ) {
        Column(
            Modifier.fillMaxHeight(.935f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            DashRow {
                Column(Modifier.weight(1f)) {
                    DashTitle(model.directoryTitle, size = 22)
                    InstrumentLabel(model.directorySubtitle, Modifier.padding(top = 4.dp))
                }
                DashIcon(Res.drawable.ic_close, model.closeLabel, onClick = model.onDismiss)
            }
            BasicTextField(
                model.searchQuery,
                model.onSearchQueryChange,
                Modifier.fillMaxWidth(),
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.onSurface),
            ) { field ->
                DashRow(
                    Modifier.clip(CircleShape)
                        .background(colors.surface)
                        .heightIn(min = 48.dp)
                        .padding(horizontal = 16.dp),
                    10,
                ) {
                    Icon(vectorResource(Res.drawable.ic_search), model.searchLabel, Modifier.size(18.dp))
                    Box(Modifier.weight(1f)) {
                        if (model.searchQuery.isEmpty()) {
                            Text(model.directorySearchHint, color = colors.onSurfaceVariant, fontSize = 14.sp)
                        }
                        field()
                    }
                    if (model.searchQuery.isNotEmpty()) {
                        DashIcon(Res.drawable.ic_close, model.clearLabel, size = 36) { model.onSearchQueryChange("") }
                    }
                }
            }
            if (model.searchQuery.isNotBlank()) {
                InstrumentLabel(model.resultsLabel)
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(model.matchingCities, key = { it.city.uniqueKey }) { City(it, true) }
                }
            } else {
                DashRow(gap = 10) {
                    DashTile(
                        Modifier.weight(1f),
                        inverse = true,
                        padding = 14,
                        onClick = model.onSelectLocatedOrRelocate,
                    ) {
                        DashRow {
                            Column(Modifier.weight(1f)) {
                                DashRow(gap = 4) {
                                    SignalDot()
                                    InstrumentLabel(
                                        "GPS LOCATED",
                                        color = colors.inverseOnSurface.copy(alpha = .75f),
                                        size = 9,
                                    )
                                }
                                DashTitle(model.locatedCityName ?: model.relocateLabel, Modifier.padding(top = 4.dp), 18)
                            }
                            DashIcon(
                                Res.drawable.ic_my_location,
                                model.relocateLabel,
                                size = 36,
                                inverse = true,
                                color = colors.inverseOnSurface.copy(alpha = .1f),
                                onClick = model.onRelocate,
                            )
                        }
                    }
                    DashTile(Modifier.weight(1f), padding = 14, gap = 4) {
                        InstrumentLabel("CURRENTLY ACTIVE", size = 9)
                        DashRow {
                            DashTitle(model.currentCityName, Modifier.weight(1f), 18)
                            MatrixMetric(
                                model.currentCityId,
                                14,
                                Modifier.widthIn(max = 65.dp),
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LazyColumn(Modifier.fillMaxWidth(.27f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(model.provinceGroups, key = { it.name }) { group ->
                            DashRow(
                                Modifier.fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (group.selected) colors.inverseSurface else colors.surfaceContainer)
                                    .clickable(onClick = group.onSelect)
                                    .heightIn(min = 40.dp)
                                    .padding(horizontal = 10.dp),
                                3,
                            ) {
                                Text(
                                    group.name,
                                    Modifier.weight(1f),
                                    fontSize = 13.sp,
                                    lineHeight = 17.sp,
                                    color = if (group.selected) colors.inverseOnSurface else colors.onSurfaceVariant,
                                )
                                InstrumentLabel(
                                    group.count.toString(),
                                    size = 9,
                                    color = if (group.selected) colors.inverseOnSurface else colors.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    key(model.activeProvince) {
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(model.activeProvinceRows, key = { it.key }) { row ->
                                when (row) {
                                    is CityPickerRowModel.City -> City(row.item)
                                    is CityPickerRowModel.County -> City(row.item)
                                    is CityPickerRowModel.PrefectureHeader -> InstrumentLabel(row.name)
                                }
                            }
                            if (model.directoryMoreCities.isNotEmpty()) {
                                item { InstrumentLabel(model.directoryMoreTitle, Modifier.padding(top = 10.dp)) }
                                items(model.directoryMoreCities, key = { "more_${it.city.uniqueKey}" }) { City(it, true) }
                            }
                        }
                    }
                }
            }
        }
    }
}
