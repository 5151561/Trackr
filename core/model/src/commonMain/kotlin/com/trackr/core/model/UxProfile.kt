package com.trackr.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** 主视觉主题包标识：决定色彩、字体、圆角、动效与各组件槽位的默认配套 */
@Serializable
enum class VisualStyle {
    @SerialName("material")
    Material,

    @SerialName("nothing")
    Nothing,
}

@Serializable
enum class ComponentStyle {
    @SerialName("classic") Classic,
    @SerialName("bento") Bento,
}

/** 顶层导航底栏形态 */
@Serializable
enum class TabBarStyle {
    @SerialName("classic_docked")
    ClassicDocked,

    @SerialName("floating_capsule")
    FloatingCapsule,
}

/** 线路详情走向条视觉样式 */
@Serializable
enum class RouteRailStyle {
    @SerialName("continuous_line")
    ContinuousLine,

    @SerialName("dotted_matrix")
    DottedMatrix,
}

/** 图标风格 */
@Serializable
enum class IconPackStyle {
    @SerialName("line_vector")
    LineVector,

    @SerialName("pixel_dot_matrix")
    PixelDotMatrix,
}

/**
 * 可扩展的多主题 UX Profile 配置（主主题包 + 可选正交覆写）。
 *
 * - `baseStyle` 决定当前启用的主题包及其全套默认配套。
 * - 各项 `*Override` 为 `null` 时跟随当前 `baseStyle` 的主题包默认值；非空时表示用户主动覆写。
 * - 进入长辈版（`UiMode.Elder`）时不修改持久化配置，仅在 `ThemeResolver` 解析期暂时忽略。
 */
@Serializable
data class UxProfile(
    @SerialName("base_style")
    val baseStyle: VisualStyle = VisualStyle.Material,
    @SerialName("tab_bar")
    val tabBarOverride: TabBarStyle? = null,
    @SerialName("route_rail")
    val routeRailOverride: RouteRailStyle? = null,
    @SerialName("icon_pack")
    val iconPackOverride: IconPackStyle? = null,
    @SerialName("shared_elements")
    val sharedElementsOverride: Boolean? = null,
    @SerialName("micro_motion")
    val microMotionOverride: Boolean? = null,
    /** 字体、形状与尺寸，配色和动效另行解析。 */
    @SerialName("appearance")
    val appearanceOverride: VisualStyle? = null,
    @SerialName("palette")
    val paletteOverride: VisualStyle? = null,
) {
    /** 切换整套主题并清空外观组件覆写，保留用户的动效性能开关偏好 */
    fun withBaseStyle(style: VisualStyle): UxProfile = UxProfile(
        baseStyle = style,
        sharedElementsOverride = sharedElementsOverride,
        microMotionOverride = microMotionOverride,
    )

    /** 恢复当前主题默认设置（清空全部覆写） */
    fun resetOverrides(): UxProfile = UxProfile(baseStyle = baseStyle)

    val hasOverrides: Boolean
        get() = appearanceOverride != null || paletteOverride != null || tabBarOverride != null ||
            routeRailOverride != null ||
            iconPackOverride != null ||
            sharedElementsOverride != null ||
            microMotionOverride != null

    companion object {
        val MaterialDefault = UxProfile(baseStyle = VisualStyle.Material)
        val NothingOs = UxProfile(baseStyle = VisualStyle.Nothing)
    }
}
