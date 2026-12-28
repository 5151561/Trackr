package com.trackr.feature.me

import com.trackr.ui.screens.me.CustomColorThemesViewModel
import com.trackr.ui.screens.me.ThemeJsonIoViewModel
import com.trackr.ui.screens.me.ThemeSettingsViewModel
import com.trackr.core.data.backup.TrackrBackupService
import com.trackr.core.data.repository.PendingRuleImportHolder
import com.trackr.core.domain.platform.AppVersionInfo
import com.trackr.core.navigation.ScreenKey
import com.trackr.ui.screens.me.AboutViewModel
import com.trackr.ui.screens.me.AmapKeyViewModel
import com.trackr.ui.screens.me.BackupViewModel
import com.trackr.ui.screens.me.DataSourceSwitcher
import com.trackr.ui.screens.me.DataSourceViewModel
import com.trackr.ui.screens.me.RuleImportViewModel
import com.trackr.ui.screens.me.MeNotices
import com.trackr.ui.screens.me.MeViewModel
import com.trackr.ui.screens.me.ReminderEditViewModel
import com.trackr.ui.screens.me.RemindersViewModel
import org.koin.dsl.onClose
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * 「我的」与「定时」页签的 ViewModel。
 *
 * 平台不一定有的能力用 `getOrNull()`：实时活动通知 `LiveUpdateAccess`、应用内更新 `UpdateChecker`（都只有 Android）、
 * 版本号 `AppVersionInfo`、判上车判定记录 `BoardingTraceLog`。iOS 没绑定时对应那一行不显示。
 */
val meModule = module {
    // 编辑页保存 / 删除后的提示交给「定时」或「我的」页显示
    single { MeNotices() }
    viewModel {
        RemindersViewModel(
            reminderRepository = get(),
            favoritesRepository = get(),
            settings = get(),
            alarms = get(),
            notices = get()
        )
    }
    viewModel {
        MeViewModel(
            settings = get(),
            amapKeys = get(),
            notices = get(),
            liveUpdateAccess = getOrNull(),
            versionName = getOrNull<AppVersionInfo>()?.name,
            notificationHealthAccess = getOrNull(),
            boardingTrace = getOrNull(),
            locationSource = getOrNull()
        )
    }
    // 换数据源后对城市要等网络，不跟页面走（页面关了也要做完）
    single {
        DataSourceSwitcher(
            settings = get(),
            notices = get(),
            realtime = getOrNull(),
            userLocationStore = getOrNull()
        )
    } onClose { it?.close() }
    single { PendingRuleImportHolder() }
    viewModel { DataSourceViewModel(switcher = get(), notices = get()) }
    viewModel {
        RuleImportViewModel(
            switcher = get(),
            notices = get(),
            pendingImport = get(),
            ruleUrlFetcher = getOrNull()
        )
    }
    viewModel { (key: ScreenKey.ReminderEdit) ->
        ReminderEditViewModel(
            reminderId = key.reminderId,
            reminderRepository = get(),
            alarms = get(),
            notices = get()
        )
    }
    viewModel { ThemeSettingsViewModel(settings = get()) }
    viewModel { CustomColorThemesViewModel(settings = get(), notices = get()) }
    viewModel { (key: ScreenKey.ThemeJsonIo) ->
        ThemeJsonIoViewModel(
            initialTab = key.initialTab,
            initialThemeId = key.themeId,
            settings = get(),
            notices = get(),
            ruleUrlFetcher = getOrNull(),
        )
    }
    viewModel { AmapKeyViewModel(amapKeys = get(), signingInfo = get(), defaults = get(), notices = get()) }
    factory {
        TrackrBackupService(
            settings = get(),
            favorites = get(),
            reminders = getOrNull(),
            alarms = getOrNull(),
            appVersion = getOrNull<AppVersionInfo>()?.name,
        )
    }
    viewModel {
        BackupViewModel(
            settings = get(),
            favorites = get(),
            backupService = get(),
            reminders = getOrNull(),
        )
    }
    viewModel {
        val version = getOrNull<AppVersionInfo>() ?: AppVersionInfo(1, "0.0.1")
        AboutViewModel(
            updateChecker = getOrNull(),
            settings = get(),
            updateInstaller = getOrNull(),
            versionProvider = { version.code to version.name }
        )
    }
}
