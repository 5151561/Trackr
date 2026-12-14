package com.trackr.core.designsystem.theme.packs.nothing

import androidx.compose.animation.core.Spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ndot47_regular
import com.trackr.core.designsystem.resources.theme_pack_nothing
import com.trackr.core.designsystem.theme.StandardDimens
import com.trackr.core.designsystem.theme.StandardTrackrTypography
import com.trackr.core.designsystem.theme.StandardTypography
import com.trackr.core.designsystem.theme.ThemePack
import com.trackr.core.designsystem.theme.ThemeTokens
import com.trackr.core.designsystem.theme.TrackrColors
import com.trackr.core.designsystem.theme.TrackrTypography
import org.jetbrains.compose.resources.Font
import com.trackr.core.designsystem.theme.specs.ControlSpec
import com.trackr.core.designsystem.theme.specs.HeroStyle
import com.trackr.core.designsystem.theme.specs.NavigationMotionSpec
import com.trackr.core.designsystem.theme.specs.PageStyle
import com.trackr.core.designsystem.theme.specs.PageTransitionStyle
import com.trackr.core.designsystem.theme.specs.PanelMotionSpec
import com.trackr.core.designsystem.theme.specs.SurfaceSpec
import com.trackr.core.designsystem.theme.specs.ThemeSwitchStyle
import com.trackr.core.designsystem.theme.specs.TrackrMotionSpec
import com.trackr.core.designsystem.theme.specs.TransitMotionSpec
import com.trackr.core.model.CardLayoutStyle
import com.trackr.core.model.IconPackStyle
import com.trackr.core.model.RouteRailStyle
import com.trackr.core.model.TabBarStyle
import com.trackr.core.model.VisualStyle

/**
 * Nothing OS 风格色彩定义：
 * - 核心基调为高对比纯黑白灰 + Nothing 标志红（#D71921）；
 * - 公交语义色保持明确区分：即将到站/追踪强调使用 Nothing 红或深对比胶囊，
 *   正常运营保留高辨识度冷绿，提醒/延迟保留琥珀色，步行/已过站使用中性灰，避免所有状态混为同一种红。
 */
internal val NothingRed = Color(0xFFD71921)
internal val NothingRedBright = Color(0xFFFF4D55)

internal val NothingLightTrackrColors = TrackrColors(
    go = Color(0xFF14804A),
    goContainer = Color(0xFFE3F4EA),
    warn = Color(0xFFB85C00),
    warnContainer = Color(0xFFFFEBD6),
    walk = Color(0xFF6B6F76),
    // 浅色模式的反色卡背景为深黑 (#141416)，使用提亮强调色保证 WCAG ≥ 4.5:1
    inverseAccent = Color(0xFFFF5C63),
    inverseWarn = Color(0xFFFFB55C),
)

internal val NothingDarkTrackrColors = TrackrColors(
    go = Color(0xFF5CE09B),
    goContainer = Color(0xFF132E20),
    warn = Color(0xFFFFB55C),
    warnContainer = Color(0xFF33220D),
    walk = Color(0xFF9EA2AA),
    // 深色模式的反色卡背景为浅灰 (#F2F2F4)，使用加深强调色保证 WCAG ≥ 4.5:1
    inverseAccent = Color(0xFFB8121A),
    inverseWarn = Color(0xFF944800),
)

internal val NothingLightColorScheme: ColorScheme = lightColorScheme(
    primary = Color(0xFF111111),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6E6E8),
    onPrimaryContainer = Color(0xFF111111),
    inversePrimary = Color(0xFFFFFFFF),
    secondary = NothingRed,
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFFCE4E6),
    onSecondaryContainer = Color(0xFF6B0B10),
    tertiary = Color(0xFF3A3C40),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFEAECEF),
    onTertiaryContainer = Color(0xFF161719),
    background = Color(0xFFF0F1F3),
    onBackground = Color(0xFF0E0E10),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF111113),
    surfaceVariant = Color(0xFFE4E6EA),
    onSurfaceVariant = Color(0xFF6B6E73),
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFF141416),
    inverseOnSurface = Color(0xFFFFFFFF),
    error = NothingRed,
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFCE4E6),
    onErrorContainer = Color(0xFF6B0B10),
    outline = Color(0xFFBFC2C8),
    outlineVariant = Color(0xFFDFE1E6),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE5E6E9),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFAFAFB),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFECEEEF),
    surfaceContainerHighest = Color(0xFFE2E4E8),
)

