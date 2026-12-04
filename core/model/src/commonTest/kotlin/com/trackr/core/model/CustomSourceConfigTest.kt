package com.trackr.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CustomSourceConfigTest {

    @Test
    fun `协议模式仅接受非空 https 地址`() {
        assertFalse(CustomSourceConfig().isConfigured)
        assertFalse(CustomSourceConfig(baseUrl = "http://example.com").isConfigured)
        assertFalse(CustomSourceConfig(baseUrl = "https://").isConfigured)
        assertTrue(CustomSourceConfig(baseUrl = "https://example.com/trackr/").isConfigured)
        assertEquals("https://example.com/trackr", CustomSourceConfig(baseUrl = " https://example.com/trackr/ ").normalizedBaseUrl)
    }

    @Test
    fun `本地规则模式必须有规则内容且经用户确认域名白名单才算已接入`() {
        val unconfirmed = CustomSourceConfig(
            mode = CustomSourceMode.LOCAL_RULE,
            ruleJson = """{"schemaVersion":1}""",
            approvedHostsCsv = "api.example.com",
            privacyConfirmed = false
        )
        assertFalse(unconfirmed.isConfigured)

        val noHosts = unconfirmed.copy(approvedHostsCsv = "", privacyConfirmed = true)
        assertFalse(noHosts.isConfigured)

        val ready = unconfirmed.copy(
            approvedHostsCsv = "API.Example.com, rt.example.com , ",
            privacyConfirmed = true
        )
        assertTrue(ready.isConfigured)
        assertEquals(setOf("api.example.com", "rt.example.com"), ready.approvedHosts)
    }

    @Test
    fun `未知模式名回落到 PROTOCOL_V1`() {
        assertEquals(CustomSourceMode.PROTOCOL_V1, CustomSourceMode.fromName("UNKNOWN"))
        assertEquals(CustomSourceMode.LOCAL_RULE, CustomSourceMode.fromName("LOCAL_RULE"))
    }
}
