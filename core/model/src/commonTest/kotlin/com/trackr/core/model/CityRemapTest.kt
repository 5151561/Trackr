package com.trackr.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** 换数据源后把已选城市对到新城市表 */
class CityRemapTest {

    private fun city(id: String, name: String, adcode: String? = null, province: String = "") =
        TransitCity(cityId = id, cityName = name, mygolbsCityCode = adcode, province = province)

    // 掌上公交写法：cityId 是带「市」的城市名
    private val nameKeyed = listOf(
        city("莆田市", "莆田", "350300", "福建"),
        city("贵阳市", "贵阳", "520100", "贵州"),
        city("漳州市角美台商投资区", "漳州市角美台商投资区", province = "福建")
    )

    // 车来了写法：cityId 是数字编号，同一个区划码下可能有几条
    private val numberKeyed = listOf(
        city("081", "昆明市", "530100", "云南"),
        city("342", "昆明市（安宁市 342）", "530100", "云南"),
        city("300", "莆田市", "350300", "福建")
    )

    @Test
    fun `已经是这张表里的城市原样返回`() {
        val putian = nameKeyed.first()
        assertEquals(putian, nameKeyed.findSameCity(putian))
    }

    @Test
    fun `按区划码对到另一个数据源的同一个城市`() {
        assertEquals("莆田市", nameKeyed.findSameCity(city("300", "莆田市", "350300"))?.cityId)
        assertEquals("300", numberKeyed.findSameCity(city("莆田市", "莆田", "350300"))?.cityId)
    }

    @Test
    fun `同一个区划码有几条时取名字对得上的`() {
        assertEquals("081", numberKeyed.findSameCity(city("昆明市", "昆明", "530100"))?.cityId)
    }

    @Test
    fun `没有区划码时按名字对，名字不唯一或没有就返回 null`() {
        assertEquals("贵阳市", nameKeyed.findSameCity(city("", "贵阳市"))?.cityId)
        assertNull(nameKeyed.findSameCity(city("999", "玉林", "450900")))
        assertNull(emptyList<TransitCity>().findSameCity(city("1", "莆田")))
    }
}
