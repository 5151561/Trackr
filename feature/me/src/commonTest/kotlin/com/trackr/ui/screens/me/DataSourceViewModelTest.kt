package com.trackr.ui.screens.me

import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.network.provider.rule.RuleValidationResult
import com.trackr.core.network.provider.rule.RuleValidator
import com.trackr.core.testing.FakeSettingsRepository
import com.trackr.core.testing.MainDispatcherHolder
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DataSourceViewModelTest {

    private val main = MainDispatcherHolder()
    private lateinit var settings: FakeSettingsRepository
    private lateinit var notices: MeNotices

    private val first = assertIs<RuleValidationResult.Valid>(RuleValidator.inspect(SAMPLE_RULE_JSON)).inspection
    private val secondJson = SAMPLE_RULE_JSON.replace("示例规则", "第二份规则").replace("bus.example.org", "bus.example.net")
    private val second = assertIs<RuleValidationResult.Valid>(RuleValidator.inspect(secondJson)).inspection

    /** 两份规则，在用第一份；协议地址也填过 */
    private val twoRules = approvedRuleSource(
        approvedRuleSource(CustomSourceConfig(baseUrl = "https://v1.example.org"), "t2", secondJson, second),
        token = "t1",
        ruleJson = SAMPLE_RULE_JSON,
        inspection = first
    )

    @BeforeTest
    fun setup() {
        main.install()
        // 假仓库默认接了一个协议服务；这里从没接入开始
        settings = FakeSettingsRepository().apply { setCustomSource(CustomSourceConfig()) }
        notices = MeNotices()
    }

    @AfterTest
    fun tearDown() {
        main.reset()
    }

    private fun viewModel() = DataSourceViewModel(DataSourceSwitcher(settings, notices), notices)

    @Test
    fun nothingConfigured_showsNoActiveSource() = runTest(main.dispatcher) {
        val state = viewModel().uiState.value
        assertNull(state.active)
        assertTrue(state.rules.isEmpty())
        assertTrue(state.canAddRule)
        assertFalse(state.canSaveProtocol)
    }

    @Test
    fun tapAnotherRule_switchesRightAway_withItsOwnToken() = runTest(main.dispatcher) {
        settings.setCustomSource(twoRules)
        val vm = viewModel()
        testScheduler.advanceUntilIdle()
        assertEquals(listOf(second.digest to false, first.digest to true), vm.uiState.value.rules.map { it.digest to it.active })
        assertEquals("示例规则", vm.uiState.value.active?.title)

        vm.onEvent(DataSourceEvent.UseRule(second.digest))
        testScheduler.advanceUntilIdle()

        val saved = settings.customSource.value
        assertEquals(second.digest, saved.ruleDigest)
        assertEquals("t2", saved.token)
        assertTrue(saved.isConfigured)
        assertEquals(listOf(second.digest to true, first.digest to false), vm.uiState.value.rules.map { it.digest to it.active })
        assertEquals("第二份规则", vm.uiState.value.active?.title)
        assertTrue(vm.uiState.value.userMessages.any { "第二份规则" in it.text })
    }

    @Test
    fun deleteActiveRule_leavesNoActiveSource_otherRuleStays() = runTest(main.dispatcher) {
        settings.setCustomSource(twoRules)
        val vm = viewModel()

        vm.onEvent(DataSourceEvent.DeleteRule(first.digest))
        testScheduler.advanceUntilIdle()

        assertNull(vm.uiState.value.active)
        assertEquals(listOf(second.digest), vm.uiState.value.rules.map { it.digest })
        assertEquals("https://v1.example.org", settings.customSource.value.baseUrl)
    }

    @Test
    fun setTokenOnInactiveRule_doesNotTouchActiveToken() = runTest(main.dispatcher) {
        settings.setCustomSource(twoRules)
        val vm = viewModel()

        vm.onEvent(DataSourceEvent.SetRuleToken(second.digest, "changed"))
        testScheduler.advanceUntilIdle()

        assertEquals("t1", settings.customSource.value.token)
        assertEquals("changed", vm.uiState.value.rules.first { it.digest == second.digest }.token)
    }

    @Test
    fun protocol_saveSwitchesFromRule_rulesStay() = runTest(main.dispatcher) {
        settings.setCustomSource(twoRules)
        val vm = viewModel()
        testScheduler.advanceUntilIdle()
        // 规则在用：协议的令牌框是空的（规则的令牌不填进来），地址已填但没在用，可以直接「保存并使用」
        assertEquals("", vm.uiState.value.protocolTokenInput)
        assertTrue(vm.uiState.value.canSaveProtocol)

        vm.onEvent(DataSourceEvent.EditBaseUrl("http://insecure.example.org"))
        testScheduler.advanceUntilIdle()
        assertTrue(vm.uiState.value.baseUrlError)
        assertFalse(vm.uiState.value.canSaveProtocol)

        vm.onEvent(DataSourceEvent.EditBaseUrl(" https://mine.example.org/trackr "))
        vm.onEvent(DataSourceEvent.EditProtocolToken("p"))
        vm.onEvent(DataSourceEvent.SaveProtocol)
        testScheduler.advanceUntilIdle()

        val saved = settings.customSource.value
        assertEquals(CustomSourceMode.PROTOCOL_V1, saved.mode)
        assertEquals("https://mine.example.org/trackr", saved.baseUrl)
        assertEquals("p", saved.token)
        assertEquals(2, saved.ruleLibrary.size)
        val state = vm.uiState.value
        assertTrue(state.protocolInUse)
        assertFalse(state.canSaveProtocol)
        assertEquals("mine.example.org", state.active?.title)
        assertTrue(state.rules.none { it.active })
    }

    @Test
    fun disconnectRule_keepsLibraryAndProtocolAddress() = runTest(main.dispatcher) {
        settings.setCustomSource(twoRules)
        val vm = viewModel()

        vm.onEvent(DataSourceEvent.Disconnect)
        testScheduler.advanceUntilIdle()

        assertNull(vm.uiState.value.active)
        assertEquals(2, vm.uiState.value.rules.size)
        assertEquals("https://v1.example.org", vm.uiState.value.baseUrlInput)
    }

    @Test
    fun libraryFull_cannotAddMore() = runTest(main.dispatcher) {
        val rules = (1..CustomSourceConfig.MAX_SAVED_RULES).map {
            com.trackr.core.model.SavedRule(ruleJson = "{}", ruleName = "r$it", ruleDigest = "d$it", approvedHostsCsv = "h$it.example.org")
        }
        settings.setCustomSource(CustomSourceConfig(mode = CustomSourceMode.LOCAL_RULE, savedRules = rules))
        val vm = viewModel()
        testScheduler.advanceUntilIdle()
        assertFalse(vm.uiState.value.canAddRule)
    }
}
