package com.constancia.app.domain

import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.JustificationPolicy
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.repository.HabitRepository
import com.constancia.app.domain.stats.HabitHistory
import com.constancia.app.domain.usecase.habit.GetRemainingJustificationsUseCase
import com.constancia.app.domain.usecase.habit.JustifyDayUseCase
import com.constancia.app.domain.usecase.habit.JustifyResult
import com.constancia.app.domain.usecase.habit.RemoveJustificationUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

class JustifyDayUseCaseTest {

    private val habitId = 1L
    private val today = LocalDate.of(2026, 11, 26)
    private lateinit var repo: FakeHabitRepository
    private lateinit var justify: JustifyDayUseCase
    private lateinit var remove: RemoveJustificationUseCase

    @Before
    fun setUp() {
        repo = FakeHabitRepository()
        val time = FixedTime(today)
        justify = JustifyDayUseCase(repo, time, GetRemainingJustificationsUseCase(repo))
        remove = RemoveJustificationUseCase(repo)
    }

    @Test
    fun `permite justificar hasta el limite mensual`() = runTest {
        assertEquals(JustifyResult.Justified(1), justify(habitId, today.minusDays(1)))
        assertEquals(JustifyResult.Justified(0), justify(habitId, today.minusDays(2)))
        assertEquals(JustifyResult.LimitReached, justify(habitId, today.minusDays(3)))
        assertEquals(JustificationPolicy.MAX_PER_MONTH, repo.countJustifiedInMonth(habitId, YearMonth.from(today)))
    }

    @Test
    fun `el limite es por mes natural del dia justificado`() = runTest {
        justify(habitId, LocalDate.of(2026, 11, 2))
        justify(habitId, LocalDate.of(2026, 11, 3))
        // Octubre tiene su propio cupo.
        assertEquals(JustifyResult.Justified(1), justify(habitId, LocalDate.of(2026, 10, 30)))
    }

    @Test
    fun `no se pueden justificar dias futuros`() = runTest {
        assertEquals(JustifyResult.FutureDate, justify(habitId, today.plusDays(1)))
    }

    @Test
    fun `justificar dos veces el mismo dia no consume cupo`() = runTest {
        justify(habitId, today)
        assertEquals(JustifyResult.Justified(1), justify(habitId, today))
    }

    @Test
    fun `quitar la justificacion devuelve el cupo`() = runTest {
        justify(habitId, today.minusDays(1))
        justify(habitId, today.minusDays(2))
        remove(habitId, today.minusDays(2))
        assertEquals(JustifyResult.Justified(0), justify(habitId, today.minusDays(3)))
    }

    @Test
    fun `quitar justificacion no borra un dia cumplido`() = runTest {
        repo.setStatus(habitId, today, LogStatus.DONE)
        remove(habitId, today)
        assertEquals(LogStatus.DONE, repo.getLog(habitId, today)?.status)
    }
}

private class FixedTime(private val day: LocalDate) : TimeProvider {
    override fun now(): Instant = day.atTime(12, 0).toInstant(ZoneOffset.UTC)
    override fun zone(): ZoneId = ZoneOffset.UTC
}

/** Repositorio en memoria: solo implementa lo que usan los casos de uso probados. */
private class FakeHabitRepository : HabitRepository {
    private val logs = mutableMapOf<Pair<Long, LocalDate>, HabitLog>()

    override suspend fun getLog(habitId: Long, date: LocalDate) = logs[habitId to date]

    override suspend fun setStatus(habitId: Long, date: LocalDate, status: LogStatus) {
        logs[habitId to date] = HabitLog(habitId, date, status, logs[habitId to date]?.note)
    }

    override suspend fun clearLog(habitId: Long, date: LocalDate) {
        logs.remove(habitId to date)
    }

    override suspend fun countJustifiedInMonth(habitId: Long, month: YearMonth): Int =
        logs.values.count { it.habitId == habitId && it.status == LogStatus.SKIPPED && YearMonth.from(it.date) == month }

    override fun observeActiveHabits(): Flow<List<Habit>> = emptyFlow()
    override fun observeHabitsScheduledOn(date: LocalDate): Flow<List<Habit>> = emptyFlow()
    override fun observeCategories(): Flow<List<String>> = emptyFlow()
    override fun observeLogsInRange(from: LocalDate, to: LocalDate): Flow<List<HabitLog>> = emptyFlow()
    override suspend fun getHabit(id: Long): Habit? = null
    override suspend fun createHabit(habit: Habit): Long = error("no usado")
    override suspend fun updateHabit(habit: Habit) = error("no usado")
    override suspend fun archiveHabit(id: Long) = error("no usado")
    override suspend fun toggleDone(habitId: Long, date: LocalDate): Boolean = error("no usado")
    override suspend fun saveNote(habitId: Long, date: LocalDate, note: String?) = error("no usado")
    override suspend fun restoreHabit(id: Long) = error("no usado")
    override fun observeArchivedHabits(): Flow<List<Habit>> = emptyFlow()
    override fun observeHistory(habitId: Long): Flow<HabitHistory?> = emptyFlow()
    override fun observeActiveHistories(): Flow<List<HabitHistory>> = emptyFlow()
    override suspend fun getHistory(habitId: Long): HabitHistory? = null
    override suspend fun getActiveHistories(): List<HabitHistory> = emptyList()
}
