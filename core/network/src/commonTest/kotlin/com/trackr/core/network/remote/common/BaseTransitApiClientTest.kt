package com.trackr.core.network.remote.common

import com.trackr.core.network.json.JSONObject
import com.trackr.core.network.testing.MockReply
import com.trackr.core.network.testing.mockHttpClient
import com.trackr.core.network.testing.unusedHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.url
import kotlinx.coroutines.runBlocking
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

class BaseTransitApiClientTest {

    private class TestTransitApiClient(httpClient: HttpClient) : BaseTransitApiClient(httpClient) {
        suspend fun testExecuteHttpCall(block: HttpRequestBuilder.() -> Unit): Int = executeHttpCall(block).code
        suspend fun testExecuteJson(block: HttpRequestBuilder.() -> Unit): JSONObject = executeJson(block)
        fun testIsSubwayStationName(name: String) = isSubwayStationName(name)
        fun testCleanSubwaySuffix(name: String) = cleanSubwaySuffix(name)
        fun testResolveDistance(
            serverDistance: Int?,
            userLat: Double?,
            userLng: Double?,
            stationLat: Double,
            stationLng: Double
        ) = resolveDistance(serverDistance, userLat, userLng, stationLat, stationLng)
        fun testSanitizeBusPlate(raw: String?) = sanitizeBusPlate(raw)
    }

    @Test
    fun testResolveDistance_prefersServerDistance() {
        val client = TestTransitApiClient(unusedHttpClient())

        // Server distance > 0 is preferred
        val dist = client.testResolveDistance(
            serverDistance = 350,
            userLat = 31.23,
            userLng = 121.47,
            stationLat = 31.24,
            stationLng = 121.48
        )
        assertEquals(350, dist)
    }

    @Test
    fun testExecuteHttpCallAndExecuteJson() = runBlocking {
        val http = mockHttpClient { request ->
            when (request.encodedPath) {
                "/success" -> MockReply("""{"status": "1", "data": "hello"}""")
                "/error" -> MockReply("""{"error": "fail"}""", code = 500)
                else -> MockReply("", code = 404)
            }
        }
        val client = TestTransitApiClient(http)

        val json = client.testExecuteJson { url("https://example.com/success") }
        assertEquals("1", json.getString("status"))
        assertEquals("hello", json.getString("data"))

        try {
            client.testExecuteJson { url("https://example.com/error") }
            fail("Expected IOException for HTTP 500")
        } catch (e: IOException) {
            assertTrue(e.message?.contains("500") == true)
        }
    }

    @Test
    fun testExecuteJson_errorMessageDoesNotLeakQueryParameters() = runBlocking {
        val client = TestTransitApiClient(mockHttpClient { MockReply("", code = 403) })

        try {
            client.testExecuteJson { url("https://example.com/v3/direction?key=SECRET_KEY&origin=1,2") }
            fail("Expected IOException for HTTP 403")
        } catch (e: IOException) {
            val msg = e.message.orEmpty()
            assertTrue(msg.contains("403"))
            assertTrue(msg.contains("https://example.com/v3/direction"))
            assertFalse(msg.contains("SECRET_KEY"))
            assertFalse(msg.contains("key="))
        }
    }

    @Test
    fun testNetworkTimeouts_matchOkHttpEra() {
        assertEquals(20_000L, NetworkTimeouts.REQUEST_MS)
        assertEquals(12_000L, NetworkTimeouts.CONNECT_MS)
        assertEquals(15_000L, NetworkTimeouts.READ_MS)
        assertEquals(12_000L, NetworkTimeouts.WRITE_MS)
    }

    @Test
    fun testRedactUrls_removesQueryFromAnyUrlInText() {
        assertEquals(
            "Request timeout has expired [url=https://restapi.amap.com/v3/assistant/inputtips, request_timeout=20000 ms]",
            NetworkErrors.redactUrls(
                "Request timeout has expired [url=https://restapi.amap.com/v3/assistant/inputtips?keywords=a&key=SECRET, request_timeout=20000 ms]"
            )
        )
        assertEquals(
            "failed: https://restapi.amap.com/v3/direction/transit/integrated",
            NetworkErrors.redactUrls("failed: https://restapi.amap.com/v3/direction/transit/integrated?origin=1,2&key=SECRET")
        )
        assertEquals("no url here", NetworkErrors.redactUrls("no url here"))
    }
}
