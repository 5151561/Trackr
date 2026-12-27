package com.trackr.ui.screens.me

import com.trackr.core.data.backup.BackupParseResult
import com.trackr.core.data.backup.BackupRestoreMode
import com.trackr.core.data.backup.TrackrBackupCodec
import com.trackr.core.data.backup.TrackrBackupService
import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.FavoriteStation
import com.trackr.core.model.FavoriteStationLine
import com.trackr.core.model.SavedRule
import com.trackr.core.model.TrackrBackup
import com.trackr.core.model.TrackrFavoritesBackup
import com.trackr.core.model.TransitCity
import com.trackr.core.testing.FakeFavoritesRepository
import com.trackr.core.testing.FakeSettingsRepository
import com.trackr.core.testing.MainDispatcherHolder
import com.trackr.data.repository.FakeScheduledReminderRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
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
class BackupViewModelTest {

    private val main = MainDispatcherHolder()

    private lateinit var settings: FakeSettingsRepository
    private lateinit var favorites: FakeFavoritesRepository
    private lateinit var reminders: FakeScheduledReminderRepository
    private lateinit var viewModel: BackupViewModel

    @BeforeTest
    fun setup() {
        main.install()
        settings = FakeSettingsRepository()
        favorites = FakeFavoritesRepository(
            initialFavorites = listOf(
                FavoriteStationLine(
                    id = "s1",
                    cityId = "021",
                    cityName = "上海",
                    lineId = "l1",
                    lineName = "49路",
                    direction = 0,
                    startStop = "上海体育馆",
                    endStop = "汉口路",
                    targetStopId = "st1",
                    targetStopName = "徐家汇",
                    targetOrder = 2,
                )
            ),
            initialStations = listOf(
                FavoriteStation(id = "st_fav", cityId = "021", cityName = "上海", stopName = "徐家汇", stopId = "st1")
            ),
            initialGroups = listOf(FavoriteGroup(id = "g1", name = "通勤", sortOrder = 0)),
        )
        reminders = FakeScheduledReminderRepository()
        val service = TrackrBackupService(
            settings = settings,
            favorites = favorites,
            reminders = reminders,
            appVersion = "0.2.5",
        )
        viewModel = BackupViewModel(
            settings = settings,
            favorites = favorites,
            backupService = service,
            reminders = reminders,
        )
    }

    @AfterTest
    fun tearDown() {
        main.reset()
    }

    @Test
    fun localSummaryReflectsCurrentData() {
        val summary = viewModel.uiState.value.localSummary
        assertEquals(1, summary.groupsCount)
        assertEquals(1, summary.stopsCount)
        assertEquals(1, summary.stationsCount)
        assertEquals(0, summary.routesCount)
    }

    @Test
    fun exportOptionsControlEncodedBackupContents() {
        viewModel.onEvent(BackupEvent.SetExportDataSource(false))
        viewModel.onEvent(BackupEvent.SetExportFavorites(false))
        viewModel.onEvent(BackupEvent.SetExportPreferences(false))
        viewModel.onEvent(BackupEvent.SetExportReminders(false))

        val json = viewModel.buildExportJson()
        val decoded = TrackrBackupCodec.parse(json)
        // 所有项都关掉时，备份里没有可恢复数据
        assertIs<BackupParseResult.Error>(decoded)

        viewModel.onEvent(BackupEvent.SetExportFavorites(true))
        val jsonWithFavs = viewModel.buildExportJson()
        val parsed = assertIs<BackupParseResult.Success>(TrackrBackupCodec.parse(jsonWithFavs))
        assertTrue(parsed.summary.hasFavorites)
        assertFalse(parsed.summary.hasDataSource)
        assertFalse(parsed.summary.hasPreferences)
    }

    @Test
    fun failedFileReadInvalidatesPreviousRestore() = runTest(main.dispatcher) {
        val raw = TrackrBackupCodec.encode(TrackrBackup(favorites = TrackrFavoritesBackup()))
        viewModel.onEvent(BackupEvent.FileLoaded(raw, "old.json"))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.canRestore)

        viewModel.onEvent(BackupEvent.FileFailed("读取失败"))
        advanceUntilIdle()
        with(viewModel.uiState.value) {
            assertFalse(canRestore)
            assertNull(parsedBackup)
            assertNull(importFileName)
            assertEquals("", importJson)
            assertEquals("读取失败", importFileError)
        }
        viewModel.onEvent(BackupEvent.ConfirmRestore)
        advanceUntilIdle()
        assertEquals(listOf("s1"), favorites.favorites.value.map { it.id })

        viewModel.onEvent(BackupEvent.FileLoaded(raw, "new.json"))
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.canRestore)
        assertNull(viewModel.uiState.value.importFileError)
    }

    @Test
    fun pasteBackupJsonAndConfirmRestoreUpdatesRepositories() = runTest(main.dispatcher) {
        val rule = SavedRule(
            ruleJson = """{"name":"测试源","version":1}""",
            ruleName = "测试源",
            ruleDigest = "d-test",
            approvedHostsCsv = "bus.example.com",
            token = "tok",
        )
        val backup = TrackrBackup(
            exportedAtMillis = 123456L,
            dataSource = CustomSourceConfig(
                mode = CustomSourceMode.LOCAL_RULE,
                token = rule.token,
                ruleJson = rule.ruleJson,
                ruleName = rule.ruleName,
                ruleDigest = rule.ruleDigest,
                approvedHostsCsv = rule.approvedHostsCsv,
                privacyConfirmed = true,
                savedRules = listOf(rule),
            ),
            selectedCity = TransitCity(cityId = "010", cityName = "北京"),
            favorites = TrackrFavoritesBackup(
                groups = listOf(FavoriteGroup(id = "g2", name = "新分组", sortOrder = 0)),
                stops = emptyList(),
                stations = listOf(
                    FavoriteStation(id = "bj_st", cityId = "010", cityName = "北京", stopName = "国贸", stopId = "gm")
                ),
                routes = emptyList(),
                items = emptyList(),
            ),
        )
        val raw = TrackrBackupCodec.encode(backup)

        viewModel.onEvent(BackupEvent.SelectTab(BackupTab.Restore))
        viewModel.onEvent(BackupEvent.EditImportJson(raw))
        advanceUntilIdle()

        val stateAfterParse = viewModel.uiState.value
        assertIs<BackupParseResult.Success>(stateAfterParse.parsedBackup)
        assertTrue(stateAfterParse.canRestore)
        assertTrue(stateAfterParse.restoreOptions.restoreDataSource)
        assertTrue(stateAfterParse.restoreOptions.restoreFavorites)
        assertFalse(stateAfterParse.restoreOptions.restoreReminders)

        viewModel.onEvent(BackupEvent.SetRestoreMode(BackupRestoreMode.Replace))
        viewModel.onEvent(BackupEvent.ConfirmRestore)
        advanceUntilIdle()

        assertEquals("d-test", settings.customSource.value.ruleDigest)
        assertEquals("北京", settings.selectedCity.value.cityName)
        assertEquals(listOf("bj_st"), favorites.favoriteStations.value.map { it.id })
        assertTrue(favorites.favorites.value.isEmpty())
        assertTrue(viewModel.uiState.value.userMessages.any { it.text.contains("已恢复") })
    }
}
