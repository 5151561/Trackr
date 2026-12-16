package com.trackr.service

import android.app.Notification
import android.content.Context
import android.graphics.Color
import androidx.core.graphics.ColorUtils
import androidx.test.core.app.ApplicationProvider
import com.trackr.R
import com.trackr.core.model.CustomColorThemeLibrary
import com.trackr.core.model.SavedColorTheme
import com.trackr.core.model.TrackingSessionState
import com.trackr.core.model.UiMode
import com.trackr.core.model.UxProfile
import com.trackr.core.model.VisualStyle
import com.trackr.core.testing.FakeSettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class NotificationThemeTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val settings = FakeSettingsRepository()
    private val notifier = LiveProgressNotifier({ true }, { null }, { false }, settings = settings)
    private val state = TrackingSessionState(
        isActive = true, lineName = "49路", targetStopName = "体育馆",
        startTrackingOrder = 1, targetOrder = 6, currentBusOrder = 3, stopsRemaining = 3,
    )

    @Test
    fun mixedPalettesKeepIconsActionsAndPrivateLockScreen() {
        val original = notifier.buildNotification(context, state)
        fun check(profile: UxProfile, icon: Int, accent: Int) {
            settings.setUxProfile(profile)
            val notification = notifier.buildNotification(context, state)
            assertEquals(icon, notification.smallIcon.resId)
            assertEquals(accent, notification.color)
            assertEquals(icon, notification.publicVersion.smallIcon.resId)
            assertEquals(accent, notification.publicVersion.color)
            assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
            assertEquals(original.publicVersion.extras.getString(Notification.EXTRA_TITLE),
                notification.publicVersion.extras.getString(Notification.EXTRA_TITLE))
            assertEquals(original.actions.map { it.title }, notification.actions.map { it.title })
            val stop = notification.actions.single { it.title.toString() == "结束追踪" }
            assertEquals(TrackingActionReceiver.ACTION_STOP_TRACKING, shadowOf(stop.actionIntent).savedIntent.action)
            assertEquals(original.extras.getInt(Notification.EXTRA_PROGRESS),
                notification.extras.getInt(Notification.EXTRA_PROGRESS))
        }
        check(UxProfile.MaterialDefault.copy(paletteOverride = VisualStyle.Nothing),
            R.drawable.ic_stat_trackr, 0xFF111111.toInt())
        val mono = notifier.themes.current(context)
        assertEquals(0xFFD71921.toInt(), mono.progress)
        assertSame(mono, notifier.themes.current(context))
        check(UxProfile.NothingOs.copy(paletteOverride = VisualStyle.Material),
            R.drawable.ic_stat_trackr_matrix, original.color)
        check(UxProfile.NothingOs, R.drawable.ic_stat_trackr_matrix, mono.accent)
        settings.setUiMode(UiMode.Elder)
        check(UxProfile.NothingOs, R.drawable.ic_stat_trackr, 0xFF0B47B8.toInt())
    }

    @Test
    fun customLightAccentIsDarkenedForLockScreen() {
        val custom = SavedColorTheme("test", "浅色", light = mapOf("primary" to 0xffffff, "secondary" to 0x654321))
        settings.setCustomColorThemes(CustomColorThemeLibrary(custom.id, listOf(custom)))
        val theme = notifier.themes.current(context)
        assertTrue(ColorUtils.calculateContrast(Color.WHITE, theme.accent) >= 4.5)
        assertEquals(0xff654321.toInt(), theme.progress)
    }
}
