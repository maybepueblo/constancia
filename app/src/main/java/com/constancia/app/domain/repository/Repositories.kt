package com.constancia.app.domain.repository

import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.ColorZone
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.ThemeColors
import com.constancia.app.domain.model.ThemePreset
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.model.Milestone
import com.constancia.app.domain.model.MilestoneType
import com.constancia.app.domain.model.NewTask
import com.constancia.app.domain.model.Task
import com.constancia.app.domain.model.TaskPriority
import com.constancia.app.domain.model.ThemeMode
import com.constancia.app.domain.model.UserPreferences
import com.constancia.app.domain.stats.HabitHistory
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.YearMonth

interface HabitRepository {
    fun observeActiveHabits(): Flow<List<Habit>>
    fun observeHabitsScheduledOn(date: LocalDate): Flow<List<Habit>>
    fun observeCategories(): Flow<List<String>>
    fun observeLogsInRange(from: LocalDate, to: LocalDate): Flow<List<HabitLog>>

    suspend fun getHabit(id: Long): Habit?
    suspend fun createHabit(habit: Habit): Long
    suspend fun updateHabit(habit: Habit)
    suspend fun archiveHabit(id: Long)
    suspend fun restoreHabit(id: Long)
    fun observeArchivedHabits(): Flow<List<Habit>>

    suspend fun getLog(habitId: Long, date: LocalDate): HabitLog?

    /** Devuelve true si el hábito queda cumplido ese día. */
    suspend fun toggleDone(habitId: Long, date: LocalDate): Boolean
    suspend fun setStatus(habitId: Long, date: LocalDate, status: LogStatus)
    suspend fun clearLog(habitId: Long, date: LocalDate)

    /** Guarda la nota; si no había registro, lo crea como cumplido ("completar con nota"). */
    suspend fun saveNote(habitId: Long, date: LocalDate, note: String?)

    suspend fun countJustifiedInMonth(habitId: Long, month: YearMonth): Int

    /** Historial completo (hábito + todos sus registros) para estadísticas. */
    fun observeHistory(habitId: Long): Flow<HabitHistory?>
    fun observeActiveHistories(): Flow<List<HabitHistory>>
    suspend fun getHistory(habitId: Long): HabitHistory?
    suspend fun getActiveHistories(): List<HabitHistory>
}

interface MilestoneRepository {
    fun observeForHabit(habitId: Long): Flow<List<Milestone>>
    fun observeAll(): Flow<List<Milestone>>
    fun observeUncelebrated(): Flow<List<Milestone>>

    /** Devuelve true si el hito es nuevo. */
    suspend fun unlock(habitId: Long, type: MilestoneType, on: LocalDate): Boolean
    suspend fun markCelebrated(ids: List<Long>)
}

interface TaskRepository {
    /** Pendientes con fecha <= [today] + completadas hoy. */
    fun observeTodayTasks(today: LocalDate): Flow<List<Task>>
    fun observeTasksForDate(date: LocalDate): Flow<List<Task>>
    fun observeUpcoming(after: LocalDate): Flow<List<Task>>
    fun observeUndated(): Flow<List<Task>>

    suspend fun createTask(task: NewTask): Long
    suspend fun getTask(id: Long): Task?
    fun observeTask(id: Long): Flow<Task?>
    suspend fun updateTask(id: Long, title: String, dueDate: LocalDate?, priority: TaskPriority)
    suspend fun addSubtask(taskId: Long, title: String)
    suspend fun deleteSubtask(id: Long)
    suspend fun setCompleted(id: Long, completed: Boolean)
    suspend fun setSubtaskCompleted(id: Long, completed: Boolean)
    suspend fun reschedule(id: Long, newDate: LocalDate)
    suspend fun rollOverOverdue(today: LocalDate): Int
    suspend fun deleteTask(id: Long)
}

interface UserPreferencesRepository {
    val preferences: Flow<UserPreferences>
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setThemePreset(preset: ThemePreset)

    /** Cambia el color de una zona y pasa al tema "Personalizado". */
    suspend fun setZoneColor(zone: ColorZone, argb: Int)
    suspend fun setCustomTheme(colors: ThemeColors)
    suspend fun resetTheme()
    suspend fun setAutoRescheduleByDefault(enabled: Boolean)
}
