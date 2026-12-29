package com.trackr

import com.trackr.core.domain.math.RouteProjectionMath
import com.trackr.core.model.BusStop
import com.trackr.core.model.DataSourceType
import com.trackr.core.model.NearbyStop
import com.trackr.core.model.isPureSubwayStation
import com.trackr.core.model.sanitizePlateOrFleetNo
import com.trackr.ui.components.formatBusChipShortText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransitUnitTest {

    @Test
    fun testPureSubwayStationFilter_preservesGroundBusStopsAndFiltersMetro() {
        // 1. 同名地面公交站：必须保留（返回 false）
        val groundStopA = NearbyStop(stopId = "1", name = "湖滨中路", isSubway = false)
        val groundStopB = NearbyStop(stopId = "2", name = "湖滨中路站", isSubway = false)
        val groundStopWithMetroSuffix = NearbyStop(stopId = "3", name = "高新园地铁站", isSubway = false)
        val groundStopNamedMetroEntrance = NearbyStop(stopId = "4", name = "人民广场地铁站公交站", isSubway = false)

        org.junit.Assert.assertFalse(groundStopA.isPureSubwayStation)
        org.junit.Assert.assertFalse(groundStopB.isPureSubwayStation)
        org.junit.Assert.assertFalse(groundStopWithMetroSuffix.isPureSubwayStation)
        org.junit.Assert.assertFalse(groundStopNamedMetroEntrance.isPureSubwayStation)

        // 2. 纯地铁站点：必须被判定为 true 予以过滤
        val metroSuffixM = NearbyStop(stopId = "10", name = "湖滨中路站（M）", isSubway = false)
        val metroSuffixHalfM = NearbyStop(stopId = "11", name = "湖滨中路站(M)", isSubway = false)
        val metroParen = NearbyStop(stopId = "12", name = "湖滨中路（地铁站）", isSubway = false)
        val metroParenHalf = NearbyStop(stopId = "13", name = "湖滨中路(地铁站)", isSubway = false)
        val metroFlagged = NearbyStop(stopId = "14", name = "任意地铁站", isSubway = true)

        org.junit.Assert.assertTrue(metroSuffixM.isPureSubwayStation)
        org.junit.Assert.assertTrue(metroSuffixHalfM.isPureSubwayStation)
        org.junit.Assert.assertTrue(metroParen.isPureSubwayStation)
        org.junit.Assert.assertTrue(metroParenHalf.isPureSubwayStation)
        org.junit.Assert.assertTrue(metroFlagged.isPureSubwayStation)
    }

    @Test
    fun testComputeSegmentProgress_whenStopsNullOrZeroCoordinates_returnsOne() {
        val validStop = BusStop(stopId = "1", name = "A", order = 1, wgsLat = 31.23, wgsLng = 121.47)
        val zeroStop = BusStop(stopId = "2", name = "B", order = 2, wgsLat = 0.0, wgsLng = 0.0)

        // Null prevStop
        assertEquals(1.0f, RouteProjectionMath.computeSegmentProgress(31.23, 121.48, false, null, validStop), 0.0001f)

        // Zero coordinates
        assertEquals(1.0f, RouteProjectionMath.computeSegmentProgress(31.23, 121.48, false, validStop, zeroStop), 0.0001f)
        assertEquals(1.0f, RouteProjectionMath.computeSegmentProgress(0.0, 0.0, false, validStop, validStop), 0.0001f)
    }

    @Test
    fun testComputeSegmentProgress_interpolationAtMidpointAndEndpoints() {
        val prevStop = BusStop(stopId = "1", name = "A", order = 1, wgsLat = 31.2300, wgsLng = 121.4700)
        val targetStop = BusStop(stopId = "2", name = "B", order = 2, wgsLat = 31.2300, wgsLng = 121.4900)

        // At start stop (prevStop)
        val progressAtStart = RouteProjectionMath.computeSegmentProgress(
            busLat = 31.2300,
            busLng = 121.4700,
            isArrived = false,
            prevStop = prevStop,
            targetStop = targetStop
        )
        assertEquals(0.0f, progressAtStart, 0.01f)

        // At midpoint
        val progressAtMid = RouteProjectionMath.computeSegmentProgress(
            busLat = 31.2300,
            busLng = 121.4800,
            isArrived = false,
            prevStop = prevStop,
            targetStop = targetStop
        )
        assertEquals(0.5f, progressAtMid, 0.02f)

        // At target stop
        val progressAtTarget = RouteProjectionMath.computeSegmentProgress(
            busLat = 31.2300,
            busLng = 121.4900,
            isArrived = false,
            prevStop = prevStop,
            targetStop = targetStop
        )
        assertEquals(1.0f, progressAtTarget, 0.01f)
    }

    @Test
    fun testFindOppositeStop_exactAndCoreMatches() {
        val reverseStops = listOf(
            BusStop(stopId = "r1", name = "火车站", order = 1),
            BusStop(stopId = "r2", name = "金城商厦", order = 2),
            BusStop(stopId = "r3", name = "市政府", order = 3)
        )

        // 精确匹配
        val exactCurrent = BusStop(stopId = "s1", name = "金城商厦", order = 2)
        val matchExact = RouteProjectionMath.findOppositeStop(exactCurrent, reverseStops)
        assertNotNull(matchExact)
        assertEquals("r2", matchExact?.stopId)

        // 核心站名带括号匹配
        val withParenCurrent = BusStop(stopId = "s2", name = "金城商厦（市中医院）", order = 2)
        val matchCore = RouteProjectionMath.findOppositeStop(withParenCurrent, reverseStops)
        assertNotNull(matchCore)
        assertEquals("r2", matchCore?.stopId)

        // 空反向站列表安全兜底
        assertNull(RouteProjectionMath.findOppositeStop(exactCurrent, emptyList()))
    }

    @Test
    fun testLegacyDataSourceNames_decodeAsCustom() {
        assertEquals(com.trackr.core.model.EngineMode.CUSTOM, com.trackr.core.model.EngineMode.fromName("LEGACY_SOURCE"))
        assertEquals(com.trackr.core.model.DataSourceType.CUSTOM, com.trackr.core.model.DataSourceType.fromName("LEGACY_SOURCE_B"))
        assertEquals(com.trackr.core.model.DataSourceType.CUSTOM, com.trackr.core.model.DataSourceType.fromName(null))
    }

    @Test
    fun testSanitizePlateOrFleetNo_filtersMachineHashAndKeepsValidPlate() {
        // 40 位 SHA-1 内部哈希（如数据源返回的 busId）必须过滤为空字符串
        assertEquals("", sanitizePlateOrFleetNo("d22101794720cd421783aa69b5cb240e4d68641d"))
        assertEquals("", sanitizePlateOrFleetNo("bcefa94a2a7530d0c41660dbb195ddbbc41b4b42"))
        assertEquals("", sanitizePlateOrFleetNo("5785ab7ebccd56bdd2adb2f4f1eda47e343cd719"))

        // 32 位 MD5 内部哈希
        assertEquals("", sanitizePlateOrFleetNo("c4ca4238a0b923820dcc509a6f75849b"))

        // UUID
        assertEquals("", sanitizePlateOrFleetNo("550e8400-e29b-41d4-a716-446655440000"))

        // 正常中国车牌号（含汉字）应保留
        assertEquals("沪A·D8866", sanitizePlateOrFleetNo("沪A·D8866"))
        assertEquals("桂K03853D", sanitizePlateOrFleetNo("桂K03853D"))
        assertEquals("京A12345", sanitizePlateOrFleetNo("京A12345"))

        // 正常公交自编号（短纯数字或字母数字）应保留
        assertEquals("417", sanitizePlateOrFleetNo("417"))
        assertEquals("K102", sanitizePlateOrFleetNo("K102"))
        assertEquals("038", sanitizePlateOrFleetNo("038"))

        // 空串与 null 处理
        assertEquals("", sanitizePlateOrFleetNo(null))
        assertEquals("", sanitizePlateOrFleetNo(""))
        assertEquals("", sanitizePlateOrFleetNo("   "))
    }

    @Test
    fun testFormatBusChipShortText_preventsOverflowOnHash() {
        // 遇到 40 位哈希时应降级展示为“在途”，防止挤爆走向条
        assertEquals("在途", formatBusChipShortText("d22101794720cd421783aa69b5cb240e4d68641d"))
        assertEquals("在途", formatBusChipShortText(""))

        // 正常车牌号提取核心数字后缀
        assertEquals("8866", formatBusChipShortText("沪A·D8866"))
        assertEquals("3853D", formatBusChipShortText("桂K03853D"))

        // 纯数字自编号保持不变
        assertEquals("417", formatBusChipShortText("417"))
        assertEquals("K102", formatBusChipShortText("K102"))
    }
}
