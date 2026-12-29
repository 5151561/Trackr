package com.trackr.core.data.repository

import com.trackr.core.data.local.SerialWriter
import com.trackr.core.data.local.TransitLocalSnapshot
import com.trackr.core.data.local.TransitLocalStore
import com.trackr.core.data.local.TransitPreferencesBatch
import com.trackr.core.model.*
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlin.test.*

class DefaultSettingsRepositoryTest {

    @Test
    fun laterCityChoiceNotLostInMemoryWhenPersistCityBlockedOnDisk() = runTest {
        val store = ControllableSettingsStore()
        val writer = SerialWriter(backgroundScope)
        val repo = DefaultSettingsRepository.create(store, writer)
        val shanghai = TransitCity(cityId = "021", cityName = "上海")
        val beijing = TransitCity(cityId = "010", cityName = "北京")

        val shanghaiStarted = CompletableDeferred<Unit>()
        val allowShanghaiFinish = CompletableDeferred<Unit>()
        store.onSaveCity = {
            if (!shanghaiStarted.isCompleted) {
                shanghaiStarted.complete(Unit)
                allowShanghaiFinish.await()
            }
        }

        val persistJob = launch(start = CoroutineStart.UNDISPATCHED) {
            repo.persistCity(shanghai)
        }
        shanghaiStarted.await()

        val selectJob = launch(start = CoroutineStart.UNDISPATCHED) {
            repo.selectCity(beijing)
        }
        // selectCity updates memory immediately while queued behind persistCity
        assertEquals("北京", repo.selectedCity.value.cityName)
        assertTrue(repo.hasSavedCity.value)

        allowShanghaiFinish.complete(Unit)
        persistJob.join()
        selectJob.join()
        repo.flushWrites()

        // Memory and disk must both converge on Beijing (newer write)
        assertEquals("北京", repo.selectedCity.value.cityName)
        assertTrue(repo.selectedCity.value.province.isNotBlank())
        assertTrue(repo.hasSavedCity.value)

        val reopened = DefaultSettingsRepository.create(store, writer)
        assertEquals("北京", reopened.selectedCity.value.cityName)
        assertTrue(reopened.hasSavedCity.value)
    }

    @Test
    fun persistCityQueuedBehindBlockedSelectCityWinsInMemoryAndDisk() = runTest {
        val store = ControllableSettingsStore()
        val writer = SerialWriter(backgroundScope)
        val repo = DefaultSettingsRepository.create(store, writer)
        val shanghai = TransitCity(cityId = "021", cityName = "上海")
        val beijing = TransitCity(cityId = "010", cityName = "北京")

        val beijingStarted = CompletableDeferred<Unit>()
        val allowBeijingFinish = CompletableDeferred<Unit>()
        store.onSaveCity = {
            if (!beijingStarted.isCompleted) {
                beijingStarted.complete(Unit)
                allowBeijingFinish.await()
            }
        }

        val selectJob = launch(start = CoroutineStart.UNDISPATCHED) {
            repo.selectCity(beijing)
        }
        beijingStarted.await()
        assertEquals("北京", repo.selectedCity.value.cityName)
        assertTrue(repo.hasSavedCity.value)

        val persistJob = launch(start = CoroutineStart.UNDISPATCHED) {
            repo.persistCity(shanghai)
        }
        // Still Beijing until Shanghai finishes writing to disk
        assertEquals("北京", repo.selectedCity.value.cityName)

        allowBeijingFinish.complete(Unit)
        selectJob.join()
        persistJob.join()
        repo.flushWrites()

        assertEquals("上海", repo.selectedCity.value.cityName)
        assertTrue(repo.hasSavedCity.value)

        val reopened = DefaultSettingsRepository.create(store, writer)
        assertEquals("上海", reopened.selectedCity.value.cityName)
        assertTrue(reopened.hasSavedCity.value)
    }

