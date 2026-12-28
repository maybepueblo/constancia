package com.constancia.app.notification

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.constancia.app.MainActivity
import com.constancia.app.R
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.Task
import com.constancia.app.timer.TimerReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** Construye y publica las notificaciones de recordatorio con acciones rápidas. */
@Singleton
class ReminderNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    companion object {
        const val CHANNEL_HABITS = "reminders_habits"
        const val CHANNEL_TASKS = "reminders_tasks"
        const val CHANNEL_TIMER = "timer"
        const val CHANNEL_SUMMARY = "weekly_summary"
        private const val TIMER_ID = 3_000_000
        private const val SUMMARY_ID = 3_000_001

        fun habitNotificationId(habitId: Long): Int = 1_000_000 + habitId.toInt()
        fun taskNotificationId(taskId: Long): Int = 2_000_000 + taskId.toInt()

        /** Crea los canales (idempotente). Se llama al arrancar la app. */
        fun createChannels(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannels(
                listOf(
                    NotificationChannel(
                        CHANNEL_HABITS,
                        context.getString(R.string.channel_habits),
                        NotificationManager.IMPORTANCE_HIGH,
                    ).apply { description = context.getString(R.string.channel_habits_desc) },
                    NotificationChannel(
                        CHANNEL_TASKS,
                        context.getString(R.string.channel_tasks),
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ).apply { description = context.getString(R.string.channel_tasks_desc) },
                    NotificationChannel(
                        CHANNEL_TIMER,
                        context.getString(R.string.channel_timer),
                        NotificationManager.IMPORTANCE_LOW, // siempre visible, sin sonar
                    ).apply { description = context.getString(R.string.channel_timer_desc) },
                    NotificationChannel(
                        CHANNEL_SUMMARY,
                        context.getString(R.string.channel_summary),
                        NotificationManager.IMPORTANCE_DEFAULT,
                    ).apply { description = context.getString(R.string.channel_summary_desc) },
                ),
            )
        }

        fun canPostNotifications(context: Context): Boolean {
            val granted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            return granted && NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    private val manager = NotificationManagerCompat.from(context)

    fun notifyHabit(habit: Habit, reminderId: Long, streakDays: Int) {
        val notificationId = habitNotificationId(habit.id)
        val avoid = habit.kind == HabitKind.AVOID
        val text = if (avoid) {
            context.resources.getQuantityString(R.plurals.notif_avoid_text, streakDays, streakDays)
        } else if (streakDays > 0) {
            context.resources.getQuantityString(R.plurals.notif_habit_streak, streakDays, streakDays)
        } else {
            context.getString(R.string.notif_habit_text)
        }
        val builder = NotificationCompat.Builder(context, CHANNEL_HABITS)
            .setSmallIcon(R.drawable.ic_stat_constancia)
            .setColor(habit.colorArgb)
            .setContentTitle(habit.name)
            .setContentText(text)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(notificationId))
        // En un hábito a evitar no hay nada que completar.
        if (!avoid) {
            builder.addAction(
                R.drawable.ic_stat_constancia,
                context.getString(R.string.notif_action_complete),
                actionIntent(NotificationActionReceiver.ACTION_COMPLETE_HABIT, notificationId, 1) {
                    putExtra(NotificationActionReceiver.EXTRA_HABIT_ID, habit.id)
                },
            )
        }
        builder.addAction(
            R.drawable.ic_stat_constancia,
            context.getString(R.string.notif_action_snooze),
            actionIntent(NotificationActionReceiver.ACTION_SNOOZE, notificationId, 2) {
                putExtra(NotificationActionReceiver.EXTRA_REMINDER_ID, reminderId)
            },
        )
        post(notificationId, builder.build())
    }

