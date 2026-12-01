package com.constancia.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.constancia.app.data.local.entity.ReminderEntity
import kotlinx.coroutines.flow.Flow
import java.time.Instant

@Dao
abstract class ReminderDao {

    @Insert
    abstract suspend fun insert(reminder: ReminderEntity): Long

    @Insert
    abstract suspend fun insertAll(reminders: List<ReminderEntity>): List<Long>

    @Update
    abstract suspend fun update(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    abstract suspend fun deleteById(id: Long)

    @Query("SELECT * FROM reminders WHERE id = :id")
    abstract suspend fun getById(id: Long): ReminderEntity?

    @Query("SELECT * FROM reminders WHERE habit_id = :habitId ORDER BY time")
    abstract fun observeForHabit(habitId: Long): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE habit_id = :habitId")
    abstract suspend fun getForHabit(habitId: Long): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE task_id = :taskId ORDER BY time")
    abstract fun observeForTask(taskId: Long): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE task_id = :taskId")
    abstract suspend fun getForTask(taskId: Long): List<ReminderEntity>

    /** Reprogramar todas las alarmas tras BOOT_COMPLETED, cambio de hora o actualización de la app. */
    @Query("SELECT * FROM reminders WHERE enabled = 1")
    abstract suspend fun getAllEnabled(): List<ReminderEntity>

    @Query("UPDATE reminders SET enabled = :enabled WHERE id = :id")
    abstract suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE reminders SET snoozed_until = :until WHERE id = :id")
    abstract suspend fun setSnoozedUntil(id: Long, until: Instant?)

    @Query("DELETE FROM reminders WHERE habit_id = :habitId")
    abstract suspend fun deleteForHabit(habitId: Long)

    /**
     * Sustituye el conjunto de recordatorios de un hábito (al guardar el editor).
     * El repositorio debe cancelar en AlarmManager los IDs anteriores (getForHabit) antes de llamar.
     */
    @Transaction
    open suspend fun replaceForHabit(habitId: Long, reminders: List<ReminderEntity>): List<Long> {
        deleteForHabit(habitId)
        return insertAll(reminders.map { it.copy(id = 0, habitId = habitId, taskId = null) })
    }

    @Query("DELETE FROM reminders WHERE task_id = :taskId")
    abstract suspend fun deleteForTask(taskId: Long)

    @Transaction
    open suspend fun replaceForTask(taskId: Long, reminders: List<ReminderEntity>): List<Long> {
        deleteForTask(taskId)
        return insertAll(reminders.map { it.copy(id = 0, habitId = null, taskId = taskId) })
    }
}
