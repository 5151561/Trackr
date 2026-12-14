package com.trackr.core.network.provider.rule

import com.trackr.core.network.remote.common.NetworkErrors
import io.ktor.client.HttpClient
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.header
import io.ktor.client.request.prepareRequest
import io.ktor.client.request.url
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.contentLength
import io.ktor.http.hostWithPortIfSpecified
import io.ktor.http.isSuccess
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlin.math.max
import kotlin.math.min

/** 从远程 HTTPS 链接拉取规则 JSON 的结果 */
sealed interface RuleUrlFetchResult {
    data class Success(val text: String, val displayName: String) : RuleUrlFetchResult
    data class Error(val message: String) : RuleUrlFetchResult
}

/**
 * 从用户提供的链接获取本地规则 JSON 文本。
 *
 * 复用规则专用 HTTP 客户端（禁自动重定向 + DNS 内网拦截），手动跟进有限次 HTTPS 重定向，
 * 每一跳均做 HTTPS、凭据、内网/回环主机拦截，流式截断在 [RuleValidator.MAX_RULE_BYTES] 以内。
 */
fun interface RuleUrlFetcher {
    suspend fun fetch(rawUrl: String): RuleUrlFetchResult
}

class HttpRuleUrlFetcher(
    private val httpClient: HttpClient
) : RuleUrlFetcher {

    override suspend fun fetch(rawUrl: String): RuleUrlFetchResult {
        var current = parseAndValidateUrl(rawUrl)
            .getOrElse { return RuleUrlFetchResult.Error(it.message ?: "链接格式不正确") }

        for (hop in 0..MAX_REDIRECTS) {
            val outcome = try {
                fetchOnce(current)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                return RuleUrlFetchResult.Error(friendlyError(e))
            }

            when (outcome) {
                is HopOutcome.Done -> return outcome.result
                is HopOutcome.Redirect -> {
                    if (hop == MAX_REDIRECTS) {
                        return RuleUrlFetchResult.Error("重定向次数过多")
                    }
                    val resolved = resolveRedirectUrl(current, outcome.location)
                    current = parseAndValidateUrl(resolved)
                        .getOrElse { return RuleUrlFetchResult.Error("重定向被拦截：${it.message ?: "目标地址无效"}") }
                }
            }
        }
        return RuleUrlFetchResult.Error("重定向次数过多")
    }

    private suspend fun fetchOnce(target: Url): HopOutcome =
        httpClient.prepareRequest {
            method = HttpMethod.Get
            url(target)
            header(HttpHeaders.Accept, "application/json, text/plain;q=0.9, */*;q=0.1")
        }.execute { response ->
            val code = response.status.value
            if (code in REDIRECT_CODES) {
                val location = response.headers[HttpHeaders.Location]?.trim().orEmpty()
                return@execute if (location.isEmpty()) {
                    HopOutcome.Done(RuleUrlFetchResult.Error("服务器重定向缺少目标地址"))
                } else {
                    HopOutcome.Redirect(location)
                }
            }
            if (!response.status.isSuccess()) {
                return@execute HopOutcome.Done(RuleUrlFetchResult.Error("获取失败（HTTP $code）"))
            }
            val declaredLen = response.contentLength()
            if (declaredLen != null && declaredLen > RuleValidator.MAX_RULE_BYTES) {
                return@execute HopOutcome.Done(
                    RuleUrlFetchResult.Error("规则文件超过 ${RuleValidator.MAX_RULE_BYTES / 1024} KB 上限")
                )
            }
            val text = readBoundedUtf8(response.bodyAsChannel(), RuleValidator.MAX_RULE_BYTES)
                ?: return@execute HopOutcome.Done(
                    RuleUrlFetchResult.Error("规则文件超过 ${RuleValidator.MAX_RULE_BYTES / 1024} KB 上限")
                )
            if (text.isBlank()) {
                return@execute HopOutcome.Done(RuleUrlFetchResult.Error("链接返回内容为空"))
            }
            HopOutcome.Done(RuleUrlFetchResult.Success(text = text, displayName = displayNameFor(target)))
        }

    private sealed interface HopOutcome {
        data class Done(val result: RuleUrlFetchResult) : HopOutcome
        data class Redirect(val location: String) : HopOutcome
    }

    private fun friendlyError(error: Exception): String {
        if (error is HttpRequestTimeoutException || error is ConnectTimeoutException ||
            error::class.simpleName == "SocketTimeoutException"
        ) {
            return "请求超时，请检查网络或链接是否可访问"
        }
        val raw = error.message.orEmpty()
        if (raw.startsWith("安全拦截")) return raw
        val redacted = NetworkErrors.redactUrls(raw).trim()
        return if (redacted.isBlank()) "网络请求失败" else "获取失败：$redacted"
    }

    companion object {
        private const val MAX_REDIRECTS = 5
        private val REDIRECT_CODES = setOf(301, 302, 303, 307, 308)

        internal fun parseAndValidateUrl(raw: String): Result<Url> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                return Result.failure(IllegalArgumentException("请输入规则链接"))
            }
            if (trimmed.any { it.isWhitespace() || it.code < 0x20 }) {
                return Result.failure(IllegalArgumentException("链接包含非法空白字符"))
            }
            if (!trimmed.startsWith("https://", ignoreCase = true)) {
                return Result.failure(IllegalArgumentException("链接需以 https:// 开头"))
            }
            val parsed = try {
                Url(trimmed)
            } catch (_: Exception) {
                return Result.failure(IllegalArgumentException("链接格式不正确"))
            }
            if (parsed.protocol != URLProtocol.HTTPS) {
                return Result.failure(IllegalArgumentException("链接需以 https:// 开头"))
            }
            if (parsed.user != null || parsed.password != null) {
                return Result.failure(IllegalArgumentException("链接不允许包含用户名或密码"))
            }
            val host = parsed.host.trim().lowercase()
            if (host.isEmpty()) {
                return Result.failure(IllegalArgumentException("链接缺少域名"))
            }
            if (RuleValidator.isForbiddenHost(host)) {
                return Result.failure(IllegalArgumentException("不允许访问本地或内网地址"))
            }
            return Result.success(parsed)
        }

        internal fun resolveRedirectUrl(base: Url, location: String): String {
            val trimmed = location.trim()
            return when {
                trimmed.startsWith("//") -> "https:$trimmed"
                trimmed.contains("://") -> trimmed
                trimmed.startsWith("/") -> "https://${base.hostWithPortIfSpecified}$trimmed"
                else -> {
                    val dir = base.encodedPath.substringBeforeLast('/', "")
                    val prefix = if (dir.isEmpty()) "/" else "$dir/"
                    "https://${base.hostWithPortIfSpecified}$prefix$trimmed"
                }
            }
        }

        internal fun displayNameFor(url: Url): String {
            val lastSegment = url.segments.lastOrNull { it.isNotBlank() }
            return lastSegment?.takeIf { it.length <= 64 } ?: url.host
        }

        private suspend fun readBoundedUtf8(channel: ByteReadChannel, maxBytes: Int): String? {
            var buf = ByteArray(min(maxBytes, 16 * 1024))
            var total = 0
            val chunk = ByteArray(8 * 1024)
            while (!channel.isClosedForRead) {
                val n = channel.readAvailable(chunk, 0, chunk.size)
                if (n < 0) break
                if (n == 0) {
                    if (!channel.awaitContent()) break
                    continue
                }
                if (total + n > maxBytes) {
                    channel.cancel(null)
                    return null
                }
                if (total + n > buf.size) {
                    val newSize = min(maxBytes, max(buf.size * 2, total + n))
                    buf = buf.copyOf(newSize)
                }
                chunk.copyInto(buf, destinationOffset = total, startIndex = 0, endIndex = n)
                total += n
            }
            return buf.decodeToString(startIndex = 0, endIndex = total)
        }
    }
}
