package com.trackr.core.network.provider.rule

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RuleAddressPolicyTest {

    private fun v4(vararg o: Int) = ByteArray(4) { o[it].toByte() }
    private fun v6(text: String) = assertNotNull(RuleAddressPolicy.parseIpv6(text), "应能解析：$text")

    @Test
    fun `IPv4 私网、回环、链路本地、CGNAT、组播被拒，公网放行`() {
        listOf(v4(127, 0, 0, 1), v4(10, 1, 2, 3), v4(172, 16, 0, 1), v4(172, 31, 255, 255), v4(192, 168, 1, 1),
            v4(169, 254, 169, 254), v4(100, 64, 0, 1), v4(0, 0, 0, 0), v4(198, 18, 0, 1), v4(224, 0, 0, 1)
        ).forEach { assertTrue(RuleAddressPolicy.isForbiddenAddress(it), it.joinToString(".") { b -> (b.toInt() and 0xFF).toString() }) }
        listOf(v4(8, 8, 8, 8), v4(172, 32, 0, 1), v4(100, 128, 0, 1), v4(1, 1, 1, 1))
            .forEach { assertFalse(RuleAddressPolicy.isForbiddenAddress(it)) }
    }

    @Test
    fun `IPv6 各种写法解析后统一判断`() {
        assertContentEquals(v6("::1"), v6("0:0:0:0:0:0:0:1"))
        assertContentEquals(v6("::ffff:7f00:1"), v6("::ffff:127.0.0.1"))
        listOf("::", "::1", "::ffff:127.0.0.1", "0:0:0:0:0:ffff:c0a8:0101", "fe80::1%en0", "fc00::1", "fd00::1",
            "fec0::1", "ff02::1", "64:ff9b::7f00:1", "2002:0a00:0001::1", "::10.0.0.1"
        ).forEach { assertTrue(RuleAddressPolicy.isForbiddenAddress(v6(it)), it) }
        listOf("2001:4860:4860::8888", "::ffff:8.8.8.8", "64:ff9b::808:808", "2400:3200::1")
            .forEach { assertFalse(RuleAddressPolicy.isForbiddenAddress(v6(it)), it) }
    }

    @Test
    fun `非法 IPv6 与非严格 IPv4 不当成合法地址`() {
        listOf("1::2::3", "12345::1", ":1::", "1:2:3:4:5:6:7", "::ffff:1.2.3", "gggg::1")
            .forEach { assertNull(RuleAddressPolicy.parseIpv6(it), it) }
        listOf("127.1", "010.0.0.1", "1.2.3.256", "1.2.3", "a.b.c.d")
            .forEach { assertNull(RuleAddressPolicy.parseIpv4Strict(it), it) }
        assertTrue(RuleAddressPolicy.looksLikeNumericHost("2130706433"))
        assertTrue(RuleAddressPolicy.looksLikeNumericHost("0x7f.0.0.1"))
        assertFalse(RuleAddressPolicy.looksLikeNumericHost("1api.example.org"))
    }

    @Test
    fun `运行时 DNS 放行 Fake-IP 段但不放行内网与回环`() {
        assertFalse(RuleAddressPolicy.isForbiddenAddress(v4(198, 18, 1, 17), allowFakeIp = true))
        assertFalse(RuleAddressPolicy.isForbiddenAddress(v4(198, 19, 255, 254), allowFakeIp = true))
        assertFalse(RuleAddressPolicy.isForbiddenAddress(v6("::ffff:198.18.1.17"), allowFakeIp = true))
        // 默认（导入期静态校验）仍然拒绝
        assertTrue(RuleAddressPolicy.isForbiddenAddress(v4(198, 18, 1, 17)))
        // 私网、回环、链路本地在 allowFakeIp=true 时仍然拒绝
        listOf(v4(127, 0, 0, 1), v4(10, 0, 0, 1), v4(192, 168, 1, 1), v4(169, 254, 169, 254))
            .forEach { assertTrue(RuleAddressPolicy.isForbiddenAddress(it, allowFakeIp = true)) }
        assertTrue(RuleAddressPolicy.isForbiddenAddress(v6("fc00::1"), allowFakeIp = true))
    }
}
