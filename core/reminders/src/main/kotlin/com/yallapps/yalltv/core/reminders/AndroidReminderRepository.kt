package com.yallapps.yalltv.core.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.yallapps.yalltv.core.common.ApplicationScope
import com.yallapps.yalltv.core.common.Clock
import com.yallapps.yalltv.domain.model.Reminder
import com.yallapps.yalltv.domain.repository.ReminderRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reminders: stored on the device, an AlarmManager alarm per reminder posts a notification when the
 * programme starts (phones; Android TV mostly hides notifications), and while the app runs a ticker
 * emits [due] so the app can offer to watch the channel.
 */
@Singleton
class AndroidReminderRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val clock: Clock,
    @ApplicationScope private val scope: CoroutineScope,
) : ReminderRepository {

    private val store = ReminderStore(context)
    private val state = MutableStateFlow(store.all())
    override val reminders: Flow<List<Reminder>> = state.asStateFlow()

    private val dueEvents = MutableSharedFlow<Reminder>(extraBufferCapacity = 8)
    override val due: Flow<Reminder> = dueEvents.asSharedFlow()

    init {
        scope.launch {
            while (true) {
                fireDue()
                delay(TICK_MILLIS)
            }
        }
    }

    override suspend fun toggle(reminder: Reminder): Boolean {
        val exists = store.all().any { it.key == reminder.key }
        if (exists) {
            store.remove(reminder.key)
            Alarms.cancel(context, reminder)
        } else {
            store.add(reminder)
            Alarms.schedule(context, reminder)
        }
        state.value = store.all()
        return !exists
    }

    /** Emits and removes reminders whose programme has started (late by at most [GRACE_MILLIS]). */
    private fun fireDue() {
        val now = clock.nowEpochMillis()
        store.all().filter { it.startMillis <= now + EARLY_MILLIS }.forEach { reminder ->
            if (reminder.startMillis >= now - GRACE_MILLIS) dueEvents.tryEmit(reminder)
            store.remove(reminder.key)
            Alarms.cancel(context, reminder)
        }
        state.value = store.all()
    }

    internal companion object {
        const val TICK_MILLIS = 15_000L
        const val EARLY_MILLIS = 30_000L
        const val GRACE_MILLIS = 10L * 60 * 1000
    }
}

internal object Alarms {
    private const val EXTRA_KEY = "reminder"

    fun schedule(context: Context, reminder: Reminder) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        // Inexact window (no exact-alarm permission needed): fires within a minute before the start.
        val trigger = (reminder.startMillis - 60_000L).coerceAtLeast(System.currentTimeMillis() + 1_000L)
        alarms.setWindow(AlarmManager.RTC_WAKEUP, trigger, 60_000L, pending(context, reminder))
    }

    fun cancel(context: Context, reminder: Reminder) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context, reminder))
    }

    fun rescheduleAll(context: Context) {
        val store = ReminderStore(context)
        store.pruneBefore(System.currentTimeMillis() - AndroidReminderRepository.GRACE_MILLIS)
        store.all().forEach { schedule(context, it) }
    }

    private fun pending(context: Context, reminder: Reminder): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java)
            .setAction("com.yallapps.yalltv.REMINDER")
            .setData(Uri.parse("yalltv-reminder://${reminder.channelId}/${reminder.startMillis}"))
            .putExtra(EXTRA_KEY, ReminderStore.encode(reminder))
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun reminderFrom(intent: Intent): Reminder? = intent.getStringExtra(EXTRA_KEY)?.let(ReminderStore::decode)
}

/** Posts the "starts now" notification. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val reminder = Alarms.reminderFrom(intent) ?: return
        ReminderStore(context).remove(reminder.key)
        Notifications.show(context, reminder)
    }
}

/** Alarms do not survive a restart of the device: set them again. */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) Alarms.rescheduleAll(context)
    }
}

internal object Notifications {
    private const val CHANNEL_ID = "reminders"

    fun show(context: Context, reminder: Reminder) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, context.getString(R.string.reminders_channel), NotificationManager.IMPORTANCE_HIGH),
            )
        }
        // Opens YallTV on the channel (yalltv://play/live/<id>, handled by the main activity).
        val open = Intent(Intent.ACTION_VIEW, Uri.parse("yalltv://play/live/${reminder.channelId}")).setPackage(context.packageName)
        val content = PendingIntent.getActivity(context, reminder.key.hashCode(), open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle(reminder.programmeTitle)
            .setContentText(context.getString(R.string.reminders_starting, reminder.channelName))
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(content)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(reminder.key.hashCode(), notification) }
    }
}
