package com.trackr.data.local

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import com.trackr.core.data.legacy.LegacyDataSource
import com.trackr.core.data.local.AmapKeyStore
import com.trackr.core.data.local.FavoritesSnapshot
import com.trackr.core.data.local.FavoritesStore
import com.trackr.core.data.local.FavoritesWrite
import com.trackr.core.data.local.ReminderStore
import com.trackr.core.data.local.TransitLocalSnapshot
import com.trackr.core.data.local.TransitLocalStore
import com.trackr.core.data.local.TransitPreferencesBatch
import com.trackr.core.model.FavoriteGroup
import com.trackr.core.model.FavoriteItemRecord
import com.trackr.core.model.FavoriteStation
import com.trackr.core.model.FavoriteStationLine
import com.trackr.core.model.ScheduledReminder
import com.trackr.core.model.TransitGroup
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException
import com.trackr.data.remote.amap.AmapKeyStorage as LegacyAmapKeyStore

/*
 * 旧存储：SharedPreferences + JSON（USE_NEW_STORE 关闭或新存储回退时使用）。
 *
 * 保留原有的文件名、key、JSON 格式与损坏时的备份；所有写入均使用同步 commit() 并在失败时抛出异常（fail-closed）。
 */

private val legacyJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** 宽松解析：没存过、空串或解析失败都给空列表（旧版收藏的车、搜索历史都是这样读的） */
private inline fun <reified T> decodeOrEmpty(raw: String?): List<T> {
    if (raw.isNullOrBlank()) return emptyList()
    return try {
        legacyJson.decodeFromString<List<T>>(raw)
    } catch (_: Exception) {
        emptyList()
    }
}

/** `trackr_prefs`：设置、搜索历史、收藏页数据修复版本号（收藏的车由 [SharedPrefsFavoritesStore] 读写） */
class SharedPrefsTransitStore(private val prefs: SharedPreferences) : TransitLocalStore {

