package com.trackr.ui.screens.me

import androidx.compose.runtime.getValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.trackr.core.designsystem.theme.TrackrTheme
import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.network.provider.rule.RuleUrlFetchResult
import com.trackr.core.network.provider.rule.RuleUrlFetcher
import com.trackr.core.network.provider.rule.RuleValidationResult
import com.trackr.core.network.provider.rule.RuleValidator
import com.trackr.core.testing.FakeSettingsRepository
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 「数据源」页和「导入规则」页（原来是一个对话框）。
 *
 * 不要加 `qualifiers`（如 `w360dp-h800dp`）：Robolectric 里显式指定屏幕尺寸后，弹框里有输入框时 Compose 一直不空闲，
 * `setContent` 会空转到超时。默认窗口较小，列表里靠下的内容先 `performScrollTo()` 再断言。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataSourceScreenTest {

    @get:Rule
    val rule = createComposeRule()

    // 假仓库默认接了一个协议服务；这里从没接入开始
    private val settings = FakeSettingsRepository().apply { setCustomSource(CustomSourceConfig()) }
    private val notices = MeNotices()
    private val switcher = DataSourceSwitcher(settings, notices)

    private fun showImport(ruleUrlFetcher: RuleUrlFetcher? = null) {
        // 校验在当前协程里直接跑，结果确定，不依赖后台线程时序
        val viewModel = RuleImportViewModel(switcher, notices, Dispatchers.Unconfined, ruleUrlFetcher = ruleUrlFetcher)
        rule.setContent {
            TrackrTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                RuleImportScreen(state = state, onEvent = viewModel::onEvent, canPickFile = true)
            }
        }
    }

    @Test
    fun importRule_showsHostsAndRequiresPrivacyConfirmationBeforeSaving() {
        showImport()

        rule.onNodeWithTag("input_rule_json").performTextReplacement(SAMPLE_RULE_JSON)

        // 页面上就列出规则名和要访问的域名
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("card_rule_summary"))
        rule.onNodeWithTag("card_rule_summary").assertIsDisplayed()
        rule.onNodeWithText("示例规则").assertIsDisplayed()
        rule.onNodeWithText("下一步：确认域名").assertIsEnabled().performClick()

        // 未确认前尚未保存，弹出域名与定位隐私二次确认框
        assertFalse(settings.customSource.value.isConfigured)
        rule.onNodeWithText("确认规则访问的域名").assertIsDisplayed()
        // 页面上也有这些字，只认弹框里的
        rule.onNode(hasText("bus.example.org") and hasAnyAncestor(isDialog())).assertExists()
        rule.onNode(hasText("geo.example.org") and hasAnyAncestor(isDialog())).assertExists()
        rule.onNode(hasText("会发送定位坐标", substring = true) and hasAnyAncestor(isDialog())).assertExists()
        rule.onNodeWithText("你的位置坐标将被发送至上述域名", substring = true).performScrollTo().assertIsDisplayed()

        rule.onNodeWithText("确认并启用").performClick()
        rule.waitForIdle()
        val result = settings.customSource.value
        assertEquals(CustomSourceMode.LOCAL_RULE, result.mode)
        assertEquals("示例规则", result.ruleName)
        assertTrue(result.privacyConfirmed)
        assertEquals(setOf("bus.example.org", "geo.example.org"), result.approvedHosts)
    }

    @Test
    fun importRule_blocksHttpRuleAndDisablesSubmit() {
        showImport()

        rule.onNodeWithTag("input_rule_json")
            .performTextReplacement(SAMPLE_RULE_JSON.replace("https://bus.example.org/api", "http://bus.example.org/api"))

        // baseUrl 是 http 时每个引用它的端点各报一条，取第一条
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("必须使用 https:// 协议", substring = true))
        rule.onAllNodesWithText("必须使用 https:// 协议", substring = true).onFirst().assertIsDisplayed()
        rule.onNodeWithTag("btn_import_submit").assertIsNotEnabled()
    }

    @Test
    fun importRule_fetchFromUrl_loadsSummaryAndAllowsConfirmation() {
        showImport(ruleUrlFetcher = RuleUrlFetcher { RuleUrlFetchResult.Success(SAMPLE_RULE_JSON, "remote.json") })

        rule.onNodeWithTag("btn_fetch_rule_url").assertIsNotEnabled()
        rule.onNodeWithTag("input_rule_url").performTextReplacement("https://rules.example.org/remote.json")
        rule.onNodeWithTag("btn_fetch_rule_url").assertIsEnabled().performClick()

        rule.onNodeWithText("已载入：remote.json").performScrollTo().assertIsDisplayed()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("card_rule_summary"))
        rule.onNodeWithTag("card_rule_summary").assertIsDisplayed()
        rule.onNodeWithText("示例规则").assertIsDisplayed()
        rule.onNodeWithText("下一步：确认域名").assertIsEnabled()
    }

    @Test
    fun savedRules_tapAnotherRule_switchesRightAway() {
        val first = (RuleValidator.inspect(SAMPLE_RULE_JSON) as RuleValidationResult.Valid).inspection
        val otherJson = SAMPLE_RULE_JSON.replace("示例规则", "第二份规则").replace("bus.example.org", "bus.example.net")
        val second = (RuleValidator.inspect(otherJson) as RuleValidationResult.Valid).inspection
        settings.setCustomSource(
            approvedRuleSource(
                approvedRuleSource(CustomSourceConfig(), token = "t2", ruleJson = otherJson, inspection = second),
                token = "t1",
                ruleJson = SAMPLE_RULE_JSON,
                inspection = first
            )
        )
        val viewModel = DataSourceViewModel(switcher, notices)
        rule.setContent {
            TrackrTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                DataSourceScreen(state = state, onEvent = viewModel::onEvent)
            }
        }

        // 在用的第一份置顶为 Hero 卡，点第二份左侧圆点立即切换
        rule.onNodeWithTag("saved_rule_${first.digest}").assertIsSelected()
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasTestTag("switch_rule_${second.digest}"))
        rule.onNodeWithTag("switch_rule_${second.digest}").performClick()
        rule.waitForIdle()

        val result = settings.customSource.value
        assertEquals(second.digest, result.ruleDigest)
        assertEquals("t2", result.token)
        assertTrue(result.isConfigured)
        assertEquals(2, result.savedRules.size)
        rule.onNodeWithTag("saved_rule_${second.digest}").assertIsSelected()
        rule.onNodeWithTag("switch_rule_${first.digest}").assertIsNotSelected()
    }

    @Test
    fun nothingConfigured_saysSoAndOffersAddSource() {
        val viewModel = DataSourceViewModel(switcher, notices)
        rule.setContent {
            TrackrTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                DataSourceScreen(state = state, onEvent = viewModel::onEvent)
            }
        }

        rule.onNodeWithText("还没有添加数据源").assertIsDisplayed()
        rule.onNodeWithTag("btn_add_rule").assertIsDisplayed()
    }

    @Test
    fun addSource_switchToProtocolTab_savesAndActivatesServer() {
        showImport()

        rule.onNodeWithTag("tab_add_protocol").performClick()
        rule.onNodeWithTag("btn_save_protocol").assertIsNotEnabled()
        rule.onNodeWithTag("input_base_url").performTextReplacement("https://transit.example.com/v1")
        rule.onNodeWithTag("btn_save_protocol").assertIsEnabled().performClick()
        rule.waitForIdle()

        val result = settings.customSource.value
        assertEquals(CustomSourceMode.PROTOCOL_V1, result.mode)
        assertEquals("https://transit.example.com/v1", result.baseUrl)
        assertTrue(result.isConfigured)
    }

    private fun showTwoRules(): Pair<String, String> {
        val first = (RuleValidator.inspect(SAMPLE_RULE_JSON) as RuleValidationResult.Valid).inspection
        val otherJson = SAMPLE_RULE_JSON.replace("示例规则", "第二份规则").replace("bus.example.org", "bus.example.net")
        val second = (RuleValidator.inspect(otherJson) as RuleValidationResult.Valid).inspection
        settings.setCustomSource(
            approvedRuleSource(
                approvedRuleSource(CustomSourceConfig(), token = "t2", ruleJson = otherJson, inspection = second),
                token = "t1",
                ruleJson = SAMPLE_RULE_JSON,
                inspection = first
            )
        )
        val viewModel = DataSourceViewModel(switcher, notices)
        rule.setContent {
            TrackrTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                DataSourceScreen(state = state, onEvent = viewModel::onEvent)
            }
        }
        return first.digest to second.digest
    }

    @Test
    fun deleteRule_fromDetail_asksFirst_thenRemoves() {
        val first = (RuleValidator.inspect(SAMPLE_RULE_JSON) as RuleValidationResult.Valid).inspection
        val otherJson = SAMPLE_RULE_JSON.replace("示例规则", "第二份规则").replace("bus.example.org", "bus.example.net")
        val second = (RuleValidator.inspect(otherJson) as RuleValidationResult.Valid).inspection
        settings.setCustomSource(
            approvedRuleSource(
                approvedRuleSource(CustomSourceConfig(), token = "t2", ruleJson = otherJson, inspection = second),
                token = "t1",
                ruleJson = SAMPLE_RULE_JSON,
                inspection = first
            )
        )
        val viewModel = DataSourceViewModel(switcher, notices)
        rule.setContent {
            TrackrTheme {
                val state by viewModel.uiState.collectAsStateWithLifecycle()
                DataSourceDetailScreen(ruleDigest = second.digest, state = state, onEvent = viewModel::onEvent)
            }
        }

        rule.onNodeWithTag("btn_delete_source").performClick()
        // 先确认，没确认不删
        rule.onNodeWithText("删除规则「第二份规则」？").assertIsDisplayed()
        assertEquals(2, settings.customSource.value.ruleLibrary.size)

        rule.onNode(hasText("删除") and hasAnyAncestor(isDialog()) and hasClickAction()).performClick()
        rule.waitForIdle()
        assertEquals(1, settings.customSource.value.ruleLibrary.size)
        assertTrue(settings.customSource.value.isConfigured)
    }

    @Test
    fun disconnect_fromHeroCard_asksFirst_thenStopsButKeepsRules() {
        val (first, _) = showTwoRules()

        rule.onNodeWithTag("btn_disconnect_source").performClick()
        rule.onNodeWithText("停用数据源？").assertIsDisplayed()
        assertTrue(settings.customSource.value.isConfigured)

        rule.onNode(hasText("停用") and hasAnyAncestor(isDialog()) and hasClickAction()).performClick()
        rule.waitForIdle()
        assertFalse(settings.customSource.value.isConfigured)
        assertEquals(2, settings.customSource.value.ruleLibrary.size)
        rule.onNodeWithTag("switch_rule_$first").assertIsNotSelected()
    }
}
