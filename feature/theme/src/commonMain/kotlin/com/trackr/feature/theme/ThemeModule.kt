package com.trackr.feature.theme

import com.trackr.core.navigation.ScreenKey
import com.trackr.ui.screens.me.CustomColorThemesViewModel
import com.trackr.ui.screens.me.ThemeJsonIoViewModel
import com.trackr.ui.screens.me.ThemeSettingsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** 主题工作台与自定义配色编辑器的 Koin 模块。 */
val themeModule = module {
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
}
