package com.trackr.core.designsystem.component.dashboard

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.icon.PixelIconPack
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.IconPackStyle

val DashboardBarHeight = 54.dp

enum class DashboardTab { Bus, Route, Timer, Me }

/** 底栏和外观预览共用图文与选中态。点击和导航语义由实际底栏提供。 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DashboardTabContent(tab: DashboardTab, selected: Boolean, modifier: Modifier = Modifier, label: String? = null) {
    val ink = MaterialTheme.colorScheme.inverseOnSurface
    val motion = TrackrTheme.motion
    val animateTab = motion.microMotionEnabled && !motion.reducedMotion
    val tint by animateColorAsState(
        targetValue = if (selected) ink else ink.copy(alpha = .56f),
        animationSpec = if (animateTab) MaterialTheme.motionScheme.fastEffectsSpec() else snap(),
        label = "dashboard_tab_tint_${tab.name}",
    )
    val accent = TrackrTheme.colors.inverseAccent
    Column(
        modifier.height(DashboardBarHeight),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    ) {
        if (TrackrTheme.resolved.iconPack == IconPackStyle.PixelDotMatrix) {
            val glyph = when (tab) {
                DashboardTab.Bus -> PixelIconPack.busGlyph
                DashboardTab.Route -> PixelIconPack.routeGlyph
                DashboardTab.Timer -> PixelIconPack.timerGlyph
                DashboardTab.Me -> PixelIconPack.meGlyph
            }
            Canvas(Modifier.size(22.dp)) {
                glyph.forEachCell(size.width, size.height, selected) { x, y, radius, lit ->
                    drawCircle(if (lit) accent else tint, radius * if (lit) 1.42f else 1f, Offset(x, y))
                }
            }
        } else {
            val detail = if (selected) Modifier.vectorAccent(tab, accent) else Modifier
            val icons = TrackrTheme.icons
            when (tab) {
                DashboardTab.Bus -> icons.Bus(null, detail, tint, 22.dp)
                DashboardTab.Route -> icons.Route(null, detail, tint, 22.dp)
                DashboardTab.Timer -> icons.Timer(null, detail, tint, 22.dp)
                DashboardTab.Me -> icons.Me(null, detail, tint, 22.dp)
            }
        }
        Text(
            tab.name.uppercase(),
            modifier = if (label == null) Modifier else Modifier.semantics { contentDescription = label },
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.sp, lineHeight = 10.sp, fontFamily = FontFamily.Monospace, letterSpacing = .9.sp
            ),
            color = tint,
            maxLines = 1,
        )
    }
}

// 与线性图标资源的 24 × 24 视口对齐，只给车灯、转向箭头、指针和眼睛着色。
private fun Modifier.vectorAccent(tab: DashboardTab, color: Color) = drawWithContent {
    drawContent()
    scale(size.width / 24f, pivot = Offset.Zero) {
        when (tab) {
            DashboardTab.Bus -> {
                drawCircle(color, 1.6f, Offset(7.5f, 15.5f))
                drawCircle(color, 1.6f, Offset(16.5f, 15.5f))
            }
            DashboardTab.Route -> drawPath(Path().apply {
                moveTo(8f, 15f)
                lineTo(8f, 10f)
                lineTo(14f, 10f)
                lineTo(14f, 7.5f)
                lineTo(17.5f, 11f)
                lineTo(14f, 14.5f)
                lineTo(14f, 12f)
                lineTo(10f, 12f)
                lineTo(10f, 15f)
                close()
            }, color)
            DashboardTab.Timer -> {
                drawLine(color, Offset(12f, 7f), Offset(12f, 12.5f), 2f, StrokeCap.Round)
                drawLine(color, Offset(12f, 12.5f), Offset(16.5f, 15.5f), 2f, StrokeCap.Round)
            }
            DashboardTab.Me -> {
                drawCircle(color, 1f, Offset(10.5f, 8.5f))
                drawCircle(color, 1f, Offset(13.5f, 8.5f))
            }
        }
    }
}
