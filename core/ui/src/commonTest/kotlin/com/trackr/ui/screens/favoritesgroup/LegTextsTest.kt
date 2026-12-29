package com.trackr.ui.screens.favoritesgroup

import com.trackr.core.model.CandidateLine
import com.trackr.ui.screens.favoritesgroup.components.isStopOrderUnaligned
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * 路线规划与路线详情共用的纯函数单元测试（LegTexts.kt、BoardStopOrder.kt）。
 */
class LegTextsTest {

    private fun line(id: String, from: Int, to: Int) =
        CandidateLine(cityId = "0755", lineId = id, lineName = id, fromStopOrder = from, toStopOrder = to)

    @Test
    fun isStopOrderUnaligned_syntheticLineIdOnly() {
        assertFalse(isStopOrderUnaligned(line("B612", 5, 9)))
        assertTrue(isStopOrderUnaligned(line("line_123", 5, 9)))
    }

    @Test
    fun lineDetailNavigation_usesBoardStopOrder() {
        assertEquals(5, line("B612", 5, 9).boardStopOrderForDetail())
        assertEquals(9, line("line_1", 0, 9).boardStopOrderForDetail())
    }
}
