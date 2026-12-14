package com.trackr.core.designsystem.icon

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.trackr.core.designsystem.resources.Res
import com.trackr.core.designsystem.resources.ic_bus
import com.trackr.core.designsystem.resources.ic_clock
import com.trackr.core.designsystem.resources.ic_drag
import com.trackr.core.designsystem.resources.ic_my_location
import com.trackr.core.designsystem.resources.ic_person
import com.trackr.core.designsystem.resources.ic_qr_code
import com.trackr.core.designsystem.resources.ic_route
import com.trackr.core.model.IconPackStyle
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.vectorResource

/** 多主题图标包契约（无状态单例实现，跨 Android / iOS 通用）。 */
@Immutable
interface TrackrIconPack {
    @Composable fun Bus(contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, size: Dp = 24.dp)
    @Composable fun Route(contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, size: Dp = 24.dp)
    @Composable fun Timer(contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, size: Dp = 24.dp)
    @Composable fun Me(contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, size: Dp = 24.dp)
    @Composable fun Qr(contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, size: Dp = 24.dp)
    @Composable fun Radar(contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, size: Dp = 24.dp)
    @Composable fun DragGrip(contentDescription: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current, size: Dp = 24.dp)
}

fun iconPackFor(style: IconPackStyle): TrackrIconPack = when (style) {
    IconPackStyle.LineVector -> LineIconPack
    IconPackStyle.PixelDotMatrix -> PixelIconPack
}

/** 默认线性矢量图标包（复用 designsystem 矢量资源）。 */
object LineIconPack : TrackrIconPack {
    @Composable override fun Bus(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        VectorIcon(Res.drawable.ic_bus, contentDescription, modifier, tint, size)

    @Composable override fun Route(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        VectorIcon(Res.drawable.ic_route, contentDescription, modifier, tint, size)

    @Composable override fun Timer(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        VectorIcon(Res.drawable.ic_clock, contentDescription, modifier, tint, size)

    @Composable override fun Me(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        VectorIcon(Res.drawable.ic_person, contentDescription, modifier, tint, size)

    @Composable override fun Qr(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        VectorIcon(Res.drawable.ic_qr_code, contentDescription, modifier, tint, size)

    @Composable override fun Radar(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        VectorIcon(Res.drawable.ic_my_location, contentDescription, modifier, tint, size)

    @Composable override fun DragGrip(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        VectorIcon(Res.drawable.ic_drag, contentDescription, modifier, tint, size)
}

@Composable
private fun VectorIcon(
    res: DrawableResource,
    contentDescription: String?,
    modifier: Modifier,
    tint: Color,
    size: Dp,
) {
    Icon(
        imageVector = vectorResource(res),
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        tint = tint,
    )
}

/** 共享点阵几何，让 Compose Canvas 和 UIKit 使用相同的图案和圆点比例。 */
@Immutable
class DotMatrixGlyph internal constructor(private vararg val rows: String) {
    fun forEachDot(width: Float, height: Float, draw: (x: Float, y: Float, radius: Float) -> Unit) {
        forEachCell(width, height, selected = false) { x, y, radius, _ -> draw(x, y, radius) }
    }

    // + 是选中时换色的笔画，* 是选中时才亮起的细节。普通图标和 UIKit 维持原图案。
    internal fun forEachCell(
        width: Float, height: Float, selected: Boolean,
        draw: (x: Float, y: Float, radius: Float, accent: Boolean) -> Unit,
    ) {
        val cellWidth = width / rows.first().length
        val cellHeight = height / rows.size
        val radius = minOf(cellWidth, cellHeight) * 0.34f
        rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, cell ->
                if (cell == '#' || cell == '+' || (selected && cell == '*')) {
                    draw((x + 0.5f) * cellWidth, (y + 0.5f) * cellHeight, radius, selected && cell != '#')
                }
            }
        }
    }
}


object PixelIconPack : TrackrIconPack {
    val busGlyph = DotMatrixGlyph(
        ".#######.",
        "#.......#",
        "#.#####.#",
        "#.#####.#",
        "#.......#",
        "#+.....+#",
        "#########",
        ".#.....#.",
        ".#.....#.",
    )
    val routeGlyph = DotMatrixGlyph(
        ".##...++.",
        "#..#.+..+",
        ".##...++.",
        "..#...#..",
        "...#.#...",
        "....#....",
        "....#....",
        "...###...",
        "...###...",
    )
    val timerGlyph = DotMatrixGlyph(
        "..#####..",
        "....#....",
        "..#####..",
        ".#..+..#.",
        "#...+...#",
        "#...+++.#",
        "#.......#",
        ".#.....#.",
        "..#####..",
    )
    val meGlyph = DotMatrixGlyph(
        "...###...",
        "..#...#..",
        "..#*.*#..",
        "...###...",
        ".........",
        "..#####..",
        ".#.....#.",
        "#.......#",
        "#.......#",
    )
    private val qrGlyph = DotMatrixGlyph(
        "###.#.###",
        "#.#...#.#",
        "###.#.###",
        "....#....",
        "#.#.#.#.#",
        "....#....",
        "###.#..##",
        "#.#...#..",
        "###.#.###",
    )
    private val radarGlyph = DotMatrixGlyph(
        "...#...",
        ".#.#.#.",
        "..###..",
        "###.###",
        "..###..",
        ".#.#.#.",
        "...#...",
    )
    private val dragGripGlyph = DotMatrixGlyph(
        ".......",
        "..#.#..",
        ".......",
        "..#.#..",
        ".......",
        "..#.#..",
        ".......",
    )

    @Composable override fun Bus(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        DotMatrixIcon(busGlyph, contentDescription, modifier, tint, size)

    @Composable override fun Route(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        DotMatrixIcon(routeGlyph, contentDescription, modifier, tint, size)

    @Composable override fun Timer(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        DotMatrixIcon(timerGlyph, contentDescription, modifier, tint, size)

    @Composable override fun Me(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        DotMatrixIcon(meGlyph, contentDescription, modifier, tint, size)

    @Composable override fun Qr(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        DotMatrixIcon(qrGlyph, contentDescription, modifier, tint, size)

    @Composable override fun Radar(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        DotMatrixIcon(radarGlyph, contentDescription, modifier, tint, size)

    @Composable override fun DragGrip(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        DotMatrixIcon(dragGripGlyph, contentDescription, modifier, tint, size)
}

@Composable
private fun DotMatrixIcon(
    glyph: DotMatrixGlyph,
    contentDescription: String?,
    modifier: Modifier,
    tint: Color,
    size: Dp,
) {
    val semanticsModifier = if (contentDescription != null) {
        Modifier.semantics {
            this.contentDescription = contentDescription
            this.role = Role.Image
        }
    } else {
        Modifier
    }

    Canvas(modifier = modifier.size(size).then(semanticsModifier)) {
        glyph.forEachDot(this.size.width, this.size.height) { x, y, radius ->
            drawCircle(color = tint, radius = radius, center = Offset(x, y))
        }
    }
}