    @Test
    fun concurrentSetCustomSourceWinsOverEarlierBlockedPersistCustomSource() = runTest {
        val store = ControllableSettingsStore()
        val writer = SerialWriter(backgroundScope)
        val repo = DefaultSettingsRepository.create(store, writer)
        val sourceA = CustomSourceConfig(mode = CustomSourceMode.PROTOCOL_V1, baseUrl = "https://a.example.com/", token = " tokA ")
        val sourceB = CustomSourceConfig(mode = CustomSourceMode.PROTOCOL_V1, baseUrl = "https://b.example.com/", token = " tokB ")

        val started = CompletableDeferred<Unit>()
        val allowFinish = CompletableDeferred<Unit>()
        store.onSaveSource = {
            if (!started.isCompleted) {
                started.complete(Unit)
                allowFinish.await()
            }
        }

        val persistJob = launch(start = CoroutineStart.UNDISPATCHED) {
            repo.persistCustomSource(sourceA)
        }
        started.await()

        repo.setCustomSource(sourceB)
        assertEquals("https://b.example.com", repo.customSource.value.baseUrl)
        assertEquals("tokB", repo.customSource.value.token)

        allowFinish.complete(Unit)
        persistJob.join()
        repo.flushWrites()

        assertEquals("https://b.example.com", repo.customSource.value.baseUrl)
        assertEquals("tokB", repo.customSource.value.token)

        val reopened = DefaultSettingsRepository.create(store, writer)
        assertEquals("https://b.example.com", reopened.customSource.value.baseUrl)
        assertEquals("tokB", reopened.customSource.value.token)
    }

    @Test
    fun persistCustomSourceQueuedBehindBlockedSetCustomSourceWinsInMemoryAndDisk() = runTest {
        val store = ControllableSettingsStore()
        val writer = SerialWriter(backgroundScope)
        val repo = DefaultSettingsRepository.create(store, writer)
        val sourceA = CustomSourceConfig(mode = CustomSourceMode.PROTOCOL_V1, baseUrl = "https://a.example.com/", token = "tokA")
        val sourceB = CustomSourceConfig(mode = CustomSourceMode.PROTOCOL_V1, baseUrl = "https://b.example.com/", token = "tokB")

        val started = CompletableDeferred<Unit>()
        val allowFinish = CompletableDeferred<Unit>()
        store.onSaveSource = {
            if (!started.isCompleted) {
                started.complete(Unit)
                allowFinish.await()
            }
        }

        repo.setCustomSource(sourceA)
        started.await()
        assertEquals("https://a.example.com", repo.customSource.value.baseUrl)

        val persistJob = launch(start = CoroutineStart.UNDISPATCHED) {
            repo.persistCustomSource(sourceB)
        }
        assertEquals("https://a.example.com", repo.customSource.value.baseUrl)

        allowFinish.complete(Unit)
        persistJob.join()
        repo.flushWrites()

        assertEquals("https://b.example.com", repo.customSource.value.baseUrl)
        assertEquals("tokB", repo.customSource.value.token)

        val reopened = DefaultSettingsRepository.create(store, writer)
        assertEquals("https://b.example.com", reopened.customSource.value.baseUrl)
        assertEquals("tokB", reopened.customSource.value.token)
    }

