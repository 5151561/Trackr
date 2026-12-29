package com.trackr.core.data.repository

import com.trackr.core.data.local.SerialWriter
import com.trackr.core.data.local.TransitLocalSnapshot
import com.trackr.core.data.local.TransitLocalStore
import com.trackr.core.data.local.TransitPreferencesBatch
import com.trackr.core.model.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class PersistentPreferencesTest {
    @Test
    fun settingsSurviveReopeningAndClampInvalidValues() = runTest {
        val store = MemoryPreferencesStore()
        val writer = SerialWriter(backgroundScope)
        val first = DefaultSettingsRepository.create(store, writer)
        assertFalse(first.hasSavedCity.value)
        first.selectCity(TransitCity(cityId = "001", cityName = "北京"))
        first.setThemeMode(ThemeMode.Dark)
        first.setEngineMode(EngineMode.CUSTOM)
        first.setNearbyStopsCount(100)
        first.setAlertThresholdStops(-5)
        first.setShowTransitCodeButton(false)
        first.setFavoritesCurrentCityOnly(true)
        first.dismissFontScalePrompt()
        val customProfile = UxProfile(
            baseStyle = VisualStyle.Nothing,
            appearanceOverride = VisualStyle.Material,
            paletteOverride = VisualStyle.Material,
            tabBarOverride = TabBarStyle.ClassicDocked,
            routeRailOverride = RouteRailStyle.ContinuousLine,
        )
        first.setUxProfile(customProfile)
        first.flushWrites()
        val reopened = DefaultSettingsRepository.create(store, writer)
        assertTrue(reopened.hasSavedCity.value)
        assertEquals("北京", reopened.selectedCity.value.cityName)
        assertEquals(ThemeMode.Dark, reopened.themeMode.value)
        assertEquals(EngineMode.CUSTOM, reopened.engineMode.value)
        assertEquals(16, reopened.nearbyStopsCount.value)
        assertEquals(AlertThreshold.MIN_STOPS, reopened.alertThresholdStops.value)
        assertFalse(reopened.showTransitCodeButton.value)
        assertTrue(reopened.favoritesCurrentCityOnly.value)
        assertTrue(reopened.fontScalePromptDismissed.value)
        assertEquals(customProfile, reopened.uxProfile.value)
    }

    @Test
    fun malformedValuesFallBackToUsableDefaults() = runTest {
        val store = MemoryPreferencesStore(TransitLocalSnapshot(
            selectedCityJson = "{broken", engineMode = "unknown", themeColorsJson = "not json",
            uxProfileJson = "{broken_json",
            nearbyStopsCount = -2, alertThresholdStops = 99, uiMode = "unknown", themeMode = "unknown"
        ))
        val settings = DefaultSettingsRepository.create(store, SerialWriter(backgroundScope))
        assertEquals("上海", settings.selectedCity.value.cityName)
        assertEquals(EngineMode.CUSTOM, settings.engineMode.value)
        assertEquals(ThemeMode.System, settings.themeMode.value)
        assertEquals(UxProfile.MaterialDefault, settings.uxProfile.value)
        assertEquals(1, settings.nearbyStopsCount.value)
        assertEquals(AlertThreshold.MAX_STOPS, settings.alertThresholdStops.value)
    }

    @Test
    fun historyIsDeduplicatedBoundedAndPersistedUnderConcurrentEdits() = runTest {
        val store = MemoryPreferencesStore()
        val writer = SerialWriter(backgroundScope)
        val history = DefaultSearchHistoryRepository.create(store, writer)
        (1..30).map { launch { history.addSearchHistory("Line $it") } }.forEach { it.join() }
        history.addSearchHistory(" line 30 ")
        history.addSearchHistory("   ")
        assertEquals(20, history.searchHistory.value.size)
        assertEquals("line 30", history.searchHistory.value.first())
        assertEquals(1, history.searchHistory.value.count { it.equals("line 30", true) })
        val reopened = DefaultSearchHistoryRepository.create(store, writer)
        assertEquals(history.searchHistory.value, reopened.searchHistory.value)
        reopened.removeSearchHistory("LINE 30")
        assertEquals(19, store.snapshot.searchHistory.size)
        reopened.clearSearchHistory()
        assertTrue(DefaultSearchHistoryRepository.create(store, writer).searchHistory.value.isEmpty())
    }

    @Test
    fun serialWriterRunPreservesOrderWithEnqueueAndPropagatesFailure() = runTest {
        val events = mutableListOf<String>()
        val errors = mutableListOf<Exception>()
        val writer = SerialWriter(backgroundScope).apply {
            onError = { errors += it }
        }
        writer.enqueue {
            delay(50)
            events += "enqueue-1"
        }
        val runResult = writer.run {
            events += "run-2"
            42
        }
        assertEquals(42, runResult)
        assertEquals(listOf("enqueue-1", "run-2"), events)

        val failure = assertFailsWith<IllegalStateException> {
            writer.run {
                events += "run-fail"
                throw IllegalStateException("disk full")
            }
        }
        assertEquals("disk full", failure.message)
        assertEquals(1, errors.size)
        assertEquals("disk full", errors.single().message)

        writer.enqueue { events += "enqueue-after-fail" }.join()
        assertEquals(listOf("enqueue-1", "run-2", "run-fail", "enqueue-after-fail"), events)
    }

    @Test
    fun durableMethodsFailClosedWithoutMutatingStateAndPersistOnSuccess() = runTest {
        val store = MemoryPreferencesStore()
        val writer = SerialWriter(backgroundScope)
        val repo = DefaultSettingsRepository.create(store, writer)
        val initialSource = repo.customSource.value
        val initialCity = repo.selectedCity.value
        val source = CustomSourceConfig(
            mode = CustomSourceMode.PROTOCOL_V1,
            baseUrl = "https://example.com/api/ ",
            token = " secret ",
        )
        val beijing = TransitCity(cityId = "010", cityName = "北京")
        val prefs = TrackrPreferencesBackup(
            preferredTransitCodeProvider = TransitCodeProvider.ALIPAY,
            showTransitCodeButton = false,
            autoStopAfterBoarding = false,
            voiceAlerts = true,
            sortLinesByArrival = true,
            favoritesCurrentCityOnly = true,
            nearbyStopsCount = 99,
            isLiveNotificationEnabled = false,
            showOnLockScreen = false,
            alertThresholdStops = 0,
            uiMode = UiMode.Elder.name,
            railMode = RailMode.Vertical.name,
            themeMode = ThemeMode.Dark.name,
            uxProfile = UxProfile(baseStyle = VisualStyle.Nothing),
        )

        // Failure leaves in-memory state untouched
        store.failSource = true
        assertFailsWith<IllegalStateException> { repo.persistCustomSource(source) }
        assertEquals(initialSource, repo.customSource.value)
        store.failSource = false

        store.failCity = true
        assertFailsWith<IllegalStateException> { repo.persistCity(beijing) }
        assertEquals(initialCity, repo.selectedCity.value)
        assertFalse(repo.hasSavedCity.value)
        store.failCity = false

        store.failBatch = true
        assertFailsWith<IllegalStateException> { repo.restorePreferences(prefs) }
        assertEquals(TransitCodeProvider.ASK_ALWAYS, repo.preferredTransitCodeProvider.value)
        assertTrue(repo.showTransitCodeButton.value)
        assertFalse(repo.voiceAlerts.value)
        assertEquals(ThemeMode.System, repo.themeMode.value)
        store.failBatch = false

        // Success persists normalized values and survives reopen
        store.batchCalls = 0
        repo.persistCustomSource(source)
        repo.persistCity(beijing)
        repo.restorePreferences(prefs.copy(uiMode = "UNKNOWN_MODE"))
        assertEquals(1, store.batchCalls)

        val reopened = DefaultSettingsRepository.create(store, writer)
        assertEquals("https://example.com/api", reopened.customSource.value.baseUrl)
        assertEquals("secret", reopened.customSource.value.token)
        assertTrue(reopened.hasSavedCity.value)
        assertEquals("北京", reopened.selectedCity.value.cityName)
        assertTrue(reopened.selectedCity.value.province.isNotBlank())
        assertEquals(TransitCodeProvider.ALIPAY, reopened.preferredTransitCodeProvider.value)
        assertFalse(reopened.showTransitCodeButton.value)
        assertFalse(reopened.autoStopAfterBoarding.value)
        assertTrue(reopened.voiceAlerts.value)
        assertTrue(reopened.sortLinesByArrival.value)
        assertTrue(reopened.favoritesCurrentCityOnly.value)
        assertEquals(16, reopened.nearbyStopsCount.value)
        assertFalse(reopened.isLiveNotificationEnabled.value)
        assertFalse(reopened.showOnLockScreen.value)
        assertEquals(AlertThreshold.MIN_STOPS, reopened.alertThresholdStops.value)
        assertEquals(UiMode.Standard, reopened.uiMode.value)
        assertEquals(RailMode.Vertical, reopened.railMode.value)
        assertEquals(ThemeMode.Dark, reopened.themeMode.value)
        assertEquals(UxProfile(baseStyle = VisualStyle.Nothing), reopened.uxProfile.value)
    }
}

