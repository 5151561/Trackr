package com.trackr.ui.screens.me

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.component.TrackrSwitch
import com.trackr.core.designsystem.component.dashboard.*
import com.trackr.core.designsystem.resources.*
import com.trackr.core.model.*
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import com.trackr.core.designsystem.theme.ResolvedTheme
import com.trackr.core.designsystem.theme.ThemePackRegistry
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.designsystem.theme.specs.HeroStyle
import com.trackr.feature.me.resources.Res as MeRes
import com.trackr.feature.me.resources.theme_fixed_palette_notice
import com.trackr.feature.me.resources.theme_micro_motion
import com.trackr.feature.me.resources.theme_micro_motion_desc
import com.trackr.feature.me.resources.theme_shared_elements
import com.trackr.feature.me.resources.theme_shared_elements_desc

@Composable
internal fun ProfileDashboard(
    state: ThemeSettingsUiState,
    resolved: ResolvedTheme,
    modifier: Modifier,
    listState: LazyListState = rememberLazyListState(),
    send: (ThemeSettingsEvent) -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val layout = resolved.specs.layout
    Scaffold(modifier = modifier, topBar = {
        DashTop("外观与 UX Profile", "THEME × COMPONENT UX COMPOSER", { send(ThemeSettingsEvent.Back) }) {
            DashIcon(Res.drawable.ic_reset, "重置组件覆写", Modifier.testTag("theme_reset_overrides")) {
                send(ThemeSettingsEvent.ResetProfileOverrides)
            }
        }
    }) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(padding).testTag("theme_settings"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item("preview") { DashboardPreview(resolved) }
            item("profiles_header") { InstrumentLabel("PRESET PROFILES · 预设方案", size = 11) }
            item("profiles") {
                DashRow(gap = 12) {
                    ThemePackRegistry.all.sortedByDescending { it.style == resolved.baseStyle }.forEach { pack ->
                        val active = pack.style == resolved.baseStyle
                        val matrix = pack.defaultHeroStyle == HeroStyle.Matrix
                        DashTile(Modifier.weight(1f).testTag("theme_visual_${pack.style.name}").semantics { selected = active },
                            inverse = active, gap = 10, onClick = { send(ThemeSettingsEvent.SetVisualStyle(pack.style)) }) {
                            val muted = LocalContentColor.current.copy(alpha = .7f)
                            DashRow {
                                SignalDot(if (matrix) colors.secondary else Color(0xFF4082FF))
                                Spacer(Modifier.weight(1f))
                                InstrumentLabel(if (active) "ACTIVE" else "DEFAULT", color = muted, size = 9)
                            }
                            if (matrix) MatrixMetric(pack.style.name.uppercase(), 18) else DashTitle(stringResource(pack.displayName))
                            InstrumentLabel(if (matrix) "纯色磁贴 · 像素点阵" else "动态配色 · 标准列表", color = muted, size = 11)
                        }
                    }
                }
            }
            item("components_header") { InstrumentLabel("MIX & MATCH · 自由组合组件 UX", size = 11) }
            item("components") {
                DashTile(gap = 16) {
                    ProfileChoice("SURFACE & CARDS · 卡片形态", "theme_card_layout", layout.cardLayout,
                        listOf(CardLayoutStyle.BentoTiles to "BENTO 磁贴", CardLayoutStyle.StandardList to "标准列表")) {
                        send(ThemeSettingsEvent.SetCardLayoutStyle(it))
                    }
                    ProfileChoice("NAVIGATION BAR · 底栏样式", "theme_tab_bar", resolved.tabBar,
                        listOf(TabBarStyle.FloatingCapsule to "悬浮黑胶囊", TabBarStyle.ClassicDocked to "经典贴底栏")) {
                        send(ThemeSettingsEvent.SetTabBarStyle(it))
                    }
                    ProfileChoice("ROUTE RAIL · 走向条样式", "theme_route_rail", layout.routeRail,
                        listOf(RouteRailStyle.DottedMatrix to "圆点点阵", RouteRailStyle.ContinuousLine to "连续实线")) {
                        send(ThemeSettingsEvent.SetRouteRailStyle(it))
                    }
                    ProfileChoice("ICON PACK · 图标风格", "theme_icon_pack", resolved.iconPack,
                        listOf(IconPackStyle.PixelDotMatrix to "点阵像素", IconPackStyle.LineVector to "线性矢量")) {
                        send(ThemeSettingsEvent.SetIconPackStyle(it))
                    }
                }
            }
            item("motion") {
                val motionEnabled = !state.elderMode && !TrackrTheme.motion.reducedMotion
                DashTile(gap = 12) {
                    InstrumentLabel("MOTION · 动效与性能", size = 11)
                    DashMotionRow(
                        title = stringResource(MeRes.string.theme_shared_elements),
                        subtitle = stringResource(MeRes.string.theme_shared_elements_desc),
                        checked = resolved.specs.motion.sharedElementsEnabled,
                        enabled = motionEnabled,
                        tag = "theme_shared_elements_switch",
                        onCheckedChange = { send(ThemeSettingsEvent.SetSharedElementsEnabled(it)) },
                    )
                    HorizontalDivider(color = colors.outlineVariant.copy(alpha = 0.45f))
                    DashMotionRow(
                        title = stringResource(MeRes.string.theme_micro_motion),
                        subtitle = stringResource(MeRes.string.theme_micro_motion_desc),
                        checked = resolved.specs.motion.microMotionEnabled,
                        enabled = motionEnabled,
                        tag = "theme_micro_motion_switch",
                        onCheckedChange = { send(ThemeSettingsEvent.SetMicroMotionEnabled(it)) },
                    )
                }
            }
            item("mode") {
                DashTile {
                    ProfileChoice("APPEARANCE · 明暗模式", "theme_mode", state.mode,
                        listOf(ThemeMode.System to "跟随系统", ThemeMode.Light to "浅色", ThemeMode.Dark to "深色")) {
                        send(ThemeSettingsEvent.SetMode(it))
                    }
                    Text(stringResource(MeRes.string.theme_fixed_palette_notice), Modifier.testTag("theme_fixed_palette_notice"),
                        style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun DashMotionRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            DashTitle(title, size = 14)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TrackrSwitch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = Modifier.testTag(tag),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun <T : Enum<T>> ProfileChoice(
    label: String, tag: String, current: T, choices: List<Pair<T, String>>, choose: (T) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val motion = TrackrTheme.motion
    val animateChoice = motion.microMotionEnabled && !motion.reducedMotion
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        InstrumentLabel(label, size = 11)
        Row(Modifier.fillMaxWidth().background(colors.background, CircleShape).padding(4.dp).selectableGroup()) {
            choices.forEach { (value, title) ->
                val active = current == value
                val bgColor by animateColorAsState(
                    targetValue = if (active) colors.inverseSurface else Color.Transparent,
                    animationSpec = if (animateChoice) MaterialTheme.motionScheme.fastEffectsSpec() else snap(),
                    label = "profile_choice_bg_${value.name}",
                )
                val textColor by animateColorAsState(
                    targetValue = if (active) colors.inverseOnSurface else colors.onSurfaceVariant,
                    animationSpec = if (animateChoice) MaterialTheme.motionScheme.fastEffectsSpec() else snap(),
                    label = "profile_choice_text_${value.name}",
                )
                Box(Modifier.weight(1f).clip(CircleShape).background(bgColor)
                    .testTag("${tag}_${value.name}").selectable(active, role = Role.RadioButton) { choose(value) }
                    .heightIn(min = 36.dp).padding(horizontal = 4.dp), Alignment.Center) {
                    Text(title, fontSize = 12.sp, color = textColor)
                }
            }
        }
    }
}
