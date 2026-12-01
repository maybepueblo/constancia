package com.constancia.app.domain

import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.NextTrigger
import com.constancia.app.domain.model.Reminder
import com.constancia.app.domain.model.Task
import com.constancia.app.domain.model.TaskPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class NextTriggerTest {

    private val zone = ZoneId.of("Europe/Madrid")
    // Jueves 26/11/2026 a las 10:00
    private val now = ZonedDateTime.of(2026, 11, 26, 10, 0, 0, 0, zone)

    private fun habit(frequency: HabitFrequency = HabitFrequency.Daily, start: LocalDate = LocalDate.of(2026, 1, 1)) =
        Habit(id = 1, name = "H", iconKey = "x", colorArgb = 0, startDate = start, frequency = frequency)

    @Test fun `hoy si la hora no ha pasado`() {
        val r = Reminder(id = 1, habitId = 1, time = LocalTime.of(20, 0))
        assertEquals(now.withHour(20), NextTrigger.forHabit(r, habit(), now))
    }

    @Test fun `manana si la hora ya paso`() {
        val r = Reminder(id = 1, habitId = 1, time = LocalTime.of(8, 0))
        assertEquals(now.plusDays(1).withHour(8), NextTrigger.forHabit(r, habit(), now))
    }

    @Test fun `solo dias programados del habito`() {
        val r = Reminder(id = 1, habitId = 1, time = LocalTime.of(8, 0))
        val h = habit(HabitFrequency.SpecificDays(setOf(MONDAY, WEDNESDAY, FRIDAY)))
        // Jueves pasado las 8 -> viernes 27 a las 8
        assertEquals(ZonedDateTime.of(2026, 11, 27, 8, 0, 0, 0, zone), NextTrigger.forHabit(r, h, now))
    }

    @Test fun `respeta los dias activos del recordatorio`() {
        val r = Reminder(id = 1, habitId = 1, time = LocalTime.of(8, 0), days = setOf(MONDAY))
        assertEquals(ZonedDateTime.of(2026, 11, 30, 8, 0, 0, 0, zone), NextTrigger.forHabit(r, habit(), now))
    }

    @Test fun `no antes de la fecha de inicio ni si esta archivado`() {
        val r = Reminder(id = 1, habitId = 1, time = LocalTime.of(9, 0))
        assertEquals(
            ZonedDateTime.of(2026, 12, 3, 9, 0, 0, 0, zone),
            NextTrigger.forHabit(r, habit(start = LocalDate.of(2026, 12, 3)), now),
        )
        assertNull(NextTrigger.forHabit(r, habit().copy(archived = true), now))
    }

    @Test fun `posponer adelanta la siguiente alarma`() {
        val r = Reminder(id = 1, habitId = 1, time = LocalTime.of(8, 0), snoozedUntil = now.plusHours(1).toInstant())
        assertEquals(now.plusHours(1), NextTrigger.forHabit(r, habit(), now))
    }

    @Test fun `tareas suenan el dia de su fecha y no si estan completadas`() {
        val task = Task(1, "T", null, LocalDate.of(2026, 11, 27), TaskPriority.MEDIUM, false, null, true, 0, emptyList())
        val r = Reminder(id = 2, taskId = 1, time = LocalTime.of(9, 30))
        assertEquals(ZonedDateTime.of(2026, 11, 27, 9, 30, 0, 0, zone), NextTrigger.forTask(r, task, now))
        assertNull(NextTrigger.forTask(r, task.copy(completed = true), now))
        assertNull(NextTrigger.forTask(r.copy(time = LocalTime.of(9, 0)), task.copy(dueDate = LocalDate.of(2026, 11, 26)), now))
    }
}
