package com.trackr.ui.screens.me

import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.model.SavedRule
import com.trackr.core.model.TransitCity
import com.trackr.core.testing.FakeRealtimeRepository
import com.trackr.core.testing.FakeSettingsRepository
import com.trackr.core.testing.FakeUserLocationStore
import com.trackr.core.testing.MainDispatcherHolder
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** 换数据源时把已选城市对到新数据源的城市表（原来在 MeViewModel 里） */
@OptIn(ExperimentalCoroutinesApi::class)
class DataSourceSwitcherTest {

    private val main = MainDispatcherHolder()
    private lateinit var settings: FakeSettingsRepository
    private lateinit var notices: MeNotices

    @BeforeTest
    fun setup() {
        main.install()
        settings = FakeSettingsRepository()
        notices = MeNotices()
    }

    @AfterTest
    fun tearDown() {
        main.reset()
    }

    private fun TestScope.switcher(
        realtime: FakeRealtimeRepository?,
        location: FakeUserLocationStore? = null
    ) = DataSourceSwitcher(
        settings = settings,
        notices = notices,
        realtime = realtime,
        userLocationStore = location,
        scope = CoroutineScope(SupervisorJob() + main.dispatcher)
    )

    private fun ruleSource(digest: String, name: String) = SavedRule(
        ruleJson = "{}",
        ruleName = name,
        ruleDigest = digest,
        approvedHostsCsv = "$digest.example.org"
    ).let { rule ->
        CustomSourceConfig(
            mode = CustomSourceMode.LOCAL_RULE,
            ruleJson = rule.ruleJson,
            ruleName = rule.ruleName,
            ruleDigest = rule.ruleDigest,
            approvedHostsCsv = rule.approvedHostsCsv,
            privacyConfirmed = true,
            savedRules = listOf(rule)
        )
    }

    @Test
    fun switchingRule_remapsSelectedCityToNewSourceCityList() = runTest(main.dispatcher) {
        // 旧规则下选的莆田：cityId 是数字编号
        settings.setCustomSource(ruleSource("a", "车来了"))
        settings.selectCity(TransitCity(cityId = "300", cityName = "莆田市", mygolbsCityCode = "350300", province = "福建"))
        val realtime = FakeRealtimeRepository().apply {
            supportedCitiesResult = Result.success(
                listOf(
                    TransitCity(cityId = "贵阳市", cityName = "贵阳", mygolbsCityCode = "520100", province = "贵州"),
                    TransitCity(cityId = "莆田市", cityName = "莆田", mygolbsCityCode = "350300", province = "福建")
                )
            )
        }

        switcher(realtime).save(ruleSource("b", "掌上公交"))
        testScheduler.advanceUntilIdle()

        assertEquals("莆田市", settings.selectedCity.value.cityId)
        assertEquals("莆田", settings.selectedCity.value.cityName)
    }

    @Test
    fun switchingRule_tellsUserWhenCityMissingInNewSource() = runTest(main.dispatcher) {
        settings.setCustomSource(ruleSource("a", "车来了"))
        settings.selectCity(TransitCity(cityId = "300", cityName = "莆田市", mygolbsCityCode = "350300"))
        val realtime = FakeRealtimeRepository().apply {
            supportedCitiesResult = Result.success(listOf(TransitCity(cityId = "贵阳市", cityName = "贵阳", mygolbsCityCode = "520100")))
        }

        switcher(realtime).save(ruleSource("b", "掌上公交"))
        testScheduler.advanceUntilIdle()

        assertEquals("300", settings.selectedCity.value.cityId)
        assertTrue(notices.messages.value.any { "莆田市" in it.text })
    }

