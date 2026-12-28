package com.constancia.app.data

import com.constancia.app.data.backup.toDto
import com.constancia.app.data.backup.toEntity
import com.constancia.app.data.local.dao.HabitDao
import com.constancia.app.data.local.entity.HabitEntity
import com.constancia.app.data.local.entity.HabitScheduleEntity
import com.constancia.app.data.local.relation.HabitWithLogs
import com.constancia.app.data.repository.HabitRepositoryImpl
import com.constancia.app.domain.FixedTime
import com.constancia.app.domain.model.FrequencyType
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.ScheduleSegment
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

/** Qué filas de historial se guardan al editar, archivar y restaurar un hábito. */
class HabitRepositoryScheduleTest {

    private val start = LocalDate.of(2026, 12, 1)
    private val time = FixedTime(LocalDate.of(2026, 12, 20))
    private val dao = FakeHabitDao(
        HabitEntity(
            id = 1, name = "Leer", iconKey = "x", colorArgb = 0, startDate = start, frequencyType = FrequencyType.DAILY,
            createdAt = time.now(), updatedAt = time.now(),
        ),
    )
    private val repo = HabitRepositoryImpl(dao, FakeLogDao(), time)
    private val weekly = HabitFrequency.TimesPerWeek(3)

    private suspend fun segments() = repo.getHistory(1)!!.schedule.sortedBy { it.from }

    @Test fun `el primer cambio anota la regla antigua y la nueva`() = runTest {
        repo.updateHabit(repo.getHabit(1)!!.copy(frequency = weekly))
        assertEquals(
            listOf(ScheduleSegment(start, HabitFrequency.Daily), ScheduleSegment(time.day, weekly)),
            segments(),
        )
    }

    @Test fun `editar sin tocar la frecuencia no crea historial`() = runTest {
        repo.updateHabit(repo.getHabit(1)!!.copy(name = "Leer más"))
        assertTrue(segments().isEmpty())
    }

    @Test fun `aplicar al pasado reescribe las reglas y respeta las pausas`() = runTest {
        repo.archiveHabit(1)
        time.day = time.day.plusDays(2)
        repo.restoreHabit(1)
        repo.updateHabit(repo.getHabit(1)!!.copy(frequency = weekly), applyToPast = true)
        assertEquals(listOf(weekly, null, weekly), segments().map { it.frequency })
    }

    @Test fun `archivar y restaurar el mismo dia no deja pausa`() = runTest {
        repo.archiveHabit(1)
        repo.restoreHabit(1)
        assertTrue(segments().none { it.frequency == null })
    }

    @Test fun `restaurar un habito archivado con la version anterior reconstruye la pausa`() = runTest {
        val archivedAt = LocalDate.of(2026, 12, 10)
        dao.habit = dao.habit.copy(archived = true, archivedAt = archivedAt.atTime(9, 0).toInstant(java.time.ZoneOffset.UTC))
        repo.restoreHabit(1)
        assertEquals(
            listOf(
                ScheduleSegment(start, HabitFrequency.Daily),
                ScheduleSegment(archivedAt, null),
                ScheduleSegment(time.day, HabitFrequency.Daily),
            ),
            segments(),
        )
    }

    @Test fun `el historial viaja en la copia de seguridad`() {
        val row = HabitScheduleEntity(
            habitId = 1, effectiveFrom = start, frequencyType = FrequencyType.SPECIFIC_DAYS,
            daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY), timesPerWeek = null, paused = true,
        )
        assertEquals(row, row.toDto().toEntity())
    }
}

private class FakeHabitDao(var habit: HabitEntity) : HabitDao() {
    private val rows = sortedMapOf<LocalDate, HabitScheduleEntity>()

    override suspend fun getById(id: Long): HabitEntity = habit
    override suspend fun update(habit: HabitEntity) {
        this.habit = habit
    }
    override suspend fun getSchedules(habitId: Long) = rows.values.toList()
    override suspend fun putSchedules(items: List<HabitScheduleEntity>) = items.forEach { rows[it.effectiveFrom] = it }
    override suspend fun rewriteSchedules(habitId: Long, type: FrequencyType, days: Set<DayOfWeek>, times: Int?) =
        rows.keys.toList().forEach { k ->
            val row = rows.getValue(k)
            if (!row.paused) rows[k] = row.copy(frequencyType = type, daysOfWeek = days, timesPerWeek = times)
        }
    override suspend fun getWithLogs(id: Long) = HabitWithLogs(habit, emptyList(), rows.values.toList())
    override suspend fun nextSortOrder(): Int = 0

    override suspend fun insert(habit: HabitEntity): Long = error("no usado")
    override suspend fun deleteById(id: Long) = error("no usado")
    override fun observeActive(): Flow<List<HabitEntity>> = error("no usado")
    override fun observeArchived(): Flow<List<HabitEntity>> = error("no usado")
    override suspend fun updateSortOrder(id: Long, sortOrder: Int) = error("no usado")
    override fun observeCategories(): Flow<List<String>> = error("no usado")
    override fun observeWithLogs(id: Long): Flow<HabitWithLogs?> = error("no usado")
    override fun observeActiveWithLogs(): Flow<List<HabitWithLogs>> = error("no usado")
    override suspend fun getActiveWithLogs(): List<HabitWithLogs> = error("no usado")
}