    @Test
    fun concurrentPreferenceSettersWinIndividuallyWhileUntouchedRestoredFieldsApply() = runTest {
        val store = ControllableSettingsStore()
        val writer = SerialWriter(backgroundScope)
        val repo = DefaultSettingsRepository.create(store, writer)

        val batchStarted = CompletableDeferred<Unit>()
        val allowBatchFinish = CompletableDeferred<Unit>()
        store.onSaveBatch = {
            if (!batchStarted.isCompleted) {
                batchStarted.complete(Unit)
                allowBatchFinish.await()
            }
        }

        val restoredProfile = UxProfile(baseStyle = VisualStyle.Nothing)
        val backup = TrackrPreferencesBackup(
            preferredTransitCodeProvider = TransitCodeProvider.ALIPAY,
            showTransitCodeButton = false,
            autoStopAfterBoarding = false,
            voiceAlerts = false,
            sortLinesByArrival = true,
            favoritesCurrentCityOnly = true,
            nearbyStopsCount = 8,
            isLiveNotificationEnabled = false,
            showOnLockScreen = false,
            alertThresholdStops = 3,
            uiMode = UiMode.Elder.name,
            railMode = RailMode.Vertical.name,
            themeMode = ThemeMode.Dark.name,
            uxProfile = restoredProfile,
        )

        val restoreJob = launch(start = CoroutineStart.UNDISPATCHED) {
            repo.restorePreferences(backup)
        }
        batchStarted.await()

        // Concurrent user edits on a subset of preferences while restorePreferences is in-flight
        repo.setVoiceAlerts(true)
        repo.setNearbyStopsCount(12)
        val providerJob = launch(start = CoroutineStart.UNDISPATCHED) {
            repo.setPreferredTransitCodeProvider(TransitCodeProvider.UNIONPAY)
        }
        assertTrue(repo.voiceAlerts.value)
        assertEquals(12, repo.nearbyStopsCount.value)
        assertEquals(TransitCodeProvider.UNIONPAY, repo.preferredTransitCodeProvider.value)

        allowBatchFinish.complete(Unit)
        restoreJob.join()
        providerJob.join()
        repo.flushWrites()

        // Concurrent edits win in memory
        assertTrue(repo.voiceAlerts.value)
        assertEquals(12, repo.nearbyStopsCount.value)
        assertEquals(TransitCodeProvider.UNIONPAY, repo.preferredTransitCodeProvider.value)
        // Untouched restored preferences still apply in memory
        assertFalse(repo.showTransitCodeButton.value)
        assertFalse(repo.autoStopAfterBoarding.value)
        assertTrue(repo.sortLinesByArrival.value)
        assertTrue(repo.favoritesCurrentCityOnly.value)
        assertFalse(repo.isLiveNotificationEnabled.value)
        assertFalse(repo.showOnLockScreen.value)
        assertEquals(3, repo.alertThresholdStops.value)
        assertEquals(UiMode.Elder, repo.uiMode.value)
        assertEquals(RailMode.Vertical, repo.railMode.value)
        assertEquals(ThemeMode.Dark, repo.themeMode.value)
        assertEquals(restoredProfile, repo.uxProfile.value)

        // Disk state matches memory for every single field
        val reopened = DefaultSettingsRepository.create(store, writer)
        assertTrue(reopened.voiceAlerts.value)
        assertEquals(12, reopened.nearbyStopsCount.value)
        assertEquals(TransitCodeProvider.UNIONPAY, reopened.preferredTransitCodeProvider.value)
        assertFalse(reopened.showTransitCodeButton.value)
        assertFalse(reopened.autoStopAfterBoarding.value)
        assertTrue(reopened.sortLinesByArrival.value)
        assertTrue(reopened.favoritesCurrentCityOnly.value)
        assertFalse(reopened.isLiveNotificationEnabled.value)
        assertFalse(reopened.showOnLockScreen.value)
        assertEquals(3, reopened.alertThresholdStops.value)
        assertEquals(UiMode.Elder, reopened.uiMode.value)
        assertEquals(RailMode.Vertical, reopened.railMode.value)
        assertEquals(ThemeMode.Dark, reopened.themeMode.value)
        assertEquals(restoredProfile, reopened.uxProfile.value)
    }

    @Test
    fun restorePreferencesQueuedBehindBlockedSetterWinsInMemoryAndDisk() = runTest {
        val store = ControllableSettingsStore()
        val writer = SerialWriter(backgroundScope)
        val repo = DefaultSettingsRepository.create(store, writer)

        val voiceStarted = CompletableDeferred<Unit>()
        val allowVoiceFinish = CompletableDeferred<Unit>()
        store.onSaveVoiceAlerts = {
            if (!voiceStarted.isCompleted) {
                voiceStarted.complete(Unit)
                allowVoiceFinish.await()
            }
        }

        repo.setVoiceAlerts(true)
        voiceStarted.await()
        assertTrue(repo.voiceAlerts.value)

        val restoreJob = launch(start = CoroutineStart.UNDISPATCHED) {
            repo.restorePreferences(
                TrackrPreferencesBackup(
                    voiceAlerts = false,
                    themeMode = ThemeMode.Dark.name,
                )
            )
        }
        // Not yet overwritten while restore is still queued
        assertTrue(repo.voiceAlerts.value)
        assertEquals(ThemeMode.System, repo.themeMode.value)

        allowVoiceFinish.complete(Unit)
        restoreJob.join()
        repo.flushWrites()

        assertFalse(repo.voiceAlerts.value)
        assertEquals(ThemeMode.Dark, repo.themeMode.value)

        val reopened = DefaultSettingsRepository.create(store, writer)
        assertFalse(reopened.voiceAlerts.value)
        assertEquals(ThemeMode.Dark, reopened.themeMode.value)
    }

