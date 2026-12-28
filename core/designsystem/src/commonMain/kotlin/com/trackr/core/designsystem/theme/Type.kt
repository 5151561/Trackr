package com.trackr.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * M3 Typography 之外的三个扩展字号（M3 的 Typography 不能加字段，所以单独一组，
 * 通过 `MaterialTheme.typography.eta` / `.item` / `.monoLabel` 读取）。其余用 M3 默认。
 */
@Immutable
data class TrackrTypography(
    /** 线路页、追踪卡的大数字：40sp Bold，等宽数字。 */
    val eta: TextStyle,
    /** 列表主行：15sp SemiBold。 */
    val item: TextStyle,
    /** 紧凑英文/数字徽标（如 LIVE、LEG 01、3 STOPS）：11sp 等宽数字。 */
    val monoLabel: TextStyle = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.8.sp,
        fontFeatureSettings = "tnum",
    ),
)

internal val StandardTrackrTypography = TrackrTypography(
    eta = TextStyle(
        fontSize = 40.sp,
        lineHeight = 44.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp,
        fontFeatureSettings = "tnum",
    ),
    item = TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
    ),
)

internal val StandardTypography = Typography()

val LocalTrackrTypography = staticCompositionLocalOf { StandardTrackrTypography }

/** 大数字（到站分钟数等）。 */
val Typography.eta: TextStyle
    @Composable
    @ReadOnlyComposable
    get() = LocalTrackrTypography.current.eta

/** 列表主行。 */
val Typography.item: TextStyle
    @Composable
    @ReadOnlyComposable
    get() = LocalTrackrTypography.current.item

/** 英文/数字徽标与状态微标签。 */
val Typography.monoLabel: TextStyle
    @Composable
    @ReadOnlyComposable
    get() = LocalTrackrTypography.current.monoLabel
