package com.trackr.core.data.repository

import com.trackr.core.data.local.SerialWriter
import com.trackr.core.data.local.TransitLocalSnapshot
import com.trackr.core.data.local.TransitLocalStore
import com.trackr.core.data.local.TransitPreferencesBatch
import com.trackr.core.data.local.UxProfileCodec
import com.trackr.core.data.theme.CustomColorThemeCodec
import com.trackr.core.model.*
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Persistent settings shared across Android and iOS. Initialize off the UI thread before creating ViewModels. */
class DefaultSettingsRepository private constructor(
    private val store: TransitLocalStore,
    private val writer: SerialWriter,
    private val initial: TransitLocalSnapshot
) : SettingsRepository {
    private enum class Field {
        CITY,
        ENGINE_MODE,
        CUSTOM_SOURCE,
        TRANSIT_CODE_PROVIDER,
        SHOW_TRANSIT_CODE_BUTTON,
        AUTO_STOP_AFTER_BOARDING,
        VOICE_ALERTS,
        SORT_LINES_BY_ARRIVAL,
        FAVORITES_CURRENT_CITY_ONLY,
        BETA_UPDATES,
        NEARBY_STOPS_COUNT,
        LIVE_NOTIFICATION_ENABLED,
        SHOW_ON_LOCK_SCREEN,
        ALERT_THRESHOLD_STOPS,
        UI_MODE,
        RAIL_MODE,
        THEME_MODE,
        THEME_COLORS,
        CUSTOM_COLOR_THEMES,
        UX_PROFILE,
        FONT_SCALE_PROMPT_DISMISSED,
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val stateLock = SynchronizedObject()
    private val fieldTickets = LongArray(Field.entries.size)

    private val _selectedCity = MutableStateFlow(loadInitialCity())
    override val selectedCity: StateFlow<TransitCity> = _selectedCity.asStateFlow()

    private val _hasSavedCity = MutableStateFlow(initial.selectedCityJson != null)
    override val hasSavedCity: StateFlow<Boolean> = _hasSavedCity.asStateFlow()

    private val _engineMode = MutableStateFlow(loadInitialEngineMode())
    override val engineMode: StateFlow<EngineMode> = _engineMode.asStateFlow()
    private val _customSource = MutableStateFlow(
        initial.customSourceJson?.let { runCatching { json.decodeFromString<CustomSourceConfig>(it) }.getOrNull() }
            ?: CustomSourceConfig()
    )
    override val customSource: StateFlow<CustomSourceConfig> = _customSource.asStateFlow()

    override fun setCustomSource(config: CustomSourceConfig) {
        val normalized = normalizeCustomSource(config)
        // ruleJson 最大 256KB，把 JSON 序列化移到后台写盘协程，避免阻塞主线程
        enqueueFieldUpdate(Field.CUSTOM_SOURCE, _customSource, normalized) {
            store.saveCustomSourceJson(json.encodeToString(normalized))
        }
    }



    private val _preferredTransitCodeProvider = MutableStateFlow(TransitCodeProvider.fromId(initial.transitCodeProvider ?: TransitCodeProvider.ASK_ALWAYS.id))
    override val preferredTransitCodeProvider: StateFlow<TransitCodeProvider> = _preferredTransitCodeProvider.asStateFlow()

    private val _showTransitCodeButton = MutableStateFlow(initial.showTransitCodeButton ?: true)
    override val showTransitCodeButton: StateFlow<Boolean> = _showTransitCodeButton.asStateFlow()

    private val _autoStopAfterBoarding = MutableStateFlow(initial.autoStopAfterBoarding ?: true)
    override val autoStopAfterBoarding: StateFlow<Boolean> = _autoStopAfterBoarding.asStateFlow()

    private val _voiceAlerts = MutableStateFlow(initial.voiceAlerts ?: false)
    override val voiceAlerts: StateFlow<Boolean> = _voiceAlerts.asStateFlow()
    private val _sortLinesByArrival = MutableStateFlow(initial.sortLinesByArrival ?: false)
    override val sortLinesByArrival: StateFlow<Boolean> = _sortLinesByArrival.asStateFlow()
    private val _favoritesCurrentCityOnly = MutableStateFlow(initial.favoritesCurrentCityOnly ?: false)
    override val favoritesCurrentCityOnly: StateFlow<Boolean> = _favoritesCurrentCityOnly.asStateFlow()
    private val _betaUpdates = MutableStateFlow(initial.betaUpdates ?: false)
    override val betaUpdates: StateFlow<Boolean> = _betaUpdates.asStateFlow()

    private val _nearbyStopsCount = MutableStateFlow((initial.nearbyStopsCount ?: 4).coerceIn(1, 16))
    override val nearbyStopsCount: StateFlow<Int> = _nearbyStopsCount.asStateFlow()

    private val _isLiveNotificationEnabled = MutableStateFlow(initial.liveNotificationEnabled ?: true)
    override val isLiveNotificationEnabled: StateFlow<Boolean> = _isLiveNotificationEnabled.asStateFlow()

    private val _showOnLockScreen = MutableStateFlow(initial.showOnLockScreen ?: true)
    override val showOnLockScreen: StateFlow<Boolean> = _showOnLockScreen.asStateFlow()

    private val _alertThresholdStops = MutableStateFlow(
        (initial.alertThresholdStops ?: AlertThreshold.DEFAULT_STOPS).coerceIn(AlertThreshold.MIN_STOPS, AlertThreshold.MAX_STOPS)
    )
    override val alertThresholdStops: StateFlow<Int> = _alertThresholdStops.asStateFlow()

    private val _uiMode = MutableStateFlow(UiMode.entries.firstOrNull { it.name == initial.uiMode } ?: UiMode.Standard)
    override val uiMode: StateFlow<UiMode> = _uiMode.asStateFlow()

    private val _railMode = MutableStateFlow(RailMode.entries.firstOrNull { it.name == initial.railMode } ?: RailMode.Horizontal)
    override val railMode: StateFlow<RailMode> = _railMode.asStateFlow()

    private val _themeColors = MutableStateFlow(
        initial.themeColorsJson?.let { runCatching { json.decodeFromString<ThemeColors>(it).normalized() }.getOrNull() } ?: ThemeColors()
    )
    override val themeColors: StateFlow<ThemeColors> = _themeColors.asStateFlow()

    private val _customColorThemes = MutableStateFlow(CustomColorThemeCodec.decodeLibrary(initial.customColorThemesJson))
    override val customColorThemes: StateFlow<CustomColorThemeLibrary> = _customColorThemes.asStateFlow()

    private val _themeMode = MutableStateFlow(ThemeMode.entries.firstOrNull { it.name == initial.themeMode } ?: ThemeMode.System)
    override val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _uxProfile = MutableStateFlow(UxProfileCodec.decode(initial.uxProfileJson))
    override val uxProfile: StateFlow<UxProfile> = _uxProfile.asStateFlow()

    private val _fontScalePromptDismissed = MutableStateFlow(initial.fontScalePromptDismissed ?: false)
    override val fontScalePromptDismissed: StateFlow<Boolean> = _fontScalePromptDismissed.asStateFlow()

    private inline fun commitIfLatest(field: Field, ticket: Long, apply: () -> Unit) {
        synchronized(stateLock) {
            if (ticket > fieldTickets[field.ordinal]) {
                fieldTickets[field.ordinal] = ticket
                apply()
            }
        }
    }

    private fun <T> enqueueFieldUpdate(
        field: Field,
        flow: MutableStateFlow<T>,
        value: T,
        persist: suspend () -> Unit,
    ): Job = writer.enqueueWithTicket(
        onQueued = { ticket ->
            commitIfLatest(field, ticket) { flow.value = value }
        },
        block = persist,
    )

    private fun normalizeCity(city: TransitCity): TransitCity =
        if (city.province.isBlank()) {
            city.copy(province = ProvinceCityCatalog.inferProvince(city.cityName))
        } else {
            city
        }

    private fun normalizeCustomSource(config: CustomSourceConfig): CustomSourceConfig =
        config.copy(baseUrl = config.normalizedBaseUrl, token = config.token.trim())

    private fun loadInitialCity(): TransitCity {
        val cityJson = initial.selectedCityJson
        if (!cityJson.isNullOrBlank()) {
            try {
                val city = json.decodeFromString<TransitCity>(cityJson)
                val prov = if (city.province.isNotBlank()) city.province else ProvinceCityCatalog.inferProvince(city.cityName)
                return city.copy(province = prov)
            } catch (_: Exception) {}
        }
        return TransitCity(cityId = "", cityName = "上海", pinyin = "ShangHai", supportSubway = true, isHot = true, mygolbsCityCode = "310100", province = "直辖市")
    }

    override fun setNearbyStopsCount(count: Int) {
        val clamped = count.coerceIn(1, 16)
        enqueueFieldUpdate(Field.NEARBY_STOPS_COUNT, _nearbyStopsCount, clamped) {
            store.saveNearbyStopsCount(clamped)
        }
    }

    override fun setLiveNotificationEnabled(enabled: Boolean) {
        enqueueFieldUpdate(Field.LIVE_NOTIFICATION_ENABLED, _isLiveNotificationEnabled, enabled) {
            store.saveLiveNotificationEnabled(enabled)
        }
    }

    override fun setShowOnLockScreen(enabled: Boolean) {
        enqueueFieldUpdate(Field.SHOW_ON_LOCK_SCREEN, _showOnLockScreen, enabled) {
            store.saveShowOnLockScreen(enabled)
        }
    }

    override fun setShowTransitCodeButton(enabled: Boolean) {
        enqueueFieldUpdate(Field.SHOW_TRANSIT_CODE_BUTTON, _showTransitCodeButton, enabled) {
            store.saveShowTransitCodeButton(enabled)
        }
    }

    override fun setAutoStopAfterBoarding(enabled: Boolean) {
        enqueueFieldUpdate(Field.AUTO_STOP_AFTER_BOARDING, _autoStopAfterBoarding, enabled) {
            store.saveAutoStopAfterBoarding(enabled)
        }
    }

    override fun setVoiceAlerts(enabled: Boolean) {
        enqueueFieldUpdate(Field.VOICE_ALERTS, _voiceAlerts, enabled) {
            store.saveVoiceAlerts(enabled)
        }
    }

    override fun setSortLinesByArrival(enabled: Boolean) {
        enqueueFieldUpdate(Field.SORT_LINES_BY_ARRIVAL, _sortLinesByArrival, enabled) {
            store.saveSortLinesByArrival(enabled)
        }
    }

    override fun setFavoritesCurrentCityOnly(enabled: Boolean) {
        enqueueFieldUpdate(Field.FAVORITES_CURRENT_CITY_ONLY, _favoritesCurrentCityOnly, enabled) {
            store.saveFavoritesCurrentCityOnly(enabled)
        }
    }

    override fun setBetaUpdates(enabled: Boolean) {
        enqueueFieldUpdate(Field.BETA_UPDATES, _betaUpdates, enabled) {
            store.saveBetaUpdates(enabled)
        }
    }

    override fun setAlertThresholdStops(stops: Int) {
        val clamped = stops.coerceIn(AlertThreshold.MIN_STOPS, AlertThreshold.MAX_STOPS)
        enqueueFieldUpdate(Field.ALERT_THRESHOLD_STOPS, _alertThresholdStops, clamped) {
            store.saveAlertThresholdStops(clamped)
        }
    }

    override fun setUiMode(mode: UiMode) {
        enqueueFieldUpdate(Field.UI_MODE, _uiMode, mode) {
            store.saveUiMode(mode.name)
        }
    }

    override fun setRailMode(mode: RailMode) {
        enqueueFieldUpdate(Field.RAIL_MODE, _railMode, mode) {
            store.saveRailMode(mode.name)
        }
    }

    override fun setThemeColors(colors: ThemeColors) {
        val normalized = colors.normalized()
        enqueueFieldUpdate(Field.THEME_COLORS, _themeColors, normalized) {
            store.saveThemeColors(json.encodeToString(normalized))
        }
    }

    override fun setCustomColorThemes(library: CustomColorThemeLibrary) {
        val normalized = library.normalized()
        enqueueFieldUpdate(Field.CUSTOM_COLOR_THEMES, _customColorThemes, normalized) {
            store.saveCustomColorThemes(CustomColorThemeCodec.encodeLibrary(normalized))
        }
    }

    override fun setThemeMode(mode: ThemeMode) {
        enqueueFieldUpdate(Field.THEME_MODE, _themeMode, mode) {
            store.saveThemeMode(mode.name)
        }
    }

    override fun setUxProfile(profile: UxProfile) {
        enqueueFieldUpdate(Field.UX_PROFILE, _uxProfile, profile) {
            store.saveUxProfile(UxProfileCodec.encode(profile))
        }
    }

    override fun dismissFontScalePrompt() {
        if (_fontScalePromptDismissed.value) return
        enqueueFieldUpdate(Field.FONT_SCALE_PROMPT_DISMISSED, _fontScalePromptDismissed, true) {
            store.saveFontScalePromptDismissed(true)
        }
    }

    private fun loadInitialEngineMode(): EngineMode {
        return EngineMode.fromName(initial.engineMode)
    }

    override fun setEngineMode(mode: EngineMode) {
        enqueueFieldUpdate(Field.ENGINE_MODE, _engineMode, mode) {
            store.saveEngineMode(mode.name)
        }
    }

    override suspend fun selectCity(city: TransitCity) {
        val effectiveCity = normalizeCity(city)
        val str = json.encodeToString(effectiveCity)
        writer.enqueueWithTicket(
            onQueued = { ticket ->
                commitIfLatest(Field.CITY, ticket) {
                    _selectedCity.value = effectiveCity
                    _hasSavedCity.value = true
                }
            },
            block = { store.saveSelectedCityJson(str) },
        ).join()
    }

    override suspend fun setPreferredTransitCodeProvider(provider: TransitCodeProvider) {
        enqueueFieldUpdate(Field.TRANSIT_CODE_PROVIDER, _preferredTransitCodeProvider, provider) {
            store.saveTransitCodeProvider(provider.id)
        }.join()
    }

    override suspend fun persistCustomSource(config: CustomSourceConfig) {
        val normalized = normalizeCustomSource(config)
        writer.runWithTicket { ticket ->
            store.saveCustomSourceJson(json.encodeToString(normalized))
            commitIfLatest(Field.CUSTOM_SOURCE, ticket) {
                _customSource.value = normalized
            }
        }
    }

    override suspend fun persistCity(city: TransitCity) {
        val effectiveCity = normalizeCity(city)
        val str = json.encodeToString(effectiveCity)
        writer.runWithTicket { ticket ->
            store.saveSelectedCityJson(str)
            commitIfLatest(Field.CITY, ticket) {
                _selectedCity.value = effectiveCity
                _hasSavedCity.value = true
            }
        }
    }

    override suspend fun restorePreferences(preferences: TrackrPreferencesBackup) {
        val clampedNearbyStops = preferences.nearbyStopsCount?.coerceIn(1, 16)
        val clampedAlertThreshold = preferences.alertThresholdStops?.coerceIn(
            AlertThreshold.MIN_STOPS,
            AlertThreshold.MAX_STOPS,
        )
        val parsedUiMode = preferences.uiMode?.let { name -> UiMode.entries.firstOrNull { it.name == name } }
        val parsedRailMode = preferences.railMode?.let { name -> RailMode.entries.firstOrNull { it.name == name } }
        val parsedThemeMode = preferences.themeMode?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
        val normalizedThemeColors = preferences.themeColors?.normalized()
        val normalizedCustomColorThemes = preferences.customColorThemes?.normalized()
        val batch = TransitPreferencesBatch(
            transitCodeProvider = preferences.preferredTransitCodeProvider?.id,
            showTransitCodeButton = preferences.showTransitCodeButton,
            autoStopAfterBoarding = preferences.autoStopAfterBoarding,
            voiceAlerts = preferences.voiceAlerts,
            sortLinesByArrival = preferences.sortLinesByArrival,
            favoritesCurrentCityOnly = preferences.favoritesCurrentCityOnly,
            nearbyStopsCount = clampedNearbyStops,
            liveNotificationEnabled = preferences.isLiveNotificationEnabled,
            showOnLockScreen = preferences.showOnLockScreen,
            alertThresholdStops = clampedAlertThreshold,
            uiMode = parsedUiMode?.name,
            railMode = parsedRailMode?.name,
            themeMode = parsedThemeMode?.name,
            themeColorsJson = normalizedThemeColors?.let { json.encodeToString(it) },
            customColorThemesJson = normalizedCustomColorThemes?.let { CustomColorThemeCodec.encodeLibrary(it) },
            uxProfileJson = preferences.uxProfile?.let { UxProfileCodec.encode(it) },
        )
        if (batch.isEmpty) return
        writer.runWithTicket { ticket ->
            store.savePreferencesBatch(batch)
            synchronized(stateLock) {
                fun <T> commitField(field: Field, flow: MutableStateFlow<T>, value: T?) {
                    if (value != null && ticket > fieldTickets[field.ordinal]) {
                        fieldTickets[field.ordinal] = ticket
                        flow.value = value
                    }
                }
                commitField(Field.TRANSIT_CODE_PROVIDER, _preferredTransitCodeProvider, preferences.preferredTransitCodeProvider)
                commitField(Field.SHOW_TRANSIT_CODE_BUTTON, _showTransitCodeButton, preferences.showTransitCodeButton)
                commitField(Field.AUTO_STOP_AFTER_BOARDING, _autoStopAfterBoarding, preferences.autoStopAfterBoarding)
                commitField(Field.VOICE_ALERTS, _voiceAlerts, preferences.voiceAlerts)
                commitField(Field.SORT_LINES_BY_ARRIVAL, _sortLinesByArrival, preferences.sortLinesByArrival)
                commitField(Field.FAVORITES_CURRENT_CITY_ONLY, _favoritesCurrentCityOnly, preferences.favoritesCurrentCityOnly)
                commitField(Field.NEARBY_STOPS_COUNT, _nearbyStopsCount, clampedNearbyStops)
                commitField(Field.LIVE_NOTIFICATION_ENABLED, _isLiveNotificationEnabled, preferences.isLiveNotificationEnabled)
                commitField(Field.SHOW_ON_LOCK_SCREEN, _showOnLockScreen, preferences.showOnLockScreen)
                commitField(Field.ALERT_THRESHOLD_STOPS, _alertThresholdStops, clampedAlertThreshold)
                commitField(Field.UI_MODE, _uiMode, parsedUiMode)
                commitField(Field.RAIL_MODE, _railMode, parsedRailMode)
                commitField(Field.THEME_MODE, _themeMode, parsedThemeMode)
                commitField(Field.THEME_COLORS, _themeColors, normalizedThemeColors)
                commitField(Field.CUSTOM_COLOR_THEMES, _customColorThemes, normalizedCustomColorThemes)
                commitField(Field.UX_PROFILE, _uxProfile, preferences.uxProfile)
            }
        }
    }


    suspend fun flushWrites() = writer.flush()

    companion object {
        suspend fun create(store: TransitLocalStore, writer: SerialWriter): DefaultSettingsRepository =
            create(store, writer, store.load())

        fun create(store: TransitLocalStore, writer: SerialWriter, initial: TransitLocalSnapshot): DefaultSettingsRepository =
            DefaultSettingsRepository(store, writer, initial)
    }
}
