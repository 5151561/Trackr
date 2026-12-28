package com.trackr.ui.screens.routeplan.panel

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.component.TrackrSurfaceCard
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.ui.screens.routeplan.RouteSchemeTrackingModel

/** 规划页追踪状态条："第 1/2 程 · 等车 · 4 分钟" + 我已上车 / 结束 */
@Composable
internal fun TrackingStatusBar(
    model: RouteSchemeTrackingModel,
    modifier: Modifier = Modifier
) {
    val inverted = TrackrTheme.specs.surface.useInvertedHeroSurface
    val containerColor = if (inverted) MaterialTheme.colorScheme.inverseSurface else MaterialTheme.colorScheme.primaryContainer
    val contentColor = if (inverted) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onPrimaryContainer
    TrackrSurfaceCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("tracking_status_bar"),
        containerColor = containerColor,
        contentColor = contentColor,
        contentPadding = PaddingValues(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = model.statusText,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                color = contentColor,
                modifier = Modifier
                    .weight(1f)
                    .testTag("tracking_status_text")
            )
            if (model.canConfirmBoarded) {
                FilledTonalButton(
                    onClick = model.onConfirmBoarded,
                    modifier = Modifier.testTag("btn_plan_confirm_boarded")
                ) {
                    Text(model.boardedLabel)
                }
            }
            Button(
                onClick = model.onStopTracking,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ),
                modifier = Modifier.testTag("btn_plan_stop_tracking")
            ) {
                Text(model.endLabel)
            }
        }
    }
}
