package com.trackr.feature.reminders

import com.trackr.core.navigation.ScreenKey
import com.trackr.ui.screens.me.ReminderEditViewModel
import com.trackr.ui.screens.me.RemindersViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** 「定时」页签的 ViewModel。 */
val remindersModule = module {
    viewModel {
        RemindersViewModel(
            reminderRepository = get(),
            favoritesRepository = get(),
            settings = get(),
            alarms = get(),
            notices = get()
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
}
