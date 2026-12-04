package com.trackr.core.network.remote.common

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.plugin

internal actual fun platformHttpClient(configure: HttpClientConfig<*>.() -> Unit): HttpClient =
    HttpClient(Darwin) {
        configure()
        // Darwin 没有分开的读 / 写超时，用 socketTimeout 取读超时
        install(HttpTimeout) {
            connectTimeoutMillis = NetworkTimeouts.CONNECT_MS
            socketTimeoutMillis = NetworkTimeouts.READ_MS
        }
    }

internal actual fun platformRuleHttpClient(configure: HttpClientConfig<*>.() -> Unit): HttpClient =
    HttpClient(Darwin) {
        // Ktor 3 的 Darwin 引擎在 NSURLSessionTaskDelegate 中默认把系统重定向交回 Ktor；
        // 搭配 configure() 中的 followRedirects = false 即可完全拦截 3xx 跳转。
        configure()
        install(HttpTimeout) {
            connectTimeoutMillis = NetworkTimeouts.CONNECT_MS
            socketTimeoutMillis = NetworkTimeouts.READ_MS
        }
    }.also { client ->
        // Darwin 引擎拿不到 DNS 钩子：发请求前先自己解析一次，解析到内网 / 回环就拒绝（尽力而为，见 RuleHostGuard.ios.kt）
        client.plugin(HttpSend).intercept { request ->
            assertRuleHostResolvesPublic(request.url.host)
            execute(request)
        }
    }
