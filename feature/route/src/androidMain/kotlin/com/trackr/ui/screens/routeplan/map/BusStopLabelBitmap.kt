package com.trackr.ui.screens.routeplan.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import com.amap.api.maps.model.BitmapDescriptor
import com.amap.api.maps.model.BitmapDescriptorFactory
import kotlin.math.ceil

/** 常驻站点标签的配色（ARGB Int，来自当前 Compose 主题） */
internal data class StopPillColors(
    val background: Int,
    val text: Int,
    val border: Int,
    val dot: Int
)

/**
 * 离屏绘制带底部小尖角的圆角胶囊常驻标签，用于高德地图 Marker（锚点设为 0.5f, 1.0f）。
 * 在浅色与深色底图上均保持高对比度，且支持常驻显示站名与距离，不依赖只能单开的 InfoWindow。
 */
internal fun createStopPillDescriptor(
    label: String,
    density: Float,
    colors: StopPillColors,
    emphasized: Boolean = false
): BitmapDescriptor {
    val safeLabel = label.ifBlank { "公交站" }
    val scale = density.coerceIn(1f, 4f)

    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = colors.text
        textSize = (if (emphasized) 12.5f else 11.5f) * scale
        typeface = if (emphasized) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
    }

    val textWidth = textPaint.measureText(safeLabel)
    val fontMetrics = textPaint.fontMetrics
    val textHeight = fontMetrics.descent - fontMetrics.ascent

    val hPadding = 8f * scale
    val vPadding = 4.5f * scale
    val dotRadius = 3.2f * scale
    val dotGap = 5f * scale
    val pointerWidth = 8f * scale
    val pointerHeight = 5f * scale
    val shadowPad = 3f * scale
    val strokeWidth = 1f * scale

    val pillWidth = hPadding * 2f + dotRadius * 2f + dotGap + textWidth
    val pillHeight = textHeight + vPadding * 2f
    val cornerRadius = pillHeight / 2f

    val totalWidth = ceil((pillWidth + shadowPad * 2f).toDouble()).toInt().coerceAtLeast(1)
    val totalHeight = ceil((pillHeight + pointerHeight + shadowPad * 2f).toDouble()).toInt().coerceAtLeast(1)

    val bitmap = Bitmap.createBitmap(totalWidth, totalHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val left = shadowPad
    val top = shadowPad
    val right = left + pillWidth
    val bottom = top + pillHeight
    val centerX = (left + right) / 2f

    // 底部小尖角 + 胶囊主体共用填充与描边
    val pointerPath = Path().apply {
        moveTo(centerX - pointerWidth / 2f, bottom - strokeWidth)
        lineTo(centerX, bottom + pointerHeight)
        lineTo(centerX + pointerWidth / 2f, bottom - strokeWidth)
        close()
    }

    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = colors.background
        setShadowLayer(2.2f * scale, 0f, 1.2f * scale, Color.argb(64, 0, 0, 0))
    }

    val pillRect = RectF(left, top, right, bottom)
    canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, fillPaint)
    // 尖角不再叠加阴影，避免接缝处发灰
    fillPaint.clearShadowLayer()
    canvas.drawPath(pointerPath, fillPaint)

    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        this.strokeWidth = strokeWidth
        color = colors.border
    }
    canvas.drawRoundRect(pillRect, cornerRadius, cornerRadius, borderPaint)

    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = colors.dot
    }
    val dotCx = left + hPadding + dotRadius
    val dotCy = (top + bottom) / 2f
    canvas.drawCircle(dotCx, dotCy, dotRadius, dotPaint)

    val textX = dotCx + dotRadius + dotGap
    val textBaseline = dotCy - (fontMetrics.ascent + fontMetrics.descent) / 2f
    canvas.drawText(safeLabel, textX, textBaseline, textPaint)

    return BitmapDescriptorFactory.fromBitmap(bitmap)
}
