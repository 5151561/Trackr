package com.trackr

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import com.trackr.core.data.repository.FavoritesRepository
import com.trackr.core.data.repository.SettingsRepository
import com.trackr.core.designsystem.theme.ThemeResolver
import com.trackr.core.model.IconPackStyle
import com.trackr.widget.BusStopWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/** 追踪应用是否在前台；配置变更（如转屏、深浅色切换）期间保持前台状态，避免误触发后台动作。 */
internal class AppForegroundState : Application.ActivityLifecycleCallbacks {
    private var startedCount = 0
    private val _inForeground = MutableStateFlow(true)
    val inForeground: StateFlow<Boolean> = _inForeground.asStateFlow()

    override fun onActivityStarted(activity: Activity) {
        startedCount++
        _inForeground.value = true
    }

    override fun onActivityStopped(activity: Activity) {
        startedCount = (startedCount - 1).coerceAtLeast(0)
        if (startedCount == 0 && !activity.isChangingConfigurations) {
            _inForeground.value = false
        }
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}

/**
 * 只切换桌面别名。通知、小组件、导入文件和快捷方式始终可直接打开 MainActivity。
 *
 * 不能在前台直接禁用当前活跃的 `activity-alias`：即使带 `DONT_KILL_APP`，
 * Android 仍会以 `disabled-package` 立即结束正通过该别名运行的 Activity（表现类似闪退）。
 * 因此只记录目标图标包，等应用退到后台时再切换。
 */
internal class LauncherIconSync(private val context: Context) {
    private val pm = context.packageManager
    private val standard = ComponentName(context, "com.trackr.Launcher")
    private val matrix = ComponentName(context, "com.trackr.MatrixLauncher")

    suspend fun observe(
        settings: SettingsRepository,
        favorites: FavoritesRepository,
        inForeground: StateFlow<Boolean>,
    ) {
        val desiredPack = combine(settings.uiMode, settings.uxProfile) { mode, profile ->
            ThemeResolver.resolve(mode, profile).iconPack
        }.distinctUntilChanged()

        combine(desiredPack, inForeground) { pack, foreground ->
            pack to foreground
        }.collect { (pack, foreground) ->
            if (foreground) return@collect
            try {
                if (applyIcon(pack)) {
                    // 动态快捷方式默认归属于发布时的桌面入口。
                    BusStopWidgetProvider.updateDynamicShortcuts(context, favorites.favorites.value)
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