    constructor(context: Context) : this(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    override suspend fun load(): TransitLocalSnapshot = TransitLocalSnapshot(
        // 旧版 hasSavedCity = prefs.contains(...)；存的是空串时也算存过
        selectedCityJson = if (prefs.contains(KEY_SELECTED_CITY)) prefs.getString(KEY_SELECTED_CITY, null).orEmpty() else null,
        // 旧的聚合配置按和新存储导入同样的规则落成主数据源（只读，不改旧文件）
        engineMode = LegacyDataSource.resolve(
            engineMode = prefs.getString(KEY_ENGINE_MODE, null),
            aggregatedPriority = prefs.getString(KEY_AGGREGATED_PRIORITY, null)
        ),
        customSourceJson = prefs.getString(KEY_CUSTOM_SOURCE, null),
        transitCodeProvider = prefs.getString(KEY_TRANSIT_CODE_PROVIDER, null),
        showTransitCodeButton = if (prefs.contains(KEY_SHOW_TRANSIT_CODE_BUTTON)) prefs.getBoolean(KEY_SHOW_TRANSIT_CODE_BUTTON, true) else null,
        autoStopAfterBoarding = if (prefs.contains(KEY_AUTO_STOP_AFTER_BOARDING)) prefs.getBoolean(KEY_AUTO_STOP_AFTER_BOARDING, true) else null,
        voiceAlerts = if (prefs.contains(KEY_VOICE_ALERTS)) prefs.getBoolean(KEY_VOICE_ALERTS, false) else null,
        sortLinesByArrival = if (prefs.contains(KEY_SORT_LINES_BY_ARRIVAL)) prefs.getBoolean(KEY_SORT_LINES_BY_ARRIVAL, false) else null,
        favoritesCurrentCityOnly = if (prefs.contains(KEY_FAVORITES_CURRENT_CITY_ONLY)) prefs.getBoolean(KEY_FAVORITES_CURRENT_CITY_ONLY, false) else null,
        betaUpdates = if (prefs.contains(KEY_BETA_UPDATES)) prefs.getBoolean(KEY_BETA_UPDATES, false) else null,
        nearbyStopsCount = if (prefs.contains(KEY_NEARBY_STOPS_COUNT)) prefs.getInt(KEY_NEARBY_STOPS_COUNT, 4) else null,
        liveNotificationEnabled = if (prefs.contains(KEY_LIVE_NOTIFICATION)) prefs.getBoolean(KEY_LIVE_NOTIFICATION, true) else null,
        showOnLockScreen = if (prefs.contains(KEY_SHOW_ON_LOCK_SCREEN)) prefs.getBoolean(KEY_SHOW_ON_LOCK_SCREEN, true) else null,
        alertThresholdStops = if (prefs.contains(KEY_ALERT_THRESHOLD_STOPS)) prefs.getInt(KEY_ALERT_THRESHOLD_STOPS, 2) else null,
        uiMode = prefs.getString(KEY_UI_MODE, null),
        railMode = prefs.getString(KEY_RAIL_MODE, null),
        themeMode = prefs.getString(KEY_THEME_MODE, null),
        themeColorsJson = prefs.getString(KEY_THEME_COLORS, null),
        customColorThemesJson = prefs.getString(KEY_CUSTOM_COLOR_THEMES, null),
        uxProfileJson = prefs.getString(KEY_UX_PROFILE, null),
        fontScalePromptDismissed = if (prefs.contains(KEY_FONT_SCALE_PROMPT_DISMISSED)) prefs.getBoolean(KEY_FONT_SCALE_PROMPT_DISMISSED, false) else null,
        searchHistory = decodeOrEmpty(prefs.getString(KEY_SEARCH_HISTORY, null))
    )

    private fun commitOrThrow(editor: SharedPreferences.Editor, description: String) {
        if (!editor.commit()) {
            throw IOException("Failed to commit $description")
        }
    }

    override suspend fun saveSelectedCityJson(json: String) {
        commitOrThrow(prefs.edit().putString(KEY_SELECTED_CITY, json), "selected city")
    }

    override suspend fun saveCustomSourceJson(json: String) {
        commitOrThrow(prefs.edit().putString(KEY_CUSTOM_SOURCE, json), "custom source")
    }

    override suspend fun saveEngineMode(name: String) {
        commitOrThrow(prefs.edit().putString(KEY_ENGINE_MODE, name), "engine mode")
    }

    override suspend fun saveTransitCodeProvider(id: String) {
        commitOrThrow(prefs.edit().putString(KEY_TRANSIT_CODE_PROVIDER, id), "transit code provider")
    }

    override suspend fun saveNearbyStopsCount(count: Int) {
        commitOrThrow(prefs.edit().putInt(KEY_NEARBY_STOPS_COUNT, count), "nearby stops count")
    }

    override suspend fun saveShowTransitCodeButton(enabled: Boolean) {
        commitOrThrow(prefs.edit().putBoolean(KEY_SHOW_TRANSIT_CODE_BUTTON, enabled), "show transit code button")
    }

    override suspend fun saveAutoStopAfterBoarding(enabled: Boolean) {
        commitOrThrow(prefs.edit().putBoolean(KEY_AUTO_STOP_AFTER_BOARDING, enabled), "auto stop after boarding")
    }

    override suspend fun saveVoiceAlerts(enabled: Boolean) {
        commitOrThrow(prefs.edit().putBoolean(KEY_VOICE_ALERTS, enabled), "voice alerts")
    }

    override suspend fun saveSortLinesByArrival(enabled: Boolean) {
        commitOrThrow(prefs.edit().putBoolean(KEY_SORT_LINES_BY_ARRIVAL, enabled), "sort lines by arrival")
    }

    override suspend fun saveFavoritesCurrentCityOnly(enabled: Boolean) {
        commitOrThrow(prefs.edit().putBoolean(KEY_FAVORITES_CURRENT_CITY_ONLY, enabled), "favorites current city only")
    }

    override suspend fun saveBetaUpdates(enabled: Boolean) {
        commitOrThrow(prefs.edit().putBoolean(KEY_BETA_UPDATES, enabled), "beta updates")
    }

    override suspend fun saveLiveNotificationEnabled(enabled: Boolean) {
        commitOrThrow(prefs.edit().putBoolean(KEY_LIVE_NOTIFICATION, enabled), "live notification enabled")
    }

    override suspend fun saveShowOnLockScreen(enabled: Boolean) {
        commitOrThrow(prefs.edit().putBoolean(KEY_SHOW_ON_LOCK_SCREEN, enabled), "show on lock screen")
    }

    override suspend fun saveAlertThresholdStops(stops: Int) {
        commitOrThrow(prefs.edit().putInt(KEY_ALERT_THRESHOLD_STOPS, stops), "alert threshold stops")
    }

    override suspend fun saveUiMode(name: String) {
        commitOrThrow(prefs.edit().putString(KEY_UI_MODE, name), "ui mode")
    }

    override suspend fun saveRailMode(name: String) {
        commitOrThrow(prefs.edit().putString(KEY_RAIL_MODE, name), "rail mode")
    }

    override suspend fun saveThemeColors(json: String) {
        commitOrThrow(prefs.edit().putString(KEY_THEME_COLORS, json), "theme colors")
    }

    override suspend fun saveCustomColorThemes(json: String) {
        commitOrThrow(prefs.edit().putString(KEY_CUSTOM_COLOR_THEMES, json), "custom color themes")
    }

    override suspend fun saveUxProfile(json: String) {
        commitOrThrow(prefs.edit().putString(KEY_UX_PROFILE, json), "ux profile")
    }

    override suspend fun saveThemeMode(name: String) {
        commitOrThrow(prefs.edit().putString(KEY_THEME_MODE, name), "theme mode")
    }

    override suspend fun saveFontScalePromptDismissed(dismissed: Boolean) {
        commitOrThrow(prefs.edit().putBoolean(KEY_FONT_SCALE_PROMPT_DISMISSED, dismissed), "font scale prompt dismissed")
    }

    override suspend fun savePreferencesBatch(batch: TransitPreferencesBatch) {
        if (batch.isEmpty) return
        val editor = prefs.edit()
        batch.transitCodeProvider?.let { editor.putString(KEY_TRANSIT_CODE_PROVIDER, it) }
        batch.showTransitCodeButton?.let { editor.putBoolean(KEY_SHOW_TRANSIT_CODE_BUTTON, it) }
        batch.autoStopAfterBoarding?.let { editor.putBoolean(KEY_AUTO_STOP_AFTER_BOARDING, it) }
        batch.voiceAlerts?.let { editor.putBoolean(KEY_VOICE_ALERTS, it) }
        batch.sortLinesByArrival?.let { editor.putBoolean(KEY_SORT_LINES_BY_ARRIVAL, it) }
        batch.favoritesCurrentCityOnly?.let { editor.putBoolean(KEY_FAVORITES_CURRENT_CITY_ONLY, it) }
        batch.nearbyStopsCount?.let { editor.putInt(KEY_NEARBY_STOPS_COUNT, it) }
        batch.liveNotificationEnabled?.let { editor.putBoolean(KEY_LIVE_NOTIFICATION, it) }
        batch.showOnLockScreen?.let { editor.putBoolean(KEY_SHOW_ON_LOCK_SCREEN, it) }
        batch.alertThresholdStops?.let { editor.putInt(KEY_ALERT_THRESHOLD_STOPS, it) }
        batch.uiMode?.let { editor.putString(KEY_UI_MODE, it) }
        batch.railMode?.let { editor.putString(KEY_RAIL_MODE, it) }
        batch.themeMode?.let { editor.putString(KEY_THEME_MODE, it) }
        batch.themeColorsJson?.let { editor.putString(KEY_THEME_COLORS, it) }
        batch.customColorThemesJson?.let { editor.putString(KEY_CUSTOM_COLOR_THEMES, it) }
        batch.uxProfileJson?.let { editor.putString(KEY_UX_PROFILE, it) }
        commitOrThrow(editor, "preferences")
    }

    override suspend fun saveSearchHistory(list: List<String>) {
        commitOrThrow(
            prefs.edit().putString(KEY_SEARCH_HISTORY, legacyJson.encodeToString(list)),
            "search history"
        )
    }

    override suspend fun clearSearchHistory() {
        commitOrThrow(prefs.edit().remove(KEY_SEARCH_HISTORY), "clear search history")
    }

    override suspend fun favoritesGroupMigrationVersion(): Int = prefs.getInt(KEY_FAVORITES_GROUP_MIGRATION_VERSION, 0)

    override suspend fun saveFavoritesGroupMigrationVersion(version: Int) {
        commitOrThrow(
            prefs.edit().putInt(KEY_FAVORITES_GROUP_MIGRATION_VERSION, version),
            "favorites group migration version"
        )
    }

    companion object {
        const val PREFS_NAME = "trackr_prefs"
        private const val KEY_SELECTED_CITY = "selected_city_json"
        private const val KEY_ENGINE_MODE = "engine_mode"
        private const val KEY_CUSTOM_SOURCE = "custom_source_json"
        private const val KEY_AGGREGATED_PRIORITY = "aggregated_source_priority"
        private const val KEY_TRANSIT_CODE_PROVIDER = "preferred_transit_code_provider"
        private const val KEY_SHOW_TRANSIT_CODE_BUTTON = "show_transit_code_button"
        private const val KEY_AUTO_STOP_AFTER_BOARDING = "auto_stop_after_boarding"
        private const val KEY_VOICE_ALERTS = "voice_alerts"
        private const val KEY_SORT_LINES_BY_ARRIVAL = "sort_lines_by_arrival"
        private const val KEY_FAVORITES_CURRENT_CITY_ONLY = "favorites_current_city_only"
        private const val KEY_BETA_UPDATES = "beta_updates"
        private const val KEY_NEARBY_STOPS_COUNT = "nearby_stops_count"
        private const val KEY_LIVE_NOTIFICATION = "is_live_notification_enabled"
        private const val KEY_SHOW_ON_LOCK_SCREEN = "show_on_lock_screen"
        private const val KEY_ALERT_THRESHOLD_STOPS = "alert_threshold_stops"
        private const val KEY_UI_MODE = "ui_mode"
        private const val KEY_RAIL_MODE = "rail_mode"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_THEME_COLORS = "theme_colors"
        private const val KEY_CUSTOM_COLOR_THEMES = "custom_color_themes"
        private const val KEY_UX_PROFILE = "ux_profile"
        private const val KEY_FONT_SCALE_PROMPT_DISMISSED = "font_scale_prompt_dismissed"
        /** 收藏的车（[SharedPrefsFavoritesStore] 读写） */
        const val KEY_FAVORITES = "favorites_json"
        private const val KEY_SEARCH_HISTORY = "search_history_json"
        const val KEY_FAVORITES_GROUP_MIGRATION_VERSION = "favorites_group_migration_version"
    }
}

/**
 * `trackr_route_groups`：路线、收藏分组、合一索引；JSON 损坏时先把原文存到 `<key>_corrupt_backup_<时间戳>`（只留最新一份）。
 * 由 [SharedPrefsFavoritesStore] 调用，不单独作为存储入口使用。
 */
class SharedPrefsRouteGroupStore(private val prefs: SharedPreferences) {

