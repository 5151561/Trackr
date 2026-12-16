package com.trackr

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import com.trackr.core.model.IconPackStyle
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
}