    @Test
    fun failedDurableWritesThrowAndLeaveMemoryUnchangedAndDoNotBlockQueuedUpdates() = runTest {
        val store = ControllableSettingsStore()
        val writer = SerialWriter(backgroundScope)
        val repo = DefaultSettingsRepository.create(store, writer)
        val initialCity = repo.selectedCity.value
        val initialSource = repo.customSource.value

        // Fail persistCity directly
        store.onSaveCity = { error("disk full city") }
        assertFailsWith<IllegalStateException> {
            repo.persistCity(TransitCity(cityId = "010", cityName = "北京"))
        }
        assertEquals(initialCity, repo.selectedCity.value)
        assertFalse(repo.hasSavedCity.value)
        store.onSaveCity = {}

        // Fail persistCustomSource directly
        store.onSaveSource = { error("disk full source") }
        assertFailsWith<IllegalStateException> {
            repo.persistCustomSource(CustomSourceConfig(mode = CustomSourceMode.PROTOCOL_V1, baseUrl = "https://x.test"))
        }
        assertEquals(initialSource, repo.customSource.value)
        store.onSaveSource = {}

        // Fail restorePreferences directly
        store.onSaveBatch = { error("disk full batch") }
        assertFailsWith<IllegalStateException> {
            repo.restorePreferences(
                TrackrPreferencesBackup(
                    voiceAlerts = true,
                    nearbyStopsCount = 10,
                    themeMode = ThemeMode.Dark.name,
                )
            )
        }
        assertFalse(repo.voiceAlerts.value)
        assertEquals(4, repo.nearbyStopsCount.value)
        assertEquals(ThemeMode.System, repo.themeMode.value)
        store.onSaveBatch = {}

        // Failing persistCity while a newer selectCity is queued behind it
        val started = CompletableDeferred<Unit>()
        val allowFail = CompletableDeferred<Unit>()
        var calls = 0
        store.onSaveCity = {
            calls++
            if (calls == 1) {
                started.complete(Unit)
                allowFail.await()
                error("transient write failure")
            }
        }
        var persistError: Throwable? = null
        val persistJob = launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                repo.persistCity(TransitCity(cityId = "020", cityName = "广州"))
            } catch (e: IllegalStateException) {
                persistError = e
            }
        }
        started.await()

        val selectJob = launch(start = CoroutineStart.UNDISPATCHED) {
            repo.selectCity(TransitCity(cityId = "010", cityName = "北京"))
        }
        allowFail.complete(Unit)
        persistJob.join()
        selectJob.join()
        repo.flushWrites()

        assertEquals("transient write failure", persistError?.message)
        assertEquals("北京", repo.selectedCity.value.cityName)
        assertTrue(repo.hasSavedCity.value)
        val reopened = DefaultSettingsRepository.create(store, writer)
        assertEquals("北京", reopened.selectedCity.value.cityName)
        assertTrue(reopened.hasSavedCity.value)
    }

    @Test
    fun serialWriterTicketsStrictlyMatchFifoExecutionOrderAndHandleCancellation() = runTest {
        val writer = SerialWriter(backgroundScope)
        val gate = CompletableDeferred<Unit>()
        val executedOrder = mutableListOf<Long>()
        val assignedTickets = mutableListOf<Long>()

        val firstJob = writer.enqueueWithTicket(onQueued = { assignedTickets += it }) {
            gate.await()
            executedOrder += assignedTickets[0]
        }

        val cancelledRunJob = launch(start = CoroutineStart.UNDISPATCHED) {
            writer.runWithTicket { ticket ->
                executedOrder += ticket
            }
        }

        val thirdJob = writer.enqueueWithTicket(onQueued = { assignedTickets += it }) {
            executedOrder += assignedTickets[1]
        }

        val fourthResult = CompletableDeferred<Long>()
        val fourthJob = launch(start = CoroutineStart.UNDISPATCHED) {
            val t = writer.runWithTicket { ticket ->
                executedOrder += ticket
                ticket
            }
            fourthResult.complete(t)
        }

        // Cancel the second waiter while it is still queued behind the first write
        cancelledRunJob.cancel()
        yield()

        gate.complete(Unit)
        firstJob.join()
        thirdJob.join()
        fourthJob.join()
        writer.flush()

        val fourthTicket = fourthResult.await()
        assertTrue(assignedTickets[0] < assignedTickets[1])
        assertTrue(assignedTickets[1] < fourthTicket)
        assertEquals(listOf(assignedTickets[0], assignedTickets[1], fourthTicket), executedOrder)
    }

    @Test
    fun serialWriterOnCancelledScopeDoesNotDeadlock() = runTest {
        val deadScope = CoroutineScope(SupervisorJob())
        deadScope.cancel()
        val writer = SerialWriter(deadScope)

        val job = writer.enqueueWithTicket { error("should never run") }
        assertTrue(job.isCancelled)
        // Subsequent run / flush must still succeed immediately without deadlocking
        val value = writer.run { 7 }
        assertEquals(7, value)
        writer.flush()

        // Already-cancelled caller to runWithTicket throws CancellationException and does not leak turn
        var ranBlock = false
        val cancelledJob = Job().apply { cancel() }
        assertFailsWith<CancellationException> {
            withContext(cancelledJob) {
                writer.runWithTicket {
                    ranBlock = true
                }
            }
        }
        assertFalse(ranBlock)
        assertEquals(9, writer.run { 9 })
    }

    @Test
    fun concurrentMultiThreadedWritesConvergeMemoryAndDisk() = runTest {
        val store = ControllableSettingsStore()
        withContext(Dispatchers.Default) {
            val writerScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            try {
                val writer = SerialWriter(writerScope)
                val repo = DefaultSettingsRepository.create(store, writer)
                val cities = listOf(
                    TransitCity(cityId = "010", cityName = "北京"),
                    TransitCity(cityId = "021", cityName = "上海"),
                    TransitCity(cityId = "020", cityName = "广州"),
                    TransitCity(cityId = "0755", cityName = "深圳"),
                )

                coroutineScope {
                    repeat(40) { i ->
                        launch {
                            when (i % 4) {
                                0 -> repo.persistCity(cities[i % cities.size])
                                1 -> repo.selectCity(cities[i % cities.size])
                                2 -> repo.restorePreferences(
                                    TrackrPreferencesBackup(
                                        voiceAlerts = (i % 2 == 0),
                                        nearbyStopsCount = (i % 16) + 1,
                                        themeMode = if (i % 2 == 0) ThemeMode.Dark.name else ThemeMode.Light.name,
                                    )
                                )
                                3 -> {
                                    repo.setVoiceAlerts(i % 3 == 0)
                                    repo.setNearbyStopsCount((i % 16) + 1)
                                    repo.setThemeMode(if (i % 3 == 0) ThemeMode.System else ThemeMode.Dark)
                                }
                            }
                        }
                    }
                }
                repo.flushWrites()

                val reopened = DefaultSettingsRepository.create(store, writer)
                assertEquals(repo.selectedCity.value, reopened.selectedCity.value)
                assertEquals(repo.hasSavedCity.value, reopened.hasSavedCity.value)
                assertEquals(repo.voiceAlerts.value, reopened.voiceAlerts.value)
                assertEquals(repo.nearbyStopsCount.value, reopened.nearbyStopsCount.value)
                assertEquals(repo.themeMode.value, reopened.themeMode.value)
            } finally {
                writerScope.cancel()
            }
        }
    }
}

