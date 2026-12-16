package com.trackr

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import com.trackr.core.designsystem.theme.ThemeResolver
import com.trackr.core.model.IconPackStyle
import com.trackr.data.repository.ITransitRepository
import com.trackr.widget.BusStopWidgetProvider
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** 只切换桌面别名。通知、小组件、导入文件和快捷方式始终可直接打开 MainActivity。 */
internal class LauncherIconSync(private val context: Context) {
    private val pm = context.packageManager
    private val standard = ComponentName(context, "com.trackr.Launcher")
    private val matrix = ComponentName(context, "com.trackr.MatrixLauncher")

    suspend fun observe(repository: ITransitRepository) {
        combine(repository.uiMode, repository.uxProfile) { mode, profile ->
            ThemeResolver.resolve(mode, profile).iconPack
        }.distinctUntilChanged().collect { pack ->
            try {
                if (applyIcon(pack)) {
                    // 动态快捷方式默认归属于发布时的桌面入口。
                    BusStopWidgetProvider.updateDynamicShortcuts(context, repository.favorites.value)
                }
            } catch (e: RuntimeException) {
                Log.w("LauncherIconSync", "桌面图标切换失败", e)
            }
        }
    }

    fun applyIcon(pack: IconPackStyle): Boolean {
        val (target, previous) = when (pack) {
            IconPackStyle.LineVector -> standard to matrix
            IconPackStyle.PixelDotMatrix -> matrix to standard
        }
        val changes = buildList {
            if (!isEnabled(target)) add(target to PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
            if (isEnabled(previous)) add(previous to PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
        }
        if (changes.isEmpty()) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.setComponentEnabledSettings(changes.map { (component, state) ->
                PackageManager.ComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            })
        } else {
            // 老系统逐个切换，先启用新入口，避免中途失败导致桌面无入口。
            changes.forEach { (component, state) ->
                pm.setComponentEnabledSetting(component, state, PackageManager.DONT_KILL_APP)
            }
        }
        return true
    }

    private fun isEnabled(component: ComponentName): Boolean =
        when (pm.getComponentEnabledSetting(component)) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> component == standard
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            else -> false
        }
}
