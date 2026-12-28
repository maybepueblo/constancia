package com.constancia.app.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.repository.HabitRepository
import com.constancia.app.domain.repository.ReminderRepository
import com.constancia.app.domain.repository.ReminderScheduler
import com.constancia.app.domain.repository.TaskRepository
import com.constancia.app.domain.repository.UserPreferencesRepository
import com.constancia.app.domain.stats.HabitStatsCalculator
import com.constancia.app.domain.usecase.habit.CompleteHabitTodayUseCase
import com.constancia.app.domain.usecase.habit.LogAmountUseCase
import com.constancia.app.domain.usecase.habit.ToggleHabitUseCase
import com.constancia.app.domain.usecase.reminder.SnoozeReminderUseCase
import com.constancia.app.domain.usecase.stats.EvaluateMilestonesUseCase
import com.constancia.app.domain.usecase.task.RollOverOverdueTasksUseCase
import com.constancia.app.domain.usecase.task.ToggleTaskUseCase
import com.constancia.app.timer.HabitTimer
import com.constancia.app.widget.refreshWidgets
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Acceso a dependencias desde receivers y workers (sin @AndroidEntryPoint). */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface NotificationEntryPoint {
    fun timeProvider(): TimeProvider
    fun reminderRepository(): ReminderRepository
    fun habitRepository(): HabitRepository
    fun taskRepository(): TaskRepository
    fun userPreferencesRepository(): UserPreferencesRepository
    fun scheduler(): ReminderScheduler
    fun notifier(): ReminderNotifier
    fun completeHabitToday(): CompleteHabitTodayUseCase
    fun toggleTask(): ToggleTaskUseCase
    fun snoozeReminder(): SnoozeReminderUseCase
    fun rollOverOverdueTasks(): RollOverOverdueTasksUseCase
    fun evaluateMilestones(): EvaluateMilestonesUseCase
    fun toggleHabit(): ToggleHabitUseCase
    fun logAmount(): LogAmountUseCase
    fun habitTimer(): HabitTimer
}

internal fun Context.notificationEntryPoint(): NotificationEntryPoint =
    EntryPointAccessors.fromApplication(applicationContext, NotificationEntryPoint::class.java)

private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** Ejecuta trabajo suspendido en un receiver manteniéndolo vivo con goAsync(). */
internal fun BroadcastReceiver.runAsync(block: suspend () -> Unit) {
    val pending = goAsync()
    receiverScope.launch {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Un fallo puntual en segundo plano no debe cerrar la app.
            Log.e("Constancia", "Error en segundo plano", e)
        } finally {
            pending.finish()
        }
    }
}

/** Se dispara a la hora del recordatorio: decide si notificar y programa la siguiente ocurrencia. */
class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        if (reminderId < 0) return
        val deps = context.notificationEntryPoint()

        runAsync {
            val reminder = deps.reminderRepository().getById(reminderId) ?: return@runAsync
            val now = deps.timeProvider().now()
            val today = deps.timeProvider().today()

            // Un aplazamiento ya vencido se consume.
            if (reminder.snoozedUntil != null && !reminder.snoozedUntil.isAfter(now.plusSeconds(60))) {
                deps.reminderRepository().setSnoozedUntil(reminderId, null)
            }

            reminder.habitId?.let { habitId ->
                val history = deps.habitRepository().getHistory(habitId) ?: return@let
                val habit = history.habit
                if (habit.archived) return@let
                val byDate = history.statuses(today)
                val status = history.logs.firstOrNull { it.date == today }?.status
                val streak = HabitStatsCalculator.streak(habit, byDate, today, history.schedule).currentDays
                val weeklyMet = HabitStatsCalculator.weekGoal(habit, byDate, today, today, history.schedule)?.isMet ?: false
                val settled = status == LogStatus.DONE || status == LogStatus.SKIPPED || status == LogStatus.RELAPSED
                if (!settled && !weeklyMet) deps.notifier().notifyHabit(habit, reminderId, streak)
            }

            reminder.taskId?.let { taskId ->
                val task = deps.taskRepository().getTask(taskId) ?: return@let
                if (!task.completed) deps.notifier().notifyTask(task, reminderId)
            }

            deps.scheduler().schedule(reminderId)
        }
    }

    companion object {
        const val ACTION_FIRE = "com.constancia.app.action.REMINDER_FIRE"
        const val EXTRA_REMINDER_ID = "reminder_id"
    }
}

/** Botones "Completar" y "Posponer 1 hora" de la notificación, sin abrir la app. */
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val deps = context.notificationEntryPoint()
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        runAsync {
            when (intent.action) {
                ACTION_COMPLETE_HABIT -> {
                    val habitId = intent.getLongExtra(EXTRA_HABIT_ID, -1L)
                    if (habitId >= 0) deps.completeHabitToday()(habitId)
                }
                ACTION_COMPLETE_TASK -> {
                    val taskId = intent.getLongExtra(EXTRA_TASK_ID, -1L)
                    if (taskId >= 0) deps.toggleTask()(taskId, true)
                }
                ACTION_SNOOZE -> {
                    val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
                    if (reminderId >= 0) deps.snoozeReminder()(reminderId)
                }
            }
            if (notificationId >= 0) deps.notifier().cancel(notificationId)
        }
    }

    companion object {
        const val ACTION_COMPLETE_HABIT = "com.constancia.app.action.COMPLETE_HABIT"
        const val ACTION_COMPLETE_TASK = "com.constancia.app.action.COMPLETE_TASK"
        const val ACTION_SNOOZE = "com.constancia.app.action.SNOOZE"
        const val EXTRA_HABIT_ID = "habit_id"
        const val EXTRA_TASK_ID = "task_id"
        const val EXTRA_REMINDER_ID = "reminder_id"
        const val EXTRA_NOTIFICATION_ID = "notification_id"
    }
}

/**
 * Reprograma todas las alarmas cuando el sistema las borra o cambian las reglas: reinicio,
 * cambio de hora o de zona, actualización de la app o cambio del permiso de alarmas exactas.
 */
class RescheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in HANDLED_ACTIONS) return
        val deps = context.notificationEntryPoint()
        MidnightAlarm.schedule(context)
        WeeklySummaryAlarm.schedule(context)
        MaintenanceScheduler.enqueue(context)
        runAsync {
            deps.scheduler().rescheduleAll()
            deps.habitTimer().restore()
            refreshWidgets(context) // la hora o la zona pueden haber cambiado el día
        }
    }

    private companion object {
        val HANDLED_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}
