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

/** 数据源配置的纯函数：只动这一步要改的字段，另一种模式的配置原样保留 */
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
        val saved = clearRuleSource(protocolInUse)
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
        val noRule = clearRuleSource(ruleInUse)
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

    private val otherRuleJson = ruleJson.replace("示例规则", "另一份规则").replace("api.example.org", "bus.example.net")
    private val otherInspection = assertIs<RuleValidationResult.Valid>(RuleValidator.inspect(otherRuleJson)).inspection

    @Test
    fun `旧版本只存了一份规则，读出来就是规则列表的第一条`() {
        val legacy = ruleInUse.copy(savedRules = emptyList())
        val library = legacy.ruleLibrary
        assertEquals(1, library.size)
        assertEquals(inspection.digest, library.single().ruleDigest)
        assertEquals("t", library.single().token)
    }

    @Test
    fun `导入第二份规则后两份都在列表里，切回第一份用它自己的令牌`() {
        val second = approvedRuleSource(ruleInUse, token = "t2", ruleJson = otherRuleJson, inspection = otherInspection)
        assertEquals(otherInspection.digest, second.ruleDigest)
        assertEquals("t2", second.token)
        assertEquals(listOf(inspection.digest, otherInspection.digest), second.savedRules.map { it.ruleDigest })

        val first = second.ruleLibrary.first { it.ruleDigest == inspection.digest }
        val back = activateSavedRule(second, first)
        assertEquals(CustomSourceMode.LOCAL_RULE, back.mode)
        assertEquals(ruleJson, back.ruleJson)
        assertEquals(inspection.approvedHostsCsv, back.approvedHostsCsv)
        assertEquals("t", back.token)
        assertTrue(back.isConfigured)
        assertEquals(2, back.savedRules.size)
    }

    @Test
    fun `同一份规则重复导入只替换那一条，不用再确认`() {
        assertTrue(isRuleApproved(ruleInUse.ruleLibrary, inspection))
        assertFalse(isRuleApproved(ruleInUse.ruleLibrary, otherInspection))
        val again = approvedRuleSource(ruleInUse, token = "new", ruleJson = ruleJson, inspection = inspection)
        assertEquals(1, again.savedRules.size)
        assertEquals("new", again.savedRules.single().token)
    }

    @Test
    fun `删掉在用的规则后保存就断开，剩下的规则还在`() {
        val two = approvedRuleSource(ruleInUse, token = "t2", ruleJson = otherRuleJson, inspection = otherInspection)
        val remaining = two.ruleLibrary.filterNot { it.ruleDigest == otherInspection.digest }
        val saved = clearRuleSource(two, remaining)
        assertFalse(saved.isConfigured)
        assertEquals("", saved.token)
        assertEquals(listOf(inspection.digest), saved.ruleLibrary.map { it.ruleDigest })
    }

    @Test
    fun `协议页签留空保存不会把规则的令牌改掉`() {
        val saved = saveProtocolSource(ruleInUse, baseUrl = "", token = "")
        assertEquals("t", saved.token)
        assertTrue(saved.isConfigured)
    }

    @Test
    fun `删掉在用的规则就断开，剩下的留着；删别的只少一条`() {
        val two = approvedRuleSource(ruleInUse, token = "t2", ruleJson = otherRuleJson, inspection = otherInspection)

        val other = removeSavedRule(two, inspection.digest)
        assertTrue(other.isConfigured)
        assertEquals(otherInspection.digest, other.ruleDigest)
        assertEquals(listOf(otherInspection.digest), other.ruleLibrary.map { it.ruleDigest })

        val active = removeSavedRule(two, otherInspection.digest)
        assertFalse(active.isConfigured)
        assertEquals("", active.token)
        assertEquals(listOf(inspection.digest), active.ruleLibrary.map { it.ruleDigest })
    }

    @Test
    fun `协议在用时删掉留着副本的规则，列表里不会再冒出来`() {
        // 规则在用时切到协议：当前配置里还留着规则的副本字段
        val toProtocol = saveProtocolSource(ruleInUse.copy(savedRules = emptyList()), "https://new.example.org", "p")
        assertEquals(listOf(inspection.digest), toProtocol.ruleLibrary.map { it.ruleDigest })

        val removed = removeSavedRule(toProtocol, inspection.digest)
        assertTrue(removed.ruleLibrary.isEmpty())
        assertEquals("p", removed.token)
        assertTrue(removed.isConfigured)
    }

    @Test
    fun `改令牌只改那一份，在用的那份当前令牌一起换`() {
        val two = approvedRuleSource(ruleInUse, token = "t2", ruleJson = otherRuleJson, inspection = otherInspection)

        val inactive = setSavedRuleToken(two, inspection.digest, " new ")
        assertEquals("t2", inactive.token)
        assertEquals("new", inactive.ruleLibrary.first { it.ruleDigest == inspection.digest }.token)

        val active = setSavedRuleToken(two, otherInspection.digest, "x")
        assertEquals("x", active.token)
        assertEquals("x", active.ruleLibrary.first { it.ruleDigest == otherInspection.digest }.token)
        assertEquals("t", active.ruleLibrary.first { it.ruleDigest == inspection.digest }.token)
    }

    @Test
    fun `停用：规则模式留着列表和协议地址，协议模式清掉地址`() {
        val noRule = disconnectSource(ruleInUse)
        assertFalse(noRule.isConfigured)
        assertEquals("https://v1.example.org", noRule.baseUrl)
        assertEquals(1, noRule.ruleLibrary.size)

        val noProtocol = disconnectSource(protocolInUse)
        assertFalse(noProtocol.isConfigured)
        assertEquals("", noProtocol.baseUrl)
        assertEquals("", noProtocol.token)
    }
}
