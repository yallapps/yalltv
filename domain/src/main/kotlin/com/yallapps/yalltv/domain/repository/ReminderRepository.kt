package com.yallapps.yalltv.domain.repository

import com.yallapps.yalltv.domain.model.Reminder
import kotlinx.coroutines.flow.Flow

/** Reminders for upcoming programmes, kept on the device. */
interface ReminderRepository {
    /** Pending reminders, soonest first. */
    val reminders: Flow<List<Reminder>>

    /** Reminders whose programme is starting, emitted while the app is running (shown as a prompt). */
    val due: Flow<Reminder>

    /** Adds the reminder, or removes it if already set; returns true when it is now set. */
    suspend fun toggle(reminder: Reminder): Boolean
}