    /** Cuenta atrás fija mientras corre el temporizador; en pausa, el tiempo que queda. */
    fun notifyTimer(habit: Habit, endsAtMillis: Long?, minutesLeft: Int) {
        val builder = NotificationCompat.Builder(context, CHANNEL_TIMER)
            .setSmallIcon(R.drawable.ic_stat_constancia)
            .setColor(habit.colorArgb)
            .setContentTitle(habit.name)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setContentIntent(openAppIntent(TIMER_ID))
        if (endsAtMillis != null) {
            builder.setContentText(context.getString(R.string.timer_running))
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(endsAtMillis)
                .setShowWhen(true)
                .addAction(R.drawable.ic_stat_constancia, context.getString(R.string.timer_pause), timerIntent(TimerReceiver.ACTION_PAUSE, 1))
        } else {
            builder.setContentText(
                context.resources.getQuantityString(R.plurals.timer_paused_left, minutesLeft, minutesLeft),
            )
                .addAction(R.drawable.ic_stat_constancia, context.getString(R.string.timer_resume), timerIntent(TimerReceiver.ACTION_RESUME, 2))
        }
        builder.addAction(R.drawable.ic_stat_constancia, context.getString(R.string.timer_stop), timerIntent(TimerReceiver.ACTION_STOP, 3))
        post(TIMER_ID, builder.build())
    }

    fun notifyTimerDone(habit: Habit) {
        cancelTimer()
        post(
            habitNotificationId(habit.id),
            NotificationCompat.Builder(context, CHANNEL_HABITS)
                .setSmallIcon(R.drawable.ic_stat_constancia)
                .setColor(habit.colorArgb)
                .setContentTitle(habit.name)
                .setContentText(context.getString(R.string.timer_done))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(openAppIntent(habitNotificationId(habit.id)))
                .build(),
        )
    }

    fun cancelTimer() = manager.cancel(TIMER_ID)

    fun notifyWeeklySummary(title: String, text: String) {
        post(
            SUMMARY_ID,
            NotificationCompat.Builder(context, CHANNEL_SUMMARY)
                .setSmallIcon(R.drawable.ic_stat_constancia)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(openAppIntent(SUMMARY_ID, MainActivity.DESTINATION_SUMMARY))
                .build(),
        )
    }

    private fun timerIntent(action: String, slot: Int): PendingIntent = PendingIntent.getBroadcast(
        context,
        slot,
        Intent(context, TimerReceiver::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun notifyTask(task: Task, reminderId: Long) {
        val notificationId = taskNotificationId(task.id)
        val notification = NotificationCompat.Builder(context, CHANNEL_TASKS)
            .setSmallIcon(R.drawable.ic_stat_constancia)
            .setContentTitle(task.title)
            .setContentText(context.getString(R.string.notif_task_text))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(notificationId))
            .addAction(
                R.drawable.ic_stat_constancia,
                context.getString(R.string.notif_action_complete),
                actionIntent(NotificationActionReceiver.ACTION_COMPLETE_TASK, notificationId, 1) {
                    putExtra(NotificationActionReceiver.EXTRA_TASK_ID, task.id)
                },
            )
            .addAction(
                R.drawable.ic_stat_constancia,
                context.getString(R.string.notif_action_snooze),
                actionIntent(NotificationActionReceiver.ACTION_SNOOZE, notificationId, 2) {
                    putExtra(NotificationActionReceiver.EXTRA_REMINDER_ID, reminderId)
                },
            )
            .build()
        post(notificationId, notification)
    }

    fun cancel(notificationId: Int) = manager.cancel(notificationId)

    private fun post(id: Int, notification: android.app.Notification) {
        if (!canPostNotifications(context)) return
        try {
            manager.notify(id, notification)
        } catch (_: SecurityException) {
            // Permiso revocado entre la comprobación y la publicación.
        }
    }

    private fun openAppIntent(requestCode: Int, destination: String? = null): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply { if (destination != null) putExtra(MainActivity.EXTRA_DESTINATION, destination) }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    /** requestCode único por notificación y acción para que los PendingIntent no se pisen. */
    private fun actionIntent(action: String, notificationId: Int, slot: Int, extras: Intent.() -> Unit): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java)
            .setAction(action)
            .putExtra(NotificationActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
            .apply(extras)
        return PendingIntent.getBroadcast(
            context,
            notificationId * 4 + slot,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