    @Test
    fun onlyTokenChanged_doesNotRefetchCities() = runTest(main.dispatcher) {
        settings.setCustomSource(ruleSource("a", "车来了"))
        settings.selectCity(TransitCity(cityId = "300", cityName = "莆田市", mygolbsCityCode = "350300"))
        val realtime = FakeRealtimeRepository().apply {
            supportedCitiesResult = Result.success(listOf(TransitCity(cityId = "贵阳市", cityName = "贵阳", mygolbsCityCode = "520100")))
        }

        switcher(realtime).save(ruleSource("a", "车来了").copy(token = "new"))
        testScheduler.advanceUntilIdle()

        assertEquals("new", settings.customSource.value.token)
        assertEquals("300", settings.selectedCity.value.cityId)
        assertTrue(notices.messages.value.isEmpty())
    }

    @Test
    fun firstRuleImport_withoutChosenCity_picksLocatedCityInsteadOfDefault() = runTest(main.dispatcher) {
        // 新装：没选过城市，用的是默认上海（cityId 空）
        settings.selectCity(TransitCity(cityId = "", cityName = "上海", mygolbsCityCode = "310100"))
        settings.setHasSavedCity(false)
        val putian = TransitCity(cityId = "莆田市", cityName = "莆田", mygolbsCityCode = "350300", province = "福建")
        val realtime = FakeRealtimeRepository().apply {
            supportedCitiesResult = Result.success(
                listOf(TransitCity(cityId = "上海市", cityName = "上海", mygolbsCityCode = "310100"), putian)
            )
            resolveCityResult = Result.success(TransitCity(cityId = "", cityName = "莆田市", mygolbsCityCode = "350300"))
        }

        switcher(realtime, FakeUserLocationStore(25.43 to 119.0)).save(ruleSource("b", "掌上公交"))
        testScheduler.advanceUntilIdle()

        assertEquals(putian, settings.selectedCity.value)
    }

    @Test
    fun firstRuleImport_withoutLocation_stillMapsDefaultCityToNewSource() = runTest(main.dispatcher) {
        settings.selectCity(TransitCity(cityId = "", cityName = "上海", mygolbsCityCode = "310100"))
        settings.setHasSavedCity(false)
        val realtime = FakeRealtimeRepository().apply {
            supportedCitiesResult = Result.success(listOf(TransitCity(cityId = "上海市", cityName = "上海", mygolbsCityCode = "310100")))
        }

        switcher(realtime, FakeUserLocationStore(null)).save(ruleSource("b", "掌上公交"))
        testScheduler.advanceUntilIdle()

        assertEquals("上海市", settings.selectedCity.value.cityId)
    }

    @Test
    fun importPageCleared_beforeCitiesReturn_remapStillFinishes() = runTest(main.dispatcher) {
        // 在「导入规则」页导入完马上返回：页面的 ViewModel 没了，对城市不能跟着被取消
        settings.setCustomSource(ruleSource("a", "车来了"))
        settings.selectCity(TransitCity(cityId = "300", cityName = "莆田市", mygolbsCityCode = "350300"))
        val realtime = FakeRealtimeRepository().apply {
            supportedCitiesResult = Result.success(listOf(TransitCity(cityId = "莆田市", cityName = "莆田", mygolbsCityCode = "350300")))
        }
        val switcher = switcher(realtime)
        val store = ViewModelStore()
        val importPage = ViewModelProvider.create(
            store,
            viewModelFactory { initializer { RuleImportViewModel(switcher, notices, main.dispatcher) } }
        )[RuleImportViewModel::class]

        importPage.onEvent(RuleImportEvent.EditJson(SAMPLE_RULE_JSON))
        testScheduler.advanceUntilIdle()
        importPage.onEvent(RuleImportEvent.Submit)
        importPage.onEvent(RuleImportEvent.ConfirmHosts)
        assertEquals(CustomSourceMode.LOCAL_RULE, settings.customSource.value.mode)
        assertEquals("示例规则", settings.customSource.value.ruleName)

        store.clear()
        testScheduler.advanceUntilIdle()

        assertEquals("莆田市", settings.selectedCity.value.cityId)
    }
}
