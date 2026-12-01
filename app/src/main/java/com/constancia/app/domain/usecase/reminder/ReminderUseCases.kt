package com.constancia.app.domain.usecase.reminder

import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.model.Reminder
import com.constancia.app.domain.model.ReminderDraft
import com.constancia.app.domain.repository.ReminderRepository
import com.constancia.app.domain.repository.ReminderScheduler
import kotlinx.coroutines.flow.Flow
import java.time.Duration
import java.time.LocalTime
import javax.inject.Inject

class ObserveHabitRemindersUseCase @Inject constructor(private val repo: ReminderRepository) {
    operator fun invoke(habitId: Long): Flow<List<Reminder>> = repo.observeForHabit(habitId)
}

class ObserveTaskRemindersUseCase @Inject constructor(private val repo: ReminderRepository) {
    operator fun invoke(taskId: Long): Flow<List<Reminder>> = repo.observeForTask(taskId)
}

class GetHabitRemindersUseCase @Inject constructor(private val repo: ReminderRepository) {
    suspend operator fun invoke(habitId: Long): List<Reminder> = repo.getForHabit(habitId)
}

/** Guarda los recordatorios de un hábito y reprograma sus alarmas. */
class SaveHabitRemindersUseCase @Inject constructor(
    private val repo: ReminderRepository,
    private val scheduler: ReminderScheduler,
) {
    suspend operator fun invoke(habitId: Long, drafts: List<ReminderDraft>) {
        val oldIds = repo.replaceForHabit(habitId, drafts.distinct().filter { it.days.isNotEmpty() })
        scheduler.cancelReminders(oldIds)
        scheduler.scheduleHabit(habitId)
    }
}

class SaveTaskRemindersUseCase @Inject constructor(
    private val repo: ReminderRepository,
    private val scheduler: ReminderScheduler,
) {
    suspend operator fun invoke(taskId: Long, times: List<LocalTime>) {
        val oldIds = repo.replaceForTask(taskId, times.distinct())
        scheduler.cancelReminders(oldIds)
        scheduler.scheduleTask(taskId)
    }
}

/** "Posponer 1 hora" desde la notificación. Persiste el aplazamiento (sobrevive a reinicios). */
class SnoozeReminderUseCase @Inject constructor(
    private val repo: ReminderRepository,
    private val scheduler: ReminderScheduler,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(reminderId: Long, duration: Duration = Duration.ofHours(1)) {
        val reminder = repo.getById(reminderId) ?: return
        repo.setSnoozedUntil(reminderId, time.now().plus(duration))
        reminder.habitId?.let { scheduler.dismissHabitNotification(it) }
        reminder.taskId?.let { scheduler.dismissTaskNotification(it) }
        scheduler.schedule(reminderId)
    }
}

class RescheduleAllRemindersUseCase @Inject constructor(private val scheduler: ReminderScheduler) {
    suspend operator fun invoke() = scheduler.rescheduleAll()
}
