package com.constancia.app.data.repository

import com.constancia.app.core.time.TimeProvider
import com.constancia.app.data.local.dao.HabitDao
import com.constancia.app.data.local.dao.HabitLogDao
import com.constancia.app.data.local.entity.HabitEntity
import com.constancia.app.data.local.entity.HabitLogEntity
import com.constancia.app.data.local.entity.HabitScheduleEntity
import com.constancia.app.data.local.relation.HabitWithLogs
import com.constancia.app.data.mapper.scheduleFrom
import com.constancia.app.data.mapper.toDomain
import com.constancia.app.data.mapper.toEntity
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.JournalEntry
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

    override fun observeCategories(): Flow<List<String>> = habitDao.observeCategories()

    override suspend fun getHabit(id: Long): Habit? = habitDao.getById(id)?.toDomain()

    override suspend fun createHabit(habit: Habit): Long {
        val now = time.now()
        return habitDao.insert(
            habit.copy(id = 0, sortOrder = habitDao.nextSortOrder()).toEntity(createdAt = now, updatedAt = now),
        )
    }

    override suspend fun updateHabit(habit: Habit, applyToPast: Boolean) {
        val existing = habitDao.getById(habit.id) ?: return
        val updated = habit.toEntity(
            createdAt = existing.createdAt,
            updatedAt = time.now(),
            archivedAt = existing.archivedAt,
        )
        val today = time.today()
        when {
            existing.toDomain().frequency == habit.frequency || existing.archived ->
                habitDao.update(updated)
            applyToPast -> habitDao.updateRewritingPast(updated)
            else -> habitDao.updateWithSchedules(updated, changeRows(existing, updated.scheduleFrom(today), today))
        }
    }

    /**
     * Filas que hay que guardar para que [change] rija desde hoy: si es el primer cambio, también
     * se anota con qué regla empezó el hábito. Un hábito que aún no tiene pasado no necesita nada.
     */
    private suspend fun changeRows(
        before: HabitEntity,
        change: HabitScheduleEntity,
        today: LocalDate,
    ): List<HabitScheduleEntity> {
        val hasRows = habitDao.getSchedules(before.id).isNotEmpty()
        return when {
            hasRows -> listOf(change)
            !before.startDate.isBefore(today) -> emptyList()
            else -> listOf(before.scheduleFrom(before.startDate), change)
        }
    }

    override suspend fun archiveHabit(id: Long) {
        val existing = habitDao.getById(id) ?: return
        val now = time.now()
        val today = time.today()
        habitDao.updateWithSchedules(
            existing.copy(archived = true, archivedAt = now, updatedAt = now),
            changeRows(existing, existing.scheduleFrom(today, paused = true), today),
        )
    }

    override suspend fun deleteHabit(id: Long) = habitDao.deleteById(id)

    override suspend fun reorderHabits(idsInOrder: List<Long>) = habitDao.reorder(idsInOrder)

    override suspend fun getLog(habitId: Long, date: LocalDate): HabitLog? =
        logDao.get(habitId, date)?.toDomain()

    override suspend fun toggleDone(habitId: Long, date: LocalDate): Boolean {
        val habit = getHabit(habitId) ?: return false
        return if (habit.kind == HabitKind.AVOID) {
            logDao.toggleRelapse(habitId, date, time.now())
        } else {
            logDao.toggleDone(habitId, date, time.now(), habit.doneAmount())
        }
    }

    override suspend fun markDone(habitId: Long, date: LocalDate): Boolean {
        val habit = getHabit(habitId) ?: return false
        if (habit.kind == HabitKind.AVOID || logDao.get(habitId, date)?.status == LogStatus.DONE) return false
        logDao.markDone(habitId, date, time.now(), habit.doneAmount())
        return true
    }

    override suspend fun addAmount(habitId: Long, date: LocalDate, delta: Int): Boolean {
        val habit = getHabit(habitId)?.takeIf { it.hasAmount } ?: return false
        return logDao.addAmount(habitId, date, delta, habit.targetOrOne, time.now())
    }

    override suspend fun setAmount(habitId: Long, date: LocalDate, amount: Int): Boolean {
        val habit = getHabit(habitId)?.takeIf { it.hasAmount } ?: return false
        return logDao.setAmount(habitId, date, amount, habit.targetOrOne, time.now())
    }

    private fun Habit.doneAmount(): Int? = if (hasAmount) targetOrOne else null

    override suspend fun setStatus(habitId: Long, date: LocalDate, status: LogStatus) =
        logDao.setStatus(habitId, date, status, time.now())

    override suspend fun clearLog(habitId: Long, date: LocalDate) {
        logDao.delete(habitId, date)
    }

    override suspend fun saveNote(habitId: Long, date: LocalDate, note: String?) {
        val text = note?.trim()?.takeIf { it.isNotEmpty() }
        val habit = getHabit(habitId) ?: return
        val isNew = logDao.get(habitId, date) == null
        if (isNew && text == null && habit.kind != HabitKind.CHECK) return // nada que guardar
        val status = if (habit.hasAmount) LogStatus.PARTIAL else LogStatus.DONE
        logDao.saveNote(habitId, date, text, time.now(), status)
    }

    override fun observeJournal(): Flow<List<JournalEntry>> = logDao.observeNotes()

    override suspend fun countJustifiedInMonth(habitId: Long, month: YearMonth): Int =
        logDao.countSkippedInRange(habitId, month.atDay(1), month.atEndOfMonth())

    override suspend fun restoreHabit(id: Long) {
        val existing = habitDao.getById(id) ?: return
        val today = time.today()
        val rows = habitDao.getSchedules(id).toMutableList()
        // Archivado con una versión anterior (sin historial): se reconstruye la pausa.
        val archivedOn = existing.archivedAt?.atZone(time.zone())?.toLocalDate()
        if (rows.isEmpty() && archivedOn != null && existing.startDate.isBefore(archivedOn)) {
            rows += existing.scheduleFrom(existing.startDate)
            rows += existing.scheduleFrom(archivedOn, paused = true)
        }
        // Restaurar el mismo día sustituye a la pausa: archivar sin querer no rompe la racha.
        if (rows.isNotEmpty()) rows += existing.scheduleFrom(today)
        habitDao.updateWithSchedules(
            existing.copy(archived = false, archivedAt = null, updatedAt = time.now(), sortOrder = habitDao.nextSortOrder()),
            rows,
        )
    }

    override suspend fun putLog(log: HabitLog) {
        logDao.upsert(
            HabitLogEntity(
                habitId = log.habitId,
                date = log.date,
                status = log.status,
                note = log.note,
                loggedAt = time.now(),
                amount = log.amount,
            ),
        )
    }

    override fun observeArchivedHabits(): Flow<List<Habit>> =
        habitDao.observeArchived().map { list -> list.map { it.toDomain() } }

    override fun observeHistory(habitId: Long): Flow<HabitHistory?> =
        habitDao.observeWithLogs(habitId).map { it?.toHistory() }

    override fun observeActiveHistories(): Flow<List<HabitHistory>> =
        habitDao.observeActiveWithLogs().map { list -> list.map { it.toHistory() } }

    override suspend fun getHistory(habitId: Long): HabitHistory? = habitDao.getWithLogs(habitId)?.toHistory()

    override suspend fun getActiveHistories(): List<HabitHistory> = habitDao.getActiveWithLogs().map { it.toHistory() }

    private fun HabitWithLogs.toHistory() = HabitHistory(
        habit = habit.toDomain(),
        logs = logs.map { it.toDomain() },
        schedule = schedules.map { it.toDomain() },
    )
}
