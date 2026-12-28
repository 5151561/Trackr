package com.trackr.ui.screens.routedetail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.dashboard.DashChip
import com.trackr.core.designsystem.component.dashboard.DashRow
import com.trackr.core.designsystem.component.dashboard.DashTile
import com.trackr.core.designsystem.component.dashboard.DashTitle
import com.trackr.core.designsystem.component.dashboard.InstrumentLabel
import com.trackr.core.designsystem.component.dashboard.MatrixMetric
import com.trackr.core.designsystem.component.dashboard.SignalDot
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_check
import com.trackr.core.designsystem.resources.ic_chevron_right
import com.trackr.core.designsystem.resources.ic_plus
import com.trackr.core.designsystem.resources.ic_walk
import com.trackr.core.designsystem.theme.TrackrTheme
import org.jetbrains.compose.resources.vectorResource

@Composable
internal fun RouteDetailDashboard(
    model: RouteDetailContentModel,
    padding: PaddingValues,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(
            start = 16.dp,
            top = padding.calculateTopPadding() + 4.dp,
            end = 16.dp,
            bottom = padding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 顶部路线链摘要条
        item(key = "dash_meta", contentType = "route_meta") {
            DashRow(Modifier.fillMaxWidth().padding(horizontal = 4.dp), gap = 8) {
                Box(
                    Modifier
                        .size(6.dp)
                        .background(MaterialTheme.colorScheme.onSurface, CircleShape)
                )
                InstrumentLabel(
                    text = model.chainLabel,
                    modifier = Modifier.weight(1f),
                    size = 11
                )
                if (model.rightTag.isNotBlank()) {
                    InstrumentLabel(text = model.rightTag, size = 10)
                }
            }
        }

        // 进行中追踪主磁贴（反色 Hero）
        model.tracking?.let { tracking ->
            item(key = "dash_tracking", contentType = "route_tracking") {
                RouteTrackingHeroTile(model = tracking)
            }
        }

        // 分段 Bento 磁贴 + 段间圆点换乘连接
        model.legs.forEach { leg ->
            item(key = "dash_leg_${leg.legIndex}", contentType = "route_leg") {
                DashLegTile(leg = leg)
            }
            leg.transferAfter?.let { transfer ->
                item(key = "dash_transfer_${leg.legIndex}", contentType = "route_walk") {
                    DashTransferDivider(transfer = transfer)
                }
            }
        }
    }
}

@Composable
private fun RouteTrackingHeroTile(
    model: RouteTrackingCardModel,
) {
    val ink = MaterialTheme.colorScheme.inverseOnSurface
    val muted = ink.copy(alpha = 0.68f)

    DashTile(inverse = true, padding = 18, gap = 10) {
        DashRow {
            SignalDot(TrackrTheme.colors.inverseAccent)
            InstrumentLabel(
                text = model.legCode,
                color = ink,
                size = 11
            )
            Spacer(Modifier.weight(1f))
            InstrumentLabel(
                text = model.progressText,
                color = muted,
                size = 10
            )
        }
        DashRow(gap = 12) {
            MatrixMetric(value = model.bentoMetric, size = 36, modifier = Modifier.weight(1f), color = ink)
            Column(horizontalAlignment = Alignment.End) {
                if (model.targetStopName != null && model.stopsRemainingText != null) {
                    DashTitle(
                        text = model.targetStopName,
                        size = 14,
                        color = ink
                    )
                    InstrumentLabel(
                        text = model.stopsRemainingText,
                        color = muted,
                        size = 10
                    )
                }
            }
        }
        HorizontalDivider(color = ink.copy(alpha = 0.14f))
        InstrumentLabel(text = model.summaryText, color = muted, size = 11)
        val boardChoiceLabel = model.boardChoiceLabel
        val onChoose = model.onChooseBoardedBus
        if (boardChoiceLabel != null && onChoose != null) {
            Button(
                onClick = onChoose,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(boardChoiceLabel)
            }
        }
    }
}

