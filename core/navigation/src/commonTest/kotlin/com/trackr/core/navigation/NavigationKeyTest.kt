package com.trackr.core.navigation

import com.trackr.core.model.DataSourceType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals

class NavigationKeyTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun testScreenKey_lineDetailSerialization_preservesFields() {
        val key: ScreenKey = ScreenKey.LineDetail(
            cityId = "021",
            lineId = "line_999",
            targetOrder = 8,
            stopId = "stop_123",
            source = DataSourceType.CUSTOM,
            lineName = "49路"
        )
        assertEquals(key, json.decodeFromString<ScreenKey>(json.encodeToString(key)))
    }

    @Test
    fun testScreenKey_stopDetailSerialization_preservesFields() {
        val key: ScreenKey = ScreenKey.StopDetail(
            cityId = "021",
            stopId = "stop_555",
            stopName = "陕西南路",
            physicalStId = "pst_001",
            namesakeStId = "nst_001",
            lat = 31.22,
            lng = 121.45
        )
        assertEquals(key, json.decodeFromString<ScreenKey>(json.encodeToString(key)))
    }
}
