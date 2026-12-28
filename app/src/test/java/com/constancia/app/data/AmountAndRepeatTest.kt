package com.constancia.app.data

import com.constancia.app.data.local.entity.HabitLogEntity
import com.constancia.app.data.repository.TaskRepositoryImpl
import com.constancia.app.domain.FixedTime
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.model.NewTask
import com.constancia.app.domain.model.RepeatRule
import com.constancia.app.domain.model.RepeatSchedule
import com.constancia.app.domain.model.TaskEdit
import com.constancia.app.domain.model.TaskPriority
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** Cantidades, recaídas y tareas que se repiten, con las transacciones reales de los DAO. */
class AmountAndRepeatTest {
    private val now = Instant.parse("2026-12-28T10:00:00Z")
    private val today = LocalDate.of(2026, 12, 28)
    private val logs = FakeLogDao()
    private suspend fun log(): HabitLogEntity? = logs.get(1, today)

    @Test fun `sumar llega al objetivo y restar lo deshace`() = runTest {
        repeat(7) { assertFalse(logs.addAmount(1, today, 1, 8, now)) }
        assertEquals(LogStatus.PARTIAL, log()?.status)
        assertTrue(logs.addAmount(1, today, 1, 8, now))
        assertEquals(LogStatus.DONE, log()?.status)
        logs.addAmount(1, today, 2, 8, now)
        assertEquals(10, log()?.amount)
        logs.addAmount(1, today, -3, 8, now)
        assertEquals(LogStatus.PARTIAL, log()?.status)
        logs.addAmount(1, today, -50, 8, now)
        assertNull(log())
    }

    @Test fun `la nota sobrevive a las cantidades`() = runTest {
        logs.saveNote(1, today, "con limón", now, LogStatus.PARTIAL)
        assertEquals(LogStatus.PARTIAL, log()?.status)
        logs.addAmount(1, today, 8, 8, now)
        logs.setAmount(1, today, 0, 8, now)
        assertEquals("con limón", log()?.note)
        assertEquals(LogStatus.PARTIAL, log()?.status)
    }

    @Test fun `marcar entero desde el calendario anota el objetivo sin perder lo que sobraba`() = runTest {
        logs.addAmount(1, today, 3, 8, now)
        assertTrue(logs.toggleDone(1, today, now, 8))
        assertEquals(8, log()?.amount)
        assertFalse(logs.toggleDone(1, today, now, 8))
        assertNull(log())
    }

    @Test fun `sumar a un habito de si o no cumplido parte del objetivo`() = runTest {
        logs.setStatus(1, today, LogStatus.DONE, now) // de cuando aún no tenía cantidad
        logs.addAmount(1, today, 1, 8, now)
        assertEquals(9, log()?.amount)
    }

    @Test fun `recaida de ida y vuelta`() = runTest {
        assertFalse(logs.toggleRelapse(1, today, now))
        assertEquals(LogStatus.RELAPSED, log()?.status)
        assertTrue(logs.toggleRelapse(1, today, now))
        assertNull(log())
        logs.saveNote(1, today, "en la cena", now, LogStatus.DONE)
        logs.toggleRelapse(1, today, now)
        logs.toggleRelapse(1, today, now)
        assertEquals("en la cena", log()?.note)
    }

    // ------------------------------------------------------------------ Repetición

    private fun next(rule: RepeatRule, base: LocalDate, on: LocalDate = base, day: Int = base.dayOfMonth) =
        RepeatSchedule.next(rule, base, on, day)

    @Test fun `siguiente fecha de cada regla`() {
        val monday = LocalDate.of(2026, 12, 28)
        assertEquals(monday.plusDays(1), next(RepeatRule.DAILY, monday))
        assertEquals(LocalDate.of(2027, 1, 4), next(RepeatRule.WEEKDAYS, LocalDate.of(2027, 1, 1)))
        assertEquals(monday.plusDays(7), next(RepeatRule.WEEKLY, monday))
        assertEquals(LocalDate.of(2027, 12, 28), next(RepeatRule.YEARLY, monday))
    }

    @Test fun `el dia 31 baja en febrero y vuelve en marzo`() {
        val feb = next(RepeatRule.MONTHLY, LocalDate.of(2027, 1, 31))
        assertEquals(LocalDate.of(2027, 2, 28), feb)
        assertEquals(LocalDate.of(2027, 3, 31), next(RepeatRule.MONTHLY, feb, day = 31))
        assertEquals(LocalDate.of(2025, 2, 28), next(RepeatRule.YEARLY, LocalDate.of(2024, 2, 29)))
    }

    @Test fun `completar tarde no genera las atrasadas`() {
        assertEquals(LocalDate.of(2027, 1, 4), next(RepeatRule.WEEKLY, LocalDate.of(2026, 12, 7), on = today))
        assertEquals(LocalDate.of(2027, 1, 5), next(RepeatRule.MONTHLY, LocalDate.of(2026, 9, 5), on = today))
    }

    private val dao = FakeTaskDao()
    private val time = FixedTime(LocalDate.of(2027, 1, 31))
    private val repo = TaskRepositoryImpl(dao, time)
    private suspend fun rent() = repo.createTask(
        NewTask("Alquiler", time.day, TaskPriority.HIGH, listOf("Transferir", "Guardar recibo"), repeat = RepeatRule.MONTHLY),
    )

    @Test fun `al completarla nace la siguiente limpia`() = runTest {
        val id = rent()
        repo.setSubtaskCompleted(dao.subtasks.values.first { it.taskId == id }.id, true)
        val next = dao.getWithSubtasks(repo.complete(id)!!)!!
        assertEquals(LocalDate.of(2027, 2, 28), next.task.dueDate)
        assertEquals(31, next.task.repeatDay)
        assertEquals(listOf("Transferir", "Guardar recibo"), next.subtasks.map { it.title })
        assertTrue(next.subtasks.none { it.completed })
        assertNull(repo.complete(id)) // dos toques seguidos no crean dos
        assertEquals(2, dao.tasks.size)
    }

    @Test fun `desmarcar retira la siguiente solo si nadie la ha tocado`() = runTest {
        val id = rent()
        val next = repo.complete(id)!!
        assertEquals(next, repo.reopen(id))
        assertEquals(1, dao.tasks.size)

        val again = repo.complete(id)!!
        time.day = time.day.plusDays(1)
        repo.updateTask(again, TaskEdit("Alquiler nuevo", null, LocalDate.of(2027, 2, 28), TaskPriority.HIGH, true, RepeatRule.MONTHLY))
        assertNull(repo.reopen(id))
        assertNotNull(dao.tasks[again])
        assertNull(repo.complete(id)) // la siguiente ya existe
        assertEquals(2, dao.tasks.size)
        assertEquals(31, dao.tasks.getValue(again).repeatDay) // editar el título no cambia el día
    }

    @Test fun `posponer no mueve la serie`() = runTest {
        val id = rent()
        time.day = LocalDate.of(2027, 2, 3)
        repo.reschedule(id, LocalDate.of(2027, 2, 4))
        val next = dao.tasks.getValue(repo.complete(id)!!)
        assertEquals(LocalDate.of(2027, 2, 28), next.dueDate)
        assertNull(next.originalDueDate)
        assertEquals(0, next.rescheduleCount)
    }

    @Test fun `sin fecha no hay repeticion`() = runTest {
        val id = repo.createTask(NewTask("Algún día", null, repeat = RepeatRule.WEEKLY))
        assertNull(repo.complete(id))
    }
}
