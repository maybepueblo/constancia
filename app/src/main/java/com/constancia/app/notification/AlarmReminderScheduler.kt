package com.constancia.app.notification

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.model.NextTrigger
import com.constancia.app.domain.model.Reminder
import com.constancia.app.domain.repository.HabitRepository
import com.constancia.app.domain.repository.ReminderRepository
import com.constancia.app.domain.repository.ReminderScheduler
import com.constancia.app.domain.repository.TaskRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Una única alarma "siguiente ocurrencia" por recordatorio (requestCode = id del recordatorio).
 * Al dispararse, ReminderAlarmReceiver vuelve a programar la siguiente.
 *
 * Alarmas exactas: con SCHEDULE_EXACT_ALARM concedido se usa setExactAndAllowWhileIdle
 * (funciona en Doze). Si el usuario no lo concede (Android 14+ lo deniega por defecto), se cae a
 * setWindow con una ventana de 10 minutos: el aviso llega, pero puede retrasarse un poco.
 */
@Singleton
class AlarmReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reminders: ReminderRepository,
    private val habits: HabitRepository,
    private val tasks: TaskRepository,
    private val time: TimeProvider,
    private val notifier: ReminderNotifier,
) : ReminderScheduler {

    private val alarmManager: AlarmManager = context.getSystemService(AlarmManager::class.java)

    override suspend fun schedule(reminderId: Long) {
        val reminder = reminders.getById(reminderId)
        if (reminder == null) cancelAlarm(reminderId) else scheduleReminder(reminder)
    }

    override suspend fun scheduleHabit(habitId: Long) {
        reminders.getForHabit(habitId).forEach { scheduleReminder(it) }
    }

    override suspend fun scheduleTask(taskId: Long) {
        reminders.getForTask(taskId).forEach { scheduleReminder(it) }
    }

    override suspend fun cancelHabit(habitId: Long) {
        reminders.getForHabit(habitId).forEach { cancelAlarm(it.id) }
        dismissHabitNotification(habitId)
    }

    override suspend fun cancelTask(taskId: Long) {
        reminders.getForTask(taskId).forEach { cancelAlarm(it.id) }
    }

    override suspend fun cancelReminders(ids: List<Long>) {
        ids.forEach { cancelAlarm(it) }
    }

    override suspend fun rescheduleAll() {
        reminders.getAllEnabled().forEach { scheduleReminder(it) }
    }

    override fun dismissHabitNotification(habitId: Long) =
        notifier.cancel(ReminderNotifier.habitNotificationId(habitId))

    override fun dismissTaskNotification(taskId: Long) =
        notifier.cancel(ReminderNotifier.taskNotificationId(taskId))

    private suspend fun scheduleReminder(reminder: Reminder) {
        val now = time.now().atZone(time.zone())
        val next = when {
            reminder.habitId != null -> habits.getHabit(reminder.habitId)?.let { NextTrigger.forHabit(reminder, it, now) }
            reminder.taskId != null -> tasks.getTask(reminder.taskId)?.let { NextTrigger.forTask(reminder, it, now) }
            else -> null
        }
        if (next == null) {
            cancelAlarm(reminder.id)
        } else {
            setAlarm(reminder.id, next.toInstant().toEpochMilli())
        }
    }

    fun canScheduleExact(): Boolean = canScheduleExactAlarms(context)

    private fun setAlarm(reminderId: Long, triggerAtMillis: Long) {
        val pending = alarmIntent(reminderId, create = true) ?: return
        try {
            if (canScheduleExact()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pending)
            } else {
                alarmManager.setWindow(AlarmManager.RTC_WAKEUP, triggerAtMillis, INEXACT_WINDOW_MS, pending)
            }
        } catch (_: SecurityException) {
            alarmManager.setWindow(AlarmManager.RTC_WAKEUP, triggerAtMillis, INEXACT_WINDOW_MS, pending)
        }
    }

    private fun cancelAlarm(reminderId: Long) {
        alarmIntent(reminderId, create = false)?.let {
            alarmManager.cancel(it)
            it.cancel()
        }
    }

    private fun alarmIntent(reminderId: Long, create: Boolean): PendingIntent? {
        val intent = Intent(context, ReminderAlarmReceiver::class.java)
            .setAction(ReminderAlarmReceiver.ACTION_FIRE)
            .putExtra(ReminderAlarmReceiver.EXTRA_REMINDER_ID, reminderId)
        val flags = PendingIntent.FLAG_IMMUTABLE or
            if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(context, reminderId.toInt(), intent, flags)
    }

    companion object {
        private const val INEXACT_WINDOW_MS = 10 * 60 * 1000L

        fun canScheduleExactAlarms(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }
}
