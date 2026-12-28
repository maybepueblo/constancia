package com.constancia.app.domain

import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.JournalEntry
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.model.Milestone
import com.constancia.app.domain.model.MilestoneType
import com.constancia.app.domain.model.ScheduleSegment
import com.constancia.app.domain.repository.HabitRepository
import com.constancia.app.domain.repository.MilestoneRepository
import com.constancia.app.domain.repository.ReminderScheduler
import com.constancia.app.domain.stats.HabitHistory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

class FixedTime(var day: LocalDate) : TimeProvider {
    override fun now(): Instant = day.atTime(12, 0).toInstant(ZoneOffset.UTC)
    override fun zone(): ZoneId = ZoneOffset.UTC
}

/** Repositorio en memoria con el mismo comportamiento que el real para los registros. */
class FakeHabitRepository(private val habits: List<Habit> = emptyList()) : HabitRepository {
    val logs = mutableMapOf<Pair<Long, LocalDate>, HabitLog>()
    var schedules: Map<Long, List<ScheduleSegment>> = emptyMap()

    private fun history(habit: Habit) =
        HabitHistory(habit, logs.values.filter { it.habitId == habit.id }, schedules[habit.id].orEmpty())

    override suspend fun getLog(habitId: Long, date: LocalDate) = logs[habitId to date]
    override suspend fun setStatus(habitId: Long, date: LocalDate, status: LogStatus) {
        logs[habitId to date] = HabitLog(habitId, date, status, logs[habitId to date]?.note)
    }
    override suspend fun clearLog(habitId: Long, date: LocalDate) {
        logs.remove(habitId to date)
    }
    override suspend fun putLog(log: HabitLog) {
        logs[log.habitId to log.date] = log
    }
    override suspend fun toggleDone(habitId: Long, date: LocalDate): Boolean {
        val done = logs[habitId to date]?.status != LogStatus.DONE
        if (done) setStatus(habitId, date, LogStatus.DONE) else clearLog(habitId, date)
        return done
    }
    override suspend fun markDone(habitId: Long, date: LocalDate): Boolean {
        if (logs[habitId to date]?.status == LogStatus.DONE) return false
        setStatus(habitId, date, LogStatus.DONE)
        return true
    }
    override suspend fun addAmount(habitId: Long, date: LocalDate, delta: Int): Boolean = error("no usado")
    override suspend fun setAmount(habitId: Long, date: LocalDate, amount: Int): Boolean = error("no usado")
    override fun observeJournal(): Flow<List<JournalEntry>> = flowOf(emptyList())
    override suspend fun saveNote(habitId: Long, date: LocalDate, note: String?) {
        logs[habitId to date] = HabitLog(habitId, date, logs[habitId to date]?.status ?: LogStatus.DONE, note)
    }
    override suspend fun countJustifiedInMonth(habitId: Long, month: YearMonth): Int =
        logs.values.count { it.habitId == habitId && it.status == LogStatus.SKIPPED && YearMonth.from(it.date) == month }

    override fun observeActiveHabits(): Flow<List<Habit>> = flowOf(habits)
    override fun observeHistory(habitId: Long): Flow<HabitHistory?> = flowOf(habits.find { it.id == habitId }?.let(::history))
    override fun observeActiveHistories(): Flow<List<HabitHistory>> = flowOf(habits.map(::history))
    override suspend fun getHistory(habitId: Long): HabitHistory? = habits.find { it.id == habitId }?.let(::history)
    override suspend fun getActiveHistories(): List<HabitHistory> = habits.map(::history)
    override suspend fun getHabit(id: Long): Habit? = habits.find { it.id == id }

    override fun observeCategories(): Flow<List<String>> = flowOf(emptyList())
    override fun observeArchivedHabits(): Flow<List<Habit>> = flowOf(emptyList())
    override suspend fun createHabit(habit: Habit): Long = error("no usado")
    override suspend fun updateHabit(habit: Habit, applyToPast: Boolean) = error("no usado")
    override suspend fun deleteHabit(id: Long) = error("no usado")
    override suspend fun reorderHabits(idsInOrder: List<Long>) = error("no usado")
    override suspend fun archiveHabit(id: Long) = error("no usado")
    override suspend fun restoreHabit(id: Long) = error("no usado")
}

class FakeMilestones : MilestoneRepository {
    val unlocked = mutableSetOf<Pair<Long, MilestoneType>>()
    override fun observeForHabit(habitId: Long): Flow<List<Milestone>> = flowOf(emptyList())
    override fun observeAll(): Flow<List<Milestone>> = flowOf(emptyList())
    override fun observeUncelebrated(): Flow<List<Milestone>> = flowOf(emptyList())
    override suspend fun unlock(habitId: Long, type: MilestoneType, on: LocalDate) = unlocked.add(habitId to type)
    override suspend fun markCelebrated(ids: List<Long>) = Unit
}

class FakeScheduler : ReminderScheduler {
    override suspend fun scheduleHabit(habitId: Long) = Unit
    override suspend fun scheduleTask(taskId: Long) = Unit
    override suspend fun cancelHabit(habitId: Long) = Unit
    override suspend fun cancelTask(taskId: Long) = Unit
    override suspend fun cancelReminders(ids: List<Long>) = Unit
    override suspend fun schedule(reminderId: Long) = Unit
    override suspend fun rescheduleAll() = Unit
    override fun dismissHabitNotification(habitId: Long) = Unit
    override fun dismissTaskNotification(taskId: Long) = Unit
}
