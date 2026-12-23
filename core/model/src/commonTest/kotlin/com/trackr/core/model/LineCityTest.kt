package com.trackr.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

class LineCityTest {
    private val selected = TransitCity("034", "上海", pinyin = "shanghai", mygolbsCityCode = "310000")

    @Test
    fun legacyCityHintsRecoverSelectedCity() {
        assertEquals(selected, resolveLineCity(selected, "", "", null))
        assertEquals(selected, resolveLineCity(selected, "", "上海市", ""))
        assertEquals(selected, resolveLineCity(selected, "", "", "310000"))
        assertEquals(selected, resolveLineCity(selected, "310000", "上海", null))
        assertEquals(selected, resolveLineCity(selected, "legacy_sh", "上海市", "310000"))
        assertEquals(selected, resolveLineCity(selected, "legacy_sh", "上海", null))
    }

    @Test
    fun switchingCityDoesNotOverwriteTrackingCity() {
        val other = TransitCity("051", "深圳", mygolbsCityCode = "440300")
        assertEquals(other, resolveLineCity(selected, "051", "深圳", "440300"))
        assertEquals(other.copy(cityId = ""), resolveLineCity(selected.copy(cityId = ""), "", "深圳", "440300"))
        assertEquals(TransitCity("", "深圳"), resolveLineCity(selected, "", "深圳", null))
        assertEquals(TransitCity("051", ""), resolveLineCity(selected, "051", "", null))
    }
}
