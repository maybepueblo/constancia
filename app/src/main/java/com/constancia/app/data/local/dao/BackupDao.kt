package com.constancia.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.constancia.app.data.local.entity.HabitEntity
import com.constancia.app.data.local.entity.HabitLogEntity
import com.constancia.app.data.local.entity.HabitScheduleEntity
import com.constancia.app.data.local.entity.MilestoneEntity
import com.constancia.app.data.local.entity.ReminderEntity
import com.constancia.app.data.local.entity.SubtaskEntity
import com.constancia.app.data.local.entity.TaskEntity

/** Lectura y reemplazo completo de la base de datos para copias de seguridad. */
@Dao
abstract class BackupDao {

    @Query("SELECT * FROM habits ORDER BY id") abstract suspend fun habits(): List<HabitEntity>
    @Query("SELECT * FROM habit_logs ORDER BY habit_id, date") abstract suspend fun logs(): List<HabitLogEntity>
    @Query("SELECT * FROM habit_schedules ORDER BY habit_id, effective_from") abstract suspend fun schedules(): List<HabitScheduleEntity>
    @Query("SELECT * FROM tasks ORDER BY id") abstract suspend fun tasks(): List<TaskEntity>
    @Query("SELECT * FROM subtasks ORDER BY task_id, position") abstract suspend fun subtasks(): List<SubtaskEntity>
    @Query("SELECT * FROM reminders ORDER BY id") abstract suspend fun reminders(): List<ReminderEntity>
    @Query("SELECT * FROM milestones ORDER BY habit_id, achieved_on") abstract suspend fun milestones(): List<MilestoneEntity>

    @Query("SELECT COUNT(*) FROM habits") abstract suspend fun countHabits(): Int
    @Query("SELECT COUNT(*) FROM habit_logs") abstract suspend fun countLogs(): Int
    @Query("SELECT COUNT(*) FROM tasks") abstract suspend fun countTasks(): Int

    // El borrado en cascada elimina registros, subtareas, recordatorios e hitos.
    @Query("DELETE FROM tasks") abstract suspend fun clearTasks()
    @Query("DELETE FROM habits") abstract suspend fun clearHabits()

    @Insert abstract suspend fun insertHabits(items: List<HabitEntity>)
    @Insert abstract suspend fun insertLogs(items: List<HabitLogEntity>)
    @Insert abstract suspend fun insertSchedules(items: List<HabitScheduleEntity>)
    @Insert abstract suspend fun insertTasks(items: List<TaskEntity>)
    @Insert abstract suspend fun insertSubtasks(items: List<SubtaskEntity>)
    @Insert abstract suspend fun insertReminders(items: List<ReminderEntity>)
    @Insert abstract suspend fun insertMilestones(items: List<MilestoneEntity>)

    /** Todo o nada: si algo falla, los datos actuales quedan intactos. */
    @Transaction
    open suspend fun replaceAll(
        habits: List<HabitEntity>,
        logs: List<HabitLogEntity>,
        schedules: List<HabitScheduleEntity>,
        tasks: List<TaskEntity>,
        subtasks: List<SubtaskEntity>,
        reminders: List<ReminderEntity>,
        milestones: List<MilestoneEntity>,
    ) {
        clearTasks()
        clearHabits()
        insertHabits(habits)
        insertLogs(logs)
        insertSchedules(schedules)
        insertTasks(tasks)
        insertSubtasks(subtasks)
        insertReminders(reminders)
        insertMilestones(milestones)
    }
}
