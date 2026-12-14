package com.trackr.feature.bus.citypicker

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.dashboard.*
import com.trackr.core.designsystem.resources.*
import com.trackr.core.model.*
import org.jetbrains.compose.resources.vectorResource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import com.trackr.core.designsystem.component.TrackrBottomSheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CityDirectory(
    current: TransitCity, located: TransitCity?, province: String, cities: List<TransitCity>, query: String,
    search: (String) -> Unit, selectProvince: (String) -> Unit, select: (TransitCity) -> Unit,
    relocate: () -> Unit, dismiss: () -> Unit, modifier: Modifier,
    offline: Set<String>, recent: List<TransitCity>, hot: List<TransitCity>?
) {
    val colors = MaterialTheme.colorScheme
    val groups = remember(cities) {
        val grouped = cities.groupBy { it.province.ifBlank { ProvinceCityCatalog.inferProvince(it.cityName) } }
        (ProvinceCityCatalog.PROVINCE_ORDER + grouped.keys).distinct().filter { it in grouped }
            .associateWith { grouped.getValue(it) }
    }
    val active = province.takeIf { it in groups } ?: groups.keys.firstOrNull()
    val rows = remember(active, groups) { buildCityPickerRows(groups[active].orEmpty()) }
    val history = remember(recent, cities) {
        recent.mapNotNull { previous -> cities.firstOrNull { it.matchesCity(previous) } }
    }
    val results = remember(query, cities) {
        val q = query.trim()
        if (q.isEmpty()) emptyList() else cities.filter {
            it.cityName.contains(q, true) || it.pinyin.contains(q, true) ||
                it.effectivePrefecture.orEmpty().contains(q, true) ||
                it.province.ifBlank { ProvinceCityCatalog.inferProvince(it.cityName, it.mygolbsCityCode) }.contains(q, true)
        }
    }
    @Composable
    fun City(city: TransitCity, region: Boolean = false) {
        val selected = city.matchesCity(current)
        val gps = city.matchesCity(located)
        val unreachable = city.cityName in offline
        val fg = if (selected) colors.inverseOnSurface else colors.onSurface
        DashRow(Modifier.padding(start = if (city.isCountyLevel) 12.dp else 0.dp).fillMaxWidth()
            .clip(RoundedCornerShape(20.dp)).background(if (selected) colors.inverseSurface else colors.surfaceContainer)
            .clickable { select(city) }.heightIn(min = 50.dp).padding(horizontal = 14.dp, vertical = 8.dp), 5) {
            if (selected) SignalDot()
            Text(city.cityName, Modifier.weight(1f), color = fg, fontWeight = FontWeight.Medium,
                fontSize = 15.sp, lineHeight = 19.sp)
            if (unreachable) DashChip("OFFLINE", size = 9, ink = colors.error)
            if (selected || gps) {
                if (selected) DashChip("当前", size = 9, background = fg.copy(alpha = .1f), ink = fg)
                if (gps) DashChip("定位", size = 9, background = fg.copy(alpha = .1f), ink = fg)
            } else if (!unreachable) {
                InstrumentLabel(if (region) city.prefectureTrail().ifBlank { city.province } else city.pinyin.uppercase(),
                    Modifier.widthIn(max = 96.dp))
            }
        }
    }
    TrackrBottomSheet(onDismissRequest = dismiss, modifier = modifier, containerColor = colors.background,
        dragHandle = { Box(Modifier.padding(vertical = 12.dp).size(40.dp, 4.dp)
            .background(colors.onSurfaceVariant.copy(alpha = .3f), CircleShape)) }) {
        Column(Modifier.fillMaxHeight(.935f).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            DashRow {
                Column(Modifier.weight(1f)) {
                    DashTitle("选择城市", size = 22)
                    InstrumentLabel("CITY DIRECTORY · ${cities.size} CITIES", Modifier.padding(top = 4.dp))
                }
                DashIcon(Res.drawable.ic_close, "关闭", onClick = dismiss)
            }
            BasicTextField(query, search, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.onSurface)) { field ->
                DashRow(Modifier.clip(CircleShape).background(colors.surface).heightIn(min = 48.dp)
                    .padding(horizontal = 16.dp), 10) {
                    Icon(vectorResource(Res.drawable.ic_search), "搜索", Modifier.size(18.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) Text("搜索城市名、拼音或省份…", color = colors.onSurfaceVariant, fontSize = 14.sp)
                        field()
                    }
                    if (query.isNotEmpty()) DashIcon(Res.drawable.ic_close, "清空", size = 36) { search("") }
                }
            }
            if (query.isNotBlank()) {
                InstrumentLabel("RESULTS · ${results.size} 个结果")
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(results, key = { it.uniqueKey }) { City(it, true) }
                }
            } else {
                DashRow(gap = 10) {
                    DashTile(Modifier.weight(1f), inverse = true, padding = 14,
                        onClick = { if (located != null) select(located) else relocate() }) {
                        DashRow {
                            Column(Modifier.weight(1f)) {
                                DashRow(gap = 4) {
                                    SignalDot()
                                    InstrumentLabel("GPS LOCATED", color = colors.inverseOnSurface.copy(alpha = .75f), size = 9)
                                }
                                DashTitle(located?.cityName ?: "重新定位", Modifier.padding(top = 4.dp), 18)
                            }
                            DashIcon(Res.drawable.ic_my_location, "重新定位", size = 36, inverse = true,
                                color = colors.inverseOnSurface.copy(alpha = .1f), onClick = relocate)
                        }
                    }
                    DashTile(Modifier.weight(1f), padding = 14, gap = 4) {
                        InstrumentLabel("CURRENTLY ACTIVE", size = 9)
                        DashRow {
                            DashTitle(current.cityName, Modifier.weight(1f), 18)
                            MatrixMetric(current.cityId, 14, Modifier.widthIn(max = 65.dp), color = colors.onSurfaceVariant)
                        }
                    }
                }
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LazyColumn(Modifier.fillMaxWidth(.27f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(groups.keys.toList(), key = { it }) { name ->
                            val selected = name == active
                            DashRow(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .background(if (selected) colors.inverseSurface else colors.surfaceContainer)
                                .clickable { selectProvince(name) }.heightIn(min = 40.dp).padding(horizontal = 10.dp), 3) {
                                Text(name, Modifier.weight(1f), fontSize = 13.sp, lineHeight = 17.sp,
                                    color = if (selected) colors.inverseOnSurface else colors.onSurfaceVariant)
                                InstrumentLabel(groups.getValue(name).size.toString(), size = 9,
                                    color = if (selected) colors.inverseOnSurface else colors.onSurfaceVariant)
                            }
                        }
                    }
                    key(active) {
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(rows, key = { it.key }) {
                                when (it) {
                                    is CityPickerRow.City -> City(it.city)
                                    is CityPickerRow.County -> City(it.city)
                                    is CityPickerRow.PrefectureHeader -> InstrumentLabel(it.name)
                                }
                            }
                            val more = history.ifEmpty { (hot ?: cities.filter { it.isHot }).filterNot { it in groups[active].orEmpty() }.take(8) }
                            if (more.isNotEmpty()) {
                                item { InstrumentLabel(if (history.isEmpty()) "HOT · 热门城市" else "RECENT · 最近切换",
                                    Modifier.padding(top = 10.dp)) }
                                items(more) { City(it, true) }
                            }
                        }
                    }
                }
            }
        }
    }
}