    constructor(context: Context) : this(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    fun loadGroups(): List<TransitGroup>? {
        val rawJson = prefs.getString(KEY_GROUPS_JSON, null)
        if (rawJson.isNullOrBlank()) return null
        return try {
            legacyJson.decodeFromString<List<TransitGroup>>(rawJson)
        } catch (e: Exception) {
            // 解析失败时先备份原始数据，避免下次写入无声覆盖
            Log.e(TAG, "Failed to parse groups json, backing up raw data", e)
            backupCorruptJson(KEY_GROUPS_JSON, rawJson)
            emptyList()
        }
    }

    fun loadFavoriteGroups(): List<FavoriteGroup>? {
        val rawJson = prefs.getString(KEY_FAVORITE_GROUPS_JSON, null)
        if (rawJson.isNullOrBlank()) return null
        return try {
            legacyJson.decodeFromString<List<FavoriteGroup>>(rawJson)
        } catch (e: Exception) {
            // 解析失败时先备份原始数据，再由仓库写入默认分组
            Log.e(TAG, "Failed to parse favorite groups json, backing up raw data", e)
            backupCorruptJson(KEY_FAVORITE_GROUPS_JSON, rawJson)
            null
        }
    }

    /** 合一索引；没存过为 null。损坏时先备份原文，也给 null（仓库按车和路线现有的顺序重新推出来） */
    fun loadFavoriteItems(): List<FavoriteItemRecord>? {
        val rawJson = prefs.getString(KEY_FAVORITE_ITEMS, null)
        if (rawJson.isNullOrBlank()) return null
        return try {
            legacyJson.decodeFromString<List<FavoriteItemRecord>>(rawJson)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse favorite items json, backing up raw data", e)
            backupCorruptJson(KEY_FAVORITE_ITEMS, rawJson)
            null
        }
    }

    fun saveGroups(list: List<TransitGroup>) {
        check(prefs.edit().putString(KEY_GROUPS_JSON, legacyJson.encodeToString(list)).commit()) {
            "Failed to commit route groups"
        }
    }

    fun saveFavoriteGroups(list: List<FavoriteGroup>) {
        check(prefs.edit().putString(KEY_FAVORITE_GROUPS_JSON, legacyJson.encodeToString(list)).commit()) {
            "Failed to commit favorite groups"
        }
    }

    /** 分组建过没有（写过默认分组，或者用户自己建过 / 删过分组）；和 `favorite_groups_list_json` 一起写 */
    fun hasFavoriteGroupsInitialized(): Boolean = prefs.getBoolean(KEY_FAVORITE_GROUPS_INITIALIZED, false)

    fun markFavoriteGroupsInitialized() {
        check(prefs.edit().putBoolean(KEY_FAVORITE_GROUPS_INITIALIZED, true).commit()) {
            "Failed to commit favorite groups initialized flag"
        }
    }

    /** 收藏的站（issue #47）；没存过或坏了是空列表 */
    fun loadFavoriteStations(): List<FavoriteStation> =
        decodeOrEmpty(prefs.getString(KEY_FAVORITE_STATIONS, null))

    fun saveFavoriteStations(list: List<FavoriteStation>) {
        check(prefs.edit().putString(KEY_FAVORITE_STATIONS, legacyJson.encodeToString(list)).commit()) {
            "Failed to commit favorite stations"
        }
    }

    fun saveFavoriteItems(list: List<FavoriteItemRecord>) {
        check(prefs.edit().putString(KEY_FAVORITE_ITEMS, legacyJson.encodeToString(list)).commit()) {
            "Failed to commit favorite items"
        }
    }

    /** 单次原子提交 `trackr_route_groups` 中的多项改动，任一字段写入失败则整体失败并抛出异常 */
    internal fun saveBatch(
        groups: List<FavoriteGroup>? = null,
        routes: List<TransitGroup>? = null,
        stations: List<FavoriteStation>? = null,
        items: List<FavoriteItemRecord>? = null,
        markGroupsInitialized: Boolean = false
    ) {
        if (groups == null && routes == null && stations == null && items == null && !markGroupsInitialized) {
            return
        }
        val groupsJson = groups?.let { legacyJson.encodeToString(it) }
        val routesJson = routes?.let { legacyJson.encodeToString(it) }
        val stationsJson = stations?.let { legacyJson.encodeToString(it) }
        val itemsJson = items?.let { legacyJson.encodeToString(it) }

        val editor = prefs.edit()
        groupsJson?.let { editor.putString(KEY_FAVORITE_GROUPS_JSON, it) }
        routesJson?.let { editor.putString(KEY_GROUPS_JSON, it) }
        stationsJson?.let { editor.putString(KEY_FAVORITE_STATIONS, it) }
        if (markGroupsInitialized) {
            editor.putBoolean(KEY_FAVORITE_GROUPS_INITIALIZED, true)
        }
        itemsJson?.let { editor.putString(KEY_FAVORITE_ITEMS, it) }
        check(editor.commit()) { "Failed to commit route group store batch" }
    }

    /** 将无法解析的原始 JSON 备份到 `<key>_corrupt_backup_<时间戳>`，同一 key 只保留最近一份 */
    private fun backupCorruptJson(key: String, rawJson: String) {
        val backupPrefix = key + CORRUPT_BACKUP_SUFFIX
        val editor = prefs.edit()
        prefs.all.keys
            .filter { it.startsWith(backupPrefix) }
            .forEach { editor.remove(it) }
        editor.putString(backupPrefix + System.currentTimeMillis(), rawJson)
        editor.apply()
    }

    companion object {
        private const val TAG = "RouteGroupRepository"
        const val PREFS_NAME = "trackr_route_groups"
        const val CORRUPT_BACKUP_SUFFIX = "_corrupt_backup_"
        private const val KEY_GROUPS_JSON = "groups_list_json"
        private const val KEY_FAVORITE_GROUPS_JSON = "favorite_groups_list_json"

        /**
         * 收藏分组建过没有（v0.1.6 起）。旧版本没有这个 key：那时写的 `[]` 就是「删光了」，
         * 空列表已经能区分（见 DefaultFavoritesRepository.create）。
         */
        private const val KEY_FAVORITE_GROUPS_INITIALIZED = "favorite_groups_initialized"

        /** 合一索引；和 :core:data 里 LegacyPrefs.KEY_FAVORITE_ITEMS 必须一致（新存储导入时读它） */
        const val KEY_FAVORITE_ITEMS = "favorite_items_json"

        /** 收藏的站（issue #47）；和 :core:data 里 LegacyPrefs.KEY_FAVORITE_STATIONS 必须一致 */
        const val KEY_FAVORITE_STATIONS = "favorite_stations_json"
    }
}

/**
 * 收藏合一的旧存储：收藏的车在 `trackr_prefs` 的 `favorites_json`，路线、收藏分组、合一索引在
 * `trackr_route_groups`（见 [SharedPrefsRouteGroupStore]）。写入时按文件使用同步 `commit()` 校验落盘，
 * `trackr_route_groups` 的多项改动合并为单次原子提交，且在两个文件都提交成功后才更新内存缓存。
 */
class SharedPrefsFavoritesStore(
    private val transitPrefs: SharedPreferences,
    routeGroupPrefs: SharedPreferences
) : FavoritesStore {

    constructor(context: Context) : this(
        context.getSharedPreferences(SharedPrefsTransitStore.PREFS_NAME, Context.MODE_PRIVATE),
        context.getSharedPreferences(SharedPrefsRouteGroupStore.PREFS_NAME, Context.MODE_PRIVATE)
    )

    private val routeGroups = SharedPrefsRouteGroupStore(routeGroupPrefs)

    /** 最近一次读到或写下的合一索引；[FavoritesWrite.itemUpdates] 合并到它上面再整份写回 */
    private var cachedItems: List<FavoriteItemRecord>? = null

    override suspend fun load(): FavoritesSnapshot {
        val items = routeGroups.loadFavoriteItems()
        cachedItems = items
        val groups = routeGroups.loadFavoriteGroups()
        return FavoritesSnapshot(
            stops = decodeOrEmpty<FavoriteStationLine>(transitPrefs.getString(SharedPrefsTransitStore.KEY_FAVORITES, null)),
            routes = routeGroups.loadGroups(),
            groups = groups,
            items = items,
            // JSON 读不出来（null）说明文件坏了，按「没建过」处理，和旧版一样回落到两个默认分组；
            // 存成 "[]" 读到的是空列表，那才是用户自己删光的
            groupsInitialized = groups != null && routeGroups.hasFavoriteGroupsInitialized(),
            stations = routeGroups.loadFavoriteStations()
        )
    }

    override suspend fun write(change: FavoritesWrite) {
        val stopsJson = change.stops?.let { legacyJson.encodeToString(it) }
        val nextItems = if (change.items != null || change.itemUpdates.isNotEmpty()) {
            change.items ?: mergeByKey(cachedItems.orEmpty(), change.itemUpdates)
        } else {
            null
        }
        val hasRouteGroupWrite = change.groups != null ||
            change.routes != null ||
            change.stations != null ||
            change.markGroupsInitialized ||
            nextItems != null

        val hadPreviousStops = stopsJson != null && transitPrefs.contains(SharedPrefsTransitStore.KEY_FAVORITES)
        val previousStopsJson = if (hadPreviousStops) {
            transitPrefs.getString(SharedPrefsTransitStore.KEY_FAVORITES, null)
        } else {
            null
        }

        if (stopsJson != null) {
            check(transitPrefs.edit().putString(SharedPrefsTransitStore.KEY_FAVORITES, stopsJson).commit()) {
                "Failed to commit favorite stops"
            }
        }
        if (hasRouteGroupWrite) {
            try {
                routeGroups.saveBatch(
                    groups = change.groups,
                    routes = change.routes,
                    stations = change.stations,
                    items = nextItems,
                    markGroupsInitialized = change.markGroupsInitialized
                )
            } catch (e: Throwable) {
                if (stopsJson != null) {
                    // 第二份文件提交失败时尽力回滚第一份文件，避免两份 SharedPreferences 漂移
                    try {
                        val rollback = transitPrefs.edit()
                        if (hadPreviousStops) {
                            rollback.putString(SharedPrefsTransitStore.KEY_FAVORITES, previousStopsJson)
                        } else {
                            rollback.remove(SharedPrefsTransitStore.KEY_FAVORITES)
                        }
                        rollback.commit()
                    } catch (rollbackError: Exception) {
                        e.addSuppressed(rollbackError)
                    }
                }
                throw e
            }
        }
        if (nextItems != null) {
            cachedItems = nextItems
        }
    }

    /** 同 key 的换成新的，没有的加在后面 */
    private fun mergeByKey(base: List<FavoriteItemRecord>, updates: List<FavoriteItemRecord>): List<FavoriteItemRecord> {
        val updateByKey = updates.associateBy { it.key }
        val baseKeys = base.mapTo(HashSet()) { it.key }
        return base.map { updateByKey[it.key] ?: it } + updateByKey.values.filterNot { it.key in baseKeys }
    }
}

/** `trackr_scheduled_reminders`：定时提醒；JSON 损坏时先把原文存到 `reminders_list_json_corrupt_backup_<时间戳>` */
class SharedPrefsReminderStore(private val prefs: SharedPreferences) : ReminderStore {

