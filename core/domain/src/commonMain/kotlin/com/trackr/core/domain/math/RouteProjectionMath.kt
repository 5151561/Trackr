package com.trackr.core.domain.math

import com.trackr.core.model.BusStop
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 车辆在走向条（Route Rail）上的站间正交投影插值与同名反向站匹配工具
 * 算法移植自 misakano7545/yulin-bus-activity
 */
object RouteProjectionMath {

    /**
     * 计算车辆在「上一站 prevStop (order-1) → 正在接近的站 targetStop (order)」段内的比例 [0.0f, 1.0f]。
     * - 1.0f 表示到达 targetStop
     * - 0.0f 表示刚离开 prevStop
     * - 若车辆 state == Arrived (isArrived = true)，恒返回 1.0f
     */
    fun computeSegmentProgress(
        busLat: Double,
        busLng: Double,
        isArrived: Boolean,
        prevStop: BusStop?,
        targetStop: BusStop?
    ): Float {
        if (isArrived || prevStop == null || targetStop == null) return 1.0f
        if (busLat == 0.0 || busLng == 0.0 ||
            prevStop.wgsLat == 0.0 || prevStop.wgsLng == 0.0 ||
            targetStop.wgsLat == 0.0 || targetStop.wgsLng == 0.0
        ) {
            return 1.0f
        }
        val k = cos(busLat * PI / 180.0)
        val ax = prevStop.wgsLng * k
        val ay = prevStop.wgsLat
        val bx = targetStop.wgsLng * k
        val by = targetStop.wgsLat
        val dx = bx - ax
        val dy = by - ay
        val dd = dx * dx + dy * dy
        if (dd <= 1e-12) return 1.0f

        val t = (((busLng * k - ax) * dx) + ((busLat - ay) * dy)) / dd
        return min(1.0, max(0.0, t)).toFloat()
    }

    private val BRACKET_ANNOTATION_REGEX = Regex("[（(][^）)]*[）)]")

    /**
     * 剥离站名中的中英文括号附注，获取核心站名（例如 "金城商厦（市中医院）" -> "金城商厦"）
     */
    fun coreStopName(rawName: String): String {
        return rawName.replace(BRACKET_ANNOTATION_REGEX, "").trim()
    }

    /**
     * 在反向线路站表中查找与当前选中站对应的同名候车站：
     * 1. 优先精确匹配全站名
     * 2. 次选匹配剥离括号后的核心站名
     *
     * 找不到就返回 null，由调用方决定退到哪个默认站（换向要据此告诉用户「站变了」）。
     */
    fun findOppositeStop(currentStop: BusStop, reverseStops: List<BusStop>): BusStop? {
        if (reverseStops.isEmpty()) return null
        reverseStops.firstOrNull { it.name == currentStop.name }?.let { return it }
        val core = coreStopName(currentStop.name)
        return reverseStops.firstOrNull { coreStopName(it.name) == core }
    }

    /**
     * 格式化剩余秒数为可读中文文案
     */
    fun formatEtaText(etaSeconds: Int, isArrivedAtTarget: Boolean = false): String {
        if (isArrivedAtTarget) return "已到站"
        if (etaSeconds <= 0) return "暂无预测"
        if (etaSeconds <= 60) return "即将到站"
        val mins = (etaSeconds / 60.0).roundToInt().coerceAtLeast(1)
        return "约 $mins 分钟"
    }

    /**
     * 计算两个经纬度坐标点之间的测地直线距离（米，基于 Haversine 公式）
     */
    fun calculateDistanceMeters(
        lat1: Double,
        lng1: Double,
        lat2: Double,
        lng2: Double
    ): Int? {
        if (lat1 <= 0.0 || lng1 <= 0.0 || lat2 <= 0.0 || lng2 <= 0.0) return null
        val earthRadius = 6371000.0 // 地球平均半径（米）
        val dLat = toRadians(lat2 - lat1)
        val dLng = toRadians(lng2 - lng1)
        val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
                kotlin.math.cos(toRadians(lat1)) * kotlin.math.cos(toRadians(lat2)) *
                kotlin.math.sin(dLng / 2) * kotlin.math.sin(dLng / 2)
        val c = 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
        return (earthRadius * c).roundToInt()
    }

    /**
     * 格式化距离文本（小于1公里显示米，大于等于1公里显示公里）
     */
    fun formatDistanceText(meters: Int?): String {
        if (meters == null || meters <= 0) return ""
        return if (meters < 1000) {
            "${meters}米"
        } else {
            formatKilometers(meters)
        }
    }

    /**
     * 角度转弧度。和 JDK `Math.toRadians` 乘同一个常数（`Math.DEGREES_TO_RADIANS`），结果逐位相同。
     */
    fun toRadians(degrees: Double): Double = degrees * DEGREES_TO_RADIANS

    /** JDK `Math.DEGREES_TO_RADIANS` 的值 */
    private const val DEGREES_TO_RADIANS = 0.017453292519943295

    /**
     * 米数 → 「1.3公里」：保留 1 位小数，四舍五入（第二位 ≥ 5 进位）。
     * 等同于原来的 `String.format(Locale.CHINA, "%.1f公里", meters / 1000.0)`：
     * 米数是整数，`meters / 1000.0` 的十进制写法最多 3 位小数，(meters + 50) / 100 就是 HALF_UP 取整后的十分位数。
     */
    internal fun formatKilometers(meters: Int): String {
        val tenths = (meters + 50) / 100
        return "${tenths / 10}.${tenths % 10}公里"
    }

    private val TRAILING_TAG_REGEX = Regex("""\s*\[[^\[\]]+]$""")

    /**
     * 路线名称智能排序：纯数字线路按数值升序排在前面，带字母/汉字专线排在后面
     */
    fun compareLineNames(a: String, b: String): Int {
        val cleanA = a.replace(TRAILING_TAG_REGEX, "").trim()
        val cleanB = b.replace(TRAILING_TAG_REGEX, "").trim()
        val numA = cleanA.removeSuffix("路").toIntOrNull()
        val numB = cleanB.removeSuffix("路").toIntOrNull()
        return when {
            numA != null && numB != null -> {
                val cmp = numA.compareTo(numB)
                if (cmp != 0) cmp else {
                    // 若数字相同，基础名短的（无后缀）排在前面
                    val lenCmp = a.length.compareTo(b.length)
                    if (lenCmp != 0) lenCmp else a.compareTo(b)
                }
            }
            numA != null -> -1
            numB != null -> 1
            else -> {
                val cleanCmp = cleanA.compareTo(cleanB)
                if (cleanCmp != 0) cleanCmp else {
                    val lenCmp = a.length.compareTo(b.length)
                    if (lenCmp != 0) lenCmp else a.compareTo(b)
                }
            }
        }
    }
}
