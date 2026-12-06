package com.trackr.core.network.remote.common

import java.net.UnknownHostException
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** 规则专用客户端的 DNS 拦截：只解析本机名，不发网络请求 */
class RuleGuardDnsTest {

    @Test
    fun `解析到回环地址的主机名被拒绝`() {
        val err = assertFailsWith<UnknownHostException> { RuleGuardDns.lookup("localhost") }
        assertTrue(err.message!!.contains("安全拦截"))
    }

    @Test
    fun `IP 字面量也按解析结果拦截`() {
        assertFailsWith<UnknownHostException> { RuleGuardDns.lookup("127.0.0.1") }
        assertFailsWith<UnknownHostException> { RuleGuardDns.lookup("::1") }
    }

    @Test
    fun `代理 Fake-IP 段在运行时 DNS 放行`() {
        val addrs = RuleGuardDns.lookup("198.18.1.17")
        assertTrue(addrs.isNotEmpty())
    }
}