internal val NothingDarkColorScheme: ColorScheme = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF0A0A0C),
    primaryContainer = Color(0xFF26272B),
    onPrimaryContainer = Color(0xFFFFFFFF),
    inversePrimary = Color(0xFF0E0E10),
    secondary = NothingRedBright,
    onSecondary = Color(0xFF1A0203),
    secondaryContainer = Color(0xFF421013),
    onSecondaryContainer = Color(0xFFFFD9DB),
    tertiary = Color(0xFFC4C7CE),
    onTertiary = Color(0xFF16171A),
    tertiaryContainer = Color(0xFF232428),
    onTertiaryContainer = Color(0xFFE4E6EB),
    background = Color(0xFF000000),
    onBackground = Color(0xFFF5F5F7),
    surface = Color(0xFF141518),
    onSurface = Color(0xFFF5F5F7),
    surfaceVariant = Color(0xFF222328),
    onSurfaceVariant = Color(0xFFA0A4AD),
    surfaceTint = Color.Transparent,
    inverseSurface = Color(0xFFF2F2F4),
    inverseOnSurface = Color(0xFF0E0E10),
    error = NothingRedBright,
    onError = Color(0xFF260305),
    errorContainer = Color(0xFF421013),
    onErrorContainer = Color(0xFFFFD9DB),
    outline = Color(0xFF3A3C42),
    outlineVariant = Color(0xFF24262B),
    surfaceBright = Color(0xFF2A2C31),
    surfaceDim = Color(0xFF000000),
    surfaceContainerLowest = Color(0xFF000000),
    surfaceContainerLow = Color(0xFF111214),
    surfaceContainer = Color(0xFF17181C),
    surfaceContainerHigh = Color(0xFF1F2126),
    surfaceContainerHighest = Color(0xFF282A30),
)

internal val NothingShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal object NothingTokens : ThemeTokens {
    override fun colorScheme(darkTheme: Boolean) = if (darkTheme) NothingDarkColorScheme else NothingLightColorScheme
    override fun colors(darkTheme: Boolean) = if (darkTheme) NothingDarkTrackrColors else NothingLightTrackrColors
    override val typography = StandardTypography
    override val trackrTypography = StandardTrackrTypography
    override val shapes = NothingShapes
    override val dimens = StandardDimens
    override val motion = MotionScheme.standard()

    /**
     * 仅对大数字 ETA 与英文/数字微标签启用开源 NDOT 47 点阵字体（SIL OFL 1.1），
     * 中文正文与长站名始终保持系统无衬线字体，避免中英混排基线错位与大字体裁剪。
     */
    @Composable
    override fun rememberTrackrTypography(): TrackrTypography {
        val ndotFont = Font(Res.font.ndot47_regular, FontWeight.Normal)
        return remember(ndotFont) {
            val ndotFamily = FontFamily(ndotFont)
            StandardTrackrTypography.copy(
                eta = StandardTrackrTypography.eta.copy(
                    fontFamily = ndotFamily,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 0.5.sp,
                ),
                monoLabel = StandardTrackrTypography.monoLabel.copy(
                    fontFamily = ndotFamily,
                    fontWeight = FontWeight.Normal,
                    letterSpacing = 1.sp,
                ),
            )
        }
    }
}

internal object NothingThemePack : ThemePack {
    override val style = VisualStyle.Nothing
    override val displayName = Res.string.theme_pack_nothing
    override val tokens = NothingTokens
    override val supportsDynamicColor = false
    override val surface = SurfaceSpec(
        cardCornerRadius = 26.dp,
        cardBorderWidth = 0.dp,
        tonalElevation = 0.dp,
        useInvertedHeroSurface = true,
    )
    override val controls = ControlSpec(
        useNativeMaterialSwitch = false,
        switchTrackWidth = 54.dp,
        switchTrackHeight = 32.dp,
        switchAccentDot = true,
    )
    override val motion = TrackrMotionSpec(
        navigation = NavigationMotionSpec(
            pageTransition = PageTransitionStyle.SnappySlide,
            tabFadeThroughMillis = 160,
            tabEnterScale = 1f,
            pushDurationMillis = 200,
            pushEnterFraction = 0.16f,
            pushParallaxFraction = 0.08f,
            barVisibilityMillis = 180,
        ),
        panel = PanelMotionSpec(
            durationMillis = 200,
            slideFraction = 0.05f,
            sizeDamping = Spring.DampingRatioNoBouncy,
            sizeStiffness = Spring.StiffnessMedium,
        ),
        transit = TransitMotionSpec(
            busMovementDamping = Spring.DampingRatioNoBouncy,
            busMovementStiffness = Spring.StiffnessMedium,
            rotationDamping = Spring.DampingRatioNoBouncy,
            rotationStiffness = Spring.StiffnessMedium,
            pulseEnabled = true,
            animateBusMovement = true,
        ),
        themeSwitch = ThemeSwitchStyle.SnapshotCrossfade,
    )
    override val pageStyle = PageStyle.Dashboard
    override val defaultHeroStyle = HeroStyle.Matrix
    override val defaultCardLayout = CardLayoutStyle.BentoTiles
    override val defaultTabBar = TabBarStyle.FloatingCapsule
    override val defaultRouteRail = RouteRailStyle.DottedMatrix
    override val defaultIconPack = IconPackStyle.PixelDotMatrix
}
