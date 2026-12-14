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

/** 页面转场风格（由 `:composeApp` 桥接至 `:core:navigation`） */
enum class PageTransitionStyle {
    /** 柔和视差位移 + 淡入淡出（Material 默认） */
    SharedAxis,
    /** 短程干脆位移 + 快速淡入淡出（Nothing 等仪表盘主题） */
    SnappySlide,
    /** 纯柔和淡入淡出，减少大范围位移（长辈版等） */
    FadeOnly,
    /** 0ms 直切（系统弱动效 / 未来水墨屏） */
    Instant,
}

/** 主题切换过渡方式（预留给阶段 4 根级过渡容器验证与消费） */
enum class ThemeSwitchStyle {
    None,
    SnapshotCrossfade,
    CircularReveal,
}

/** 导航与壳层显隐动效规格 */
@Immutable
data class NavigationMotionSpec(
    val pageTransition: PageTransitionStyle = PageTransitionStyle.SharedAxis,
    val tabFadeThroughMillis: Int = 220,
    val tabEnterScale: Float = 0.96f,
    val pushDurationMillis: Int = 280,
    val pushEnterFraction: Float = 0.28f,
    val pushParallaxFraction: Float = 0.14f,
    val barVisibilityMillis: Int = 240,
)

/** 页内面板切换与折叠展开动效规格 */
@Immutable
data class PanelMotionSpec(
    val durationMillis: Int = 260,
    val slideFraction: Float = 0.08f,
    val sizeDamping: Float = Spring.DampingRatioNoBouncy,
    val sizeStiffness: Float = Spring.StiffnessMediumLow,
    val animateSize: Boolean = true,
) {
    fun <T> sizeSpring(): SpringSpec<T> = spring(
        dampingRatio = sizeDamping,
        stiffness = sizeStiffness,
    )
}

/** 公交业务专用动效规格（车辆位移、换向旋转、实时脉冲） */
@Immutable
data class TransitMotionSpec(
    val busMovementDamping: Float = Spring.DampingRatioLowBouncy,
    val busMovementStiffness: Float = Spring.StiffnessLow,
    val rotationDamping: Float = Spring.DampingRatioMediumBouncy,
    val rotationStiffness: Float = Spring.StiffnessLow,
    val pulseEnabled: Boolean = true,
    val animateBusMovement: Boolean = true,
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

/**
 * 按职责拆分的应用动效规格。
 *
 * 通用空间/颜色/透明度物理弹簧由 `MaterialTheme.motionScheme` 承载；
 * 本规格承载导航、面板、公交业务以及全局策略开关（如弱动效与共享元素）。
 */
@Immutable
data class TrackrMotionSpec(
    val navigation: NavigationMotionSpec = NavigationMotionSpec(),
    val panel: PanelMotionSpec = PanelMotionSpec(),
    val transit: TransitMotionSpec = TransitMotionSpec(),
    val themeSwitch: ThemeSwitchStyle = ThemeSwitchStyle.SnapshotCrossfade,
    val sharedElementsEnabled: Boolean = true,
    val microMotionEnabled: Boolean = true,
    val reducedMotion: Boolean = false,
) {
    val transitionDurationMillis: Int get() = panel.durationMillis

    fun <T> busChipSpring(): SpringSpec<T> = transit.busChipSpring()

    fun <T> rotateSpring(): SpringSpec<T> = transit.rotateSpring()

    companion object {
        /** 系统开启「移除动画 / Reduce Motion」时的全局强制降级规格。 */
        val Reduced = TrackrMotionSpec(
            navigation = NavigationMotionSpec(
                pageTransition = PageTransitionStyle.Instant,
                tabFadeThroughMillis = 0,
                tabEnterScale = 1f,
                pushDurationMillis = 0,
                pushEnterFraction = 0f,
                pushParallaxFraction = 0f,
                barVisibilityMillis = 0,
            ),
            panel = PanelMotionSpec(
                durationMillis = 0,
                slideFraction = 0f,
                sizeDamping = Spring.DampingRatioNoBouncy,
                sizeStiffness = Spring.StiffnessHigh,
                animateSize = false,
            ),
            transit = TransitMotionSpec(
                busMovementDamping = Spring.DampingRatioNoBouncy,
                busMovementStiffness = Spring.StiffnessHigh,
                rotationDamping = Spring.DampingRatioNoBouncy,
                rotationStiffness = Spring.StiffnessHigh,
                pulseEnabled = false,
                animateBusMovement = false,
            ),
            themeSwitch = ThemeSwitchStyle.None,
            sharedElementsEnabled = false,
            microMotionEnabled = false,
            reducedMotion = true,
        )
    }
}

/** 聚合的语义规格入口，供 `TrackrTheme.specs` 暴露 */
@Immutable
data class TrackrDesignSpecs(
    val surface: SurfaceSpec = SurfaceSpec(),
    val controls: ControlSpec = ControlSpec(),
    val layout: LayoutSpec = LayoutSpec(),
    val motion: TrackrMotionSpec = TrackrMotionSpec(),
)
