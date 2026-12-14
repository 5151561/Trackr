package com.trackr.core.designsystem.theme.specs

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trackr.core.model.CardLayoutStyle
import com.trackr.core.model.RouteRailStyle

/** 主信息卡（追踪/到站 Hero 卡）的渲染形态 */
enum class HeroStyle {
    Standard,
    Matrix,
}

/** 卡片与容器表面规格 */
@Immutable
data class SurfaceSpec(
    val cardCornerRadius: Dp = 16.dp,
    val cardBorderWidth: Dp = 0.dp,
    val tonalElevation: Dp = 0.dp,
    val useInvertedHeroSurface: Boolean = false,
)

/** 基础交互控件规格（如开关） */
@Immutable
data class ControlSpec(
    val useNativeMaterialSwitch: Boolean = true,
    val switchTrackWidth: Dp = 52.dp,
    val switchTrackHeight: Dp = 32.dp,
    val switchAccentDot: Boolean = false,
)

/** 页面排版与卡片列数独立，切换单列时保留主题的顶栏、追踪卡和快捷入口。 */
enum class PageStyle { Standard, Dashboard }

/** 布局语义规格 */
@Immutable
data class LayoutSpec(
    val cardLayout: CardLayoutStyle = CardLayoutStyle.StandardList,
    val routeRail: RouteRailStyle = RouteRailStyle.ContinuousLine,
    val heroStyle: HeroStyle = HeroStyle.Standard,
    val pageStyle: PageStyle = PageStyle.Standard,
)

/** 业务动效规格（覆盖公交车标推进、换向旋转与常规过渡） */
@Immutable
data class TrackrMotionSpec(
    val busMovementDamping: Float = Spring.DampingRatioLowBouncy,
    val busMovementStiffness: Float = Spring.StiffnessLow,
    val rotationDamping: Float = Spring.DampingRatioMediumBouncy,
    val rotationStiffness: Float = Spring.StiffnessLow,
    val transitionDurationMillis: Int = 280,
) {
    fun <T> busChipSpring(): SpringSpec<T> = spring(
        dampingRatio = busMovementDamping,
        stiffness = busMovementStiffness,
    )

    fun <T> rotateSpring(): SpringSpec<T> = spring(
        dampingRatio = rotationDamping,
        stiffness = rotationStiffness,
    )
}

/** 聚合的语义规格入口，供 `TrackrTheme.specs` 暴露 */
@Immutable
data class TrackrDesignSpecs(
    val surface: SurfaceSpec = SurfaceSpec(),
    val controls: ControlSpec = ControlSpec(),
    val layout: LayoutSpec = LayoutSpec(),
    val motion: TrackrMotionSpec = TrackrMotionSpec(),
)
