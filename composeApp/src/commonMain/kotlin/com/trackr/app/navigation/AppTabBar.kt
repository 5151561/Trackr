package com.trackr.app.navigation

import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.navigation.ScreenKey

/** 平台注入的底栏。选择状态由 Navigator 持有，原生控件只上报点击。 */
internal interface AppTabBar {
    val collapsesOnScroll: Boolean
    val initialContentHeight: Dp
    /** 是否支持根级 Compose 全屏快照捕获；原生视图（如 iOS UIKitView）返回 false 自动降级为直接切换。 */
    val supportsThemeSnapshot: Boolean get() = true

    @Composable
    fun Content(
        tabs: List<ScreenKey>,
        selected: ScreenKey,
        onSelect: (ScreenKey) -> Unit,
        modifier: Modifier,
    )
}

@Composable
internal fun AppTabIcon(
    key: ScreenKey,
    contentDescription: String?,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
) {
    val icons = TrackrTheme.icons
    when (key) {
        ScreenKey.Home -> icons.Bus(contentDescription, tint = tint, size = size)
        ScreenKey.RoutePlan -> icons.Route(contentDescription, tint = tint, size = size)
        ScreenKey.Reminders -> icons.Timer(contentDescription, tint = tint, size = size)
        ScreenKey.More -> icons.Me(contentDescription, tint = tint, size = size)
        else -> error("$key 不是顶层页签")
    }
}
