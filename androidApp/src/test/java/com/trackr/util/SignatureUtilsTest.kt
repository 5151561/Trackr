package com.trackr.util

import android.content.pm.Signature
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SignatureUtilsTest {

    @Test
    fun selectCurrentFromHistory_returnsLastEntry() {
        // 官方文档：原始证书在下标 0，当前（轮换后）证书在最后
        val original = Signature(byteArrayOf(0x01, 0x02))
        val rotated = Signature(byteArrayOf(0x03, 0x04))
        val selected = SignatureUtils.selectCurrentFromHistory(arrayOf(original, rotated))
        assertEquals(rotated, selected)

        assertNull(SignatureUtils.selectCurrentFromHistory(null))
        assertNull(SignatureUtils.selectCurrentFromHistory(emptyArray<Signature>()))
    }

    @Test
    fun sha1Fingerprint_formatsUppercaseColonSeparated() {
        val fingerprint = SignatureUtils.sha1Fingerprint("abc".toByteArray(Charsets.UTF_8))
        assertEquals("A9:99:3E:36:47:06:81:6A:BA:3E:25:71:78:50:C2:6C:9C:D0:D8:9D", fingerprint)
    }
}