@Composable
private fun DashLegTile(
    leg: RouteLegModel,
) {
    val colors = MaterialTheme.colorScheme

    DashTile(padding = 16, gap = 12) {
        // 顶部段号点阵胶囊 + 角色 + 站数
        DashRow(gap = 8) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (leg.isFirst) colors.inverseSurface else colors.surfaceVariant)
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) {
                MatrixMetric(
                    value = leg.legCode,
                    size = 13,
                    color = if (leg.isFirst) colors.inverseOnSurface else colors.onSurface
                )
            }
            InstrumentLabel(
                text = leg.bentoRoleLabel,
                modifier = Modifier.weight(1f),
                size = 10
            )
            leg.stopsCountText?.let { countText ->
                InstrumentLabel(text = countText, size = 10)
            }
        }

        // 上车站名
        DashRow(gap = 10, modifier = Modifier.padding(horizontal = 2.dp)) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .border(2.5.dp, colors.onSurface, CircleShape)
            )
            DashTitle(text = leg.fromStopName, size = 16, modifier = Modifier.weight(1f))
        }

        // 候选线路列表
        if (leg.candidates.isEmpty()) {
            InstrumentLabel(text = leg.noCandidatesLabel, size = 12)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                leg.candidates.forEach { candidate ->
                    DashCandidateRow(candidate = candidate)
                }
            }
        }

        // 添加候选线胶囊
        DashRow(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.surfaceVariant)
                .clickable(role = Role.Button, onClick = leg.onAddLine)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            gap = 4
        ) {
            Icon(
                imageVector = vectorResource(Res.drawable.ic_plus),
                contentDescription = null,
                tint = colors.onSurface,
                modifier = Modifier.size(14.dp)
            )
            InstrumentLabel(
                text = leg.moreLinesLabel,
                color = colors.onSurface,
                size = 11
            )
        }

        // 下车站凹槽条 + 换下车站胶囊
        DashRow(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(colors.background)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            gap = 10
        ) {
            Column(modifier = Modifier.weight(1f)) {
                InstrumentLabel(text = leg.alightHeaderText, size = 9)
                Spacer(Modifier.height(2.dp))
                DashTitle(
                    text = leg.alightStopText,
                    size = 13,
                    color = colors.onSurface
                )
            }
            val changeLabel = leg.changeAlightStopLabel
            val onChange = leg.onChangeAlightStop
            if (changeLabel != null && onChange != null) {
                DashChip(
                    label = changeLabel,
                    modifier = Modifier.testTag("btn_change_alight_${leg.legIndex}"),
                    size = 11,
                    background = colors.surface,
                    ink = colors.onSurface,
                    onClick = onChange
                )
            }
        }
    }
}

@Composable
private fun DashCandidateRow(
    candidate: RouteCandidateModel,
) {
    val colors = MaterialTheme.colorScheme
    val container = if (candidate.selected) colors.inverseSurface else colors.background
    val ink = if (candidate.selected) colors.inverseOnSurface else colors.onSurface
    val muted = if (candidate.selected) colors.inverseOnSurface.copy(alpha = 0.68f) else colors.onSurfaceVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(container)
            .clickable(onClick = candidate.onClick)
            .semantics { this.selected = candidate.selected }
            .padding(horizontal = 14.dp, vertical = if (candidate.selected) 12.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 勾选指示圆
        if (candidate.selected) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .background(ink, CircleShape)
                    .semantics { contentDescription = candidate.selectionDescription },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = vectorResource(Res.drawable.ic_check),
                    contentDescription = null,
                    tint = container,
                    modifier = Modifier.size(13.dp)
                )
            }
        } else {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .border(1.5.dp, colors.outline, CircleShape)
                    .semantics { contentDescription = candidate.selectionDescription }
            )
        }

        // 线路名
        Text(
            text = candidate.lineName,
            fontSize = if (candidate.selected) 15.sp else 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        // 中间实时副状态（即将进站配信号红点）
        Row(
            modifier = Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (candidate.isApproaching) {
                SignalDot(
                    color = if (candidate.selected) TrackrTheme.colors.inverseAccent else colors.secondary
                )
            }
            if (candidate.bentoSubStatus.isNotBlank()) {
                InstrumentLabel(text = candidate.bentoSubStatus, color = muted, size = 11)
            }
        }

        // 右侧点阵倒计时 + 详情箭头
        candidate.bentoMetric?.let { metric ->
            MatrixMetric(
                value = metric,
                size = if (candidate.selected) 17 else 15,
                color = ink
            )
        }
        Icon(
            imageVector = vectorResource(Res.drawable.ic_chevron_right),
            contentDescription = candidate.lineDetailDescription,
            tint = muted,
            modifier = Modifier
                .size(18.dp)
                .clickable(onClick = candidate.onOpenLine)
        )
    }
}

@Composable
private fun DashTransferDivider(transfer: RouteTransferModel) {
    val colors = MaterialTheme.colorScheme

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TransferDots()
        DashRow(
            modifier = Modifier
                .clip(CircleShape)
                .background(colors.surfaceVariant)
                .padding(horizontal = 12.dp, vertical = 5.dp),
            gap = 5
        ) {
            Icon(
                imageVector = vectorResource(Res.drawable.ic_walk),
                contentDescription = null,
                tint = colors.onSurfaceVariant,
                modifier = Modifier.size(13.dp)
            )
            InstrumentLabel(text = transfer.bentoLabel, color = colors.onSurfaceVariant, size = 10)
        }
        TransferDots()
    }
}

@Composable
private fun TransferDots() {
    val dotColor = MaterialTheme.colorScheme.outline
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(3) {
            Box(Modifier.size(4.dp).background(dotColor, CircleShape))
        }
    }
}
