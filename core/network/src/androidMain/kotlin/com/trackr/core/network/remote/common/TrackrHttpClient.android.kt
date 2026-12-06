package com.trackr.core.network.remote.common

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import com.trackr.core.network.provider.rule.RuleAddressPolicy
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.Dns
import java.net.InetAddress
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

internal actual fun platformHttpClient(configure: HttpClientConfig<*>.() -> Unit): HttpClient =
    HttpClient(OkHttp) {
        engine {
            config {
                connectTimeout(NetworkTimeouts.CONNECT_MS, TimeUnit.MILLISECONDS)
                readTimeout(NetworkTimeouts.READ_MS, TimeUnit.MILLISECONDS)
                writeTimeout(NetworkTimeouts.WRITE_MS, TimeUnit.MILLISECONDS)
                // 整个调用（含重定向与重试）的总时限，和 HttpTimeout 插件的总超时一致
                callTimeout(NetworkTimeouts.REQUEST_MS, TimeUnit.MILLISECONDS)
            }
        }
        configure()
    }

internal actual fun platformRuleHttpClient(configure: HttpClientConfig<*>.() -> Unit): HttpClient =
    HttpClient(OkHttp) {
        engine {
            config {
                connectTimeout(NetworkTimeouts.CONNECT_MS, TimeUnit.MILLISECONDS)
                readTimeout(NetworkTimeouts.READ_MS, TimeUnit.MILLISECONDS)
                writeTimeout(NetworkTimeouts.WRITE_MS, TimeUnit.MILLISECONDS)
                callTimeout(NetworkTimeouts.REQUEST_MS, TimeUnit.MILLISECONDS)
                // 引擎层同样禁止重定向，防止 3xx 在进入 Ktor 前泄漏坐标到未确认域名
                followRedirects(false)
                followSslRedirects(false)
                // 域名解析到回环 / 内网 / 链路本地地址一律拒绝（规则里看起来是公网域名也一样）
                dns(RuleGuardDns)
            }
        }
        configure()
    }

/** 规则数据源专用 DNS：只要解析结果里有一个是禁止访问的地址，整个主机都拒绝（放行代理 Fake-IP 198.18.0.0/15） */
internal object RuleGuardDns : Dns {
    override fun lookup(hostname: String): List<InetAddress> {
        val all = Dns.SYSTEM.lookup(hostname)
        if (all.any { RuleAddressPolicy.isForbiddenAddress(it.address, allowFakeIp = true) }) {
            throw UnknownHostException("安全拦截：$hostname 解析到本地或内网地址")
        }
        return all
    }
}

/**
 * 下载 APK 用的客户端。
 *
 * 应用共用的 [createTrackrHttpClient] 把整个调用限制在 20 秒，几十兆的安装包会被它掐断。
 * 这里不设 `callTimeout`（不限总时长），只限制连接和两次读取之间的间隔。
 */
fun createTrackrDownloadHttpClient(): HttpClient =
    HttpClient(OkHttp) {
        expectSuccess = false
        engine {
            config {
                connectTimeout(NetworkTimeouts.CONNECT_MS, TimeUnit.MILLISECONDS)
                readTimeout(NetworkTimeouts.DOWNLOAD_READ_MS, TimeUnit.MILLISECONDS)
                writeTimeout(NetworkTimeouts.WRITE_MS, TimeUnit.MILLISECONDS)
            }
        }
    }
