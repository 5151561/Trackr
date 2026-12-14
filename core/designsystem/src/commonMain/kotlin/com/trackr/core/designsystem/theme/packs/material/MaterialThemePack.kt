package com.trackr.core.designsystem.theme.packs.material

import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.theme_pack_material
import com.trackr.core.designsystem.theme.StandardTokens
import com.trackr.core.designsystem.theme.ThemePack
import com.trackr.core.designsystem.theme.specs.ControlSpec
import com.trackr.core.designsystem.theme.specs.HeroStyle
import com.trackr.core.designsystem.theme.specs.SurfaceSpec
import com.trackr.core.designsystem.theme.specs.TrackrMotionSpec
import com.trackr.core.model.CardLayoutStyle
import com.trackr.core.model.IconPackStyle
import com.trackr.core.model.RouteRailStyle
import com.trackr.core.model.TabBarStyle
import com.trackr.core.model.VisualStyle

internal object MaterialThemePack : ThemePack {
    override val style = VisualStyle.Material
    override val displayName = Res.string.theme_pack_material
    override val tokens = StandardTokens
    override val supportsDynamicColor = true
    override val surface = SurfaceSpec()
    override val controls = ControlSpec(useNativeMaterialSwitch = true)
    override val motion = TrackrMotionSpec()
    override val defaultHeroStyle = HeroStyle.Standard
    override val defaultCardLayout = CardLayoutStyle.StandardList
    override val defaultTabBar = TabBarStyle.ClassicDocked
    override val defaultRouteRail = RouteRailStyle.ContinuousLine
    override val defaultIconPack = IconPackStyle.LineVector
}
