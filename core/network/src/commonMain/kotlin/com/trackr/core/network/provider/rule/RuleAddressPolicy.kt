package com.trackr.core.network.provider.rule

/**
 * 本地规则数据源的目标地址策略：哪些 IP 不允许访问（回环、私网、链路本地、组播、保留段等）。
 *
 * 用在三处：
 * 1. 导入期静态校验 IP 字面量主机（[RuleValidator.isForbiddenHost]）；
 * 2. Android：规则专用 OkHttp 的 DNS 解析结果（建连前最后一道拦截，域名解析到内网同样拒绝）；
 * 3. iOS：发请求前预先解析一次主机名再判断（Darwin 引擎拿不到 DNS 钩子，尽力而为）。
 */
internal object RuleAddressPolicy {

    /**
     * 4 字节 IPv4 或 16 字节 IPv6 地址是否禁止访问；长度不对一律视为禁止。
     *
     * @param allowFakeIp 运行时 DNS 复核传 true：放行 `198.18.0.0/15`（RFC 2544 基准测试段，
     *   Clash / Mihomo / Surge / sing-box 等代理软件的 Fake-IP 均落在这一段，且真实内网不会用它）。
     *   导入期静态校验字面量主机时传 false，仍禁止规则直接写死 `198.18.x.x`。
     */
    fun isForbiddenAddress(addr: ByteArray, allowFakeIp: Boolean = false): Boolean = when (addr.size) {
        4 -> isForbiddenIpv4(addr, allowFakeIp)
        16 -> isForbiddenIpv6(addr, allowFakeIp)
        else -> true
    }

    private fun u(b: Byte): Int = b.toInt() and 0xFF

    private fun isForbiddenIpv4(a: ByteArray, allowFakeIp: Boolean): Boolean {
        val o0 = u(a[0])
        val o1 = u(a[1])
        val o2 = u(a[2])
        return when {
            o0 == 0 -> true // 0.0.0.0/8
            o0 == 10 -> true // 10.0.0.0/8
            o0 == 127 -> true // 127.0.0.0/8
            o0 == 100 && o1 in 64..127 -> true // 100.64.0.0/10 CGNAT
            o0 == 169 && o1 == 254 -> true // 169.254.0.0/16 链路本地 / 云元数据
            o0 == 172 && o1 in 16..31 -> true // 172.16.0.0/12
            o0 == 192 && o1 == 0 && o2 == 0 -> true // 192.0.0.0/24 协议保留
            o0 == 192 && o1 == 168 -> true // 192.168.0.0/16
            o0 == 198 && o1 in 18..19 -> !allowFakeIp // 198.18.0.0/15 基准测试 / 代理 Fake-IP
            o0 >= 224 -> true // 组播与保留段
            else -> false
        }
    }

    private fun isForbiddenIpv6(a: ByteArray, allowFakeIp: Boolean): Boolean {
        val first12Zero = (0 until 12).all { a[it] == 0.toByte() }
        if (first12Zero) {
            // :: 与 ::1，以及已废弃的 IPv4 兼容地址 ::a.b.c.d
            return if ((12 until 15).all { a[it] == 0.toByte() } && u(a[15]) <= 1) {
                true
            } else {
                isForbiddenIpv4(a.copyOfRange(12, 16), allowFakeIp)
            }
        }
        // ::ffff:a.b.c.d（IPv4 映射）
        if ((0 until 10).all { a[it] == 0.toByte() } && u(a[10]) == 0xFF && u(a[11]) == 0xFF) {
            return isForbiddenIpv4(a.copyOfRange(12, 16), allowFakeIp)
        }
        // 64:ff9b::/96（NAT64，内嵌 IPv4）
        if (u(a[0]) == 0x00 && u(a[1]) == 0x64 && u(a[2]) == 0xFF && u(a[3]) == 0x9B &&
            (4 until 12).all { a[it] == 0.toByte() }
        ) {
            return isForbiddenIpv4(a.copyOfRange(12, 16), allowFakeIp)
        }
        // 2002::/16（6to4，内嵌 IPv4）
        if (u(a[0]) == 0x20 && u(a[1]) == 0x02) {
            return isForbiddenIpv4(a.copyOfRange(2, 6), allowFakeIp)
        }
        val b0 = u(a[0])
        val b1 = u(a[1])
        return when {
            b0 and 0xFE == 0xFC -> true // fc00::/7 唯一本地
            b0 == 0xFE && (b1 and 0xC0) == 0x80 -> true // fe80::/10 链路本地
            b0 == 0xFE && (b1 and 0xC0) == 0xC0 -> true // fec0::/10 站点本地（已废弃）
            b0 == 0xFF -> true // ff00::/8 组播
            else -> false
        }
    }

    /** 严格的点分十进制 IPv4：4 段、每段 0..255、不允许前导零（避免八进制歧义） */
    fun parseIpv4Strict(text: String): ByteArray? {
        val parts = text.split('.')
        if (parts.size != 4) return null
        val out = ByteArray(4)
        for ((i, p) in parts.withIndex()) {
            if (p.isEmpty() || p.length > 3 || !p.all { it in '0'..'9' }) return null
            if (p.length > 1 && p[0] == '0') return null
            val v = p.toInt()
            if (v > 255) return null
            out[i] = v.toByte()
        }
        return out
    }

    /** 解析 IPv6 字面量（支持 `::` 压缩、末尾内嵌 IPv4、`%zone`），非法返回 null */
    fun parseIpv6(text: String): ByteArray? {
        var s = text.trim().removePrefix("[").removeSuffix("]").substringBefore('%')
        if (s.isEmpty() || !s.contains(':')) return null
        var tailV4: ByteArray? = null
        val lastColon = s.lastIndexOf(':')
        val tail = s.substring(lastColon + 1)
        if (tail.contains('.')) {
            tailV4 = parseIpv4Strict(tail) ?: return null
            s = s.substring(0, lastColon + 1) + "0:0"
        }
        val dbl = s.indexOf("::")
        if (dbl >= 0 && s.indexOf("::", dbl + 1) >= 0) return null

        fun groups(part: String): List<Int>? {
            if (part.isEmpty()) return emptyList()
            return part.split(':').map { g ->
                if (g.isEmpty() || g.length > 4) return null
                g.toIntOrNull(16) ?: return null
            }
        }

        val words: List<Int> = if (dbl >= 0) {
            val head = groups(s.substring(0, dbl)) ?: return null
            val rest = groups(s.substring(dbl + 2)) ?: return null
            val missing = 8 - head.size - rest.size
            if (missing < 1) return null
            head + List(missing) { 0 } + rest
        } else {
            groups(s)?.takeIf { it.size == 8 } ?: return null
        }
        val out = ByteArray(16)
        for ((i, w) in words.withIndex()) {
            out[i * 2] = (w ushr 8).toByte()
            out[i * 2 + 1] = (w and 0xFF).toByte()
        }
        tailV4?.copyInto(out, destinationOffset = 12)
        return out
    }

    /**
     * 像 IP 但不是严格点分十进制的主机名：`2130706433`、`127.1`、`0x7f.0.0.1`、`010.0.0.1`。
     * 系统解析器（inet_aton 兼容）可能把它们当成 IP，统一拒绝。
     */
    fun looksLikeNumericHost(host: String): Boolean {
        val labels = host.split('.')
        return labels.isNotEmpty() && labels.all { label ->
            label.isNotEmpty() && (
                label.all { it in '0'..'9' } ||
                    (label.startsWith("0x") && label.drop(2).all { it in '0'..'9' || it in 'a'..'f' })
                )
        }
    }
}
