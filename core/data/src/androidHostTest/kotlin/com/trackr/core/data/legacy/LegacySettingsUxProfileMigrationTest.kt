package com.trackr.core.data.legacy

import androidx.datastore.preferences.core.mutablePreferencesOf
import com.trackr.core.datastore.SettingsKeys
import org.junit.Assert.assertEquals
import org.junit.Test

class LegacySettingsUxProfileMigrationTest {

    @Test
    fun copySettings_migratesUxProfileJsonFromLegacyPrefs() {
        val rawProfile = """{"base_style":"nothing","tab_bar":"floating_capsule"}"""
        val legacy = mapOf<String, Any>(LegacyPrefs.KEY_UX_PROFILE to rawProfile)
        val target = mutablePreferencesOf()

        LegacySettingsMigration.copySettings(legacy, target)

        assertEquals(rawProfile, target[SettingsKeys.UX_PROFILE])
    }

    @Test
    fun copySettings_preservesExistingDataStoreUxProfileWhenLegacyMissing() {
        val existing = """{"base_style":"nothing"}"""
        val target = mutablePreferencesOf(SettingsKeys.UX_PROFILE to existing)

        LegacySettingsMigration.copySettings(emptyMap<String, Any>(), target)

        assertEquals(existing, target[SettingsKeys.UX_PROFILE])
    }
}