private class MemoryPreferencesStore(var snapshot: TransitLocalSnapshot = TransitLocalSnapshot()) : TransitLocalStore {
    private var migrationVersion = 0
    var failSource = false
    var failCity = false
    var failBatch = false
    var batchCalls = 0
    override suspend fun load() = snapshot
    override suspend fun saveSelectedCityJson(json: String) {
        if (failCity) error("city write failed")
        snapshot = snapshot.copy(selectedCityJson = json)
    }
    override suspend fun saveEngineMode(name: String) { snapshot = snapshot.copy(engineMode = name) }
    override suspend fun saveCustomSourceJson(json: String) {
        if (failSource) error("source write failed")
        snapshot = snapshot.copy(customSourceJson = json)
    }
    override suspend fun saveTransitCodeProvider(id: String) { snapshot = snapshot.copy(transitCodeProvider = id) }
    override suspend fun saveShowTransitCodeButton(enabled: Boolean) { snapshot = snapshot.copy(showTransitCodeButton = enabled) }
    override suspend fun saveAutoStopAfterBoarding(enabled: Boolean) { snapshot = snapshot.copy(autoStopAfterBoarding = enabled) }
    override suspend fun saveVoiceAlerts(enabled: Boolean) { snapshot = snapshot.copy(voiceAlerts = enabled) }
    override suspend fun saveSortLinesByArrival(enabled: Boolean) { snapshot = snapshot.copy(sortLinesByArrival = enabled) }
    override suspend fun saveFavoritesCurrentCityOnly(enabled: Boolean) { snapshot = snapshot.copy(favoritesCurrentCityOnly = enabled) }
    override suspend fun saveBetaUpdates(enabled: Boolean) { snapshot = snapshot.copy(betaUpdates = enabled) }
    override suspend fun saveNearbyStopsCount(count: Int) { snapshot = snapshot.copy(nearbyStopsCount = count) }
    override suspend fun saveLiveNotificationEnabled(enabled: Boolean) { snapshot = snapshot.copy(liveNotificationEnabled = enabled) }
    override suspend fun saveShowOnLockScreen(enabled: Boolean) { snapshot = snapshot.copy(showOnLockScreen = enabled) }
    override suspend fun saveAlertThresholdStops(stops: Int) { snapshot = snapshot.copy(alertThresholdStops = stops) }
    override suspend fun saveUiMode(name: String) { snapshot = snapshot.copy(uiMode = name) }
    override suspend fun saveRailMode(name: String) { snapshot = snapshot.copy(railMode = name) }
    override suspend fun saveThemeMode(name: String) { snapshot = snapshot.copy(themeMode = name) }
    override suspend fun saveThemeColors(json: String) { snapshot = snapshot.copy(themeColorsJson = json) }
    override suspend fun saveUxProfile(json: String) { snapshot = snapshot.copy(uxProfileJson = json) }
    override suspend fun saveFontScalePromptDismissed(dismissed: Boolean) { snapshot = snapshot.copy(fontScalePromptDismissed = dismissed) }
    override suspend fun savePreferencesBatch(batch: TransitPreferencesBatch) {
        batchCalls++
        if (failBatch) error("batch write failed")
        super.savePreferencesBatch(batch)
    }
    override suspend fun saveSearchHistory(list: List<String>) { snapshot = snapshot.copy(searchHistory = list) }
    override suspend fun clearSearchHistory() { snapshot = snapshot.copy(searchHistory = emptyList()) }
    override suspend fun favoritesGroupMigrationVersion() = migrationVersion
    override suspend fun saveFavoritesGroupMigrationVersion(version: Int) { migrationVersion = version }
}
