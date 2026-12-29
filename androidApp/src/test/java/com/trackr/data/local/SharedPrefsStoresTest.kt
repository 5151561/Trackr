package com.trackr.data.local

import android.content.SharedPreferences
import com.trackr.core.data.local.FavoritesWrite
import com.trackr.core.data.local.TransitPreferencesBatch
import com.trackr.core.data.repository.DefaultFavoritesRepository
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.FavoriteItemRecord
import com.trackr.core.model.FavoriteItemType
import com.trackr.core.model.FavoriteStation
import com.trackr.core.model.FavoriteStationLine
import com.trackr.core.model.TransitGroup
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class SharedPrefsStoresTest {

    private fun sampleStop(id: String) = FavoriteStationLine(
        id = id,
        cityId = "051",
        cityName = "莆田",
        lineId = "line_$id",
        lineName = "${id}路",
        startStop = "起点",
        endStop = "终点",
        targetStopId = "stop_$id",
        targetStopName = "站_$id",
        targetOrder = 3
    )

    private fun sampleRoute(id: String, name: String = "路线_$id") = TransitGroup(
        id = id,
        name = name,
        sortOrder = 1,
        createdAt = 10L,
        updatedAt = 20L
    )

    private fun sampleStation(id: String) = FavoriteStation(
        id = id,
        cityId = "051",
        cityName = "莆田",
        stopName = "站点_$id",
        stopId = "st_$id",
        addedAtMillis = 100L
    )

    private inline fun <reified T : Throwable> assertThrows(block: () -> Unit): T {
        try {
            block()
        } catch (t: Throwable) {
            if (t is T) return t
            throw AssertionError("Expected ${T::class.simpleName}, got ${t::class.simpleName}: ${t.message}", t)
        }
        throw AssertionError("Expected ${T::class.simpleName}, but nothing was thrown")
    }

    @Test
    fun routeGroupStore_saveMethodsThrowWhenCommitReturnsFalse() {
        val prefs = FakeSharedPreferences().apply { failCommit = true }
        val store = SharedPrefsRouteGroupStore(prefs)

        assertThrows<IllegalStateException> { store.saveGroups(listOf(sampleRoute("r1"))) }
        assertThrows<IllegalStateException> { store.saveFavoriteGroups(listOf(FavoriteGroup("g1", "分组1", 0, false))) }
        assertThrows<IllegalStateException> { store.markFavoriteGroupsInitialized() }
        assertThrows<IllegalStateException> { store.saveFavoriteStations(listOf(sampleStation("st1"))) }
        assertThrows<IllegalStateException> {
            store.saveFavoriteItems(listOf(FavoriteItemRecord(FavoriteItemType.ROUTE, "r1", null, 0)))
        }

        assertEquals(5, prefs.commitCount)
        assertEquals(0, prefs.applyCount)
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun routeGroupStore_saveMethodsPropagateCommitException() {
        val boom = RuntimeException("disk full")
        val prefs = FakeSharedPreferences().apply { commitError = boom }
        val store = SharedPrefsRouteGroupStore(prefs)

        assertSame(boom, assertThrows<RuntimeException> { store.saveGroups(listOf(sampleRoute("r1"))) })
        assertSame(boom, assertThrows<RuntimeException> { store.saveFavoriteGroups(listOf(FavoriteGroup("g1", "分组1", 0, false))) })
        assertSame(boom, assertThrows<RuntimeException> { store.markFavoriteGroupsInitialized() })
        assertSame(boom, assertThrows<RuntimeException> { store.saveFavoriteStations(listOf(sampleStation("st1"))) })
        assertSame(
            boom,
            assertThrows<RuntimeException> {
                store.saveFavoriteItems(listOf(FavoriteItemRecord(FavoriteItemType.ROUTE, "r1", null, 0)))
            }
        )
        assertEquals(0, prefs.applyCount)
    }

    @Test
    fun favoritesStore_writeCommitsRouteGroupChangesAtomicallyInSingleCommit() = runTest {
        val transitPrefs = FakeSharedPreferences()
        val routeGroupPrefs = FakeSharedPreferences()
        val store = SharedPrefsFavoritesStore(transitPrefs, routeGroupPrefs)

        val stop = sampleStop("s1")
        val route = sampleRoute("r1")
        val station = sampleStation("st1")
        val group = FavoriteGroup("g1", "通勤", 0, false)
        val items = listOf(
            FavoriteItemRecord(FavoriteItemType.STOP, stop.id, null, 0),
            FavoriteItemRecord(FavoriteItemType.ROUTE, route.id, group.id, 1),
            FavoriteItemRecord(FavoriteItemType.STATION, station.id, null, 2)
        )

        store.write(
            FavoritesWrite(
                stops = listOf(stop),
                routes = listOf(route),
                stations = listOf(station),
                groups = listOf(group),
                items = items,
                markGroupsInitialized = true
            )
        )

        assertEquals(1, transitPrefs.commitCount)
        assertEquals(0, transitPrefs.applyCount)
        assertEquals(1, routeGroupPrefs.commitCount)
        assertEquals(0, routeGroupPrefs.applyCount)

        val loaded = store.load()
        assertEquals(listOf(stop), loaded.stops)
        assertEquals(listOf(route), loaded.routes)
        assertEquals(listOf(station), loaded.stations)
        assertEquals(listOf(group), loaded.groups)
        assertEquals(items, loaded.items)
        assertTrue(loaded.groupsInitialized)
    }

    @Test
    fun favoritesStore_writeThrowsWhenTransitPrefsCommitFails_doesNotTouchRouteGroupsOrCache() = runTest {
        val transitPrefs = FakeSharedPreferences()
        val routeGroupPrefs = FakeSharedPreferences()
        val store = SharedPrefsFavoritesStore(transitPrefs, routeGroupPrefs)

        val initialStop = sampleStop("s1")
        val initialItem = FavoriteItemRecord(FavoriteItemType.STOP, initialStop.id, null, 0)
        store.write(FavoritesWrite(stops = listOf(initialStop), items = listOf(initialItem)))
        val routeCommitsBefore = routeGroupPrefs.commitCount

        val failedStop = sampleStop("s2")
        val failedItem = FavoriteItemRecord(FavoriteItemType.STOP, failedStop.id, null, 1)
        transitPrefs.failCommit = true

        assertThrows<IllegalStateException> {
            store.write(
                FavoritesWrite(
                    stops = listOf(initialStop, failedStop),
                    itemUpdates = listOf(failedItem)
                )
            )
        }

        // routeGroupPrefs was not touched at all
        assertEquals(routeCommitsBefore, routeGroupPrefs.commitCount)

        // Subsequent itemUpdates write must merge against unpolluted cachedItems (without failedItem)
        transitPrefs.failCommit = false
        val nextItem = FavoriteItemRecord(FavoriteItemType.ROUTE, "r1", null, 2)
        store.write(FavoritesWrite(itemUpdates = listOf(nextItem)))

        val loaded = store.load()
        assertEquals(listOf(initialStop), loaded.stops)
        assertEquals(listOf(initialItem, nextItem), loaded.items)
    }

    @Test
    fun favoritesStore_writeThrowsWhenRouteGroupPrefsCommitFails_rollsBackTransitPrefsAndKeepsCache() = runTest {
        val transitPrefs = FakeSharedPreferences()
        val routeGroupPrefs = FakeSharedPreferences()
        val store = SharedPrefsFavoritesStore(transitPrefs, routeGroupPrefs)

        val initialStop = sampleStop("s1")
        val initialItem = FavoriteItemRecord(FavoriteItemType.STOP, initialStop.id, null, 0)
        store.write(FavoritesWrite(stops = listOf(initialStop), items = listOf(initialItem)))

        val failedStop = sampleStop("s2")
        val failedItem = FavoriteItemRecord(FavoriteItemType.STOP, failedStop.id, null, 1)
        routeGroupPrefs.failCommit = true

        assertThrows<IllegalStateException> {
            store.write(
                FavoritesWrite(
                    stops = listOf(initialStop, failedStop),
                    itemUpdates = listOf(failedItem)
                )
            )
        }

        // transitPrefs was rolled back to the prior stops snapshot
        assertEquals(listOf(initialStop), store.load().stops)

        // Recover and apply an incremental itemUpdate to verify cachedItems never recorded failedItem
        routeGroupPrefs.failCommit = false
        val nextItem = FavoriteItemRecord(FavoriteItemType.ROUTE, "r1", null, 2)
        store.write(FavoritesWrite(itemUpdates = listOf(nextItem)))

        val loaded = store.load()
        assertEquals(listOf(initialStop), loaded.stops)
        assertEquals(listOf(initialItem, nextItem), loaded.items)
    }

    @Test
    fun favoritesStore_writeRemovesNewlyAddedStopsKeyOnRollbackWhenRouteGroupCommitThrows() = runTest {
        val transitPrefs = FakeSharedPreferences()
        val routeGroupPrefs = FakeSharedPreferences()
        val store = SharedPrefsFavoritesStore(transitPrefs, routeGroupPrefs)

        val boom = RuntimeException("route prefs io error")
        routeGroupPrefs.commitError = boom

        val thrown = assertThrows<RuntimeException> {
            store.write(
                FavoritesWrite(
                    stops = listOf(sampleStop("s1")),
                    items = listOf(FavoriteItemRecord(FavoriteItemType.STOP, "s1", null, 0))
                )
            )
        }
        assertSame(boom, thrown)
        assertFalse(transitPrefs.contains(SharedPrefsTransitStore.KEY_FAVORITES))
    }

    @Test
    fun defaultFavoritesRepository_backedByFailingSharedPrefsStore_isFailClosed() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val transitPrefs = FakeSharedPreferences()
        val routeGroupPrefs = FakeSharedPreferences()
        val store = SharedPrefsFavoritesStore(transitPrefs, routeGroupPrefs)
        val repo = DefaultFavoritesRepository.create(store, ioDispatcher = dispatcher, loadContext = dispatcher)

        val stop1 = sampleStop("s1")
        val route1 = sampleRoute("r1")
        val station1 = sampleStation("st1")
        repo.toggleFavorite(stop1)
        repo.saveRoute(route1)
        repo.toggleStation(station1)
        repo.createGroup("自定义")

        val expectedStops = repo.favorites.value
        val expectedRoutes = repo.routes.value
        val expectedGroups = repo.favoriteGroups.value
        val expectedStations = repo.favoriteStations.value
        val expectedItems = repo.favoriteItems.value

        // 1) transitPrefs commit returns false
        transitPrefs.failCommit = true
        assertThrows<IllegalStateException> { repo.toggleFavorite(sampleStop("s2")) }
        assertEquals(expectedStops, repo.favorites.value)
        assertEquals(expectedRoutes, repo.routes.value)
        assertEquals(expectedGroups, repo.favoriteGroups.value)
        assertEquals(expectedStations, repo.favoriteStations.value)
        assertEquals(expectedItems, repo.favoriteItems.value)

        // 2) routeGroupPrefs commit returns false across all entity types
        transitPrefs.failCommit = false
        routeGroupPrefs.failCommit = true

        assertThrows<IllegalStateException> { repo.toggleFavorite(sampleStop("s2")) }
        assertThrows<IllegalStateException> { repo.saveRoute(sampleRoute("r2")) }
        assertThrows<IllegalStateException> { repo.createGroup("失败分组") }
        assertThrows<IllegalStateException> { repo.toggleStation(sampleStation("st2")) }
        assertThrows<IllegalStateException> {
            repo.restoreFavorites(
                stops = listOf(sampleStop("s9")),
                routes = listOf(sampleRoute("r9")),
                stations = listOf(sampleStation("st9")),
                groups = listOf(FavoriteGroup("g9", "导入", 0, false)),
                items = listOf(FavoriteItemRecord(FavoriteItemType.STOP, "s9", "g9", 0)),
                replace = true
            )
        }

        assertEquals(expectedStops, repo.favorites.value)
        assertEquals(expectedRoutes, repo.routes.value)
        assertEquals(expectedGroups, repo.favoriteGroups.value)
        assertEquals(expectedStations, repo.favoriteStations.value)
        assertEquals(expectedItems, repo.favoriteItems.value)
        // Re-reading from underlying prefs also sees the uncorrupted state
        assertEquals(expectedStops, store.load().stops)

        // 3) routeGroupPrefs commit throws exception
        val boom = RuntimeException("io failure")
        routeGroupPrefs.failCommit = false
        routeGroupPrefs.commitError = boom
        val thrown = assertThrows<RuntimeException> { repo.saveRoute(sampleRoute("r3")) }
        assertEquals("io failure", thrown.message)
        assertEquals(expectedRoutes, repo.routes.value)
        assertEquals(expectedItems, repo.favoriteItems.value)

        // 4) Recovery: next valid write succeeds without leaking any failed items
        routeGroupPrefs.commitError = null
        val recovered = repo.createGroup("恢复分组")
        assertTrue(repo.favoriteGroups.value.any { it.id == recovered.id })
        assertEquals(expectedStops, repo.favorites.value)
        assertEquals(expectedRoutes, repo.routes.value)
        assertEquals(expectedStations, repo.favoriteStations.value)
    }

    @Test
    fun transitStore_saveMethodsThrowWhenCommitReturnsFalse() = runTest {
        val prefs = FakeSharedPreferences().apply { failCommit = true }
        val store = SharedPrefsTransitStore(prefs)

        val operations: List<suspend () -> Unit> = listOf(
            { store.saveSelectedCityJson("""{"cityId":"051"}""") },
            { store.saveCustomSourceJson("""{"mode":"SERVER"}""") },
            { store.savePreferencesBatch(TransitPreferencesBatch(voiceAlerts = true, nearbyStopsCount = 6)) },
            { store.saveEngineMode("CUSTOM") },
            { store.saveTransitCodeProvider("alipay") },
            { store.saveNearbyStopsCount(5) },
            { store.saveShowTransitCodeButton(false) },
            { store.saveAutoStopAfterBoarding(false) },
            { store.saveVoiceAlerts(true) },
            { store.saveSortLinesByArrival(true) },
            { store.saveFavoritesCurrentCityOnly(true) },
            { store.saveBetaUpdates(true) },
            { store.saveLiveNotificationEnabled(false) },
            { store.saveShowOnLockScreen(false) },
            { store.saveAlertThresholdStops(3) },
            { store.saveUiMode("Elder") },
            { store.saveRailMode("Vertical") },
            { store.saveThemeMode("Dark") },
            { store.saveThemeColors("{}") },
            { store.saveCustomColorThemes("{}") },
            { store.saveUxProfile("{}") },
            { store.saveFontScalePromptDismissed(true) },
            { store.saveSearchHistory(listOf("59路")) },
            { store.clearSearchHistory() },
            { store.saveFavoritesGroupMigrationVersion(3) }
        )

        operations.forEach { op ->
            assertThrows<IOException> { op() }
        }

        assertEquals(operations.size, prefs.commitCount)
        assertEquals(0, prefs.applyCount)
        assertTrue(prefs.all.isEmpty())
    }

    @Test
    fun transitStore_saveMethodsPropagateCommitException() = runTest {
        val boom = RuntimeException("storage unavailable")
        val prefs = FakeSharedPreferences().apply { commitError = boom }
        val store = SharedPrefsTransitStore(prefs)

        assertSame(boom, assertThrows<RuntimeException> { store.saveSelectedCityJson("{}") })
        assertSame(boom, assertThrows<RuntimeException> { store.saveCustomSourceJson("{}") })
        assertSame(
            boom,
            assertThrows<RuntimeException> {
                store.savePreferencesBatch(TransitPreferencesBatch(showOnLockScreen = false))
            }
        )
        assertSame(boom, assertThrows<RuntimeException> { store.saveSearchHistory(listOf("1路")) })
        assertEquals(0, prefs.applyCount)
    }

    @Test
    fun amapKeyStore_saveMethodsThrowWhenCommitFailsOrPrefsUnavailable() = runTest {
        val unavailable = SharedPrefsAmapKeyStore(prefs = null)
        assertThrows<IllegalStateException> { unavailable.saveAndroidKey("ak") }
        assertThrows<IllegalStateException> { unavailable.saveWebKey("wk") }
        assertThrows<IllegalStateException> { unavailable.savePrivacyConsent(true) }

        val prefs = FakeSharedPreferences().apply { failCommit = true }
        val store = SharedPrefsAmapKeyStore(prefs)
        assertThrows<IllegalStateException> { store.saveAndroidKey("ak") }
        assertThrows<IllegalStateException> { store.saveWebKey("wk") }
        assertThrows<IllegalStateException> { store.savePrivacyConsent(true) }
        assertEquals(3, prefs.commitCount)
        assertEquals(0, prefs.applyCount)
        assertTrue(prefs.all.isEmpty())

        // Succeeds cleanly when commit returns true, and blank/null removes keys
        prefs.failCommit = false
        store.saveAndroidKey(" ak-1 ")
        store.saveWebKey(" wk-1 ")
        store.savePrivacyConsent(true)
        assertEquals("ak-1", store.loadAndroidKey())
        assertEquals("wk-1", store.loadWebKey())
        assertEquals(true, store.loadPrivacyConsent())

        store.saveAndroidKey("   ")
        store.saveWebKey(null)
        assertNull(store.loadAndroidKey())
        assertNull(store.loadWebKey())
    }

    private class FakeSharedPreferences : SharedPreferences {
        private val data = LinkedHashMap<String, Any>()
        var failCommit: Boolean = false
        var commitError: RuntimeException? = null
        var commitCount: Int = 0
            private set
        var applyCount: Int = 0
            private set

        override fun getAll(): MutableMap<String, *> = LinkedHashMap(data)

        override fun getString(key: String?, defValue: String?): String? =
            (data[key] as? String) ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? Set<String>)?.toMutableSet() ?: defValues

        override fun getInt(key: String?, defValue: Int): Int =
            (data[key] as? Int) ?: defValue

        override fun getLong(key: String?, defValue: Long): Long =
            (data[key] as? Long) ?: defValue

        override fun getFloat(key: String?, defValue: Float): Float =
            (data[key] as? Float) ?: defValue

        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            (data[key] as? Boolean) ?: defValue

        override fun contains(key: String?): Boolean = key != null && data.containsKey(key)

        override fun edit(): SharedPreferences.Editor = FakeEditor()

        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

        private inner class FakeEditor : SharedPreferences.Editor {
            private var clearAll = false
            private val removals = LinkedHashSet<String>()
            private val puts = LinkedHashMap<String, Any>()

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply {
                if (key == null) return@apply
                if (value == null) {
                    puts.remove(key)
                    removals.add(key)
                } else {
                    removals.remove(key)
                    puts[key] = value
                }
            }

            override fun putStringSet(key: String?, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (key == null) return@apply
                if (values == null) {
                    puts.remove(key)
                    removals.add(key)
                } else {
                    removals.remove(key)
                    puts[key] = values.toSet()
                }
            }

            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply {
                if (key != null) {
                    removals.remove(key)
                    puts[key] = value
                }
            }

            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply {
                if (key != null) {
                    removals.remove(key)
                    puts[key] = value
                }
            }

            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply {
                if (key != null) {
                    removals.remove(key)
                    puts[key] = value
                }
            }

            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply {
                if (key != null) {
                    removals.remove(key)
                    puts[key] = value
                }
            }

            override fun remove(key: String?): SharedPreferences.Editor = apply {
                if (key != null) {
                    puts.remove(key)
                    removals.add(key)
                }
            }

            override fun clear(): SharedPreferences.Editor = apply {
                clearAll = true
                puts.clear()
                removals.clear()
            }

            private fun applyMutations() {
                if (clearAll) data.clear()
                removals.forEach { data.remove(it) }
                data.putAll(puts)
            }

            override fun commit(): Boolean {
                commitCount++
                commitError?.let { throw it }
                if (failCommit) return false
                applyMutations()
                return true
            }

            override fun apply() {
                applyCount++
                applyMutations()
            }
        }
    }
}
