package com.trackr.core.data.repository

import com.trackr.core.data.local.SerialWriter
import com.trackr.core.data.local.TransitLocalSnapshot
import com.trackr.core.data.local.TransitLocalStore
import com.trackr.core.data.local.TransitPreferencesBatch
import com.trackr.core.data.local.UxProfileCodec
import com.trackr.core.data.theme.CustomColorThemeCodec
import com.trackr.core.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString

/** Persistent settings shared across Android and iOS. Initialize off the UI thread before creating ViewModels. */
class DefaultSettingsRepository private constructor(
    private val store: TransitLocalStore,
    private val writer: SerialWriter,
    private val initial: TransitLocalSnapshot
) : SettingsRepository {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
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
        val normalized = config.copy(baseUrl = config.normalizedBaseUrl, token = config.token.trim())
        _customSource.value = normalized
        // ruleJson 最大 256KB，把 JSON 序列化移到后台写盘协程，避免阻塞主线程
        writer.enqueue { store.saveCustomSourceJson(json.encodeToString(normalized)) }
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
        _nearbyStopsCount.value = clamped
        writer.enqueue { store.saveNearbyStopsCount(clamped) }
    }

    override fun setLiveNotificationEnabled(enabled: Boolean) {
        _isLiveNotificationEnabled.value = enabled
        writer.enqueue { store.saveLiveNotificationEnabled(enabled) }
    }

    override fun setShowOnLockScreen(enabled: Boolean) {
        _showOnLockScreen.value = enabled
        writer.enqueue { store.saveShowOnLockScreen(enabled) }
    }

    override fun setShowTransitCodeButton(enabled: Boolean) {
        _showTransitCodeButton.value = enabled
        writer.enqueue { store.saveShowTransitCodeButton(enabled) }
    }

    override fun setAutoStopAfterBoarding(enabled: Boolean) {
        _autoStopAfterBoarding.value = enabled
        writer.enqueue { store.saveAutoStopAfterBoarding(enabled) }
    }

    override fun setVoiceAlerts(enabled: Boolean) {
        _voiceAlerts.value = enabled
        writer.enqueue { store.saveVoiceAlerts(enabled) }
    }

    override fun setSortLinesByArrival(enabled: Boolean) {
        _sortLinesByArrival.value = enabled
        writer.enqueue { store.saveSortLinesByArrival(enabled) }
    }

    override fun setFavoritesCurrentCityOnly(enabled: Boolean) {
        _favoritesCurrentCityOnly.value = enabled
        writer.enqueue { store.saveFavoritesCurrentCityOnly(enabled) }
    }

    override fun setBetaUpdates(enabled: Boolean) {
        _betaUpdates.value = enabled
        writer.enqueue { store.saveBetaUpdates(enabled) }
    }

    override fun setAlertThresholdStops(stops: Int) {
        val clamped = stops.coerceIn(AlertThreshold.MIN_STOPS, AlertThreshold.MAX_STOPS)
        _alertThresholdStops.value = clamped
        writer.enqueue { store.saveAlertThresholdStops(clamped) }
    }

    override fun setUiMode(mode: UiMode) {
        _uiMode.value = mode
        writer.enqueue { store.saveUiMode(mode.name) }
    }

    override fun setRailMode(mode: RailMode) {
        _railMode.value = mode
        writer.enqueue { store.saveRailMode(mode.name) }
    }

    override fun setThemeColors(colors: ThemeColors) {
        val normalized = colors.normalized()
        _themeColors.value = normalized
        writer.enqueue { store.saveThemeColors(json.encodeToString(normalized)) }
    }

    override fun setCustomColorThemes(library: CustomColorThemeLibrary) {
        val normalized = library.normalized()
        _customColorThemes.value = normalized
        writer.enqueue { store.saveCustomColorThemes(CustomColorThemeCodec.encodeLibrary(normalized)) }
    }

    override fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        writer.enqueue { store.saveThemeMode(mode.name) }
    }

    override fun setUxProfile(profile: UxProfile) {
        _uxProfile.value = profile
        writer.enqueue { store.saveUxProfile(UxProfileCodec.encode(profile)) }
    }

    override fun dismissFontScalePrompt() {
        if (_fontScalePromptDismissed.value) return
        _fontScalePromptDismissed.value = true
        writer.enqueue { store.saveFontScalePromptDismissed(true) }
    }

    private fun loadInitialEngineMode(): EngineMode {
        return EngineMode.fromName(initial.engineMode)
    }

    override fun setEngineMode(mode: EngineMode) {
        _engineMode.value = mode
        writer.enqueue { store.saveEngineMode(mode.name) }
    }

    override suspend fun selectCity(city: TransitCity) {
        val effectiveCity = if (city.province.isBlank()) {
            city.copy(province = ProvinceCityCatalog.inferProvince(city.cityName))
        } else {
            city
        }
        _selectedCity.value = effectiveCity
        _hasSavedCity.value = true
        val str = json.encodeToString(effectiveCity)
        writer.enqueue { store.saveSelectedCityJson(str) }.join()
    }

    override suspend fun setPreferredTransitCodeProvider(provider: TransitCodeProvider) {
        _preferredTransitCodeProvider.value = provider
        writer.enqueue { store.saveTransitCodeProvider(provider.id) }.join()
    }

    override suspend fun persistCustomSource(config: CustomSourceConfig) {
        val normalized = config.copy(baseUrl = config.normalizedBaseUrl, token = config.token.trim())
        writer.run {
            store.saveCustomSourceJson(json.encodeToString(normalized))
        }
        _customSource.value = normalized
    }

    override suspend fun persistCity(city: TransitCity) {
        val effectiveCity = if (city.province.isBlank()) {
            city.copy(province = ProvinceCityCatalog.inferProvince(city.cityName))
        } else {
            city
        }
        writer.run {
            store.saveSelectedCityJson(json.encodeToString(effectiveCity))
        }
        _selectedCity.value = effectiveCity
        _hasSavedCity.value = true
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
        if (!batch.isEmpty) {
            writer.run {
                store.savePreferencesBatch(batch)
            }
        }
        preferences.preferredTransitCodeProvider?.let { _preferredTransitCodeProvider.value = it }
        preferences.showTransitCodeButton?.let { _showTransitCodeButton.value = it }
        preferences.autoStopAfterBoarding?.let { _autoStopAfterBoarding.value = it }
        preferences.voiceAlerts?.let { _voiceAlerts.value = it }
        preferences.sortLinesByArrival?.let { _sortLinesByArrival.value = it }
        preferences.favoritesCurrentCityOnly?.let { _favoritesCurrentCityOnly.value = it }
        clampedNearbyStops?.let { _nearbyStopsCount.value = it }
        preferences.isLiveNotificationEnabled?.let { _isLiveNotificationEnabled.value = it }
        preferences.showOnLockScreen?.let { _showOnLockScreen.value = it }
        clampedAlertThreshold?.let { _alertThresholdStops.value = it }
        parsedUiMode?.let { _uiMode.value = it }
        parsedRailMode?.let { _railMode.value = it }
        parsedThemeMode?.let { _themeMode.value = it }
        normalizedThemeColors?.let { _themeColors.value = it }
        normalizedCustomColorThemes?.let { _customColorThemes.value = it }
        preferences.uxProfile?.let { _uxProfile.value = it }
    }


    suspend fun flushWrites() = writer.flush()

    companion object {
        suspend fun create(store: TransitLocalStore, writer: SerialWriter): DefaultSettingsRepository =
            create(store, writer, store.load())

        fun create(store: TransitLocalStore, writer: SerialWriter, initial: TransitLocalSnapshot): DefaultSettingsRepository =
            DefaultSettingsRepository(store, writer, initial)
    }
}
