package com.trackr

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.trackr.core.model.IconPackStyle
import com.trackr.core.model.UxProfile
import com.trackr.core.testing.FakeFavoritesRepository
import com.trackr.core.testing.FakeSettingsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32, 34])
class LauncherIconSyncTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val pm = context.packageManager
    private val sync = LauncherIconSync(context)

    private fun activeLauncherName(): String {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(context.packageName)
        return pm.queryIntentActivities(intent, PackageManager.GET_META_DATA).single().activityInfo.name
    }

    @Test
    fun switchesBothWaysWhileKeepingOneLauncherAndShortcuts() {
        fun verify(name: String, icon: Int) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                .setPackage(context.packageName)
            val entry = pm.queryIntentActivities(intent, PackageManager.GET_META_DATA).single().activityInfo
            assertEquals(name, entry.name)
            assertEquals(icon, entry.icon)
            assertEquals(MainActivity::class.java.name, entry.targetActivity)
            assertEquals(R.xml.shortcuts, entry.metaData.getInt("android.app.shortcuts"))
            assertTrue(pm.getActivityInfo(ComponentName(context, MainActivity::class.java), 0).enabled)
        }
        assertFalse(sync.applyIcon(IconPackStyle.LineVector))
        verify("com.trackr.Launcher", R.mipmap.ic_launcher)
        assertTrue(sync.applyIcon(IconPackStyle.PixelDotMatrix))
        verify("com.trackr.MatrixLauncher", R.mipmap.ic_launcher_matrix)
        assertFalse(sync.applyIcon(IconPackStyle.PixelDotMatrix))
        assertTrue(sync.applyIcon(IconPackStyle.LineVector))
        verify("com.trackr.Launcher", R.mipmap.ic_launcher)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun observe_defersAliasSwitchUntilAppEntersBackground() = runTest {
        val settings = FakeSettingsRepository()
        val favorites = FakeFavoritesRepository()
        val inForeground = MutableStateFlow(true)
        val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            sync.observe(settings, favorites, inForeground)
        }

        // 前台切换主题：不得立即禁用当前活跃的 launcher alias
        settings.setUxProfile(UxProfile.NothingOs)
        assertEquals("com.trackr.Launcher", activeLauncherName())

        // 退到后台：应用最新的图标包
        inForeground.value = false
        assertEquals("com.trackr.MatrixLauncher", activeLauncherName())

        // 回到前台切回 Material：同样延后到下次退后台
        inForeground.value = true
        settings.setUxProfile(UxProfile.MaterialDefault)
        assertEquals("com.trackr.MatrixLauncher", activeLauncherName())

        inForeground.value = false
        assertEquals("com.trackr.Launcher", activeLauncherName())

        job.cancel()
    }

    @Test
    fun appForegroundState_ignoresConfigurationChangeStop() {
        val state = AppForegroundState()
        val rotatingActivity = object : Activity() {
            override fun isChangingConfigurations(): Boolean = true
        }
        val normalActivity = object : Activity() {
            override fun isChangingConfigurations(): Boolean = false
        }

        state.onActivityStarted(rotatingActivity)
        assertTrue(state.inForeground.value)

        // 配置变更触发的 onStop 不应视为退后台
        state.onActivityStopped(rotatingActivity)
        assertTrue(state.inForeground.value)

        // 重建后的新 Activity onStart，随后正常退后台
        state.onActivityStarted(normalActivity)
        assertTrue(state.inForeground.value)
        state.onActivityStopped(normalActivity)
        assertFalse(state.inForeground.value)
    }
}
