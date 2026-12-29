package com.trackr.core.designsystem.component.dashboard

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.trackr.core.designsystem.resources.*
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.*
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource
import androidx.compose.ui.text.font.FontFamily
import com.trackr.core.designsystem.theme.eta
import org.jetbrains.compose.resources.DrawableResource

@Composable
fun SignalDot(color: Color = MaterialTheme.colorScheme.secondary, modifier: Modifier = Modifier) {
    Box(modifier.size(7.dp).background(color, CircleShape))
}

private val InstrumentStyle9 = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 9.sp, lineHeight = 13.sp, letterSpacing = 0.2.sp)
private val InstrumentStyle10 = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 0.2.sp)
private val InstrumentStyle11 = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, lineHeight = 15.sp, letterSpacing = 0.2.sp)
private val InstrumentStyle12 = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.2.sp)
private val InstrumentStyle13 = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 17.sp, letterSpacing = 0.2.sp)

private fun instrumentTextStyle(size: Int): TextStyle = when (size) {
    9 -> InstrumentStyle9
    10 -> InstrumentStyle10
    11 -> InstrumentStyle11
    12 -> InstrumentStyle12
    13 -> InstrumentStyle13
    else -> TextStyle(fontFamily = FontFamily.Monospace, fontSize = size.sp, lineHeight = (size + 4).sp, letterSpacing = 0.2.sp)
}

@Composable
fun InstrumentLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    size: Int = 10,
    marquee: Boolean = false,
) {
    val textModifier = if (marquee) {
        modifier.basicMarquee(
            initialDelayMillis = 900,
            repeatDelayMillis = 1400,
            velocity = 36.dp,
            spacing = MarqueeSpacing(24.dp),
        )
    } else {
        modifier
    }
    Text(
        text = text,
        modifier = textModifier,
        color = color,
        style = instrumentTextStyle(size),
        maxLines = 1,
        softWrap = !marquee,
        overflow = if (marquee) TextOverflow.Clip else TextOverflow.Ellipsis,
    )
}

@Composable
fun MatrixMetric(
    value: String,
    size: Int,
    modifier: Modifier = Modifier,
    description: String = value,
    color: Color = LocalContentColor.current,
) {
    val numeric = remember(value) { value.all { it in 'A'..'Z' || it.isDigit() || it in " .:" } }
    val etaStyle = MaterialTheme.typography.eta
    val bodyMedium = MaterialTheme.typography.bodyMedium
    val style = remember(numeric, size, etaStyle, bodyMedium) {
        if (numeric) {
            etaStyle.copy(fontSize = size.sp, lineHeight = size.sp, letterSpacing = (-size * 0.04f).sp)
        } else {
            bodyMedium.copy(fontWeight = FontWeight.Medium)
        }
    }
    val semanticsModifier = if (description != value) {
        modifier.semantics { contentDescription = description }
    } else {
        modifier
    }
    Text(
        value, semanticsModifier, color = color,
        style = style, maxLines = if (numeric) 1 else 2, overflow = TextOverflow.Ellipsis
    )
}

internal data class MatrixTextSegment(val text: String, val isMatrix: Boolean)

private fun isMatrixCore(c: Char): Boolean = c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9'

private fun isMatrixConnector(c: Char): Boolean = c in " .-:/+"

/**
 * 将标题拆分为点阵段（ASCII 字母/数字及夹在其中的连接符）与常规段（中文及其他符号），
 * 使中英混排线路名（如「23号夜班」「B1-2路」）保留英文数字的点阵风格，中文自然回落系统无衬线字体。
 */
internal fun splitMatrixText(text: String): List<MatrixTextSegment> {
    if (text.isEmpty()) return emptyList()
    val flags = BooleanArray(text.length) { i ->
        val c = text[i]
        when {
            isMatrixCore(c) -> true
            isMatrixConnector(c) -> {
                var left = i - 1
                while (left >= 0 && isMatrixConnector(text[left])) left--
                var right = i + 1
                while (right < text.length && isMatrixConnector(text[right])) right++
                left >= 0 && right < text.length && isMatrixCore(text[left]) && isMatrixCore(text[right])
            }
            else -> false
        }
    }
    val segments = mutableListOf<MatrixTextSegment>()
    var start = 0
    for (i in 1..text.length) {
        if (i == text.length || flags[i] != flags[start]) {
            segments += MatrixTextSegment(text.substring(start, i), flags[start])
            start = i
        }
    }
    return segments
}