private class ControllableSettingsStore(
    initial: TransitLocalSnapshot = TransitLocalSnapshot(),
) : TransitLocalStore {
    private val lock = SynchronizedObject()
    private var snapshot: TransitLocalSnapshot = initial
    var onSaveCity: suspend () -> Unit = {}
    var onSaveSource: suspend () -> Unit = {}
    var onSaveBatch: suspend () -> Unit = {}
    var onSaveVoiceAlerts: suspend () -> Unit = {}

    private var migrationVersion = 0

    private fun update(transform: (TransitLocalSnapshot) -> TransitLocalSnapshot) {
        synchronized(lock) { snapshot = transform(snapshot) }
    }

    override suspend fun load(): TransitLocalSnapshot = synchronized(lock) { snapshot }

    override suspend fun saveSelectedCityJson(json: String) {
        onSaveCity()
        update { it.copy(selectedCityJson = json) }
    }

    override suspend fun saveEngineMode(name: String) {
        update { it.copy(engineMode = name) }
    }

    override suspend fun saveCustomSourceJson(json: String) {
        onSaveSource()
        update { it.copy(customSourceJson = json) }
    }

    override suspend fun saveTransitCodeProvider(id: String) {
        update { it.copy(transitCodeProvider = id) }
    }

    override suspend fun saveShowTransitCodeButton(enabled: Boolean) {
        update { it.copy(showTransitCodeButton = enabled) }
    }

    override suspend fun saveAutoStopAfterBoarding(enabled: Boolean) {
        update { it.copy(autoStopAfterBoarding = enabled) }
    }

    override suspend fun saveVoiceAlerts(enabled: Boolean) {
        onSaveVoiceAlerts()
        update { it.copy(voiceAlerts = enabled) }
    }

    override suspend fun saveSortLinesByArrival(enabled: Boolean) {
        update { it.copy(sortLinesByArrival = enabled) }
    }

    override suspend fun saveFavoritesCurrentCityOnly(enabled: Boolean) {
        update { it.copy(favoritesCurrentCityOnly = enabled) }
    }

    override suspend fun saveBetaUpdates(enabled: Boolean) {
        update { it.copy(betaUpdates = enabled) }
    }

    override suspend fun saveNearbyStopsCount(count: Int) {
        update { it.copy(nearbyStopsCount = count) }
    }

    override suspend fun saveLiveNotificationEnabled(enabled: Boolean) {
        update { it.copy(liveNotificationEnabled = enabled) }
    }

    override suspend fun saveShowOnLockScreen(enabled: Boolean) {
        update { it.copy(showOnLockScreen = enabled) }
    }

    override suspend fun saveAlertThresholdStops(stops: Int) {
        update { it.copy(alertThresholdStops = stops) }
    }

    override suspend fun saveUiMode(name: String) {
        update { it.copy(uiMode = name) }
    }

    override suspend fun saveRailMode(name: String) {
        update { it.copy(railMode = name) }
    }

    override suspend fun saveThemeMode(name: String) {
        update { it.copy(themeMode = name) }
    }

    override suspend fun saveThemeColors(json: String) {
        update { it.copy(themeColorsJson = json) }
    }

    override suspend fun saveCustomColorThemes(json: String) {
        update { it.copy(customColorThemesJson = json) }
    }

    override suspend fun saveUxProfile(json: String) {
        update { it.copy(uxProfileJson = json) }
    }

    override suspend fun saveFontScalePromptDismissed(dismissed: Boolean) {
        update { it.copy(fontScalePromptDismissed = dismissed) }
    }

    override suspend fun savePreferencesBatch(batch: TransitPreferencesBatch) {
        onSaveBatch()
        super.savePreferencesBatch(batch)
    }

    override suspend fun saveSearchHistory(list: List<String>) {
        update { it.copy(searchHistory = list) }
    }

    override suspend fun clearSearchHistory() {
        update { it.copy(searchHistory = emptyList()) }
    }

    override suspend fun favoritesGroupMigrationVersion(): Int = synchronized(lock) { migrationVersion }

    override suspend fun saveFavoritesGroupMigrationVersion(version: Int) {
        synchronized(lock) { migrationVersion = version }
    }
}
