package com.trackr.feature.bus.citypicker

import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.component.dashboard.*
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.DataSourceBadge
import com.trackr.core.designsystem.component.TrackrBottomSheet
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_close
import com.trackr.core.designsystem.resources.action_relocate
import com.trackr.core.designsystem.resources.ic_close
import com.trackr.core.designsystem.resources.ic_my_location
import com.trackr.core.designsystem.resources.ic_search
import com.trackr.core.model.ProvinceCityCatalog
import com.trackr.core.model.TransitCity
import com.trackr.feature.bus.resources.Res as BusRes
import com.trackr.feature.bus.resources.bus_city_clear
import com.trackr.feature.bus.resources.bus_city_current
import com.trackr.feature.bus.resources.bus_city_directory_results
import com.trackr.feature.bus.resources.bus_city_directory_search_hint
import com.trackr.feature.bus.resources.bus_city_directory_subtitle
import com.trackr.feature.bus.resources.bus_city_directory_title
import com.trackr.feature.bus.resources.bus_city_hot_title
import com.trackr.feature.bus.resources.bus_city_located
import com.trackr.feature.bus.resources.bus_city_located_name
import com.trackr.feature.bus.resources.bus_city_match_count
import com.trackr.feature.bus.resources.bus_city_offline
import com.trackr.feature.bus.resources.bus_city_province_count
import com.trackr.feature.bus.resources.bus_city_recent_title
import com.trackr.feature.bus.resources.bus_city_search
import com.trackr.feature.bus.resources.bus_city_search_hint
import com.trackr.feature.bus.resources.bus_city_selected_name
import com.trackr.feature.bus.resources.bus_city_title
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/**
 * 城市项条目卡片 (统一用于搜索过滤列表与省份展开列表，消除近 100 行重复渲染逻辑)
 */
