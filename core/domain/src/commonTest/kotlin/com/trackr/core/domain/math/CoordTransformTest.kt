package com.trackr.core.domain.math

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CoordTransformTest {

    @Test
    fun `境外坐标不偏移`() {
        val (tokyoLat, tokyoLng) = CoordTransform.wgs84ToGcj02(35.6812, 139.7671)
        assertEquals(35.6812, tokyoLat, 1e-9)
        assertEquals(139.7671, tokyoLng, 1e-9)
    }

    @Test
    fun `往返转换误差小于一米`() {
        // 国内任意点，仅用于验证正反转换的自洽性
        val wgsLat = 31.0
        val wgsLng = 121.0
        val (gcjLat, gcjLng) = CoordTransform.wgs84ToGcj02(wgsLat, wgsLng)
        val (backLat, backLng) = CoordTransform.gcj02ToWgs84(gcjLat, gcjLng)

        // 1e-5 度 ≈ 1.1 米
        assertEquals(wgsLat, backLat, 1e-5)
        assertEquals(wgsLng, backLng, 1e-5)
    }

    @Test
    fun `坐标串转换保持经度在前`() {
        val result = CoordTransform.wgs84PairToGcj02Pair("114.0579,22.5431")
        val parts = result.split(",")
        assertEquals(2, parts.size)
        val lng = parts[0].toDouble()
        val lat = parts[1].toDouble()
        // 经度是两位数以上且大于纬度，转换后顺序不能颠倒
        assertTrue(lng > 100.0 && lat in 20.0..25.0, "经度纬度疑似颠倒: $result")
    }

    @Test
    fun `GCJ02转BD09落在已知参考值上`() {
        // 参考值按百度坐标转换的公开公式离线算得（上海人民广场一带）
        val (bdLat, bdLng) = CoordTransform.gcj02ToBd09(31.2304, 121.4737)
        assertEquals(31.236334819793708, bdLat, 1e-6)
        assertEquals(121.48023740342614, bdLng, 1e-6)
    }

    @Test
    fun `WGS84与BD09往返误差小于两米`() {
        val (bdLat, bdLng) = CoordTransform.wgs84ToBd09(31.2304, 121.4737)
        val (backLat, backLng) = CoordTransform.bd09ToWgs84(bdLat, bdLng)
        assertEquals(31.2304, backLat, 2e-5)
        assertEquals(121.4737, backLng, 2e-5)
    }
}
