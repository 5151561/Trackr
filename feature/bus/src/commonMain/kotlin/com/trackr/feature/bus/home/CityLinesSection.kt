package com.trackr.feature.bus.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.TrackrSurfaceCard
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.item
import com.trackr.feature.bus.resources.Res as BusRes
import com.trackr.feature.bus.resources.bus_city_lines_count
import com.trackr.feature.bus.resources.bus_city_lines_title
import com.trackr.ui.layout.fullWidthItem
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/** 「本城线路」折叠时显示几条；超过才出现底部「展开全部 / 收起」 */
internal const val COLLAPSED_CITY_LINES_LIMIT = 3

/**
 * 「本城线路」：当数据源支持 `listAllLines` 能力（适合线路不多的城市）时，
 * 排在「附近」下面，默认只显示前 [COLLAPSED_CITY_LINES_LIMIT] 条，点底部按钮展开全部；不支持时这块不出现。
 *
 * @param expanded 展开了没有（界面状态，由页面记着，换城市后回到折叠）
 */
internal fun LazyGridScope.cityLinesSection(
    state: BusHomeUiState,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onEvent: (BusHomeEvent) -> Unit
) {
    if (state.cityLines.isEmpty() && !state.isLoadingCityLines) return

    fullWidthItem(key = "city_lines_header", contentType = "section_header") {
        SectionHeader(
            title = stringResource(BusRes.string.bus_city_lines_title) +
                " · " + stringResource(BusRes.string.bus_city_lines_count, state.cityLines.size)
        )
    }

    if (state.cityLines.isEmpty()) {
        fullWidthItem(key = "city_lines_loading", contentType = "loading") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) { CircularProgressIndicator(strokeWidth = 3.dp) }
        }
        return
    }

    val canCollapse = state.cityLines.size > COLLAPSED_CITY_LINES_LIMIT
    val visibleLines = if (canCollapse && !expanded) {
        state.cityLines.take(COLLAPSED_CITY_LINES_LIMIT)
    } else {
        state.cityLines
    }
    items(
        items = visibleLines,
        span = { GridItemSpan(maxLineSpan) },
        key = { it.key },
        contentType = { "city_line" }
    ) { line ->
        CityLineRow(line = line, onClick = { onEvent(BusHomeEvent.OpenLine(line.open)) })
    }

    if (canCollapse) {
        fullWidthItem(key = "city_lines_expand_toggle", contentType = "fav_expand_toggle") {
            SectionExpandToggle(
                expanded = expanded,
                hiddenCount = state.cityLines.size - COLLAPSED_CITY_LINES_LIMIT,
                tag = BusHomeTags.CITY_LINES_EXPAND_TOGGLE,
                onClick = onToggleExpanded
            )
        }
    }
}

@Composable
private fun CityLineRow(line: CityLineUi, onClick: () -> Unit) {
    val dimens = TrackrTheme.dimens
    TrackrSurfaceCard(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.surface,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = dimens.screenPadding)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = dimens.cardPadding, vertical = dimens.spaceM),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = line.lineName,
                    style = MaterialTheme.typography.item,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (line.startStop.isNotBlank() || line.endStop.isNotBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (line.isBidirectional) {
                            "${line.startStop} ⇄ ${line.endStop}"
                        } else {
                            "${line.startStop} → ${line.endStop}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = vectorResource(Res.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

