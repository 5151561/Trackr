package com.trackr.core.data.backup

import com.trackr.core.data.local.ReminderStore
import com.trackr.core.data.repository.DefaultScheduledReminderRepository
import com.trackr.core.domain.platform.ReminderAlarms
import com.trackr.core.testing.FakeFavoritesRepository
import kotlin.test.assertFailsWith
import com.trackr.core.data.local.FavoritesSnapshot
import com.trackr.core.data.local.FavoritesStore
import com.trackr.core.data.local.FavoritesWrite
import com.trackr.core.data.local.SerialWriter
import com.trackr.core.data.local.TransitLocalSnapshot
import com.trackr.core.data.local.TransitLocalStore
import com.trackr.core.data.local.TransitPreferencesBatch
import com.trackr.core.data.repository.DefaultFavoritesRepository
import com.trackr.core.data.repository.DefaultSettingsRepository
import com.trackr.core.model.CandidateLine
import com.trackr.core.model.CustomSourceConfig
import com.trackr.core.model.CustomSourceMode
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.FavoriteItem
import com.trackr.core.model.FavoriteStation
import com.trackr.core.model.FavoriteStationLine
import com.trackr.core.model.GroupColor
import com.trackr.core.model.RailMode
import com.trackr.core.model.SavedRule
import com.trackr.core.model.ScheduledReminder
import com.trackr.core.model.ThemeMode
import com.trackr.core.model.TrackrBackup
import com.trackr.core.model.TrackrFavoritesBackup
import com.trackr.core.model.TrackrPreferencesBackup
import com.trackr.core.model.TransitCity
import com.trackr.core.model.TransitCodeProvider
import com.trackr.core.model.TransitGroup
import com.trackr.core.model.TransitLeg
import com.trackr.core.model.UiMode
import com.trackr.core.testing.FakeReminderAlarms
import com.trackr.core.testing.FakeSettingsRepository
import com.trackr.data.repository.FakeScheduledReminderRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class TrackrBackupServiceTest {

    private val shanghai = TransitCity(cityId = "021", cityName = "上海", province = "上海")
    private val beijing = TransitCity(cityId = "010", cityName = "北京", province = "北京")

    private val ruleA = SavedRule(
        ruleJson = """{"name":"规则A","version":1}""",
        ruleName = "规则A",
        ruleDigest = "digest-a",
        approvedHostsCsv = "api.a.example.com",
        token = "secret-a",
    )
    private val ruleB = SavedRule(
        ruleJson = """{"name":"规则B","version":1}""",
        ruleName = "规则B",
        ruleDigest = "digest-b",
        approvedHostsCsv = "api.b.example.com",
        token = "secret-b",
    )

    private val stop1 = FavoriteStationLine(
        id = "stop_1",
        cityId = "021",
        cityName = "上海",
        lineId = "line_49",
        lineName = "49路",
        direction = 0,
        startStop = "上海体育馆",
        endStop = "汉口路",
        targetStopId = "st_1",
        targetStopName = "上海体育馆",
        targetOrder = 3,
    )
    private val stop2 = FavoriteStationLine(
        id = "stop_2",
        cityId = "021",
        cityName = "上海",
        lineId = "line_71",
        lineName = "71路",
        direction = 0,
        startStop = "申昆路",
        endStop = "延安东路外滩",
        targetStopId = "st_2",
        targetStopName = "凯旋路",
        targetOrder = 5,
    )
    private val station1 = FavoriteStation(
        id = "station_1",
        cityId = "021",
        cityName = "上海",
        stopName = "徐家汇",
        stopId = "st_xjh",
        platformLabel = "往东",
    )
    private val route1 = TransitGroup(
        id = "route_1",
        name = "早高峰通勤",
        legs = listOf(
            TransitLeg(
                legIndex = 0,
                fromStopName = "徐家汇",
                toStopName = "人民广场",
                candidateLines = listOf(
                    CandidateLine(cityId = "021", lineId = "line_49", lineName = "49路")
                ),
            )
        ),
    )
    private val reminder1 = ScheduledReminder(
        id = "rem_1",
        enabled = true,
        hour = 8,
        minute = 15,
        cityId = "021",
        cityName = "上海",
        lineId = "line_49",
        lineName = "49路",
        direction = 0,
        endStopName = "汉口路",
        targetStopId = "st_1",
        targetStopName = "上海体育馆",
        targetOrder = 3,
    )
    private val reminder2 = reminder1.copy(id = "rem_2", hour = 18, minute = 30, enabled = false)

    @Test
    fun exportAndReplaceRestoreRoundTripPreservesAllData() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val sourceSettings = FakeSettingsRepository().apply {
            setCustomSource(
                CustomSourceConfig(
                    mode = CustomSourceMode.LOCAL_RULE,
                    token = ruleA.token,
                    ruleJson = ruleA.ruleJson,
                    ruleName = ruleA.ruleName,
                    ruleDigest = ruleA.ruleDigest,
                    approvedHostsCsv = ruleA.approvedHostsCsv,
                    privacyConfirmed = true,
                    savedRules = listOf(ruleA, ruleB),
                )
            )
            selectCity(shanghai)
            setPreferredTransitCodeProvider(TransitCodeProvider.ALIPAY)
            setShowTransitCodeButton(false)
            setVoiceAlerts(true)
            setAlertThresholdStops(3)
            setRailMode(RailMode.Vertical)
            setThemeMode(ThemeMode.Dark)
            setUiMode(UiMode.Elder)
        }
        val sourceFavs = DefaultFavoritesRepository.create(
            store = InMemoryFavoritesStore(),
            ioDispatcher = dispatcher,
            loadContext = EmptyCoroutineContext,
        )
        val group = sourceFavs.createGroup("早班", color = GroupColor.Preset.BLUE)
        sourceFavs.toggleFavorite(stop1)
        sourceFavs.toggleStation(station1)
        sourceFavs.saveRoute(route1)
        sourceFavs.setGroup(FavoriteItem.stopKey(stop1.id), group.id)
        sourceFavs.setGroup(FavoriteItem.stationKey(station1.id), group.id)
        sourceFavs.setGroup(FavoriteItem.routeKey(route1.id), group.id)
        sourceFavs.move(listOf(FavoriteItem.routeKey(route1.id), FavoriteItem.stationKey(station1.id), FavoriteItem.stopKey(stop1.id)))

        val sourceReminders = FakeScheduledReminderRepository(listOf(reminder1, reminder2))
        val exporter = TrackrBackupService(
            settings = sourceSettings,
            favorites = sourceFavs,
            reminders = sourceReminders,
            appVersion = "0.2.5",
            now = { 1700000000000L },
        )

        val json = TrackrBackupCodec.encode(exporter.createBackup())
        val parsed = assertIs<BackupParseResult.Success>(TrackrBackupCodec.parse(json))
        assertEquals("0.2.5", parsed.summary.appVersion)
        assertEquals("规则A", parsed.summary.activeSourceLabel)
        assertEquals(2, parsed.summary.savedRulesCount)
        assertTrue(parsed.summary.hasTokens)
        assertEquals(listOf("api.a.example.com", "api.b.example.com"), parsed.summary.sourceHosts)
        assertEquals(1, parsed.summary.stopsCount)
        assertEquals(1, parsed.summary.stationsCount)
        assertEquals(1, parsed.summary.routesCount)
        assertEquals(2, parsed.summary.remindersCount)

        // 恢复到一台全新的目标设备
        val targetSettings = FakeSettingsRepository()
        val targetFavs = DefaultFavoritesRepository.create(
            store = InMemoryFavoritesStore(),
            ioDispatcher = dispatcher,
            loadContext = EmptyCoroutineContext,
        )
        val oldReminder = reminder1.copy(id = "old_rem")
        val targetAlarms = FakeReminderAlarms()
        val targetReminders = DefaultScheduledReminderRepository.create(
            MemoryReminders(listOf(oldReminder)), targetAlarms, dispatcher
        )

        val restorer = TrackrBackupService(
            settings = targetSettings,
            favorites = targetFavs,
            reminders = targetReminders,
        )
        val report = restorer.restore(parsed.backup, BackupRestoreOptions(mode = BackupRestoreMode.Replace))

        assertTrue(report.restoredDataSource)
        assertTrue(report.restoredPreferences)
        assertEquals("digest-a", targetSettings.customSource.value.ruleDigest)
        assertEquals(2, targetSettings.customSource.value.ruleLibrary.size)
        assertEquals("secret-a", targetSettings.customSource.value.token)
        assertEquals(shanghai, targetSettings.selectedCity.value)
        assertEquals(TransitCodeProvider.ALIPAY, targetSettings.preferredTransitCodeProvider.value)
        assertFalse(targetSettings.showTransitCodeButton.value)
        assertTrue(targetSettings.voiceAlerts.value)
        assertEquals(3, targetSettings.alertThresholdStops.value)
        assertEquals(RailMode.Vertical, targetSettings.railMode.value)
        assertEquals(ThemeMode.Dark, targetSettings.themeMode.value)
        assertEquals(UiMode.Elder, targetSettings.uiMode.value)

        // 分组、颜色、顺序和归属完全还原
        val restoredGroup = targetFavs.favoriteGroups.value.firstOrNull { it.id == group.id }
        assertNotNull(restoredGroup)
        assertEquals("早班", restoredGroup.name)
        assertEquals(GroupColor.Preset.BLUE, restoredGroup.color)
        assertEquals(
            listOf(FavoriteItem.routeKey(route1.id), FavoriteItem.stationKey(station1.id), FavoriteItem.stopKey(stop1.id)),
            targetFavs.favoriteItems.value.map { it.key },
        )
        assertTrue(targetFavs.favoriteItems.value.all { it.groupId == group.id })

        // 提醒替换并重排闹钟
        assertEquals(setOf("rem_1", "rem_2"), targetReminders.reminders.value.map { it.id }.toSet())
        assertEquals(setOf("rem_1"), targetAlarms.scheduled.keys)
    }

    @Test
    fun exportWithoutTokensStripsAllCredentials() {
        val settings = FakeSettingsRepository().apply {
            setCustomSource(
                CustomSourceConfig(
                    mode = CustomSourceMode.LOCAL_RULE,
                    token = ruleA.token,
                    ruleJson = ruleA.ruleJson,
                    ruleName = ruleA.ruleName,
                    ruleDigest = ruleA.ruleDigest,
                    approvedHostsCsv = ruleA.approvedHostsCsv,
                    privacyConfirmed = true,
                    savedRules = listOf(ruleA, ruleB),
                )
            )
        }
        val service = TrackrBackupService(
            settings = settings,
            favorites = com.trackr.core.testing.FakeFavoritesRepository(),
        )

        val backup = service.createBackup(BackupExportOptions(includeDataSource = true, includeTokens = false))
        val source = assertNotNull(backup.dataSource)
        assertEquals("", source.token)
        assertTrue(source.savedRules.all { it.token.isEmpty() })
        assertFalse(BackupSummary.from(backup).hasTokens)
    }

    @Test
    fun mergeRestoreKeepsExistingItemsAndAppendsNewOnes() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val currentSettings = FakeSettingsRepository().apply {
            setCustomSource(
                CustomSourceConfig(
                    mode = CustomSourceMode.LOCAL_RULE,
                    token = ruleA.token,
                    ruleJson = ruleA.ruleJson,
                    ruleName = ruleA.ruleName,
                    ruleDigest = ruleA.ruleDigest,
                    approvedHostsCsv = ruleA.approvedHostsCsv,
                    privacyConfirmed = true,
                    savedRules = listOf(ruleA),
                )
            )
            selectCity(beijing)
        }
        val currentFavs = DefaultFavoritesRepository.create(
            store = InMemoryFavoritesStore(),
            ioDispatcher = dispatcher,
            loadContext = EmptyCoroutineContext,
        )
        currentFavs.toggleFavorite(stop1)
        val currentReminders = FakeScheduledReminderRepository(listOf(reminder1))

        val incomingBackup = TrackrBackup(
            exportedAtMillis = 1L,
            dataSource = CustomSourceConfig(
                mode = CustomSourceMode.LOCAL_RULE,
                token = ruleB.token,
                ruleJson = ruleB.ruleJson,
                ruleName = ruleB.ruleName,
                ruleDigest = ruleB.ruleDigest,
                approvedHostsCsv = ruleB.approvedHostsCsv,
                privacyConfirmed = true,
                savedRules = listOf(ruleA, ruleB),
            ),
            selectedCity = shanghai,
            favorites = TrackrFavoritesBackup(
                groups = listOf(FavoriteGroup(id = "g_new", name = "周末", sortOrder = 0, color = GroupColor.Preset.GREEN)),
                stops = listOf(stop1, stop2),
                stations = listOf(station1),
                routes = emptyList(),
                items = emptyList(),
            ),
            reminders = listOf(reminder1, reminder2),
        )

        val service = TrackrBackupService(
            settings = currentSettings,
            favorites = currentFavs,
            reminders = currentReminders,
        )
        val first = service.restore(
            backup = incomingBackup,
            options = BackupRestoreOptions(
                mode = BackupRestoreMode.Merge,
                restoreDataSource = true,
                restoreFavorites = true,
                restoreReminders = true,
                restorePreferences = false,
            ),
        )

        // 当前源保留规则A，但规则库合并了规则B
        assertEquals("digest-a", currentSettings.customSource.value.ruleDigest)
        assertEquals(setOf("digest-a", "digest-b"), currentSettings.customSource.value.ruleLibrary.map { it.ruleDigest }.toSet())
        // 已选过城市在合并模式下保留
        assertEquals(beijing, currentSettings.selectedCity.value)
        // 收藏去重合并
        assertEquals(setOf("stop_1", "stop_2"), currentFavs.favorites.value.map { it.id }.toSet())
        assertEquals(listOf("station_1"), currentFavs.favoriteStations.value.map { it.id })
        assertTrue(currentFavs.favoriteGroups.value.any { it.id == "g_new" })
        // 提醒去重合并
        assertEquals(setOf("rem_1", "rem_2"), currentReminders.reminders.value.map { it.id }.toSet())
        assertEquals(2, first.restoredFavoritesCount)
        assertEquals(1, first.restoredGroupsCount)
        assertEquals(0, first.removedCount)
        assertFalse(first.formatMessage().contains("删除"))
        val second = service.restore(incomingBackup, BackupRestoreOptions(mode = BackupRestoreMode.Merge))
        assertEquals(0, second.restoredFavoritesCount)
        assertEquals(0, second.restoredGroupsCount)
        assertEquals(0, second.restoredRemindersCount)
        assertEquals(0, second.removedCount)
        assertTrue(second.formatMessage().contains("新增 0"))
        assertTrue(second.formatMessage().contains("跳过 6"))
        assertFalse(second.formatMessage().contains("删除"))
    }

    private class MemoryReminders(var rows: List<ScheduledReminder>) : ReminderStore {
        var writes = 0
        var fail = false
        override suspend fun load() = rows
        override suspend fun save(list: List<ScheduledReminder>) {
            writes++
            if (fail) error("写盘失败")
            rows = list
        }
    }

    @Test fun failedFavoritesWriteDoesNotPublishOrStartReminderCommit() = runTest {
        val store = object : FavoritesStore {
            override suspend fun load() = FavoritesSnapshot(stops = listOf(stop1), groupsInitialized = true)
            override suspend fun write(change: FavoritesWrite) { error("收藏存储不可用") }
        }
        val favorites = DefaultFavoritesRepository.create(
            store = store, ioDispatcher = UnconfinedTestDispatcher(testScheduler), loadContext = EmptyCoroutineContext,
        )
        val reminders = FakeScheduledReminderRepository(listOf(reminder2))
        val service = TrackrBackupService(FakeSettingsRepository(), favorites, reminders)
        assertFailsWith<IllegalStateException> {
            service.restore(TrackrBackup(
                favorites = TrackrFavoritesBackup(stops = listOf(stop2)),
                reminders = listOf(reminder1),
            ))
        }
        assertEquals(listOf(stop1), favorites.favorites.value)
        assertEquals(listOf(reminder2), reminders.reminders.value)
    }

    @Test fun preparedRestoreRejectsConcurrentEdits() = runTest {
        val store = MemoryReminders(listOf(reminder2))
        val repo = DefaultScheduledReminderRepository.create(
            store, FakeReminderAlarms(), UnconfinedTestDispatcher(testScheduler)
        )
        val plan = repo.prepareRestore(repo.reminders.value, listOf(reminder1))
        val edited = reminder2.copy(hour = 12)
        repo.saveReminder(edited)
        assertFailsWith<IllegalStateException> { plan.commit() }
        assertEquals(listOf(edited), store.rows)
        assertEquals(listOf(edited), repo.reminders.value)
    }

    @Test fun replaceCountsUniqueIdsAndReportsDuplicates() = runTest {
        val favorites = DefaultFavoritesRepository.create(
            store = InMemoryFavoritesStore(), ioDispatcher = UnconfinedTestDispatcher(testScheduler),
            loadContext = EmptyCoroutineContext,
        )
        favorites.toggleFavorite(stop1)
        val report = TrackrBackupService(FakeSettingsRepository(), favorites).restore(
            TrackrBackup(favorites = TrackrFavoritesBackup(stops = listOf(stop1, stop2, stop2)))
        )
        assertEquals(2, report.restoredFavoritesCount)
        assertEquals(1, report.overwrittenCount)
        assertEquals(1, report.skippedCount)
        assertEquals(2, report.removedCount)
        assertEquals("已恢复：分组与收藏共新增 1 项，覆盖 1 项，跳过 1 项，删除 2 项", report.formatMessage())
        assertFalse(report.formatMessage().contains("提醒"))

        val reminderOnlyReport = TrackrBackupService(
            FakeSettingsRepository(),
            favorites,
            FakeScheduledReminderRepository(emptyList()),
        ).restore(TrackrBackup(reminders = listOf(reminder1)))
        assertEquals(0, reminderOnlyReport.removedCount)
        assertEquals("已恢复：定时提醒共新增 1 项，覆盖 0 项，跳过 0 项", reminderOnlyReport.formatMessage())
        assertFalse(reminderOnlyReport.formatMessage().contains("收藏"))
        assertFalse(reminderOnlyReport.formatMessage().contains("删除"))
    }

    @Test fun replaceRestoreCountsMixedAddedOverwrittenAndRemovedAcrossCollections() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val groupKeep = FavoriteGroup(id = "g_keep", name = "保留分组", sortOrder = 0)
        val groupOld = FavoriteGroup(id = "g_old", name = "旧分组", sortOrder = 1)
        val groupNew = FavoriteGroup(id = "g_new", name = "新分组", sortOrder = 1)
        val station2 = station1.copy(id = "station_2", stopName = "人民广场", stopId = "st_rmgc")
        val route2 = route1.copy(id = "route_2", name = "晚高峰通勤")
        val reminder3 = reminder1.copy(id = "rem_3", hour = 9, minute = 0)

        val defaultRepo = DefaultFavoritesRepository.create(
            store = InMemoryFavoritesStore(
                FavoritesSnapshot(
                    stops = listOf(stop1, stop2),
                    stations = listOf(station1),
                    routes = listOf(route1),
                    groups = listOf(groupKeep, groupOld),
                    groupsInitialized = true,
                )
            ),
            ioDispatcher = dispatcher,
            loadContext = EmptyCoroutineContext,
        )
        val fakeRepo = FakeFavoritesRepository(
            initialFavorites = listOf(stop1, stop2),
            initialStations = listOf(station1),
            initialRoutes = listOf(route1),
            initialGroups = listOf(groupKeep, groupOld),
        )

        val incoming = TrackrBackup(
            favorites = TrackrFavoritesBackup(
                groups = listOf(groupKeep, groupNew),
                stops = listOf(stop1),
                stations = listOf(station2),
                routes = listOf(route1, route2),
            ),
            reminders = listOf(reminder1, reminder3),
        )

        for (favorites in listOf(defaultRepo, fakeRepo)) {
            val reminders = FakeScheduledReminderRepository(listOf(reminder1, reminder2))
            val report = TrackrBackupService(FakeSettingsRepository(), favorites, reminders).restore(
                incoming,
                BackupRestoreOptions(mode = BackupRestoreMode.Replace),
            )
            assertEquals(2, report.restoredGroupsCount)
            assertEquals(4, report.restoredFavoritesCount)
            assertEquals(2, report.restoredRemindersCount)
            assertEquals(4, report.overwrittenCount)
            assertEquals(0, report.skippedCount)
            assertEquals(4, report.removedCount)
            assertEquals(
                "已恢复：分组、收藏和提醒共新增 4 项，覆盖 4 项，跳过 0 项，删除 4 项",
                report.formatMessage(),
            )
        }
    }

    @Test fun replaceRestoreWithEmptyCollectionsReportsAllOldItemsRemoved() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val groupOld = FavoriteGroup(id = "g_old", name = "旧分组", sortOrder = 0)

        val defaultRepo = DefaultFavoritesRepository.create(
            store = InMemoryFavoritesStore(
                FavoritesSnapshot(
                    stops = listOf(stop1),
                    stations = listOf(station1),
                    routes = listOf(route1),
                    groups = listOf(groupOld),
                    groupsInitialized = true,
                )
            ),
            ioDispatcher = dispatcher,
            loadContext = EmptyCoroutineContext,
        )
        val fakeRepo = FakeFavoritesRepository(
            initialFavorites = listOf(stop1),
            initialStations = listOf(station1),
            initialRoutes = listOf(route1),
            initialGroups = listOf(groupOld),
        )

        for (favorites in listOf(defaultRepo, fakeRepo)) {
            val favReport = TrackrBackupService(FakeSettingsRepository(), favorites).restore(
                TrackrBackup(favorites = TrackrFavoritesBackup()),
                BackupRestoreOptions(mode = BackupRestoreMode.Replace),
            )
            assertEquals(0, favReport.restoredGroupsCount)
            assertEquals(0, favReport.restoredFavoritesCount)
            assertEquals(0, favReport.overwrittenCount)
            assertEquals(0, favReport.skippedCount)
            assertEquals(4, favReport.removedCount)
            assertEquals(
                "已恢复：分组与收藏共新增 0 项，覆盖 0 项，跳过 0 项，删除 4 项",
                favReport.formatMessage(),
            )
            assertTrue(favorites.favoriteGroups.value.isEmpty())
            assertTrue(favorites.favoriteItems.value.isEmpty())
        }

        val reminders = FakeScheduledReminderRepository(listOf(reminder1, reminder2))
        val reminderReport = TrackrBackupService(
            FakeSettingsRepository(),
            FakeFavoritesRepository(),
            reminders,
        ).restore(
            TrackrBackup(reminders = emptyList()),
            BackupRestoreOptions(mode = BackupRestoreMode.Replace),
        )
        assertEquals(0, reminderReport.restoredRemindersCount)
        assertEquals(0, reminderReport.overwrittenCount)
        assertEquals(0, reminderReport.skippedCount)
        assertEquals(2, reminderReport.removedCount)
        assertEquals(
            "已恢复：定时提醒共新增 0 项，覆盖 0 项，跳过 0 项，删除 2 项",
            reminderReport.formatMessage(),
        )
        assertTrue(reminders.reminders.value.isEmpty())
    }

    @Test fun mergeRestoreReportsZeroRemovedEvenWhenBackupIsEmptyOrDisjoint() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val groupOld = FavoriteGroup(id = "g_old", name = "旧分组", sortOrder = 0)
        val defaultRepo = DefaultFavoritesRepository.create(
            store = InMemoryFavoritesStore(
                FavoritesSnapshot(
                    stops = listOf(stop1),
                    stations = listOf(station1),
                    routes = listOf(route1),
                    groups = listOf(groupOld),
                    groupsInitialized = true,
                )
            ),
            ioDispatcher = dispatcher,
            loadContext = EmptyCoroutineContext,
        )
        val fakeRepo = FakeFavoritesRepository(
            initialFavorites = listOf(stop1),
            initialStations = listOf(station1),
            initialRoutes = listOf(route1),
            initialGroups = listOf(groupOld),
        )

        for (favorites in listOf(defaultRepo, fakeRepo)) {
            val reminders = FakeScheduledReminderRepository(listOf(reminder1))
            val report = TrackrBackupService(FakeSettingsRepository(), favorites, reminders).restore(
                TrackrBackup(
                    favorites = TrackrFavoritesBackup(stops = listOf(stop2)),
                    reminders = listOf(reminder2),
                ),
                BackupRestoreOptions(mode = BackupRestoreMode.Merge),
            )
            assertEquals(0, report.removedCount)
            assertEquals(0, report.overwrittenCount)
            assertEquals("已恢复：分组、收藏和提醒共新增 2 项，覆盖 0 项，跳过 0 项", report.formatMessage())
            assertFalse(report.formatMessage().contains("删除"))
        }
    }

    @Test fun preflightRejectsPermissionLimitAndDanglingRoutesBeforeAnyWrites() = runTest {
        for (reason in listOf("permission", "limit", "route")) {
            val store = MemoryReminders(listOf(reminder2))
            val fake = FakeReminderAlarms()
            val alarms = object : ReminderAlarms by fake {
                override val maxPendingRequests = if (reason == "limit") 4 else 64
                override suspend fun requestPermission() = reason != "permission"
            }
            val repo = DefaultScheduledReminderRepository.create(store, alarms, UnconfinedTestDispatcher(testScheduler))
            val favorites = FakeFavoritesRepository()
            val settings = FakeSettingsRepository()
            val service = TrackrBackupService(settings, favorites, repo)
            val backup = TrackrBackup(
                dataSource = CustomSourceConfig(savedRules = listOf(ruleA)),
                favorites = TrackrFavoritesBackup(
                    stops = listOf(stop1),
                    routes = if (reason == "route") listOf(route1) else emptyList(),
                ),
                reminders = listOf(reminder1.copy(routeGroupId = if (reason == "route") route1.id else null)),
            )
            val options = if (reason == "route") {
                BackupRestoreOptions(
                    mode = BackupRestoreMode.Replace,
                    restoreDataSource = true,
                    restoreFavorites = false,
                    restoreReminders = true,
                )
            } else {
                BackupRestoreOptions()
            }
            assertFailsWith<Exception> { service.restore(backup, options) }
            assertEquals(0, store.writes)
            assertEquals(listOf(reminder2), repo.reminders.value)
            assertTrue(favorites.favorites.value.isEmpty())
            assertTrue(settings.customSource.value.ruleLibrary.isEmpty())
            assertTrue(fake.scheduled.isEmpty())
        }
    }

    @Test fun exportOmitsOrphanedRouteReminderAndRoundTripsCleanly() = runTest {
        val validRouteReminder = reminder1.copy(id = "rem_valid_route", routeGroupId = route1.id)
        val orphanedRouteReminder = reminder1.copy(id = "rem_orphan_route", routeGroupId = "deleted_route")
        val normalReminder = reminder2.copy(id = "rem_normal", routeGroupId = null)
        val sourceFavs = FakeFavoritesRepository(initialRoutes = listOf(route1))
        val sourceReminders = FakeScheduledReminderRepository(listOf(validRouteReminder, orphanedRouteReminder, normalReminder))
        val exporter = TrackrBackupService(
            settings = FakeSettingsRepository(),
            favorites = sourceFavs,
            reminders = sourceReminders,
        )

        val backup = exporter.createBackup()
        val exportedIds = backup.reminders.orEmpty().map { it.id }.toSet()
        assertEquals(setOf("rem_valid_route", "rem_normal"), exportedIds)

        val targetFavs = FakeFavoritesRepository()
        val targetReminders = FakeScheduledReminderRepository(emptyList())
        val report = TrackrBackupService(
            settings = FakeSettingsRepository(),
            favorites = targetFavs,
            reminders = targetReminders,
        ).restore(backup, BackupRestoreOptions(mode = BackupRestoreMode.Replace))

        assertEquals(0, report.skippedOrphanedRemindersCount)
        assertFalse(report.formatMessage().contains("失效路线提醒"))
        assertEquals(setOf("rem_valid_route", "rem_normal"), targetReminders.reminders.value.map { it.id }.toSet())
    }

    @Test fun restoreSkipsLegacyOrphanedRouteReminderAndReportsCount() = runTest {
        val orphanedRouteReminder = reminder1.copy(id = "rem_legacy_orphan", routeGroupId = "missing_route")
        val validReminder = reminder2.copy(id = "rem_valid", routeGroupId = null)
        val backup = TrackrBackup(
            dataSource = CustomSourceConfig(
                mode = CustomSourceMode.LOCAL_RULE,
                token = ruleA.token,
                ruleJson = ruleA.ruleJson,
                ruleName = ruleA.ruleName,
                ruleDigest = ruleA.ruleDigest,
                approvedHostsCsv = ruleA.approvedHostsCsv,
                privacyConfirmed = true,
                savedRules = listOf(ruleA),
            ),
            selectedCity = beijing,
            favorites = TrackrFavoritesBackup(stops = listOf(stop1)),
            reminders = listOf(orphanedRouteReminder, validReminder),
        )
        val settings = FakeSettingsRepository()
        val favorites = FakeFavoritesRepository()
        val reminders = FakeScheduledReminderRepository(emptyList())
        val report = TrackrBackupService(settings, favorites, reminders).restore(
            backup,
            BackupRestoreOptions(mode = BackupRestoreMode.Replace),
        )

        assertEquals(1, report.skippedOrphanedRemindersCount)
        assertEquals(1, report.skippedCount)
        assertEquals(1, report.restoredRemindersCount)
        assertTrue(report.restoredDataSource)
        assertTrue(report.restoredCity)
        assertEquals(listOf("rem_valid"), reminders.reminders.value.map { it.id })
        assertEquals(listOf(stop1), favorites.favorites.value)
        assertEquals(beijing, settings.selectedCity.value)
        assertEquals("digest-a", settings.customSource.value.ruleDigest)
        assertTrue(report.formatMessage().contains("（已忽略 1 条失效路线提醒）"))
    }

    @Test fun localOrphanedRouteReminderDoesNotBlockRestoreWhileValidRouteReminderBlocksFavoritesOnlyReplace() = runTest {
        val localOrphan = reminder1.copy(id = "rem_local_orphan", routeGroupId = "gone_route")
        val localValidRouteReminder = reminder1.copy(id = "rem_local_valid", routeGroupId = route1.id)
        val incomingReminder = reminder2.copy(id = "rem_incoming", routeGroupId = null)

        // Merge with pre-existing local orphan should succeed
        val mergeReminders = FakeScheduledReminderRepository(listOf(localOrphan))
        val mergeFavs = FakeFavoritesRepository(initialRoutes = listOf(route1))
        val mergeReport = TrackrBackupService(FakeSettingsRepository(), mergeFavs, mergeReminders).restore(
            TrackrBackup(
                favorites = TrackrFavoritesBackup(stops = listOf(stop1)),
                reminders = listOf(incomingReminder),
            ),
            BackupRestoreOptions(mode = BackupRestoreMode.Merge),
        )
        assertEquals(0, mergeReport.skippedOrphanedRemindersCount)
        assertEquals(setOf("rem_local_orphan", "rem_incoming"), mergeReminders.reminders.value.map { it.id }.toSet())

        // Replace favorites only with ONLY a local orphan (no valid route reminder losing its route) should succeed
        val replaceOrphanOnlyReminders = FakeScheduledReminderRepository(listOf(localOrphan))
        val replaceOrphanOnlyFavs = FakeFavoritesRepository(initialRoutes = listOf(route1))
        TrackrBackupService(FakeSettingsRepository(), replaceOrphanOnlyFavs, replaceOrphanOnlyReminders).restore(
            TrackrBackup(favorites = TrackrFavoritesBackup(stops = listOf(stop2))),
            BackupRestoreOptions(
                mode = BackupRestoreMode.Replace,
                restoreFavorites = true,
                restoreReminders = false,
            ),
        )
        assertEquals(listOf(stop2), replaceOrphanOnlyFavs.favorites.value)

        // Replace favorites only when a valid local route reminder would lose its route MUST reject
        val replaceValidReminders = FakeScheduledReminderRepository(listOf(localValidRouteReminder))
        val replaceValidFavs = FakeFavoritesRepository(initialRoutes = listOf(route1))
        assertFailsWith<IllegalArgumentException> {
            TrackrBackupService(FakeSettingsRepository(), replaceValidFavs, replaceValidReminders).restore(
                TrackrBackup(favorites = TrackrFavoritesBackup(stops = listOf(stop2))),
                BackupRestoreOptions(
                    mode = BackupRestoreMode.Replace,
                    restoreFavorites = true,
                    restoreReminders = false,
                ),
            )
        }
        assertEquals(listOf(route1), replaceValidFavs.routes.value)
        assertTrue(replaceValidFavs.favorites.value.isEmpty())
    }

    @Test fun failingTransitLocalStoreDuringRestoreDoesNotMutateSettingsAndReportsFailure() = runTest {
        val cases = listOf(
            "source" to "数据源",
            "city" to "城市",
            "prefs" to "偏好设置",
        )
        for ((failTarget, expectedStepName) in cases) {
            val failingStore = object : TransitLocalStore {
                override suspend fun load() = TransitLocalSnapshot()
                override suspend fun saveSelectedCityJson(json: String) {
                    if (failTarget == "city") error("城市写入失败")
                }
                override suspend fun saveEngineMode(name: String) {}
                override suspend fun saveCustomSourceJson(json: String) {
                    if (failTarget == "source") error("数据源写入失败")
                }
                override suspend fun saveTransitCodeProvider(id: String) {}
                override suspend fun saveShowTransitCodeButton(enabled: Boolean) {}
                override suspend fun saveAutoStopAfterBoarding(enabled: Boolean) {}
                override suspend fun saveVoiceAlerts(enabled: Boolean) {}
                override suspend fun saveSortLinesByArrival(enabled: Boolean) {}
                override suspend fun saveFavoritesCurrentCityOnly(enabled: Boolean) {}
                override suspend fun saveBetaUpdates(enabled: Boolean) {}
                override suspend fun saveNearbyStopsCount(count: Int) {}
                override suspend fun saveLiveNotificationEnabled(enabled: Boolean) {}
                override suspend fun saveShowOnLockScreen(enabled: Boolean) {}
                override suspend fun saveAlertThresholdStops(stops: Int) {}
                override suspend fun saveUiMode(name: String) {}
                override suspend fun saveRailMode(name: String) {}
                override suspend fun saveThemeMode(name: String) {}
                override suspend fun saveThemeColors(json: String) {}
                override suspend fun saveFontScalePromptDismissed(dismissed: Boolean) {}
                override suspend fun savePreferencesBatch(batch: TransitPreferencesBatch) {
                    if (failTarget == "prefs") error("偏好写入失败")
                }
                override suspend fun saveSearchHistory(list: List<String>) {}
                override suspend fun clearSearchHistory() {}
                override suspend fun favoritesGroupMigrationVersion() = 0
                override suspend fun saveFavoritesGroupMigrationVersion(version: Int) {}
            }
            val writer = SerialWriter(backgroundScope)
            val settings = DefaultSettingsRepository.create(failingStore, writer)
            val initialSource = settings.customSource.value
            val initialCity = settings.selectedCity.value
            val initialVoiceAlerts = settings.voiceAlerts.value
            val initialThemeMode = settings.themeMode.value
            val initialFavs = FakeFavoritesRepository()
            val backup = TrackrBackup(
                dataSource = CustomSourceConfig(
                    mode = CustomSourceMode.LOCAL_RULE,
                    token = ruleA.token,
                    ruleJson = ruleA.ruleJson,
                    ruleName = ruleA.ruleName,
                    ruleDigest = ruleA.ruleDigest,
                    approvedHostsCsv = ruleA.approvedHostsCsv,
                    privacyConfirmed = true,
                    savedRules = listOf(ruleA),
                ),
                selectedCity = beijing,
                favorites = TrackrFavoritesBackup(stops = listOf(stop1)),
                preferences = TrackrPreferencesBackup(
                    voiceAlerts = true,
                    themeMode = ThemeMode.Dark.name,
                ),
            )
            val error = assertFailsWith<IllegalStateException> {
                TrackrBackupService(settings, initialFavs).restore(backup)
            }
            val message = error.message.orEmpty()
            assertTrue(message.contains("${expectedStepName}未完成"), "Unexpected message: $message")
            assertTrue(message.contains("重试"), "Unexpected message: $message")
            when (failTarget) {
                "source" -> {
                    assertEquals(initialSource, settings.customSource.value)
                    assertTrue(initialFavs.favorites.value.isEmpty())
                }
                "city" -> {
                    assertTrue(message.contains("已完成数据源、收藏与分组"))
                    assertEquals("digest-a", settings.customSource.value.ruleDigest)
                    assertEquals(listOf(stop1), initialFavs.favorites.value)
                    assertEquals(initialCity, settings.selectedCity.value)
                    assertFalse(settings.hasSavedCity.value)
                }
                "prefs" -> {
                    assertTrue(message.contains("已完成数据源、收藏与分组、城市"))
                    assertEquals("digest-a", settings.customSource.value.ruleDigest)
                    assertEquals(listOf(stop1), initialFavs.favorites.value)
                    assertEquals(beijing, settings.selectedCity.value)
                    assertEquals(initialVoiceAlerts, settings.voiceAlerts.value)
                    assertEquals(initialThemeMode, settings.themeMode.value)
                }
            }
        }
    }

    @Test fun batchWritesOnceAndSchedulesOnlyChangesEvenAfterReopen() = runTest {
        val store = MemoryReminders(listOf(reminder2))
        val calls = mutableListOf<String>()
        val alarms = object : ReminderAlarms by FakeReminderAlarms() {
            override val supportsAutoStart = false
            override suspend fun scheduleAndAwait(reminder: ScheduledReminder) { calls += reminder.id }
            override suspend fun cancelAndAwait(reminderId: String) { calls += "-$reminderId" }
        }
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val backup = TrackrBackup(reminders = listOf(reminder1.copy(autoStartLiveTracking = true), reminder1))
        repeat(2) {
            val repo = DefaultScheduledReminderRepository.create(store, alarms, dispatcher)
            TrackrBackupService(FakeSettingsRepository(), FakeFavoritesRepository(), repo).restore(backup)
            assertEquals(listOf(reminder1), repo.reminders.value)
        }
        assertEquals(1, store.writes)
        assertEquals(listOf("rem_1"), calls)
    }

    @Test fun failedStoreOrSchedulePreservesPreviousRemindersAndReportsPartialRestore() = runTest {
        for (failWrite in listOf(true, false)) {
            val old = reminder1.copy(id = "old")
            val store = MemoryReminders(listOf(old)).apply { fail = failWrite }
            val fake = FakeReminderAlarms().apply { schedule(old) }
            val alarms = object : ReminderAlarms by fake {
                override suspend fun scheduleAndAwait(reminder: ScheduledReminder) {
                    if (reminder.id == reminder1.id) error("调度失败")
                    fake.schedule(reminder)
                }
            }
            val dispatcher = UnconfinedTestDispatcher(testScheduler)
            val repo = DefaultScheduledReminderRepository.create(store, alarms, dispatcher)
            val favorites = FakeFavoritesRepository()
            val service = TrackrBackupService(FakeSettingsRepository(), favorites, repo)
            val failure = assertFailsWith<Exception> {
                service.restore(TrackrBackup(
                    favorites = TrackrFavoritesBackup(stops = listOf(stop1)),
                    reminders = listOf(reminder1),
                ))
            }
            assertTrue(failure.message.orEmpty().contains("收藏"))
            assertTrue(failure.message.orEmpty().contains("重试"))
            assertEquals(listOf(stop1), favorites.favorites.value)
            assertEquals(listOf(old), repo.reminders.value)
            assertEquals(listOf(old), DefaultScheduledReminderRepository.create(store, alarms, dispatcher).reminders.value)
            assertEquals(setOf(old.id), fake.scheduled.keys)
        }
    }

    @Test
    fun codecRejectsNonPrimitiveHeaderFields() {
        for (value in listOf("{}", "[]")) {
            assertIs<BackupParseResult.Error>(
                TrackrBackupCodec.parse("""{"format":$value,"schemaVersion":1,"favorites":{}}""")
            )
            assertIs<BackupParseResult.Error>(
                TrackrBackupCodec.parse("""{"format":"trackr-backup","schemaVersion":$value,"favorites":{}}""")
            )
        }
    }

    @Test
    fun codecRejectsInvalidOrFutureVersionBackups() {
        assertIs<BackupParseResult.Error>(TrackrBackupCodec.parse(""))
        assertIs<BackupParseResult.Error>(TrackrBackupCodec.parse("not json"))
        assertIs<BackupParseResult.Error>(TrackrBackupCodec.parse("""{"format":"other","schemaVersion":1}"""))
        val futureError = assertIs<BackupParseResult.Error>(
            TrackrBackupCodec.parse("""{"format":"trackr-backup","schemaVersion":99}""")
        )
        assertTrue(futureError.message.contains("v99"))
        assertIs<BackupParseResult.Error>(
            TrackrBackupCodec.parse("""{"format":"trackr-backup","schemaVersion":1}""")
        )
    }

    @Test
    fun auditProbe_deletedRouteWithLinkedReminder_cleansUpAndRoundTrips() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val reminderStore = MemoryReminders(emptyList())
        val sourceAlarms = FakeReminderAlarms()
        val favRepo = DefaultFavoritesRepository.create(
            InMemoryFavoritesStore(),
            dispatcher,
            loadContext = EmptyCoroutineContext,
        )
        val reminderRepo = DefaultScheduledReminderRepository.create(reminderStore, sourceAlarms, dispatcher)
        favRepo.onRouteRemoved = { routeId -> reminderRepo.removeRemindersForRoute(routeId) }

        favRepo.saveRoute(route1)
        reminderRepo.saveReminder(reminder1.copy(routeGroupId = route1.id))
        assertEquals(setOf(reminder1.id), sourceAlarms.scheduled.keys)

        favRepo.removeRoute(route1.id)
        assertTrue(favRepo.routes.value.isEmpty())
        assertTrue(reminderRepo.reminders.value.isEmpty())
        assertTrue(reminderStore.rows.isEmpty())
        assertTrue(sourceAlarms.scheduled.isEmpty())

        val backup = TrackrBackupService(FakeSettingsRepository(), favRepo, reminderRepo).createBackup()
        assertTrue(backup.reminders.orEmpty().isEmpty())

        val targetFavs = FakeFavoritesRepository()
        val targetReminders = FakeScheduledReminderRepository(emptyList())
        val report = TrackrBackupService(FakeSettingsRepository(), targetFavs, targetReminders)
            .restore(backup, BackupRestoreOptions(mode = BackupRestoreMode.Replace))
        assertEquals(0, report.skippedOrphanedRemindersCount)
        assertTrue(targetReminders.reminders.value.isEmpty())
    }

    @Test
    fun auditProbe_reminderScheduleFailure_rollsBackStoreAndMemory() = runTest {
        val store = MemoryReminders(emptyList())
        val fakeAlarms = FakeReminderAlarms()
        val alarms = object : ReminderAlarms by fakeAlarms {
            override suspend fun scheduleAndAwait(reminder: ScheduledReminder) {
                error("schedule failed")
            }
        }
        val repo = DefaultScheduledReminderRepository.create(store, alarms, UnconfinedTestDispatcher(testScheduler))

        assertFailsWith<IllegalStateException> { repo.saveReminder(reminder1) }
        assertTrue(repo.reminders.value.isEmpty())
        assertTrue(store.rows.isEmpty())
        assertTrue(fakeAlarms.scheduled.isEmpty())
    }

    @Test
    fun auditProbe_favoritesWriteFailure_isFailClosed() = runTest {
        val errors = mutableListOf<Exception>()
        val store = object : FavoritesStore {
            override suspend fun load() = FavoritesSnapshot(groupsInitialized = true)
            override suspend fun write(change: FavoritesWrite) {
                error("write failed")
            }
        }
        val repo = DefaultFavoritesRepository.create(
            store,
            UnconfinedTestDispatcher(testScheduler),
            loadContext = EmptyCoroutineContext,
        ).apply {
            onWriteError = { errors += it }
        }

        assertFailsWith<IllegalStateException> { repo.toggleFavorite(stop1) }
        assertEquals(1, errors.size)
        assertTrue(repo.favorites.value.isEmpty())
        assertTrue(store.load().stops.orEmpty().isEmpty())
    }

    @Test
    fun remindersOnlyBackupWithOrphanedRouteReminderRejectsReplaceAndPreservesLocalReminders() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val routeReminder = reminder1.copy(id = "rem_route_1", routeGroupId = route1.id)
        val sourceFavs = FakeFavoritesRepository(initialRoutes = listOf(route1))
        val sourceReminders = FakeScheduledReminderRepository(listOf(routeReminder))
        val backup = TrackrBackupService(
            settings = FakeSettingsRepository(),
            favorites = sourceFavs,
            reminders = sourceReminders,
        ).createBackup(
            BackupExportOptions(
                includeDataSource = false,
                includeFavorites = false,
                includeReminders = true,
                includePreferences = false,
            )
        )
        assertNull(backup.favorites)
        assertEquals(listOf(routeReminder), backup.reminders)

        val localReminder = reminder2.copy(id = "local_rem", enabled = true, routeGroupId = null)
        val store = MemoryReminders(listOf(localReminder))
        val alarms = FakeReminderAlarms().apply { schedule(localReminder) }
        val targetReminders = DefaultScheduledReminderRepository.create(store, alarms, dispatcher)
        val targetService = TrackrBackupService(
            settings = FakeSettingsRepository(),
            favorites = FakeFavoritesRepository(),
            reminders = targetReminders,
        )
        val replaceOptions = BackupRestoreOptions(
            mode = BackupRestoreMode.Replace,
            restoreDataSource = false,
            restoreFavorites = false,
            restoreReminders = true,
            restorePreferences = false,
        )

        val preview = targetService.previewRestore(backup, replaceOptions)
        assertNotNull(preview.blockingError)
        assertTrue(preview.isBlocked)
        assertEquals(1, preview.skippedOrphanedRemindersCount)

        val error = assertFailsWith<IllegalArgumentException> {
            targetService.restore(backup, replaceOptions)
        }
        assertEquals(preview.blockingError, error.message)
        assertEquals(0, store.writes)
        assertEquals(listOf(localReminder), store.rows)
        assertEquals(listOf(localReminder), targetReminders.reminders.value)
        assertEquals(setOf(localReminder.id), alarms.scheduled.keys)

        // 本机没有任何提醒时，全部失效的提醒备份在覆盖模式下同样应被一致拦截
        val emptyStore = MemoryReminders(emptyList())
        val emptyTargetReminders = DefaultScheduledReminderRepository.create(emptyStore, FakeReminderAlarms(), dispatcher)
        val emptyTargetService = TrackrBackupService(
            settings = FakeSettingsRepository(),
            favorites = FakeFavoritesRepository(),
            reminders = emptyTargetReminders,
        )
        val emptyPreview = emptyTargetService.previewRestore(backup, replaceOptions)
        assertNotNull(emptyPreview.blockingError)
        val emptyError = assertFailsWith<IllegalArgumentException> {
            emptyTargetService.restore(backup, replaceOptions)
        }
        assertEquals(emptyPreview.blockingError, emptyError.message)
        assertEquals(0, emptyStore.writes)
    }

    @Test
    fun intentionallyEmptyRemindersBackupInReplaceModeStillClearsLocalReminders() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val localReminder = reminder1.copy(id = "local_rem")
        val store = MemoryReminders(listOf(localReminder))
        val alarms = FakeReminderAlarms().apply { schedule(localReminder) }
        val targetReminders = DefaultScheduledReminderRepository.create(store, alarms, dispatcher)
        val service = TrackrBackupService(
            settings = FakeSettingsRepository(),
            favorites = FakeFavoritesRepository(),
            reminders = targetReminders,
        )
        val backup = TrackrBackup(reminders = emptyList())
        val options = BackupRestoreOptions(
            mode = BackupRestoreMode.Replace,
            restoreDataSource = false,
            restoreFavorites = false,
            restoreReminders = true,
            restorePreferences = false,
        )

        val preview = service.previewRestore(backup, options)
        assertNull(preview.blockingError)
        assertEquals(0, preview.addedCount)
        assertEquals(0, preview.overwrittenCount)
        assertEquals(0, preview.skippedCount)
        assertEquals(1, preview.removedCount)
        assertEquals(0, preview.skippedOrphanedRemindersCount)

        val report = service.restore(backup, options)
        assertEquals(preview.addedCount, report.addedCount)
        assertEquals(preview.overwrittenCount, report.overwrittenCount)
        assertEquals(preview.skippedCount, report.skippedCount)
        assertEquals(preview.removedCount, report.removedCount)
        assertEquals(preview.skippedOrphanedRemindersCount, report.skippedOrphanedRemindersCount)
        assertTrue(targetReminders.reminders.value.isEmpty())
        assertTrue(store.rows.isEmpty())
        assertTrue(alarms.scheduled.isEmpty())
    }

    @Test
    fun partialValidAndPartialOrphanedRemindersInReplaceModeRestoresValidAndSkipsOrphan() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val existingOverride = reminder1.copy(id = "rem_same", hour = 7, minute = 30)
        val oldToRemove = reminder2.copy(id = "rem_old")
        val incomingOverride = existingOverride.copy(hour = 8, minute = 0)
        val incomingNew = reminder2.copy(id = "rem_new", hour = 9, minute = 15)
        val incomingOrphan = reminder1.copy(id = "rem_orphan", routeGroupId = "missing_route")

        val store = MemoryReminders(listOf(existingOverride, oldToRemove))
        val targetReminders = DefaultScheduledReminderRepository.create(store, FakeReminderAlarms(), dispatcher)
        val service = TrackrBackupService(
            settings = FakeSettingsRepository(),
            favorites = FakeFavoritesRepository(),
            reminders = targetReminders,
        )
        val backup = TrackrBackup(reminders = listOf(incomingOverride, incomingNew, incomingOrphan))
        val options = BackupRestoreOptions(
            mode = BackupRestoreMode.Replace,
            restoreDataSource = false,
            restoreFavorites = false,
            restoreReminders = true,
            restorePreferences = false,
        )

        val preview = service.previewRestore(backup, options)
        assertNull(preview.blockingError)
        assertEquals(1, preview.addedCount)
        assertEquals(1, preview.overwrittenCount)
        assertEquals(1, preview.skippedCount)
        assertEquals(1, preview.removedCount)
        assertEquals(1, preview.skippedOrphanedRemindersCount)

        val report = service.restore(backup, options)
        assertEquals(preview.addedCount, report.addedCount)
        assertEquals(preview.overwrittenCount, report.overwrittenCount)
        assertEquals(preview.skippedCount, report.skippedCount)
        assertEquals(preview.removedCount, report.removedCount)
        assertEquals(preview.skippedOrphanedRemindersCount, report.skippedOrphanedRemindersCount)
        assertEquals(setOf("rem_same", "rem_new"), targetReminders.reminders.value.map { it.id }.toSet())
        assertEquals(8, targetReminders.getReminderById("rem_same")?.hour)
    }

    @Test
    fun mergeModeWithAllOrphanedRemindersDoesNotWipeLocalReminders() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val localReminder = reminder2.copy(id = "local_rem", enabled = true, routeGroupId = null)
        val orphanedRouteReminder = reminder1.copy(id = "rem_orphan", routeGroupId = route1.id)
        val store = MemoryReminders(listOf(localReminder))
        val targetReminders = DefaultScheduledReminderRepository.create(store, FakeReminderAlarms(), dispatcher)
        val service = TrackrBackupService(
            settings = FakeSettingsRepository(),
            favorites = FakeFavoritesRepository(),
            reminders = targetReminders,
        )
        val backup = TrackrBackup(reminders = listOf(orphanedRouteReminder))
        val options = BackupRestoreOptions(
            mode = BackupRestoreMode.Merge,
            restoreDataSource = false,
            restoreFavorites = false,
            restoreReminders = true,
            restorePreferences = false,
        )

        val preview = service.previewRestore(backup, options)
        assertNull(preview.blockingError)
        assertEquals(0, preview.addedCount)
        assertEquals(0, preview.overwrittenCount)
        assertEquals(1, preview.skippedCount)
        assertEquals(0, preview.removedCount)
        assertEquals(1, preview.skippedOrphanedRemindersCount)

        val report = service.restore(backup, options)
        assertEquals(preview.addedCount, report.addedCount)
        assertEquals(preview.overwrittenCount, report.overwrittenCount)
        assertEquals(preview.skippedCount, report.skippedCount)
        assertEquals(preview.removedCount, report.removedCount)
        assertEquals(preview.skippedOrphanedRemindersCount, report.skippedOrphanedRemindersCount)
        assertEquals(listOf(localReminder), targetReminders.reminders.value)
        assertEquals(listOf(localReminder), store.rows)
    }

    @Test
    fun previewRestoreCountsMatchActualRestoreReportAcrossReplaceAndMerge() = runTest {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val groupKeep = FavoriteGroup(id = "g_keep", name = "保留分组", sortOrder = 0)
        val groupOld = FavoriteGroup(id = "g_old", name = "旧分组", sortOrder = 1)
        val groupNew = FavoriteGroup(id = "g_new", name = "新分组", sortOrder = 1)
        val station2 = station1.copy(id = "station_2", stopName = "人民广场", stopId = "st_rmgc")
        val route2 = route1.copy(id = "route_2", name = "晚高峰通勤")
        val reminder3 = reminder1.copy(id = "rem_3", hour = 9, minute = 0)
        val orphanReminder = reminder1.copy(id = "rem_orphan", routeGroupId = "gone_route")

        val backup = TrackrBackup(
            dataSource = CustomSourceConfig(
                mode = CustomSourceMode.LOCAL_RULE,
                token = ruleB.token,
                ruleJson = ruleB.ruleJson,
                ruleName = ruleB.ruleName,
                ruleDigest = ruleB.ruleDigest,
                approvedHostsCsv = ruleB.approvedHostsCsv,
                privacyConfirmed = true,
                savedRules = listOf(ruleB),
            ),
            selectedCity = shanghai,
            favorites = TrackrFavoritesBackup(
                groups = listOf(groupKeep, groupNew, groupNew),
                stops = listOf(stop1, stop1),
                stations = listOf(station2),
                routes = listOf(route1, route2),
            ),
            reminders = listOf(reminder1, reminder3, reminder3, orphanReminder),
            preferences = TrackrPreferencesBackup(voiceAlerts = true),
        )

        for (mode in listOf(BackupRestoreMode.Replace, BackupRestoreMode.Merge)) {
            val settings = FakeSettingsRepository().apply { selectCity(beijing) }
            val favs = DefaultFavoritesRepository.create(
                store = InMemoryFavoritesStore(
                    FavoritesSnapshot(
                        stops = listOf(stop1, stop2),
                        stations = listOf(station1),
                        routes = listOf(route1),
                        groups = listOf(groupKeep, groupOld),
                        groupsInitialized = true,
                    )
                ),
                ioDispatcher = dispatcher,
                loadContext = EmptyCoroutineContext,
            )
            val rems = FakeScheduledReminderRepository(listOf(reminder1, reminder2))
            val service = TrackrBackupService(settings, favs, rems)
            val options = BackupRestoreOptions(
                mode = mode,
                restoreDataSource = true,
                restoreFavorites = true,
                restoreReminders = true,
                restorePreferences = true,
            )

            val preview = service.previewRestore(backup, options)
            assertNull(preview.blockingError)

            val report = service.restore(backup, options)
            assertEquals(preview.addedCount, report.addedCount, "added mismatch in $mode")
            assertEquals(preview.overwrittenCount, report.overwrittenCount, "overwritten mismatch in $mode")
            assertEquals(preview.skippedCount, report.skippedCount, "skipped mismatch in $mode")
            assertEquals(preview.removedCount, report.removedCount, "removed mismatch in $mode")
            assertEquals(preview.skippedOrphanedRemindersCount, report.skippedOrphanedRemindersCount, "orphaned mismatch in $mode")
            assertEquals(preview.willRestoreDataSource, report.restoredDataSource, "dataSource mismatch in $mode")
            assertEquals(preview.willRestoreCity, report.restoredCity, "city mismatch in $mode")
            assertEquals(preview.willRestorePreferences, report.restoredPreferences, "prefs mismatch in $mode")
            assertEquals(preview.willRestoreFavorites, report.restoredFavorites, "favs flag mismatch in $mode")
            assertEquals(preview.willRestoreReminders, report.restoredReminders, "rems flag mismatch in $mode")
        }
    }

    private class InMemoryFavoritesStore(
        initial: FavoritesSnapshot = FavoritesSnapshot(),
    ) : FavoritesStore {
        private var snapshot = initial
        override suspend fun load(): FavoritesSnapshot = snapshot
        override suspend fun write(change: FavoritesWrite) {
            snapshot = snapshot.copy(
                stops = change.stops ?: snapshot.stops,
                routes = change.routes ?: snapshot.routes,
                groups = change.groups ?: snapshot.groups,
                items = when {
                    change.items != null -> change.items
                    change.itemUpdates.isNotEmpty() -> {
                        val updated = change.itemUpdates.associateBy { it.key }
                        val kept = snapshot.items.orEmpty().map { updated[it.key] ?: it }
                        val existingKeys = kept.mapTo(HashSet()) { it.key }
                        kept + change.itemUpdates.filterNot { it.key in existingKeys }
                    }
                    else -> snapshot.items
                },
                stations = change.stations ?: snapshot.stations,
                groupsInitialized = snapshot.groupsInitialized || change.markGroupsInitialized,
            )
        }
    }
}