@Composable
fun MatrixTitle(
    text: String,
    size: Int,
    modifier: Modifier = Modifier,
    description: String = text,
    color: Color = LocalContentColor.current,
) {
    val etaStyle = MaterialTheme.typography.eta
    val styled = remember(text, size, etaStyle) {
        val matrixSpan = SpanStyle(
            fontFamily = etaStyle.fontFamily,
            fontWeight = etaStyle.fontWeight,
            fontSize = size.sp,
            letterSpacing = (-size * 0.04f).sp,
            fontFeatureSettings = etaStyle.fontFeatureSettings,
        )
        val cjkSpan = SpanStyle(
            fontFamily = FontFamily.Default,
            fontWeight = FontWeight.SemiBold,
            fontSize = (size * 0.78f).sp,
            letterSpacing = 0.sp,
        )
        buildAnnotatedString {
            for (segment in splitMatrixText(text)) {
                withStyle(if (segment.isMatrix) matrixSpan else cjkSpan) {
                    append(segment.text)
                }
            }
        }
    }
    val semanticsModifier = if (description != text) {
        modifier.semantics { contentDescription = description }
    } else {
        modifier
    }
    Text(
        text = styled,
        modifier = semanticsModifier,
        color = color,
        lineHeight = (size + 4).sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

private val DashTitleStyle15 = TextStyle(fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold)
private val DashTitleStyle16 = TextStyle(fontSize = 16.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold)
private val DashTitleStyle18 = TextStyle(fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold)
private val DashTitleStyle26 = TextStyle(fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.SemiBold)

private fun dashTitleStyle(size: Int): TextStyle = when (size) {
    15 -> DashTitleStyle15
    16 -> DashTitleStyle16
    18 -> DashTitleStyle18
    26 -> DashTitleStyle26
    else -> TextStyle(fontSize = size.sp, lineHeight = (size + 5).sp, fontWeight = FontWeight.SemiBold)
}

@Composable
fun DashTitle(text: String, modifier: Modifier = Modifier, size: Int = 15, color: Color = LocalContentColor.current) {
    Text(text, modifier, style = dashTitleStyle(size), maxLines = 1, overflow = TextOverflow.Ellipsis, color = color)
}

@Composable
fun DashRow(
    modifier: Modifier = Modifier,
    gap: Int = 8,
    content: @Composable RowScope.() -> Unit
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(gap.dp),
        verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable
fun DashTile(
    modifier: Modifier = Modifier,
    inverse: Boolean = false,
    padding: Int = 16,
    gap: Int = 10,
    color: Color = if (inverse) MaterialTheme.colorScheme.inverseSurface else MaterialTheme.colorScheme.surfaceContainer,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val cornerRadius = TrackrTheme.specs.surface.cardCornerRadius
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    CompositionLocalProvider(LocalContentColor provides if (inverse) colors.inverseOnSurface else colors.onSurface) {
        Column(
            modifier.fillMaxWidth().clip(shape).background(color)
                .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)).padding(padding.dp),
            verticalArrangement = Arrangement.spacedBy(gap.dp), content = content
        )
    }
}

@Composable
fun DashIcon(
    icon: DrawableResource, label: String, modifier: Modifier = Modifier,
    inverse: Boolean = false, size: Int = 44, enabled: Boolean = true,
    color: Color = if (inverse) MaterialTheme.colorScheme.inverseSurface else MaterialTheme.colorScheme.surface,
    tint: Color = if (inverse) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    val effectiveTint = if (enabled) tint else tint.copy(alpha = 0.38f)
    Box(modifier.size(size.dp).clip(CircleShape).background(color)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Icon(vectorResource(icon), label, Modifier.size(if (size < 40) 16.dp else 20.dp), tint = effectiveTint)
    }
}

@Composable
internal fun Modifier.dashTopBarChrome(): Modifier = this
    .fillMaxWidth()
    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
    .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp)

@Composable
fun DashTop(
    title: String, subtitle: String = "", back: (() -> Unit)? = null, matrix: Boolean = false,
    badge: String = "", titleModifier: Modifier = Modifier, subtitleMarquee: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    DashRow(Modifier.background(colors.background).dashTopBarChrome()) {
        if (back == null) {
            DashTitle(title, titleModifier, size = 26)
            if (badge.isNotBlank()) DashChip(badge, selected = true)
            Spacer(Modifier.weight(1f))
        } else {
            DashIcon(Res.drawable.ic_back, stringResource(Res.string.action_back), onClick = back)
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (matrix) MatrixTitle(title, 24, titleModifier) else DashTitle(title, titleModifier, size = 18)
                if (subtitle.isNotBlank()) {
                    InstrumentLabel(subtitle, Modifier.padding(top = 3.dp), size = 11, marquee = subtitleMarquee)
                }
            }
        }
        actions()
    }
}

@Composable
fun DashChip(
    label: String, modifier: Modifier = Modifier, selected: Boolean = false, size: Int = 11,
    background: Color = if (selected) MaterialTheme.colorScheme.inverseSurface else MaterialTheme.colorScheme.background,
    ink: Color = if (selected) MaterialTheme.colorScheme.inverseOnSurface else MaterialTheme.colorScheme.onSurface,
    dot: Color? = null, onClick: (() -> Unit)? = null
) {
    DashRow(modifier.clip(CircleShape).background(background)
        .then(if (onClick == null) Modifier else Modifier.clickable(onClick = onClick)
            .semantics { this.selected = selected })
        .padding(horizontal = 10.dp, vertical = if (onClick == null) 3.dp else 7.dp), 5) {
        if (dot != null) SignalDot(dot)
        InstrumentLabel(label, color = ink, size = size)
    }
}

@Composable
fun DashFooter(content: @Composable RowScope.() -> Unit) {
    DashRow(
        Modifier.fillMaxWidth()
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(horizontal = 16.dp, vertical = 16.dp),
        10,
        content,
    )
}

@Composable
fun DashButton(
    text: String, modifier: Modifier = Modifier, primary: Boolean = true, enabled: Boolean = true,
    height: Int = 56, dot: Boolean = primary, onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val bg = if (primary) colors.inverseSurface else colors.surface
    val ink = if (primary) colors.inverseOnSurface else colors.onSurface
    Row(modifier.heightIn(min = height.dp).clip(CircleShape).background(bg.copy(alpha = if (enabled) 1f else .45f))
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically) {
        if (dot) SignalDot()
        Text(text, color = ink, fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp,
            fontWeight = FontWeight.Medium)
    }
}