    constructor(context: Context) : this(context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE))

    override suspend fun load(): List<ScheduledReminder> {
        val rawJson = prefs.getString(KEY_REMINDERS_JSON, null) ?: return emptyList()
        return try {
            legacyJson.decodeFromString<List<ScheduledReminder>>(rawJson)
        } catch (e: Exception) {
            // 解析失败时先备份原始数据，避免下次写入无声覆盖
            Log.e(TAG, "Failed to parse reminders json, backing up raw data", e)
            backupCorruptJson(rawJson)
            emptyList()
        }
    }

    override suspend fun save(list: List<ScheduledReminder>) {
        check(prefs.edit().putString(KEY_REMINDERS_JSON, legacyJson.encodeToString(list)).commit()) {
            "保存定时提醒失败"
        }
    }

    private fun backupCorruptJson(rawJson: String) {
        val editor = prefs.edit()
        prefs.all.keys
            .filter { it.startsWith(KEY_CORRUPT_BACKUP_PREFIX) }
            .forEach { editor.remove(it) }
        editor.putString(KEY_CORRUPT_BACKUP_PREFIX + System.currentTimeMillis(), rawJson)
        editor.apply()
    }

    companion object {
        private const val TAG = "ScheduledReminderRepo"
        const val PREFS_NAME = "trackr_scheduled_reminders"
        private const val KEY_REMINDERS_JSON = "reminders_list_json"
        const val KEY_CORRUPT_BACKUP_PREFIX = "reminders_list_json_corrupt_backup_"
    }
}

/**
 * 高德 Key 的旧存储：`trackr_amap_keys`（SharedPreferences）。读写走原来的 `AmapKeyStorage` 函数，
 * 打开时把早期版本存在 `trackr_prefs` 里的 Key 搬过来（[LegacyAmapKeyStore.prefs]）。
 */
class SharedPrefsAmapKeyStore(private val prefs: SharedPreferences?) : AmapKeyStore {

