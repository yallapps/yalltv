package com.yallapps.yalltv.core.reminders

import android.content.Context
import androidx.core.content.edit
import com.yallapps.yalltv.domain.model.Reminder

/** Reminders in private SharedPreferences, one entry per reminder (fields joined with a unit separator). */
internal class ReminderStore(context: Context) {
    private val prefs = context.getSharedPreferences("yalltv_reminders", Context.MODE_PRIVATE)

    fun all(): List<Reminder> = prefs.getStringSet(KEY, emptySet()).orEmpty().mapNotNull(::decode).sortedBy { it.startMillis }

    fun add(reminder: Reminder) = update { it.filterNot { r -> r.key == reminder.key } + reminder }

    fun remove(key: String) = update { it.filterNot { r -> r.key == key } }

    /** Drops reminders whose programme started more than [graceMillis] ago. */
    fun pruneBefore(time: Long) = update { list -> list.filter { it.startMillis >= time } }

    private fun update(transform: (List<Reminder>) -> List<Reminder>) {
        val next = transform(all())
        prefs.edit { putStringSet(KEY, next.map(::encode).toSet()) }
    }

    companion object {
        private const val KEY = "reminders"
        private const val SEP = '\u001F'

        internal fun encode(r: Reminder) = listOf(r.channelId, r.startMillis, r.channelName.replace(SEP, ' '), r.programmeTitle.replace(SEP, ' '))
            .joinToString(SEP.toString())

        internal fun decode(text: String): Reminder? {
            val parts = text.split(SEP)
            if (parts.size != 4) return null
            val channelId = parts[0].toLongOrNull() ?: return null
            val start = parts[1].toLongOrNull() ?: return null
            return Reminder(channelId = channelId, channelName = parts[2], programmeTitle = parts[3], startMillis = start)
        }
    }
}
