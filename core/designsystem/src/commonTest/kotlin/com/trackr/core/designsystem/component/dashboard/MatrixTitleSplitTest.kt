package com.trackr.core.designsystem.component.dashboard

import kotlin.test.Test
import kotlin.test.assertEquals

class MatrixTitleSplitTest {

    @Test
    fun mixedLineName_splitsDigitsLettersAndCjk() {
        assertEquals(
            listOf(
                MatrixTextSegment("23", isMatrix = true),
                MatrixTextSegment("号夜班", isMatrix = false),
            ),
            splitMatrixText("23号夜班"),
        )
        assertEquals(
            listOf(
                MatrixTextSegment("23", isMatrix = true),
                MatrixTextSegment(" 号夜班", isMatrix = false),
            ),
            splitMatrixText("23 号夜班"),
        )
        assertEquals(
            listOf(
                MatrixTextSegment("夜", isMatrix = false),
                MatrixTextSegment("23", isMatrix = true),
                MatrixTextSegment("路", isMatrix = false),
            ),
            splitMatrixText("夜23路"),
        )
        assertEquals(
            listOf(
                MatrixTextSegment("B1-2", isMatrix = true),
                MatrixTextSegment("路", isMatrix = false),
            ),
            splitMatrixText("B1-2路"),
        )
        assertEquals(
            listOf(
                MatrixTextSegment("23", isMatrix = true),
                MatrixTextSegment("路(夜班)", isMatrix = false),
            ),
            splitMatrixText("23路(夜班)"),
        )
    }
}
