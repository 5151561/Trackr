package com.trackr.ui.screens.me

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.dashboard.*
import com.trackr.core.designsystem.resources.Res as DsRes
import com.trackr.core.designsystem.resources.transit_code
import com.trackr.core.designsystem.theme.ResolvedTheme
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.CardLayoutStyle
import com.trackr.core.model.RouteRailStyle
import com.trackr.core.model.TabBarStyle
import com.trackr.feature.me.resources.*
import org.jetbrains.compose.resources.stringResource

/** 共用 Material 预览中的站点和班次样例。这里只展示效果，不发起追踪或出码。 */
@Composable
internal fun DashboardPreview(resolved: ResolvedTheme) {
    val colors = MaterialTheme.colorScheme
    val layout = resolved.specs.layout
    val tile = layout.cardLayout == CardLayoutStyle.BentoTiles
    val floating = resolved.tabBar == TabBarStyle.FloatingCapsule
    DashTile(color = colors.surfaceVariant, padding = 14) {
        DashRow {
            InstrumentLabel("LIVE PREVIEW", Modifier.weight(1f), size = 11)
            val summary = listOf(resolved.baseStyle.name.uppercase(), if (tile) "TILE" else "LIST",
                if (floating) "FLOAT" else "DOCK").joinToString(" · ")
            InstrumentLabel(summary, Modifier.testTag("theme_preview_subtitle"), colors.onSurface, 11)
        }
        DashTile(inverse = tile, padding = 14, gap = 9) {
            val ink = LocalContentColor.current
            val muted = ink.copy(alpha = .72f)
            DashRow {
                SignalDot(if (tile) TrackrTheme.colors.inverseAccent else colors.secondary)
                DashTitle(stringResource(Res.string.theme_preview_stop), Modifier.weight(1f), 14)
                DashChip(stringResource(Res.string.theme_preview_favorites), background = ink.copy(alpha = .1f), ink = ink)
            }
            DashRow {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    DashTitle("M204", size = 18)
                    InstrumentLabel(stringResource(Res.string.theme_preview_towards), color = muted, size = 11)
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    MatrixMetric("2 MIN", 24)
                    InstrumentLabel(stringResource(Res.string.theme_preview_arriving) + " · " + stringResource(Res.string.theme_preview_one_stop), color = muted, size = 11)
                }
            }
            PreviewRail(layout.routeRail)
            if (!tile) {
                HorizontalDivider(color = colors.surfaceVariant)
                LastDeparture()
            }
        }
        if (tile) DashTile(padding = 14) { LastDeparture() }
        DashRow {
            Box(Modifier.weight(1f).background(colors.inverseSurface, CircleShape).heightIn(min = 38.dp),
                contentAlignment = Alignment.Center) {
                DashRow {
                    SignalDot(TrackrTheme.colors.inverseAccent)
                    DashTitle(stringResource(Res.string.theme_preview_track), size = 13, color = colors.inverseOnSurface)
                }
            }
            Box(Modifier.weight(1f).background(colors.surface, CircleShape).heightIn(min = 38.dp),
                contentAlignment = Alignment.Center) {
                DashRow {
                    TrackrTheme.icons.Qr(null, size = 16.dp)
                    DashTitle(stringResource(DsRes.string.transit_code), size = 13)
                }
            }
        }
        if (floating) {
            Row(Modifier.fillMaxWidth().testTag("theme_preview_floating_tab_bar")
                .background(colors.inverseSurface, CircleShape).padding(horizontal = 12.dp)) {
                DashboardTab.entries.forEach { tab ->
                    DashboardTabContent(tab, selected = tab == DashboardTab.Bus, modifier = Modifier.weight(1f))
                }
            }
        } else {
            PreviewDock()
        }
    }
}

@Composable
private fun LastDeparture() {
    DashRow {
        DashTitle(stringResource(Res.string.theme_preview_other), Modifier.weight(1f), 13)
        InstrumentLabel(stringResource(Res.string.theme_preview_last), color = TrackrTheme.colors.warn, size = 11)
    }
}

@Composable
private fun PreviewRail(style: RouteRailStyle) {
    val ink = LocalContentColor.current
    val accent = if (TrackrTheme.layout.cardLayout == CardLayoutStyle.BentoTiles)
        TrackrTheme.colors.inverseAccent else MaterialTheme.colorScheme.secondary
    DashRow(Modifier.testTag("theme_preview_rail_${style.name}")) {
        TrackrTheme.icons.Bus(null, size = 16.dp)
        Canvas(Modifier.weight(1f).height(14.dp)) {
            val step = (size.width - 12.dp.toPx()) / 4
            val start = Offset(6.dp.toPx(), center.y)
            val line = ink.copy(alpha = .44f)
            if (style == RouteRailStyle.DottedMatrix) {
                repeat(4) { segment ->
                    for (dot in 1..7) {
                        drawCircle(line, 1.3.dp.toPx(), start + Offset(step * (segment + dot / 8f), 0f))
                    }
                }
            } else {
                drawLine(line, start, start + Offset(step * 4, 0f), 2.dp.toPx())
            }
            repeat(5) { i ->
                val point = start + Offset(step * i, 0f)
                if (i == 1) drawCircle(accent.copy(alpha = .24f), 7.dp.toPx(), point)
                drawCircle(if (i == 1) accent else ink, 3.5.dp.toPx(), point)
            }
        }
    }
}

@Composable
private fun PreviewDock() {
    val colors = MaterialTheme.colorScheme
    val icons = TrackrTheme.icons
    Row(Modifier.fillMaxWidth().testTag("theme_preview_classic_tab_bar")
        .background(colors.surface, RoundedCornerShape(12.dp)).padding(vertical = 6.dp)) {
        DashboardTab.entries.forEach { tab ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val active = tab == DashboardTab.Bus
                Box(Modifier.width(48.dp).height(26.dp)
                    .background(if (active) colors.secondaryContainer else colors.surface, CircleShape), Alignment.Center) {
                    when (tab) {
                        DashboardTab.Bus -> icons.Bus(null, size = 18.dp)
                        DashboardTab.Route -> icons.Route(null, size = 18.dp)
                        DashboardTab.Timer -> icons.Timer(null, size = 18.dp)
                        DashboardTab.Me -> icons.Me(null, size = 18.dp)
                    }
                }
                val label = when (tab) {
                    DashboardTab.Bus -> Res.string.theme_preview_bus
                    DashboardTab.Route -> Res.string.theme_preview_route
                    DashboardTab.Timer -> Res.string.theme_preview_timer
                    DashboardTab.Me -> Res.string.theme_preview_me
                }
                InstrumentLabel(stringResource(label), size = 11)
            }
        }
    }
}
