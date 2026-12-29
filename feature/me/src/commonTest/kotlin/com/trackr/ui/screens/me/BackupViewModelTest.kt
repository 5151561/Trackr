package com.trackr.ui.screens.me

import com.trackr.core.data.backup.BackupParseResult
import com.trackr.core.data.backup.BackupRestoreMode
import com.trackr.core.data.backup.TrackrBackupCodec
import com.trackr.core.data.backup.TrackrBackupService
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.FavoriteStation
import com.trackr.core.model.FavoriteStationLine
import com.trackr.core.model.SavedRule
import com.trackr.core.model.ScheduledReminder
import com.trackr.core.model.TrackrBackup
import com.trackr.core.model.TrackrFavoritesBackup
import com.trackr.core.model.TransitCity
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg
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
import kotlin.test.assertNotNull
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
    fun exportOptionsControlEncodedBackupContents() = runTest(main.dispatcher) {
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

    @Test
    fun restorePreviewBlocksOrphanedRouteRemindersInReplaceAndRecomputesLive() = runTest(main.dispatcher) {
        val localReminder = sampleReminder(id = "local_rem", routeGroupId = null)
        reminders.saveReminder(localReminder)
        val route = TransitGroup(
            id = "route_1",
            name = "早高峰",
            legs = listOf(
                TransitLeg(
                    legIndex = 0,
                    fromStopName = "徐家汇",
                    toStopName = "人民广场",
                    candidateLines = listOf(CandidateLine(cityId = "021", lineId = "l1", lineName = "49路")),
                )
            ),
        )
        val incomingRouteReminder = sampleReminder(id = "rem_route", routeGroupId = route.id)
        val raw = TrackrBackupCodec.encode(TrackrBackup(reminders = listOf(incomingRouteReminder)))

        viewModel.onEvent(BackupEvent.EditImportJson(raw))
        advanceUntilIdle()

        val blockedState = viewModel.uiState.value
        val blockedPreview = assertNotNull(blockedState.restorePreview)
        assertNotNull(blockedPreview.blockingError)
        assertEquals(1, blockedPreview.skippedOrphanedRemindersCount)
        assertFalse(blockedState.canRestore)

        // 切换到合并模式后不再阻断，且不会删除本机提醒
        viewModel.onEvent(BackupEvent.SetRestoreMode(BackupRestoreMode.Merge))
        advanceUntilIdle()
        val mergeState = viewModel.uiState.value
        assertNull(mergeState.restorePreview?.blockingError)
        assertTrue(mergeState.canRestore)
        assertEquals(0, mergeState.restorePreview?.addedCount)
        assertEquals(1, mergeState.restorePreview?.skippedCount)
        assertEquals(0, mergeState.restorePreview?.removedCount)
        assertEquals(1, mergeState.restorePreview?.skippedOrphanedRemindersCount)

        // 切回覆盖模式重新阻断
        viewModel.onEvent(BackupEvent.SetRestoreMode(BackupRestoreMode.Replace))
        advanceUntilIdle()
        assertNotNull(viewModel.uiState.value.restorePreview?.blockingError)
        assertFalse(viewModel.uiState.value.canRestore)

        // 本机动态新增对应收藏路线后，预览自动刷新解除阻断
        favorites.saveRoute(route)
        advanceUntilIdle()
        val unblockedState = viewModel.uiState.value
        assertNull(unblockedState.restorePreview?.blockingError)
        assertTrue(unblockedState.canRestore)
        assertEquals(1, unblockedState.restorePreview?.addedCount)
        assertEquals(0, unblockedState.restorePreview?.overwrittenCount)
        assertEquals(0, unblockedState.restorePreview?.skippedCount)
        assertEquals(1, unblockedState.restorePreview?.removedCount)
        assertEquals(0, unblockedState.restorePreview?.skippedOrphanedRemindersCount)

        // 路线总数不变，依赖的 ID 变化后仍应重新校验。
        favorites.removeRoute(route.id)
        favorites.saveRoute(route.copy(id = "other"))
        advanceUntilIdle()
        assertEquals(unblockedState.localSummary, viewModel.uiState.value.localSummary)
        assertFalse(viewModel.uiState.value.canRestore)
        assertNotNull(viewModel.uiState.value.restorePreview?.blockingError)
    }

    @Test
    fun restorePreviewCountsReflectRestoreOptionsAndMode() = runTest(main.dispatcher) {
        val localReminder = sampleReminder(id = "rem_1", routeGroupId = null)
        reminders.saveReminder(localReminder)
        val backup = TrackrBackup(
            favorites = TrackrFavoritesBackup(
                groups = listOf(FavoriteGroup(id = "g1", name = "通勤", sortOrder = 0)),
                stops = listOf(
                    FavoriteStationLine(
                        id = "s_new",
                        cityId = "021",
                        cityName = "上海",
                        lineId = "l2",
                        lineName = "71路",
                        direction = 0,
                        startStop = "起点",
                        endStop = "终点",
                        targetStopId = "st2",
                        targetStopName = "凯旋路",
                        targetOrder = 1,
                    )
                ),
            ),
            reminders = listOf(localReminder, sampleReminder(id = "rem_2", routeGroupId = null)),
        )
        viewModel.onEvent(BackupEvent.EditImportJson(TrackrBackupCodec.encode(backup)))
        advanceUntilIdle()

        // 覆盖模式：收藏新增 s_new(1)、覆盖 g1(1)、删除 s1+st_fav(2)；提醒新增 rem_2(1)、覆盖 rem_1(1)、删除 0
        val replacePreview = assertNotNull(viewModel.uiState.value.restorePreview)
        assertNull(replacePreview.blockingError)
        assertEquals(2, replacePreview.addedCount)
        assertEquals(2, replacePreview.overwrittenCount)
        assertEquals(0, replacePreview.skippedCount)
        assertEquals(2, replacePreview.removedCount)

        // 合并模式：新增 s_new + rem_2 (2)、覆盖 0、跳过 g1 + rem_1 (2)、删除 0
        viewModel.onEvent(BackupEvent.SetRestoreMode(BackupRestoreMode.Merge))
        advanceUntilIdle()
        val mergePreview = assertNotNull(viewModel.uiState.value.restorePreview)
        assertEquals(2, mergePreview.addedCount)
        assertEquals(0, mergePreview.overwrittenCount)
        assertEquals(2, mergePreview.skippedCount)
        assertEquals(0, mergePreview.removedCount)

        // 取消勾选收藏，仅恢复提醒
        viewModel.onEvent(BackupEvent.SetRestoreFavorites(false))
        advanceUntilIdle()
        val remindersOnlyPreview = assertNotNull(viewModel.uiState.value.restorePreview)
        assertEquals(1, remindersOnlyPreview.addedCount)
        assertEquals(0, remindersOnlyPreview.overwrittenCount)
        assertEquals(1, remindersOnlyPreview.skippedCount)
        assertEquals(0, remindersOnlyPreview.removedCount)
    }

    @Test
    fun exportRouteReminderDependencyWarningTracksLocalRemindersAndOptions() = runTest(main.dispatcher) {
        assertEquals(0, viewModel.uiState.value.localSummary.routeRemindersCount)
        assertFalse(viewModel.uiState.value.showRouteReminderExportWarning)

        // 仅有普通提醒且未勾选收藏时不提示
        reminders.saveReminder(sampleReminder(id = "rem_plain", routeGroupId = null))
        viewModel.onEvent(BackupEvent.SetExportFavorites(false))
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.localSummary.routeRemindersCount)
        assertFalse(viewModel.uiState.value.showRouteReminderExportWarning)

        // 新增路线提醒后，includeReminders=true && includeFavorites=false 触发提示
        reminders.saveReminder(sampleReminder(id = "rem_route", routeGroupId = "route_1"))
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.localSummary.routeRemindersCount)
        assertTrue(viewModel.uiState.value.showRouteReminderExportWarning)

        // 取消勾选定时提醒后提示消失
        viewModel.onEvent(BackupEvent.SetExportReminders(false))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.showRouteReminderExportWarning)

        // 重新勾选定时提醒且同时勾选收藏后，提示保持关闭
        viewModel.onEvent(BackupEvent.SetExportReminders(true))
        viewModel.onEvent(BackupEvent.SetExportFavorites(true))
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.showRouteReminderExportWarning)
    }

    private fun sampleReminder(id: String, routeGroupId: String?) = ScheduledReminder(
        id = id,
        enabled = true,
        hour = 8,
        minute = 15,
        cityId = "021",
        cityName = "上海",
        lineId = "l1",
        lineName = "49路",
        direction = 0,
        endStopName = "汉口路",
        targetStopId = "st1",
        targetStopName = "徐家汇",
        targetOrder = 2,
        routeGroupId = routeGroupId,
    )
}
