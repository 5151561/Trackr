package com.trackr.ui.screens.me

import com.trackr.core.data.repository.PendingRuleImport
import com.trackr.core.data.repository.PendingRuleImportHolder
import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.model.SavedRule
import com.trackr.core.network.provider.rule.RuleUrlFetchResult
import com.trackr.core.network.provider.rule.RuleUrlFetcher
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class RuleImportViewModelTest {

    private val main = MainDispatcherHolder()
    private lateinit var settings: FakeSettingsRepository
    private lateinit var notices: MeNotices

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

    private fun viewModel(
        pendingImport: PendingRuleImportHolder? = null,
        ruleUrlFetcher: RuleUrlFetcher? = null
    ) = RuleImportViewModel(
        DataSourceSwitcher(settings, notices),
        notices,
        main.dispatcher,
        pendingImport,
        ruleUrlFetcher
    )

    @Test
    fun newRule_needsHostConfirmationBeforeSaving() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.onEvent(RuleImportEvent.EditJson(SAMPLE_RULE_JSON))
        testScheduler.advanceUntilIdle()

        val summary = assertNotNull(vm.uiState.value.summary)
        assertEquals("示例规则", summary.name)
        assertEquals(listOf("bus.example.org", "geo.example.org"), summary.hosts.map { it.host }.sorted())
        assertTrue(summary.hosts.first { it.host == "geo.example.org" }.receivesLocation)
        assertFalse(vm.uiState.value.alreadyApproved)

        vm.onEvent(RuleImportEvent.EditToken(" tok "))
        vm.onEvent(RuleImportEvent.Submit)
        testScheduler.advanceUntilIdle()
        // 还没确认：没保存，弹确认
        assertFalse(settings.customSource.value.isConfigured)
        assertTrue(vm.uiState.value.confirming)

        // 返回修改：还是没保存
        vm.onEvent(RuleImportEvent.DismissConfirm)
        testScheduler.advanceUntilIdle()
        assertFalse(vm.uiState.value.confirming)
        assertFalse(settings.customSource.value.isConfigured)

        vm.onEvent(RuleImportEvent.Submit)
        vm.onEvent(RuleImportEvent.ConfirmHosts)
        testScheduler.advanceUntilIdle()
        val saved = settings.customSource.value
        assertEquals(CustomSourceMode.LOCAL_RULE, saved.mode)
        assertTrue(saved.privacyConfirmed)
        assertEquals("tok", saved.token)
        assertEquals(setOf("bus.example.org", "geo.example.org"), saved.approvedHosts)
        assertTrue(vm.uiState.value.closed)
        assertTrue(notices.messages.value.any { "示例规则" in it.text })
    }

    @Test
    fun confirmWithoutSubmit_doesNothing() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.onEvent(RuleImportEvent.EditJson(SAMPLE_RULE_JSON))
        testScheduler.advanceUntilIdle()

        vm.onEvent(RuleImportEvent.ConfirmHosts)
        testScheduler.advanceUntilIdle()

        assertFalse(settings.customSource.value.isConfigured)
        assertFalse(vm.uiState.value.closed)
    }

    @Test
    fun httpRule_showsErrors_andCannotSubmit() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.onEvent(RuleImportEvent.EditJson(SAMPLE_RULE_JSON.replace("https://bus.example.org/api", "http://bus.example.org/api")))
        testScheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.errors.any { "https://" in it })
        assertNull(vm.uiState.value.summary)
        assertFalse(vm.uiState.value.canSubmit)
        vm.onEvent(RuleImportEvent.Submit)
        assertFalse(vm.uiState.value.confirming)
    }

    @Test
    fun editedAfterValidation_staleResultIsNotUsed() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.onEvent(RuleImportEvent.EditJson(SAMPLE_RULE_JSON))
        testScheduler.advanceUntilIdle()
        assertNotNull(vm.uiState.value.summary)

        // 改了一个字：旧结果对不上，校验完之前不能提交
        vm.onEvent(RuleImportEvent.EditJson(SAMPLE_RULE_JSON.replace("示例规则", "改过的规则")))
        vm.onEvent(RuleImportEvent.Submit)
        assertFalse(vm.uiState.value.confirming)

        testScheduler.advanceUntilIdle()
        assertEquals("改过的规则", vm.uiState.value.summary?.name)
    }

    @Test
    fun ruleAlreadyApproved_importsWithoutAskingAgain() = runTest(main.dispatcher) {
        val inspection = assertIs<RuleValidationResult.Valid>(RuleValidator.inspect(SAMPLE_RULE_JSON)).inspection
        settings.setCustomSource(
            clearRuleSource(approvedRuleSource(CustomSourceConfig(), "old", SAMPLE_RULE_JSON, inspection))
        )
        val vm = viewModel()
        vm.onEvent(RuleImportEvent.EditJson(SAMPLE_RULE_JSON))
        testScheduler.advanceUntilIdle()
        assertTrue(vm.uiState.value.alreadyApproved)

        vm.onEvent(RuleImportEvent.Submit)
        testScheduler.advanceUntilIdle()

        assertFalse(vm.uiState.value.confirming)
        assertTrue(settings.customSource.value.isConfigured)
        assertEquals(1, settings.customSource.value.ruleLibrary.size)
    }

    @Test
    fun libraryFull_newRuleBlocked() = runTest(main.dispatcher) {
        val rules = (1..CustomSourceConfig.MAX_SAVED_RULES).map {
            SavedRule(ruleJson = "{}", ruleName = "r$it", ruleDigest = "d$it", approvedHostsCsv = "h$it.example.org")
        }
        settings.setCustomSource(CustomSourceConfig(mode = CustomSourceMode.LOCAL_RULE, savedRules = rules))
        val vm = viewModel()
        vm.onEvent(RuleImportEvent.EditJson(SAMPLE_RULE_JSON))
        testScheduler.advanceUntilIdle()

        assertTrue(vm.uiState.value.libraryFull)
        assertFalse(vm.uiState.value.canSubmit)
    }

    @Test
    fun fileLoaded_fillsTextAndName() = runTest(main.dispatcher) {
        val vm = viewModel()
        vm.onEvent(RuleImportEvent.FileLoaded(SAMPLE_RULE_JSON, "bus.json"))
        testScheduler.advanceUntilIdle()
        assertEquals("bus.json", vm.uiState.value.fileName)
        assertNotNull(vm.uiState.value.summary)

        vm.onEvent(RuleImportEvent.Clear)
        testScheduler.advanceUntilIdle()
        assertNull(vm.uiState.value.fileName)
        assertNull(vm.uiState.value.summary)
        assertEquals("", vm.uiState.value.ruleJson)
    }

    @Test
    fun pendingImport_loadsContentAndConsumesOnce() = runTest(main.dispatcher) {
        val holder = PendingRuleImportHolder()
        holder.offer(PendingRuleImport.Content(SAMPLE_RULE_JSON, "shared.json"))

        val vm = viewModel(pendingImport = holder)
        testScheduler.advanceUntilIdle()

        assertNull(holder.pending.value)
        assertEquals("shared.json", vm.uiState.value.fileName)
        assertEquals("示例规则", vm.uiState.value.summary?.name)

        // 第二次进入页面不再重复填入
        val vm2 = viewModel(pendingImport = holder)
        testScheduler.advanceUntilIdle()
        assertEquals("", vm2.uiState.value.ruleJson)
        assertNull(vm2.uiState.value.fileName)
    }

    @Test
    fun pendingImport_arrivingWhileOpen_replacesRuleAndClearsConfirming() = runTest(main.dispatcher) {
        val holder = PendingRuleImportHolder()
        val vm = viewModel(pendingImport = holder)
        vm.onEvent(RuleImportEvent.EditJson(SAMPLE_RULE_JSON))
        testScheduler.advanceUntilIdle()
        vm.onEvent(RuleImportEvent.Submit)
        testScheduler.advanceUntilIdle()
        assertTrue(vm.uiState.value.confirming)

        holder.offer(
            PendingRuleImport.Content(
                SAMPLE_RULE_JSON.replace("示例规则", "新打开的规则"),
                "new.json"
            )
        )
        testScheduler.advanceUntilIdle()

        assertFalse(vm.uiState.value.confirming)
        assertEquals("new.json", vm.uiState.value.fileName)
        assertEquals("新打开的规则", vm.uiState.value.summary?.name)
    }

    @Test
    fun pendingImport_error_setsFileError() = runTest(main.dispatcher) {
        val holder = PendingRuleImportHolder()
        holder.offer(PendingRuleImport.Error("规则文件超过 256 KB 上限"))

        val vm = viewModel(pendingImport = holder)
        testScheduler.advanceUntilIdle()

        assertNull(holder.pending.value)
        assertEquals("规则文件超过 256 KB 上限", vm.uiState.value.fileError)
        assertEquals("", vm.uiState.value.ruleJson)
    }

    @Test
    fun fetchUrl_successFillsJsonAndValidates() = runTest(main.dispatcher) {
        var requestedUrl: String? = null
        val fetcher = RuleUrlFetcher { url ->
            requestedUrl = url
            RuleUrlFetchResult.Success(SAMPLE_RULE_JSON, "remote.json")
        }
        val vm = viewModel(ruleUrlFetcher = fetcher)
        assertTrue(vm.uiState.value.urlFetchSupported)
        assertFalse(vm.uiState.value.canFetchUrl)

        vm.onEvent(RuleImportEvent.EditUrl("  https://rules.example.org/remote.json  "))
        testScheduler.advanceUntilIdle()
        assertTrue(vm.uiState.value.canFetchUrl)

        vm.onEvent(RuleImportEvent.FetchUrl)
        testScheduler.advanceUntilIdle()

        assertEquals("https://rules.example.org/remote.json", requestedUrl)
        assertFalse(vm.uiState.value.fetchingUrl)
        assertNull(vm.uiState.value.urlError)
        assertEquals("remote.json", vm.uiState.value.fileName)
        assertEquals("示例规则", vm.uiState.value.summary?.name)
    }

    @Test
    fun fetchUrl_errorShowsUrlError_andClearedOnEdit() = runTest(main.dispatcher) {
        val fetcher = RuleUrlFetcher { RuleUrlFetchResult.Error("获取失败（HTTP 404）") }
        val vm = viewModel(ruleUrlFetcher = fetcher)

        vm.onEvent(RuleImportEvent.EditUrl("https://rules.example.org/missing.json"))
        vm.onEvent(RuleImportEvent.FetchUrl)
        testScheduler.advanceUntilIdle()

        assertFalse(vm.uiState.value.fetchingUrl)
        assertEquals("获取失败（HTTP 404）", vm.uiState.value.urlError)
        assertEquals("", vm.uiState.value.ruleJson)

        vm.onEvent(RuleImportEvent.EditUrl("https://rules.example.org/fixed.json"))
        testScheduler.advanceUntilIdle()
        assertNull(vm.uiState.value.urlError)
    }
}
