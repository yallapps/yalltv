package com.yallapps.yalltv.core.reminders.di

import com.yallapps.yalltv.core.reminders.AndroidReminderRepository
import com.yallapps.yalltv.domain.repository.ReminderRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
abstract class RemindersModule {

    @Binds
    abstract fun bindReminderRepository(impl: AndroidReminderRepository): ReminderRepository
}
