package com.constancia.app.domain.repository

import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.ColorZone
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.JournalEntry
import com.constancia.app.domain.model.ThemeColors
import com.constancia.app.domain.model.ThemePreset
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.model.Milestone
import com.constancia.app.domain.model.MilestoneType
import com.constancia.app.domain.model.NewTask
import com.constancia.app.domain.model.Task
import com.constancia.app.domain.model.TaskEdit
import com.constancia.app.domain.model.ThemeMode
import com.constancia.app.domain.model.UserPreferences
import com.constancia.app.domain.stats.HabitHistory
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.YearMonth

interface HabitRepository {
    fun observeActiveHabits(): Flow<List<Habit>>
    fun observeCategories(): Flow<List<String>>

    suspend fun getHabit(id: Long): Habit?
    suspend fun createHabit(habit: Habit): Long

    /** Si cambia la frecuencia, rige desde hoy; con [applyToPast] se aplica también al historial. */
    suspend fun updateHabit(habit: Habit, applyToPast: Boolean = false)

    /** Borrado definitivo, con todo su historial. */
    suspend fun deleteHabit(id: Long)
    suspend fun reorderHabits(idsInOrder: List<Long>)
    suspend fun archiveHabit(id: Long)
    suspend fun restoreHabit(id: Long)
    fun observeArchivedHabits(): Flow<List<Habit>>

    suspend fun getLog(habitId: Long, date: LocalDate): HabitLog?

    /**
     * Marca o desmarca el día entero, sea cual sea el tipo: con cantidad o tiempo anota el objetivo
     * completo; en los que hay que evitar, pone o quita la recaída.
     * Devuelve true si el día queda cumplido (o limpio).
     */
    suspend fun toggleDone(habitId: Long, date: LocalDate): Boolean

    /** Marca el día como cumplido; no hace nada si ya lo estaba. Devuelve si ha cambiado algo. */
    suspend fun markDone(habitId: Long, date: LocalDate): Boolean

    /** Suma [delta] a la cantidad del día. Devuelve true si se alcanza el objetivo. */
    suspend fun addAmount(habitId: Long, date: LocalDate, delta: Int): Boolean
    suspend fun setAmount(habitId: Long, date: LocalDate, amount: Int): Boolean
    suspend fun setStatus(habitId: Long, date: LocalDate, status: LogStatus)
    suspend fun clearLog(habitId: Long, date: LocalDate)

    /** Repone un registro tal cual (deshacer). */
    suspend fun putLog(log: HabitLog)

    /** Guarda la nota. Sin registro previo, un hábito de sí o no queda cumplido; el resto, igual. */
    suspend fun saveNote(habitId: Long, date: LocalDate, note: String?)

    /** Todas las notas, de más nueva a más antigua. */
    fun observeJournal(): Flow<List<JournalEntry>>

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
    suspend fun updateTask(id: Long, edit: TaskEdit)
    suspend fun addSubtask(taskId: Long, title: String)
    suspend fun deleteSubtask(id: Long)

    /** Completa la tarea. Si se repite, crea la siguiente y devuelve su id. */
    suspend fun complete(id: Long): Long?

    /** Reabre la tarea. Devuelve el id de la repetición retirada, si la había. */
    suspend fun reopen(id: Long): Long?
    suspend fun setSubtaskCompleted(id: Long, completed: Boolean)
    suspend fun reschedule(id: Long, newDate: LocalDate)
    suspend fun rollOverOverdue(today: LocalDate): Int
    suspend fun deleteTask(id: Long)

    /** Deshace el último borrado de esa tarea. Devuelve false si ya no es posible. */
    suspend fun restoreDeletedTask(id: Long): Boolean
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
    suspend fun setLastBackupOn(date: LocalDate)
    suspend fun setWeeklySummary(enabled: Boolean)
    suspend fun setAppLock(enabled: Boolean)
    suspend fun setOnboardingDone()
}
