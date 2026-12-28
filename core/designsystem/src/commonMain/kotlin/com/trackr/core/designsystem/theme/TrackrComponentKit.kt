package com.trackr.core.designsystem.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.unit.dp
import com.trackr.core.model.ComponentSlot
import com.trackr.core.model.ComponentStyle

/** 每次只组合一个实现。Lazy 布局的项目声明在另一个非组合阶段执行。 */
@Immutable
sealed interface SlotRenderer {
    @Composable
    fun Render(classic: @Composable () -> Unit, bento: @Composable () -> Unit)
    fun appendItems(classic: () -> Unit, bento: () -> Unit)
}

private object ClassicRenderer : SlotRenderer {
    @Composable
    override fun Render(classic: @Composable () -> Unit, bento: @Composable () -> Unit) = classic()
    override fun appendItems(classic: () -> Unit, bento: () -> Unit) = classic()
}

private object BentoRenderer : SlotRenderer {
    @Composable
    override fun Render(classic: @Composable () -> Unit, bento: @Composable () -> Unit) = bento()
    override fun appendItems(classic: () -> Unit, bento: () -> Unit) = bento()
}

@Immutable
class HeaderRenderer internal constructor(delegate: SlotRenderer, val fixed: Boolean) : SlotRenderer by delegate

/** 通用顶栏配置：仅向设计系统内部暴露样式，禁止业务页调用 `Render(classic, bento)`。 */
@Immutable
class TopBarConfig internal constructor(internal val style: ComponentStyle) {
    val fixed: Boolean get() = style == ComponentStyle.Bento
}

/** 通用底栏配置：仅向设计系统内部暴露样式，禁止业务页调用 `Render(classic, bento)`。 */
@Immutable
class ActionBarConfig internal constructor(internal val style: ComponentStyle) {
    val addLegInForm: Boolean get() = style == ComponentStyle.Bento
}

@Immutable
class CollectionRenderer internal constructor(
    delegate: SlotRenderer,
    val supportsHalfWidth: Boolean,
    val groupFilterInHeader: Boolean,
) : SlotRenderer by delegate

@Immutable
class FavoriteEditorRenderer internal constructor(
    delegate: SlotRenderer,
    private val style: ComponentStyle,
) : SlotRenderer by delegate {
    val createInHeader = style == ComponentStyle.Bento
    val rowSpacing = if (style == ComponentStyle.Bento) 10.dp else 16.dp
    val dragShape = if (style == ComponentStyle.Bento) RoundedCornerShape(24.dp) else RectangleShape

    val groupContainer: Color
        @Composable get() = if (style == ComponentStyle.Bento) MaterialTheme.colorScheme.surface
            else MaterialTheme.colorScheme.surfaceContainerLow
    val itemContainer: Color
        @Composable get() = if (style == ComponentStyle.Bento) Color.Transparent
            else MaterialTheme.colorScheme.surfaceContainerLow
    val dragContainer: Color
        @Composable get() = if (style == ComponentStyle.Bento) Color.Transparent
            else MaterialTheme.colorScheme.surfaceContainerHigh
}

/** 通用设置行配置：仅向设计系统内部暴露样式，禁止业务页调用 `Render(classic, bento)`。 */
@Immutable
class SettingsRowConfig internal constructor(internal val style: ComponentStyle) {
    val dense: Boolean get() = style == ComponentStyle.Bento
}

@Immutable
class SearchRenderer internal constructor(delegate: SlotRenderer, val filledInput: Boolean) : SlotRenderer by delegate

/** 只保存组件选择，不捕获实时数据、颜色或页面状态。 */
@Immutable
class TrackrComponentKit internal constructor(
    defaults: Map<ComponentSlot, ComponentStyle> = emptyMap(),
    overrides: Map<ComponentSlot, ComponentStyle> = emptyMap(),
) {
    private val styles = defaults + overrides
    operator fun get(slot: ComponentSlot): ComponentStyle = styles[slot] ?: ComponentStyle.Classic

    private fun renderer(slot: ComponentSlot) = when (get(slot)) {
        ComponentStyle.Classic -> ClassicRenderer
        ComponentStyle.Bento -> BentoRenderer
    }

    private fun header(slot: ComponentSlot) = HeaderRenderer(renderer(slot), get(slot) == ComponentStyle.Bento)

    val homeHeader = header(ComponentSlot.HomeHeader)
    val topBar = TopBarConfig(get(ComponentSlot.TopBar))
    val actionBar = ActionBarConfig(get(ComponentSlot.ActionBar))
    val favorites = CollectionRenderer(
        renderer(ComponentSlot.Favorites),
        supportsHalfWidth = get(ComponentSlot.Favorites) == ComponentStyle.Bento,
        groupFilterInHeader = get(ComponentSlot.Favorites) == ComponentStyle.Bento,
    )
    val favoriteEditor = FavoriteEditorRenderer(
        renderer(ComponentSlot.FavoriteEditor),
        style = get(ComponentSlot.FavoriteEditor),
    )
    val settingsRows = SettingsRowConfig(get(ComponentSlot.SettingsRows))
    val routeSearch = SearchRenderer(renderer(ComponentSlot.RouteSearch), get(ComponentSlot.RouteSearch) == ComponentStyle.Bento)
    val showNearestShortcut = get(ComponentSlot.QuickActions) == ComponentStyle.Bento
    val inlineTransitCode = get(ComponentSlot.TransitCode) == ComponentStyle.Bento
    val instrumentTabs = get(ComponentSlot.Capsule) == ComponentStyle.Bento
    val supportsWatchGrid = get(ComponentSlot.Hero) == ComponentStyle.Bento
    val needsHomeGutter = favorites.supportsHalfWidth || supportsWatchGrid ||
        get(ComponentSlot.Nearby) == ComponentStyle.Bento || inlineTransitCode || showNearestShortcut

    val nearby = renderer(ComponentSlot.Nearby)
    val hero = renderer(ComponentSlot.Hero)
    val stopBoard = renderer(ComponentSlot.StopBoard)
    val linePanel = renderer(ComponentSlot.LinePanel)
    val routeResults = renderer(ComponentSlot.RouteResults)
    val routeEditor = renderer(ComponentSlot.RouteEditor)
    val routeLegs = renderer(ComponentSlot.RouteLegs)
    val display = renderer(ComponentSlot.Display)
    val schedule = renderer(ComponentSlot.Schedule)
    val reminderForm = renderer(ComponentSlot.ReminderForm)
    val cityPicker = renderer(ComponentSlot.CityPicker)

    override fun equals(other: Any?) = other is TrackrComponentKit && styles == other.styles
    override fun hashCode() = styles.hashCode()
}
