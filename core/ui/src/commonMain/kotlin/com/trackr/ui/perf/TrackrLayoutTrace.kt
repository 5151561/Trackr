package com.trackr.ui.perf

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.LayoutModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Constraints
import kotlin.concurrent.Volatile

/**
 * 性能追踪总开关：仅在 debug / benchmarkRelease 等专项构建中于应用启动时打开，
 * 正式 release 构建保持 false，[trackrLayoutTrace] 直接返回原 Modifier，零节点开销。
 */
object TrackrLayoutTracing {
    @Volatile
    var enabled: Boolean = false
}

internal expect fun isPlatformTraceEnabled(): Boolean
internal expect fun beginPlatformTrace(sectionName: String)
internal expect fun endPlatformTrace()

/**
 * 轻量布局追踪修饰符：在 Perfetto 中输出该边界的 Measure（区分 Lookahead 与约束是否变化）和 Placement 切片。
 * 不修改测量约束、不改变尺寸与位置、不持有 Compose State、不逐帧分配对象。
 */
fun Modifier.trackrLayoutTrace(tag: String): Modifier =
    if (TrackrLayoutTracing.enabled) this then TrackrLayoutTraceElement(tag) else this

private data class TrackrLayoutTraceElement(
    val tag: String,
) : ModifierNodeElement<TrackrLayoutTraceNode>() {
    override fun create(): TrackrLayoutTraceNode = TrackrLayoutTraceNode(tag)

    override fun update(node: TrackrLayoutTraceNode) {
        node.updateTag(tag)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "trackrLayoutTrace"
        properties["tag"] = tag
    }
}

private class TrackrLayoutTraceNode(
    tag: String,
) : LayoutModifierNode, Modifier.Node() {
    private var measureChangedSection: String = ""
    private var measureSameSection: String = ""
    private var lookaheadChangedSection: String = ""
    private var lookaheadSameSection: String = ""
    private var placeSection: String = ""

    private var hasLastConstraints: Boolean = false
    private var lastConstraints: Constraints = Constraints()
    private var hasLastLookaheadConstraints: Boolean = false
    private var lastLookaheadConstraints: Constraints = Constraints()

    init {
        updateTag(tag)
    }

    fun updateTag(tag: String) {
        measureChangedSection = "TrackrLayout:M:$tag:C"
        measureSameSection = "TrackrLayout:M:$tag:="
        lookaheadChangedSection = "TrackrLayout:L:$tag:C"
        lookaheadSameSection = "TrackrLayout:L:$tag:="
        placeSection = "TrackrLayout:P:$tag"
    }

    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        if (!isPlatformTraceEnabled()) {
            val placeable = measurable.measure(constraints)
            return layout(placeable.width, placeable.height) {
                placeable.place(0, 0)
            }
        }

        val section = if (isLookingAhead) {
            val changed = !hasLastLookaheadConstraints || lastLookaheadConstraints != constraints
            hasLastLookaheadConstraints = true
            lastLookaheadConstraints = constraints
            if (changed) lookaheadChangedSection else lookaheadSameSection
        } else {
            val changed = !hasLastConstraints || lastConstraints != constraints
            hasLastConstraints = true
            lastConstraints = constraints
            if (changed) measureChangedSection else measureSameSection
        }

        val placeable = beginPlatformTrace(section).let {
            try {
                measurable.measure(constraints)
            } finally {
                endPlatformTrace()
            }
        }
        return layout(placeable.width, placeable.height) {
            if (isPlatformTraceEnabled()) {
                beginPlatformTrace(placeSection)
                try {
                    placeable.place(0, 0)
                } finally {
                    endPlatformTrace()
                }
            } else {
                placeable.place(0, 0)
            }
        }
    }
}
