package com.trackr.ui.screens.me

import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.network.provider.rule.RuleValidationResult
import com.trackr.core.network.provider.rule.RuleValidator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** 数据源对话框的保存规则：只动当前页签的字段，另一种模式的配置原样保留 */
class DataSourceSaveTest {

    private val ruleJson = """
        {
          "schemaVersion": 1,
          "name": "示例规则",
          "baseUrl": "https://api.example.org",
          "endpoints": {
            "cities": { "static": ["310100"] },
            "search": {
              "request": { "url": "{{baseUrl}}/search?q={{keyword|url}}" },
              "lines": { "itemsPath": "$.lines[*]", "lineId": "$.id", "name": "$.name" }
            },
            "line": {
              "request": { "url": "{{baseUrl}}/line/{{lineId|url}}" },
              "stops": { "itemsPath": "$.stops[*]", "name": "$.name" }
            },
            "stop": {
              "request": { "url": "{{baseUrl}}/stop/{{stopId|url}}" },
              "stops": { "itemsPath": "$", "name": "$.name" }
            }
          }
        }
    """.trimIndent()

    private val inspection = assertIs<RuleValidationResult.Valid>(RuleValidator.inspect(ruleJson)).inspection

    private val protocolInUse = CustomSourceConfig(mode = CustomSourceMode.PROTOCOL_V1, baseUrl = "https://v1.example.org", token = "t")
    private val ruleInUse = CustomSourceConfig(baseUrl = "https://v1.example.org").let {
        approvedRuleSource(it, token = "t", ruleJson = ruleJson, inspection = inspection)
    }

    @Test
    fun `协议在用时规则页签留空保存，协议照旧接入`() {
        val saved = clearRuleSource(protocolInUse, token = "t")
        assertEquals(CustomSourceMode.PROTOCOL_V1, saved.mode)
        assertEquals("https://v1.example.org", saved.baseUrl)
        assertTrue(saved.isConfigured)
    }

    @Test
    fun `规则在用时协议页签留空保存，规则照旧接入`() {
        val saved = saveProtocolSource(ruleInUse, baseUrl = "", token = "t")
        assertEquals(CustomSourceMode.LOCAL_RULE, saved.mode)
        assertEquals(ruleInUse.ruleDigest, saved.ruleDigest)
        assertTrue(saved.isConfigured)
    }

    @Test
    fun `在用模式的页签清空保存等于断开，另一模式的配置仍保留`() {
        val noRule = clearRuleSource(ruleInUse, token = "t")
        assertEquals(CustomSourceMode.LOCAL_RULE, noRule.mode)
        assertFalse(noRule.isConfigured)
        assertEquals("https://v1.example.org", noRule.baseUrl)

        val noProtocol = saveProtocolSource(protocolInUse.copy(ruleJson = "x"), baseUrl = "", token = "t")
        assertEquals(CustomSourceMode.PROTOCOL_V1, noProtocol.mode)
        assertFalse(noProtocol.isConfigured)
        assertEquals("x", noProtocol.ruleJson)
    }

    @Test
    fun `填了地址或确认规则就切过去，另一模式的配置保留`() {
        val toProtocol = saveProtocolSource(ruleInUse, baseUrl = "https://new.example.org", token = "t")
        assertEquals(CustomSourceMode.PROTOCOL_V1, toProtocol.mode)
        assertEquals(ruleInUse.ruleJson, toProtocol.ruleJson)

        val toRule = approvedRuleSource(protocolInUse, token = "t", ruleJson = "  $ruleJson  ", inspection = inspection)
        assertEquals(CustomSourceMode.LOCAL_RULE, toRule.mode)
        assertEquals(ruleJson, toRule.ruleJson)
        assertEquals("https://v1.example.org", toRule.baseUrl)
        assertTrue(toRule.isConfigured)
    }
}
