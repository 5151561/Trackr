@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.trackr.core.network.remote.common

import com.trackr.core.network.provider.rule.RuleAddressPolicy
import kotlinx.cinterop.CPointerVar
import kotlinx.cinterop.UByteVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.pointed
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import kotlinx.io.IOException
import platform.posix.AF_INET
import platform.posix.AF_INET6
import platform.posix.AF_UNSPEC
import platform.posix.SOCK_STREAM
import platform.posix.addrinfo
import platform.posix.freeaddrinfo
import platform.posix.getaddrinfo
import platform.posix.memset
import platform.posix.sockaddr_in
import platform.posix.sockaddr_in6

/**
 * iOS 规则数据源的发包前 DNS 复核：主机名解析出的地址只要有一个是回环 / 内网 / 链路本地，就拒绝这次请求。
 *
 * NSURLSession 建连时会再解析一次，TTL 极短的 DNS 重绑定理论上仍可能绕过，这里是尽力而为；
 * Android 在 OkHttp 的 DNS 层拦截，没有这个时间差。解析失败不拦，让请求自己按网络错误失败。
 */
internal suspend fun assertRuleHostResolvesPublic(host: String) {
    val clean = host.trim().removePrefix("[").removeSuffix("]")
    if (clean.isEmpty()) return
    val addresses = withContext(Dispatchers.IO) { resolveHostAddresses(clean) }
    if (addresses.any { RuleAddressPolicy.isForbiddenAddress(it, allowFakeIp = true) }) {
        throw IOException("安全拦截：$clean 解析到本地或内网地址")
    }
}

private fun resolveHostAddresses(host: String): List<ByteArray> = memScoped {
    val hints = alloc<addrinfo>()
    memset(hints.ptr, 0, sizeOf<addrinfo>().convert())
    hints.ai_family = AF_UNSPEC
    hints.ai_socktype = SOCK_STREAM
    val result = alloc<CPointerVar<addrinfo>>()
    if (getaddrinfo(host, null, hints.ptr, result.ptr) != 0) return@memScoped emptyList()
    val out = ArrayList<ByteArray>()
    try {
        var node = result.value
        while (node != null) {
            val info = node.pointed
            val sa = info.ai_addr
            if (sa != null) {
                when (info.ai_family) {
                    AF_INET -> {
                        val bytes = sa.reinterpret<sockaddr_in>().pointed.sin_addr.ptr.reinterpret<UByteVar>()
                        out += ByteArray(4) { bytes[it].toByte() }
                    }
                    AF_INET6 -> {
                        val bytes = sa.reinterpret<sockaddr_in6>().pointed.sin6_addr.ptr.reinterpret<UByteVar>()
                        out += ByteArray(16) { bytes[it].toByte() }
                    }
                }
            }
            node = info.ai_next
        }
    } finally {
        freeaddrinfo(result.value)
    }
    out
}
