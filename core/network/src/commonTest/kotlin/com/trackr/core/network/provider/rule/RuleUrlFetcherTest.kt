package com.trackr.core.network.provider.rule

import com.trackr.core.network.remote.common.createRuleHttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class RuleUrlFetcherTest {

    private fun fetcherWith(engine: MockEngine) = HttpRuleUrlFetcher(createRuleHttpClient(engine = engine))

    @Test
    fun fetchValidHttpsJson_returnsTextAndDisplayName() = runTest {
        val body = """{"schemaVersion":1,"name":"测试规则"}"""
        val fetcher = fetcherWith(
            MockEngine { request ->
                assertEquals("https://rules.example.org/city/beijing.json", request.url.toString())
                respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }
        )

        val result = fetcher.fetch("  https://rules.example.org/city/beijing.json  ")
        val success = assertIs<RuleUrlFetchResult.Success>(result)
        assertEquals(body, success.text)
        assertEquals("beijing.json", success.displayName)
    }

    @Test
    fun fetchRejectsBlankHttpCredentialsAndPrivateHosts() = runTest {
        var called = false
        val fetcher = fetcherWith(
            MockEngine {
                called = true
                respond("{}", HttpStatusCode.OK)
            }
        )

        val blank = assertIs<RuleUrlFetchResult.Error>(fetcher.fetch("   "))
        assertTrue("请输入" in blank.message)

        val http = assertIs<RuleUrlFetchResult.Error>(fetcher.fetch("http://rules.example.org/a.json"))
        assertTrue("https://" in http.message)

        val creds = assertIs<RuleUrlFetchResult.Error>(fetcher.fetch("https://user:pass@rules.example.org/a.json"))
        assertTrue("用户名" in creds.message)

        val local = assertIs<RuleUrlFetchResult.Error>(fetcher.fetch("https://127.0.0.1/a.json"))
        assertTrue("内网" in local.message)

        val localhost = assertIs<RuleUrlFetchResult.Error>(fetcher.fetch("https://localhost/a.json"))
        assertTrue("内网" in localhost.message)

        assertEquals(false, called)
    }

    @Test
    fun fetchFollowsSafeHttpsRedirects() = runTest {
        val seen = mutableListOf<String>()
        val fetcher = fetcherWith(
            MockEngine { request ->
                val url = request.url.toString()
                seen += url
                when (url) {
                    "https://github.example.org/releases/latest/rule.json" -> respond(
                        "",
                        HttpStatusCode.Found,
                        headersOf(HttpHeaders.Location, "https://cdn.example.org/files/v2.json")
                    )
                    "https://cdn.example.org/files/v2.json" -> respond(
                        "",
                        HttpStatusCode.MovedPermanently,
                        headersOf(HttpHeaders.Location, "/final/city.json")
                    )
                    "https://cdn.example.org/final/city.json" -> respond("""{"ok":true}""", HttpStatusCode.OK)
                    else -> error("Unexpected url: $url")
                }
            }
        )

        val success = assertIs<RuleUrlFetchResult.Success>(
            fetcher.fetch("https://github.example.org/releases/latest/rule.json")
        )
        assertEquals("""{"ok":true}""", success.text)
        assertEquals("city.json", success.displayName)
        assertEquals(
            listOf(
                "https://github.example.org/releases/latest/rule.json",
                "https://cdn.example.org/files/v2.json",
                "https://cdn.example.org/final/city.json"
            ),
            seen
        )
    }

    @Test
    fun fetchBlocksRedirectDowngradeToHttpOrPrivateHost() = runTest {
        val fetcherToHttp = fetcherWith(
            MockEngine {
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "http://evil.example.org/r.json"))
            }
        )
        val errHttp = assertIs<RuleUrlFetchResult.Error>(fetcherToHttp.fetch("https://a.example.org/r.json"))
        assertTrue("https://" in errHttp.message)

        val fetcherToLocal = fetcherWith(
            MockEngine {
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://192.168.1.1/r.json"))
            }
        )
        val errLocal = assertIs<RuleUrlFetchResult.Error>(fetcherToLocal.fetch("https://a.example.org/r.json"))
        assertTrue("内网" in errLocal.message)
    }

    @Test
    fun fetchRejectsTooManyRedirects() = runTest {
        val fetcher = fetcherWith(
            MockEngine {
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://a.example.org/loop.json"))
            }
        )

        val err = assertIs<RuleUrlFetchResult.Error>(fetcher.fetch("https://a.example.org/loop.json"))
        assertTrue("重定向次数过多" in err.message)
    }

    @Test
    fun fetchRejectsHttpErrorAndEmptyBodyAndOversizedBody() = runTest {
        val notFound = fetcherWith(MockEngine { respondError(HttpStatusCode.NotFound) })
        val err404 = assertIs<RuleUrlFetchResult.Error>(notFound.fetch("https://a.example.org/missing.json"))
        assertTrue("404" in err404.message)

        val empty = fetcherWith(MockEngine { respond("   ", HttpStatusCode.OK) })
        val errEmpty = assertIs<RuleUrlFetchResult.Error>(empty.fetch("https://a.example.org/empty.json"))
        assertTrue("为空" in errEmpty.message)

        val oversized = fetcherWith(
            MockEngine {
                respond("x".repeat(RuleValidator.MAX_RULE_BYTES + 1), HttpStatusCode.OK)
            }
        )
        val errSize = assertIs<RuleUrlFetchResult.Error>(oversized.fetch("https://a.example.org/huge.json"))
        assertTrue("256 KB" in errSize.message)
    }
}
