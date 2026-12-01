package com.constancia.app.domain.repository

import com.constancia.app.domain.model.Reminder
import com.constancia.app.domain.model.ReminderDraft
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalTime

interface ReminderRepository {
    fun observeForHabit(habitId: Long): Flow<List<Reminder>>
    fun observeForTask(taskId: Long): Flow<List<Reminder>>
    suspend fun getForHabit(habitId: Long): List<Reminder>
    suspend fun getForTask(taskId: Long): List<Reminder>
    suspend fun getById(id: Long): Reminder?
    suspend fun getAllEnabled(): List<Reminder>

    /** Sustituye el conjunto de recordatorios del hábito; devuelve los ids anteriores. */
    suspend fun replaceForHabit(habitId: Long, drafts: List<ReminderDraft>): List<Long>
    suspend fun replaceForTask(taskId: Long, times: List<LocalTime>): List<Long>
    suspend fun setSnoozedUntil(id: Long, until: Instant?)
}

/**
 * Programación de avisos. Lo implementa la capa de notificaciones (AlarmManager); el dominio solo
 * expresa la intención, de modo que los casos de uso siguen siendo testeables.
 */
interface ReminderScheduler {
    /** (Re)programa todos los recordatorios del hábito. */
    suspend fun scheduleHabit(habitId: Long)
    suspend fun scheduleTask(taskId: Long)
    suspend fun cancelHabit(habitId: Long)
    suspend fun cancelTask(taskId: Long)
    suspend fun cancelReminders(ids: List<Long>)
    suspend fun schedule(reminderId: Long)
    suspend fun rescheduleAll()
    fun dismissHabitNotification(habitId: Long)
    fun dismissTaskNotification(taskId: Long)
}
