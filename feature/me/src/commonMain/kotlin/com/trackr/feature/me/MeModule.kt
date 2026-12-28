package com.trackr.feature.me

import com.trackr.core.data.backup.TrackrBackupService
import com.trackr.core.domain.platform.AppVersionInfo
import com.trackr.ui.screens.me.AboutViewModel
import com.trackr.ui.screens.me.AmapKeyViewModel
import com.trackr.ui.screens.me.BackupViewModel
import com.trackr.ui.screens.me.MeViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/**
 * 「我的」页签的 ViewModel（高德 Key、备份与恢复、关于）。
 *
 * 平台不一定有的能力用 `getOrNull()`：实时活动通知 `LiveUpdateAccess`、应用内更新 `UpdateChecker`（都只有 Android）、
 * 版本号 `AppVersionInfo`、判上车判定记录 `BoardingTraceLog`。iOS 没绑定时对应那一行不显示。
 */
val meModule = module {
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
    viewModel { AmapKeyViewModel(amapKeys = get(), signingInfo = get(), defaults = get(), notices = get()) }
    factory {
        TrackrBackupService(
            settings = get(),
            favorites = get(),
            reminders = getOrNull(),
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
