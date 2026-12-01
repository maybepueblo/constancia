package com.constancia.app.data.repository

import com.constancia.app.core.time.DayOfWeekMask
import com.constancia.app.core.time.TimeProvider
import com.constancia.app.data.local.dao.HabitDao
import com.constancia.app.data.local.dao.HabitLogDao
import com.constancia.app.data.local.relation.HabitWithLogs
import com.constancia.app.data.mapper.toDomain
import com.constancia.app.data.mapper.toEntity
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.repository.HabitRepository
import com.constancia.app.domain.stats.HabitHistory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HabitRepositoryImpl @Inject constructor(
    private val habitDao: HabitDao,
    private val logDao: HabitLogDao,
    private val time: TimeProvider,
) : HabitRepository {

    override fun observeActiveHabits(): Flow<List<Habit>> =
        habitDao.observeActive().map { list -> list.map { it.toDomain() } }

    override fun observeHabitsScheduledOn(date: LocalDate): Flow<List<Habit>> =
        habitDao.observeScheduledOn(date, DayOfWeekMask.bitOf(date.dayOfWeek))
            .map { list -> list.map { it.toDomain() } }

    override fun observeCategories(): Flow<List<String>> = habitDao.observeCategories()

    override fun observeLogsInRange(from: LocalDate, to: LocalDate): Flow<List<HabitLog>> =
        logDao.observeInRange(from, to).map { list -> list.map { it.toDomain() } }

    override suspend fun getHabit(id: Long): Habit? = habitDao.getById(id)?.toDomain()

    override suspend fun createHabit(habit: Habit): Long {
        val now = time.now()
        return habitDao.insert(habit.copy(id = 0).toEntity(createdAt = now, updatedAt = now))
    }

    override suspend fun updateHabit(habit: Habit) {
        val existing = habitDao.getById(habit.id) ?: return
        habitDao.update(
            habit.toEntity(
                createdAt = existing.createdAt,
                updatedAt = time.now(),
                archivedAt = existing.archivedAt,
            ),
        )
    }

    override suspend fun archiveHabit(id: Long) {
        val now = time.now()
        habitDao.setArchived(id = id, archived = true, archivedAt = now, updatedAt = now)
    }

    override suspend fun getLog(habitId: Long, date: LocalDate): HabitLog? =
        logDao.get(habitId, date)?.toDomain()

    override suspend fun toggleDone(habitId: Long, date: LocalDate): Boolean =
        logDao.toggleDone(habitId, date, time.now())

    override suspend fun setStatus(habitId: Long, date: LocalDate, status: LogStatus) =
        logDao.setStatus(habitId, date, status, time.now())

    override suspend fun clearLog(habitId: Long, date: LocalDate) {
        logDao.delete(habitId, date)
    }

    override suspend fun saveNote(habitId: Long, date: LocalDate, note: String?) =
        logDao.saveNote(habitId, date, note?.trim()?.takeIf { it.isNotEmpty() }, time.now())

    override suspend fun countJustifiedInMonth(habitId: Long, month: YearMonth): Int =
        logDao.countSkippedInRange(habitId, month.atDay(1), month.atEndOfMonth())

    override suspend fun restoreHabit(id: Long) {
        habitDao.setArchived(id = id, archived = false, archivedAt = null, updatedAt = time.now())
    }

    override fun observeArchivedHabits(): Flow<List<Habit>> =
        habitDao.observeArchived().map { list -> list.map { it.toDomain() } }

    override fun observeHistory(habitId: Long): Flow<HabitHistory?> =
        habitDao.observeWithLogs(habitId).map { it?.toHistory() }

    override fun observeActiveHistories(): Flow<List<HabitHistory>> =
        habitDao.observeActiveWithLogs().map { list -> list.map { it.toHistory() } }

    override suspend fun getHistory(habitId: Long): HabitHistory? = habitDao.getWithLogs(habitId)?.toHistory()

    override suspend fun getActiveHistories(): List<HabitHistory> = habitDao.getActiveWithLogs().map { it.toHistory() }

    private fun HabitWithLogs.toHistory() = HabitHistory(habit.toDomain(), logs.map { it.toDomain() })
}
