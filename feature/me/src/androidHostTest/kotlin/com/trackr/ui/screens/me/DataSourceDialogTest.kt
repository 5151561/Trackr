package com.trackr.ui.screens.me

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.network.provider.rule.RuleValidationResult
import com.trackr.core.network.provider.rule.RuleValidator
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 不要加 `qualifiers`（如 `w360dp-h800dp`）：Robolectric 里显式指定屏幕尺寸后，`AlertDialog` 里只要有输入框，
 * Compose 就一直不空闲，`setContent` 会空转到 60 秒超时（第二条还会因反复排版 OOM）。默认窗口较小，
 * 对话框里滚动区域的内容先 `performScrollTo()` 再断言。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataSourceDialogTest {

    @get:Rule
    val rule = createComposeRule()

    private val validRuleJson = """
        {
          "schemaVersion": 1,
          "name": "示例公交规则",
          "baseUrl": "https://bus.example.org/api",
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
            },
            "nearby": {
              "request": { "url": "https://geo.example.org/nearby?lat={{lat}}&lng={{lng}}" },
              "stops": { "itemsPath": "$.stops[*]", "name": "$.name" }
            }
          }
        }
    """.trimIndent()

    @Test
    fun localRuleImport_showsHostsAndRequiresPrivacyConfirmationBeforeSaving() {
        var saved: CustomSourceConfig? = null
        rule.setContent {
            TrackrTheme {
                CustomSourceDialog(
                    current = CustomSourceConfig(),
                    onSave = { saved = it },
                    onDismiss = {},
                    // 校验在当前协程里直接跑，结果确定，不依赖后台线程时序
                    validationDispatcher = Dispatchers.Unconfined
                )
            }
        }

        // 切换到本地规则模式
        rule.onNodeWithText("本地规则").performClick()

        // 粘贴合法规则 JSON
        rule.onNodeWithTag("input_rule_json").performTextReplacement(validRuleJson)

        // 展示校验通过摘要，按钮文案为「下一步」
        rule.onNodeWithText("校验通过：示例公交规则").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("下一步").assertIsEnabled().performClick()

        // 未确认前尚未保存，弹出域名与定位隐私二次确认框
        assertNull(saved)
        rule.onNodeWithText("确认规则访问的域名").assertIsDisplayed()
        rule.onNodeWithText("bus.example.org").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("geo.example.org").performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("会发送定位坐标", substring = true).performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("你的位置坐标将被发送至上述域名", substring = true).performScrollTo().assertIsDisplayed()

        // 二次确认后才保存
        rule.onNodeWithText("确认并启用").performClick()
        rule.waitForIdle()
        val result = saved!!
        assertEquals(CustomSourceMode.LOCAL_RULE, result.mode)
        assertEquals("示例公交规则", result.ruleName)
        assertTrue(result.privacyConfirmed)
        assertEquals(setOf("bus.example.org", "geo.example.org"), result.approvedHosts)
    }

    @Test
    fun localRuleImport_blocksHttpRuleAndDisablesSubmit() {
        val insecure = validRuleJson.replace("https://bus.example.org/api", "http://bus.example.org/api")
        rule.setContent {
            TrackrTheme {
                CustomSourceDialog(
                    current = CustomSourceConfig(),
                    onSave = {},
                    onDismiss = {},
                    // 校验在当前协程里直接跑，结果确定，不依赖后台线程时序
                    validationDispatcher = Dispatchers.Unconfined
                )
            }
        }

        rule.onNodeWithText("本地规则").performClick()
        rule.onNodeWithTag("input_rule_json").performTextReplacement(insecure)

        // baseUrl 是 http 时每个引用它的端点各报一条，取第一条
        rule.onAllNodesWithText("必须使用 https:// 协议", substring = true).onFirst().performScrollTo().assertIsDisplayed()
        rule.onNodeWithText("保存").assertIsNotEnabled()
    }

    @Test
    fun savedRules_tapAnotherRuleAndSave_switchesWithoutReconfirming() {
        val first = (RuleValidator.inspect(validRuleJson) as RuleValidationResult.Valid).inspection
        val otherJson = validRuleJson.replace("示例公交规则", "第二份规则").replace("bus.example.org", "bus.example.net")
        val second = (RuleValidator.inspect(otherJson) as RuleValidationResult.Valid).inspection
        val current = approvedRuleSource(
            approvedRuleSource(CustomSourceConfig(), token = "t2", ruleJson = otherJson, inspection = second),
            token = "t1",
            ruleJson = validRuleJson,
            inspection = first
        )
        var saved: CustomSourceConfig? = null
        rule.setContent {
            TrackrTheme {
                CustomSourceDialog(
                    current = current,
                    onSave = { saved = it },
                    onDismiss = {},
                    validationDispatcher = Dispatchers.Unconfined
                )
            }
        }

        // 打开时在用的是第一份，两份都列出来
        rule.onNodeWithText("示例公交规则").performScrollTo().assertIsDisplayed()
        rule.onNodeWithTag("saved_rule_${second.digest}").performScrollTo().performClick()
        rule.onNodeWithText("保存").assertIsEnabled().performClick()
        rule.waitForIdle()

        val result = saved!!
        assertEquals(second.digest, result.ruleDigest)
        assertEquals("t2", result.token)
        assertTrue(result.isConfigured)
        assertEquals(2, result.savedRules.size)
    }
}