    constructor(context: Context) : this(LegacyAmapKeyStore.prefs(context))

    override suspend fun loadAndroidKey(): String? = LegacyAmapKeyStore.readAndroidKey(prefs)

    override suspend fun loadWebKey(): String? = LegacyAmapKeyStore.readWebKey(prefs)

    override suspend fun saveAndroidKey(key: String?) {
        val target = checkNotNull(prefs) { "Amap key preferences unavailable" }
        val normalized = key?.trim()?.ifBlank { null }
        val editor = target.edit()
        if (normalized == null) {
            editor.remove(LegacyAmapKeyStore.KEY_ANDROID)
        } else {
            editor.putString(LegacyAmapKeyStore.KEY_ANDROID, normalized)
        }
        check(editor.commit()) { "Failed to commit Amap Android key" }
    }

    override suspend fun saveWebKey(key: String?) {
        val target = checkNotNull(prefs) { "Amap key preferences unavailable" }
        val normalized = key?.trim()?.ifBlank { null }
        val editor = target.edit()
        if (normalized == null) {
            editor.remove(LegacyAmapKeyStore.KEY_WEB)
        } else {
            editor.putString(LegacyAmapKeyStore.KEY_WEB, normalized)
        }
        check(editor.commit()) { "Failed to commit Amap Web key" }
    }

    override suspend fun loadPrivacyConsent(): Boolean? = prefs?.takeIf { it.contains(KEY_PRIVACY_CONSENT) }
        ?.getBoolean(KEY_PRIVACY_CONSENT, false)

    override suspend fun savePrivacyConsent(consented: Boolean) {
        val target = checkNotNull(prefs) { "Amap key preferences unavailable" }
        check(target.edit().putBoolean(KEY_PRIVACY_CONSENT, consented).commit()) {
            "Failed to commit Amap privacy consent"
        }
    }

    private companion object {
        const val KEY_PRIVACY_CONSENT = "amap_privacy_consent"
    }
}
