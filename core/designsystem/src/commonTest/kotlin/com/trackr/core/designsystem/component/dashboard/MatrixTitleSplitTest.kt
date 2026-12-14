package com.trackr.core.designsystem.component.dashboard

import kotlin.test.Test
import kotlin.test.assertEquals

class MatrixTitleSplitTest {

    @Test
    fun pureAscii_staysSingleMatrixSegment() {
        assertEquals(
            listOf(MatrixTextSegment("K03", isMatrix = true)),
            splitMatrixText("K03"),
        )
        assertEquals(
            listOf(MatrixTextSegment("K03 EXT", isMatrix = true)),
            splitMatrixText("K03 EXT"),
        )
        assertEquals(
            listOf(MatrixTextSegment("B1-2", isMatrix = true)),
            splitMatrixText("B1-2"),
        )
    }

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

    @Test
    fun pureChineseAndEmpty_handledCleanly() {
        assertEquals(
            listOf(MatrixTextSegment("旅游专线", isMatrix = false)),
            splitMatrixText("旅游专线"),
        )
        assertEquals(
            listOf(MatrixTextSegment("---", isMatrix = false)),
            splitMatrixText("---"),
        )
        assertEquals(emptyList(), splitMatrixText(""))
    }
}
