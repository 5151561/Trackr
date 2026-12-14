package com.trackr.core.designsystem.theme.packs.material

import androidx.compose.ui.graphics.Color
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.theme_pack_material_caption
import com.trackr.core.designsystem.theme.PresetBadge
import com.trackr.core.designsystem.resources.theme_pack_material
import com.trackr.core.designsystem.theme.StandardTokens
import com.trackr.core.designsystem.theme.ThemePack
import com.trackr.core.designsystem.theme.specs.SurfaceSpec
import com.trackr.core.designsystem.theme.specs.TrackrMotionSpec
import com.trackr.core.model.IconPackStyle
import com.trackr.core.model.RouteRailStyle
import com.trackr.core.model.TabBarStyle
import com.trackr.core.model.VisualStyle

internal object MaterialThemePack : ThemePack {
    override val style = VisualStyle.Material
    override val displayName = Res.string.theme_pack_material
    override val badge = PresetBadge(Res.string.theme_pack_material_caption, Color(0xFF4082FF))
    override val tokens = StandardTokens
    override val supportsDynamicColor = true
    override val surface = SurfaceSpec()
    override val motion = TrackrMotionSpec()
    override val defaultTabBar = TabBarStyle.ClassicDocked
    override val defaultRouteRail = RouteRailStyle.ContinuousLine
    override val defaultIconPack = IconPackStyle.LineVector
}
