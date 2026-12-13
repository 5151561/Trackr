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

/** 圆点像素矩阵图标包（纯 Compose Canvas 绘制，零位图模糊、天然跨平台）。 */
object PixelIconPack : TrackrIconPack {
    private val BUS_GRID = arrayOf(
        ".#####.",
        "#.....#",
        "#######",
        "#.#.#.#",
        "#######",
        ".#...#.",
        ".......",
    )
    private val ROUTE_GRID = arrayOf(
        ".##....",
        ".##....",
        "..#....",
        "..###..",
        "....#..",
        "....##.",
        "....##.",
    )
    private val TIMER_GRID = arrayOf(
        "..###..",
        ".#...#.",
        "#..#..#",
        "#..##.#",
        "#.....#",
        ".#...#.",
        "..###..",
    )
    private val ME_GRID = arrayOf(
        "..###..",
        "..###..",
        "..###..",
        ".......",
        ".#####.",
        "#######",
        "#.....#",
    )
    private val QR_GRID = arrayOf(
        "###.###",
        "#.#.#.#",
        "###.###",
        "...#...",
        "###.#.#",
        "#.#..##",
        "###.#.#",
    )
    private val RADAR_GRID = arrayOf(
        "...#...",
        ".#.#.#.",
        "..###..",
        "###.###",
        "..###..",
        ".#.#.#.",
        "...#...",
    )
    private val DRAG_GRIP_GRID = arrayOf(
        ".......",
        "..#.#..",
        ".......",
        "..#.#..",
        ".......",
        "..#.#..",
        ".......",
    )

    @Composable override fun Bus(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        DotMatrixIcon(BUS_GRID, contentDescription, modifier, tint, size)

    @Composable override fun Route(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        DotMatrixIcon(ROUTE_GRID, contentDescription, modifier, tint, size)

    @Composable override fun Timer(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        DotMatrixIcon(TIMER_GRID, contentDescription, modifier, tint, size)

    @Composable override fun Me(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        DotMatrixIcon(ME_GRID, contentDescription, modifier, tint, size)

    @Composable override fun Qr(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        DotMatrixIcon(QR_GRID, contentDescription, modifier, tint, size)

    @Composable override fun Radar(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        DotMatrixIcon(RADAR_GRID, contentDescription, modifier, tint, size)

    @Composable override fun DragGrip(contentDescription: String?, modifier: Modifier, tint: Color, size: Dp) =
        DotMatrixIcon(DRAG_GRIP_GRID, contentDescription, modifier, tint, size)
}

@Composable
private fun DotMatrixIcon(
    grid: Array<String>,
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
        val rows = grid.size
        val cols = grid.firstOrNull()?.length ?: return@Canvas
        val cellW = this.size.width / cols
        val cellH = this.size.height / rows
        val radius = minOf(cellW, cellH) * 0.34f
        for (r in 0 until rows) {
            val rowStr = grid[r]
            for (c in 0 until cols) {
                if (rowStr[c] == '#') {
                    drawCircle(
                        color = tint,
                        radius = radius,
                        center = Offset(
                            x = (c + 0.5f) * cellW,
                            y = (r + 0.5f) * cellH,
                        ),
                    )
                }
            }
        }
    }
}