@Composable
fun CityPickerItemRow(
    city: TransitCity,
    isCurrent: Boolean,
    isLocated: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showProvinceBadge: Boolean = false,
    provinceName: String? = null,
    /** 县级城市挂在所属地级市下面，缩进一级 */
    isCounty: Boolean = false,
    /** 该城市的数据源当前连不上（标记为离线） */
    isUnreachable: Boolean = false,
    shape: Shape = RoundedCornerShape(10.dp),
    contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = if (isCounty) 14.dp else 0.dp)
            .clip(shape)
            .clickable(onClick = onClick),
        color = if (isCurrent) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
        },
        shape = shape
    ) {
        // 城市名在前、标签在后；放不下一行时整组标签换到下一行，标签多了自己再换行。
        // 以前标签行不占权重、先量，大字体下把城市名挤成一字一行（#44）。
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(contentPadding),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(end = 8.dp)
            ) {
                Text(
                    text = city.cityName,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (isCurrent) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
                if (showProvinceBadge) {
                    val prov = provinceName ?: city.province.ifBlank {
                        ProvinceCityCatalog.inferProvince(city.cityName)
                    }
                    val trail = city.prefectureTrail()
                    if (prov.isNotBlank() || trail.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = listOf(prov, trail).filter { it.isNotBlank() }.joinToString(" · "),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                if (isCurrent) {
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.primary
                    ) {
                        Text(
                            text = stringResource(BusRes.string.bus_city_current),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
                if (isLocated) {
                    Surface(
                        shape = MaterialTheme.shapes.extraSmall,
                        color = MaterialTheme.colorScheme.tertiaryContainer
                    ) {
                        Text(
                            text = stringResource(BusRes.string.bus_city_located),
                            fontSize = 10.sp,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                        )
                    }
                }
                if (isUnreachable) {
                    // 数据源声明支持城市在线探测、且这个城市此刻连不上
                    DataSourceBadge(
                        text = stringResource(BusRes.string.bus_city_offline),
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.outline,
                        shape = MaterialTheme.shapes.extraSmall,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

/**
 * 「省 → 地级市 → 县级市」里的地级市分组标题（上级城市本身不在列表时用）
 */
@Composable
private fun PrefectureHeaderRow(name: String, province: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, top = 8.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (province.isNotBlank()) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = province,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
        }
    }
}

/** 城市选择器纯展示模型（Classic / Bento 共用单份筛选、分组与本地化文案） */
internal data class CityPickerItemModel(
    val city: TransitCity,
    val isCurrent: Boolean,
    val isLocated: Boolean,
    val isCounty: Boolean,
    val isUnreachable: Boolean,
    val regionLabel: String,
    val onClick: () -> Unit,
)

internal sealed interface CityPickerRowModel {
    val key: String
    data class City(override val key: String, val item: CityPickerItemModel) : CityPickerRowModel
    data class County(override val key: String, val item: CityPickerItemModel) : CityPickerRowModel
    data class PrefectureHeader(override val key: String, val name: String, val province: String) : CityPickerRowModel
}

internal data class CityProvinceGroupModel(
    val name: String,
    val count: Int,
    val selected: Boolean,
    val onSelect: () -> Unit,
)

internal data class CityPickerModel(
    val title: String,
    val directoryTitle: String,
    val directorySubtitle: String,
    val searchHint: String,
    val directorySearchHint: String,
    val searchLabel: String,
    val clearLabel: String,
    val closeLabel: String,
    val relocateLabel: String,
    val currentBadge: String,
    val locatedBadge: String,
    val offlineBadge: String,
    val locatedStatusText: String,
    val locatedCityName: String?,
    val currentCityId: String,
    val currentCityName: String,
    val searchQuery: String,
    val matchingCities: List<CityPickerItemModel>,
    val matchCountLabel: String,
    val resultsLabel: String,
    val hotCities: List<CityPickerItemModel>,
    val directoryMoreTitle: String,
    val directoryMoreCities: List<CityPickerItemModel>,
    val provinceGroups: List<CityProvinceGroupModel>,
    val activeProvince: String,
    val activeProvinceCountLabel: String,
    val activeProvinceRows: List<CityPickerRowModel>,
    val onSearchQueryChange: (String) -> Unit,
    val onSelectLocatedOrRelocate: () -> Unit,
    val onRelocate: () -> Unit,
    val onDismiss: () -> Unit,
)

@Composable
private fun rememberCityPickerModel(
    currentCity: TransitCity,
    locatedCity: TransitCity?,
    selectedProvince: String,
    effectiveCities: List<TransitCity>,
    searchQuery: String,
    unreachableCityNames: Set<String>,
    recentCities: List<TransitCity>,
    hotCities: List<TransitCity>?,
    onSearchQueryChange: (String) -> Unit,
    onSelectProvince: (String) -> Unit,
    onSelectCity: (TransitCity) -> Unit,
    onRelocate: () -> Unit,
    onDismiss: () -> Unit,
): CityPickerModel {
    val grouped = remember(effectiveCities) {
        val raw = effectiveCities.groupBy { it.province.ifBlank { ProvinceCityCatalog.inferProvince(it.cityName) } }
        (ProvinceCityCatalog.PROVINCE_ORDER + raw.keys).distinct().filter { it in raw }
            .associateWith { raw.getValue(it) }
    }
    val availableProvinces = remember(grouped) { grouped.keys.toList() }
    val activeProvince = if (selectedProvince in grouped.keys) {
        selectedProvince
    } else {
        availableProvinces.firstOrNull() ?: "直辖市"
    }
    val provinceCities = grouped[activeProvince].orEmpty()
    val provinceRows = remember(provinceCities) { buildCityPickerRows(provinceCities) }
    val matchingRaw = remember(effectiveCities, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) emptyList() else effectiveCities.filter {
            it.cityName.lowercase().contains(q) ||
                it.pinyin.lowercase().contains(q) ||
                it.effectivePrefecture.orEmpty().lowercase().contains(q) ||
                (it.province.ifBlank {
                    ProvinceCityCatalog.inferProvince(it.cityName, it.mygolbsCityCode)
                }).lowercase().contains(q)
        }
    }
    val effectiveHotRaw = remember(effectiveCities, hotCities) {
        if (hotCities != null) {
            hotCities
        } else {
            val hot = effectiveCities.filter { it.isHot }
            if (hot.isNotEmpty()) hot.take(8) else effectiveCities.take(8)
        }
    }
    val recentResolved = remember(recentCities, effectiveCities) {
        recentCities.mapNotNull { previous -> effectiveCities.firstOrNull { it.matchesCity(previous) } }
    }
    val directoryMoreRaw = remember(recentResolved, hotCities, effectiveCities, provinceCities) {
        recentResolved.ifEmpty {
            (hotCities ?: effectiveCities.filter { it.isHot })
                .filterNot { it in provinceCities }
                .take(8)
        }
    }

    val title = stringResource(BusRes.string.bus_city_title)
    val directoryTitle = stringResource(BusRes.string.bus_city_directory_title)
    val directorySubtitle = stringResource(BusRes.string.bus_city_directory_subtitle, effectiveCities.size)
    val searchHint = stringResource(BusRes.string.bus_city_search_hint)
    val directorySearchHint = stringResource(BusRes.string.bus_city_directory_search_hint)
    val searchLabel = stringResource(BusRes.string.bus_city_search)
    val clearLabel = stringResource(BusRes.string.bus_city_clear)
    val closeLabel = stringResource(Res.string.action_close)
    val relocateLabel = stringResource(Res.string.action_relocate)
    val currentBadge = stringResource(BusRes.string.bus_city_current)
    val locatedBadge = stringResource(BusRes.string.bus_city_located)
    val offlineBadge = stringResource(BusRes.string.bus_city_offline)
    val locatedLabel = locatedCity?.let { loc ->
        val trail = loc.prefectureTrail()
        if (trail.isNotBlank()) "${loc.cityName} · $trail" else loc.cityName
    }
    val locatedStatusText = if (locatedLabel != null) {
        stringResource(BusRes.string.bus_city_located_name, locatedLabel)
    } else {
        stringResource(BusRes.string.bus_city_selected_name, currentCity.cityName)
    }
    val matchCountLabel = stringResource(BusRes.string.bus_city_match_count, matchingRaw.size)
    val resultsLabel = stringResource(BusRes.string.bus_city_directory_results, matchingRaw.size)
    val directoryMoreTitle = stringResource(
        if (recentResolved.isEmpty()) BusRes.string.bus_city_hot_title else BusRes.string.bus_city_recent_title
    )
    val activeProvinceCountLabel = stringResource(
        BusRes.string.bus_city_province_count,
        activeProvince,
        provinceCities.size,
    )

    return remember(
        title,
        directoryTitle,
        directorySubtitle,
        searchHint,
        directorySearchHint,
        searchLabel,
        clearLabel,
        closeLabel,
        relocateLabel,
        currentBadge,
        locatedBadge,
        offlineBadge,
        locatedStatusText,
        locatedCity,
        currentCity,
        searchQuery,
        matchingRaw,
        matchCountLabel,
        resultsLabel,
        effectiveHotRaw,
        directoryMoreTitle,
        directoryMoreRaw,
        availableProvinces,
        grouped,
        activeProvince,
        activeProvinceCountLabel,
        provinceRows,
        unreachableCityNames,
        onSearchQueryChange,
        onSelectProvince,
        onSelectCity,
        onRelocate,
        onDismiss,
    ) {
        fun TransitCity.toItem() = CityPickerItemModel(
            city = this,
            isCurrent = matchesCity(currentCity),
            isLocated = matchesCity(locatedCity),
            isCounty = isCountyLevel(),
            isUnreachable = cityName in unreachableCityNames,
            regionLabel = prefectureTrail().ifBlank { province },
            onClick = { onSelectCity(this) },
        )
        CityPickerModel(
            title = title,
            directoryTitle = directoryTitle,
            directorySubtitle = directorySubtitle,
            searchHint = searchHint,
            directorySearchHint = directorySearchHint,
            searchLabel = searchLabel,
            clearLabel = clearLabel,
            closeLabel = closeLabel,
            relocateLabel = relocateLabel,
            currentBadge = currentBadge,
            locatedBadge = locatedBadge,
            offlineBadge = offlineBadge,
            locatedStatusText = locatedStatusText,
            locatedCityName = locatedCity?.cityName,
            currentCityId = currentCity.cityId,
            currentCityName = currentCity.cityName,
            searchQuery = searchQuery,
            matchingCities = matchingRaw.map { it.toItem() },
            matchCountLabel = matchCountLabel,
            resultsLabel = resultsLabel,
            hotCities = effectiveHotRaw.map { it.toItem() },
            directoryMoreTitle = directoryMoreTitle,
            directoryMoreCities = directoryMoreRaw.map { it.toItem() },
            provinceGroups = availableProvinces.map { name ->
                CityProvinceGroupModel(
                    name = name,
                    count = grouped[name]?.size ?: 0,
                    selected = name == activeProvince,
                    onSelect = { onSelectProvince(name) },
                )
            },
            activeProvince = activeProvince,
            activeProvinceCountLabel = activeProvinceCountLabel,
            activeProvinceRows = provinceRows.map { row ->
                when (row) {
                    is CityPickerRow.City -> CityPickerRowModel.City(row.key, row.city.toItem())
                    is CityPickerRow.County -> CityPickerRowModel.County(row.key, row.city.toItem())
                    is CityPickerRow.PrefectureHeader -> CityPickerRowModel.PrefectureHeader(row.key, row.name, row.province)
                }
            },
            onSearchQueryChange = onSearchQueryChange,
            onSelectLocatedOrRelocate = { if (locatedCity != null) onSelectCity(locatedCity) else onRelocate() },
            onRelocate = onRelocate,
            onDismiss = onDismiss,
        )
    }
}

/**
 * 全国 480+ 城市三级（省份 → 地级市 → 县级市）选择器 BottomSheet
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CityPickerBottomSheet(
    currentCity: TransitCity,
    locatedCity: TransitCity?,
    selectedProvince: String,
    cities: List<TransitCity>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    onSelectProvince: (String) -> Unit,
    onSelectCity: (TransitCity) -> Unit,
    onRelocate: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    hotCities: List<TransitCity>? = null,
    allCities: List<TransitCity> = cities,
    /** 当前连不上数据源的城市名（标记为离线） */
    unreachableCityNames: Set<String> = emptySet(),
    recentCities: List<TransitCity> = emptyList()
) {
    val effectiveCities = if (allCities.isNotEmpty()) allCities else cities
    val model = rememberCityPickerModel(
        currentCity = currentCity,
        locatedCity = locatedCity,
        selectedProvince = selectedProvince,
        effectiveCities = effectiveCities,
        searchQuery = searchQuery,
        unreachableCityNames = unreachableCityNames,
        recentCities = recentCities,
        hotCities = hotCities,
        onSearchQueryChange = onSearchQueryChange,
        onSelectProvince = onSelectProvince,
        onSelectCity = onSelectCity,
        onRelocate = onRelocate,
        onDismiss = onDismiss,
    )

    when (TrackrTheme.componentStyle) {
        com.trackr.core.model.ComponentStyle.Bento -> CityDirectory(model = model, modifier = modifier)
        com.trackr.core.model.ComponentStyle.Classic -> ClassicCityPickerSheet(model = model, modifier = modifier)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClassicCityPickerSheet(
    model: CityPickerModel,
    modifier: Modifier = Modifier,
) {
    TrackrBottomSheet(
        onDismissRequest = model.onDismiss,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 6.dp)
        ) {
            // 标题与关闭按钮
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = model.title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(onClick = model.onDismiss) {
                    Icon(imageVector = vectorResource(Res.drawable.ic_close), contentDescription = model.closeLabel)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 搜索过滤框
            OutlinedTextField(
                value = model.searchQuery,
                onValueChange = model.onSearchQueryChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(model.searchHint) },
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                leadingIcon = {
                    Icon(imageVector = vectorResource(Res.drawable.ic_search), contentDescription = model.searchLabel)
                },
                trailingIcon = {
                    if (model.searchQuery.isNotEmpty()) {
                        IconButton(onClick = { model.onSearchQueryChange("") }) {
                            Icon(imageVector = vectorResource(Res.drawable.ic_close), contentDescription = model.clearLabel)
                        }
                    }
                }
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (model.searchQuery.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = model.matchCountLabel,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp),
                    contentPadding = PaddingValues(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(
                        items = model.matchingCities,
                        key = { it.city.uniqueKey },
                        contentType = { "matching_city" }
                    ) { item ->
                        CityPickerItemRow(
                            city = item.city,
                            isCurrent = item.isCurrent,
                            isLocated = item.isLocated,
                            onClick = item.onClick,
                            showProvinceBadge = true,
                            isCounty = item.isCounty,
                            isUnreachable = item.isUnreachable,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Surface(
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .then(
                                if (model.locatedCityName != null) {
                                    Modifier.clickable(onClick = model.onSelectLocatedOrRelocate)
                                } else {
                                    Modifier
                                }
                            ),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.ic_my_location),
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = model.locatedStatusText,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.small)
                            .clickable(onClick = model.onRelocate),
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = vectorResource(Res.drawable.ic_my_location),
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = model.relocateLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 6.dp)
                ) {
                    items(
                        items = model.hotCities,
                        key = { "hot_${it.city.uniqueKey}" },
                        contentType = { "hot_city" }
                    ) { item ->
                        FilterChip(
                            selected = item.isCurrent,
                            onClick = item.onClick,
                            label = { Text(item.city.cityName) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(420.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .width(116.dp)
                            .fillMaxHeight(),
                        shape = RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    ) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            items(
                                items = model.provinceGroups,
                                key = { it.name },
                                contentType = { "available_province" }
                            ) { prov ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(onClick = prov.onSelect),
                                    color = if (prov.selected) {
                                        MaterialTheme.colorScheme.surface
                                    } else {
                                        Color.Transparent
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 12.dp, horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (prov.selected) {
                                            Box(
                                                modifier = Modifier
                                                    .width(4.dp)
                                                    .height(18.dp)
                                                    .background(
                                                        MaterialTheme.colorScheme.primary,
                                                        CircleShape
                                                    )
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                        } else {
                                            Spacer(modifier = Modifier.width(10.dp))
                                        }

                                        Text(
                                            text = prov.name,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = if (prov.selected) FontWeight.Bold else FontWeight.Normal
                                            ),
                                            color = if (prov.selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.weight(1f)
                                        )

                                        Text(
                                            text = "${prov.count}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (prov.selected) {
                                                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
                                            } else {
                                                MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)
                                            }
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                    }
                                }
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .padding(start = 10.dp)
                    ) {
                        Text(
                            text = model.activeProvinceCountLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp)
                        )

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth(),
                            contentPadding = PaddingValues(bottom = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(
                                items = model.activeProvinceRows,
                                key = { it.key },
                                contentType = { row ->
                                    when (row) {
                                        is CityPickerRowModel.City -> "province_city"
                                        is CityPickerRowModel.County -> "province_county"
                                        is CityPickerRowModel.PrefectureHeader -> "prefecture_header"
                                    }
                                }
                            ) { row ->
                                when (row) {
                                    is CityPickerRowModel.City -> CityPickerItemRow(
                                        city = row.item.city,
                                        isCurrent = row.item.isCurrent,
                                        isLocated = row.item.isLocated,
                                        onClick = row.item.onClick,
                                        showProvinceBadge = false,
                                        isUnreachable = row.item.isUnreachable,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp)
                                    )

                                    is CityPickerRowModel.County -> CityPickerItemRow(
                                        city = row.item.city,
                                        isCurrent = row.item.isCurrent,
                                        isLocated = row.item.isLocated,
                                        onClick = row.item.onClick,
                                        showProvinceBadge = false,
                                        isCounty = true,
                                        isUnreachable = row.item.isUnreachable,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                                    )

                                    is CityPickerRowModel.PrefectureHeader -> PrefectureHeaderRow(row.name, row.province)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
