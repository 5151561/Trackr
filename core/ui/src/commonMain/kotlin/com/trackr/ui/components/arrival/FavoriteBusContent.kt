package com.trackr.ui.components.arrival

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.dashboard.*
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.item

/** 首页与设置预览共用内容。点击、共享元素的来源及集合跨度由宿主提供。 */
@Composable
fun RowScope.FavoriteBusRowContent(
    lineName: String,
    boardText: String,
    direction: String,
    arrival: ArrivalUi,
    badgeModifier: Modifier = Modifier,
) {
    LineBadge(name = lineName, modifier = badgeModifier)
    Spacer(modifier = Modifier.width(TrackrTheme.dimens.spaceM))
    Column(modifier = Modifier.weight(1f)) {
        Text(text = boardText, style = MaterialTheme.typography.item, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            text = direction,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
    Spacer(modifier = Modifier.width(TrackrTheme.dimens.spaceS))
    ArrivalTrailing(arrival = arrival)
}

@Composable
fun ColumnScope.FavoriteBusTileContent(
    lineName: String,
    stopName: String,
    direction: String,
    arrival: ArrivalUi,
    metric: String,
    accent: Color? = null,
    badgeModifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.weight(1f)) {
            TileBadge(
                text = lineName,
                background = colors.inverseSurface,
                ink = colors.inverseOnSurface,
                modifier = badgeModifier,
            )
        }
        accent?.let { SignalDot(it) }
        InstrumentLabel("BUS")
    }
    Column(Modifier.padding(vertical = 6.dp)) {
        TileName(stopName)
        Text(direction, fontSize = 12.sp, lineHeight = 17.sp, color = colors.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (metric == "NOW") SignalDot()
        MatrixMetric(metric, 22, description = arrival.big)
    }
}

@Composable
fun TileName(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun TileBadge(
    text: String,
    background: Color = MaterialTheme.colorScheme.background,
    ink: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier,
) {
    InstrumentLabel(text, modifier.background(background, CircleShape).padding(horizontal = 10.dp, vertical = 2.dp),
        color = ink, size = 11)
}
