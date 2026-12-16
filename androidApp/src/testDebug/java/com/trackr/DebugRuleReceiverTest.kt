package com.trackr

import com.trackr.core.testing.FakeSettingsRepository
import com.trackr.ui.screens.me.DataSourceSwitcher
import com.trackr.ui.screens.me.MeNotices
import com.trackr.util.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class DebugRuleReceiverTest {
    @get:Rule val main = MainDispatcherRule()

    private val json = """
        {"schemaVersion":1,"name":"测试","baseUrl":"https://bus.example.org","endpoints":{
          "cities":{"static":["310100"]},
          "search":{"request":{"url":"{{baseUrl}}/search?q={{keyword|url}}"},
                    "lines":{"itemsPath":"$.lines[*]","lineId":"$.id","name":"$.name"}},
          "line":{"request":{"url":"{{baseUrl}}/line/{{lineId|url}}"},
                  "stops":{"itemsPath":"$.stops[*]","name":"$.name"}},
          "stop":{"request":{"url":"{{baseUrl}}/stop/{{stopId|url}}"},
                  "stops":{"itemsPath":"$","name":"$.name"}}
        }}
    """.trimIndent()

    @Test
    fun importActivatesOnceAndInvalidInputLeavesSourceIntact() = runTest {
        val switcher = DataSourceSwitcher(FakeSettingsRepository(), MeNotices(), scope = this)
        importDebugRule(json, switcher)
        assertTrue(switcher.current.isConfigured)
        assertEquals("测试", switcher.current.ruleName)
        val rule = switcher.current.ruleLibrary.single().copy(token = "saved")
        switcher.save(switcher.current.copy(savedRules = listOf(rule), token = rule.token))
        importDebugRule(json, switcher)
        val before = switcher.current
        assertEquals(rule, before.ruleLibrary.single())
        assertEquals("saved", before.token)
        assertTrue(runCatching { importDebugRule("{}", switcher) }.isFailure)
        assertEquals(before, switcher.current)
    }
}
