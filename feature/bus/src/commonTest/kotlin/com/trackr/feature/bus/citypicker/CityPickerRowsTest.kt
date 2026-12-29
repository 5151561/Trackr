package com.trackr.feature.bus.citypicker

import com.trackr.core.model.TransitCity
import kotlin.test.Test
import kotlin.test.assertEquals

class CityPickerRowsTest {

    private fun city(name: String, province: String) =
        TransitCity(cityId = "id_$name", cityName = name, province = province)

    private fun county(name: String, region: String, province: String) = TransitCity(
        cityId = "",
        cityName = name,
        province = province,
        parentCity = region
    )

    @Test
    fun testCountiesNestUnderPrefecture() {
        val rows = buildCityPickerRows(
            listOf(
                city("郑州", "河南"),
                city("濮阳", "河南"),
                county("范县", "濮阳", "河南"),
                county("清丰", "濮阳", "河南"),
                county("台前", "濮阳", "河南")
            )
        )

        // 郑州、濮阳 + 濮阳下面三个县 = 5 行
        assertEquals(5, rows.size)
        val puyang = rows[1] as CityPickerRow.City
        assertEquals("濮阳", puyang.city.cityName)
        assertEquals(3, puyang.countyCount)
        assertEquals(
            listOf("范县", "清丰", "台前"),
            rows.drop(2).filterIsInstance<CityPickerRow.County>().map { it.city.cityName }
        )
    }

    @Test
    fun testCityWithIdAndAreaCodeKeepsSingleRow() {
        val merged = TransitCity(
            cityId = "023",
            cityName = "鹤壁",
            province = "河南",
            mygolbsCityCode = "410600"
        )
        val rows = buildCityPickerRows(listOf(merged))
        assertEquals(1, rows.size)
        assertEquals("鹤壁", (rows[0] as CityPickerRow.City).city.cityName)
    }

    @Test
    fun testCountiesWithAreaCodeNestUnderPrefecture() {
        val yulin = TransitCity(cityId = "440", cityName = "玉林", mygolbsCityCode = "450900", province = "广西")
        val beiliu = TransitCity(cityId = "", cityName = "北流", mygolbsCityCode = "450981", province = "广西", parentCity = "玉林")
        val rongxian = TransitCity(cityId = "", cityName = "容县", mygolbsCityCode = "450921", province = "广西", parentCity = "玉林")

        val rows = buildCityPickerRows(listOf(yulin, beiliu, rongxian))

        assertEquals(3, rows.size)
        val pref = rows[0] as CityPickerRow.City
        assertEquals("玉林", pref.city.cityName)
        assertEquals(2, pref.countyCount)
        assertEquals(
            listOf("北流", "容县"),
            rows.drop(1).filterIsInstance<CityPickerRow.County>().map { it.city.cityName }
        )
    }
}
