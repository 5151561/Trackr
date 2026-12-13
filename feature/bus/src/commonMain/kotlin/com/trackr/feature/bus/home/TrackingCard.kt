package com.trackr.feature.bus.home

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.action_end
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.domain.arrival.ArrivalTone
import com.trackr.ui.components.arrival.ArrivalHeroTile
import org.jetbrains.compose.resources.stringResource

/**
 * 追踪卡（v3）：一项追踪一张 —— 同时追多条线时每张卡写自己那条线的到站，点卡片去这条线的线路页，
 * 点「结束」只停这一项（一起等里则是去掉这一条线）。
 *
 * 视觉形态由 `:core:ui` 的 [ArrivalHeroTile] 与 `:core:designsystem` 的 `TrackrHeroTile` 统一驱动，
 * 业务页面零皮肤判断。
 */
@Composable
internal fun TrackingCard(
    card: TrackingCardUi,
    onOpen: () -> Unit,
    onStop: () -> Unit,
) {
    val dimens = TrackrTheme.dimens
    val proximityDots = when (card.arrival.tone) {
        ArrivalTone.Go -> 5
        ArrivalTone.Normal -> 3
        ArrivalTone.Warn -> 2
        ArrivalTone.Mute -> 1
    }

    ArrivalHeroTile(
        title = card.title,
        arrival = card.arrival,
        detail = card.detail,
        onOpen = onOpen,
        actionLabel = stringResource(Res.string.action_end),
        onAction = onStop,
        modifier = Modifier
            .padding(horizontal = dimens.screenPadding)
            .testTag(BusHomeTags.TRACKING_CARD),
        actionModifier = Modifier.testTag(BusHomeTags.STOP_TRACKING),
        proximityDots = proximityDots,
    )
}
