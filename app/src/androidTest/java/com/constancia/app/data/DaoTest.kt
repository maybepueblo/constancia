package com.constancia.app.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.constancia.app.core.time.DayOfWeekMask
import com.constancia.app.data.local.db.ConstanciaDatabase
import com.constancia.app.data.local.entity.HabitEntity
import com.constancia.app.data.local.entity.TaskEntity
import com.constancia.app.domain.model.FrequencyType
import com.constancia.app.domain.model.LogStatus
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DaoTest {

    private lateinit var db: ConstanciaDatabase
    private val now = Instant.parse("2026-11-26T10:00:00Z")
    private val today = LocalDate.of(2026, 11, 26) // jueves

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            ConstanciaDatabase::class.java,
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    private suspend fun insertHabit(
        type: FrequencyType = FrequencyType.DAILY,
        days: Set<DayOfWeek> = emptySet(),
    ): Long = db.habitDao().insert(
        HabitEntity(
            name = "Leer", iconKey = "local_library", colorArgb = 0, startDate = today.minusDays(10),
            frequencyType = type, daysOfWeek = days, createdAt = now, updatedAt = now,
        ),
    )

    @Test
    fun toggleDone_ciclo_completo_y_desde_justificado() = runTest {
        val id = insertHabit()
        val dao = db.habitLogDao()

        assertTrue(dao.toggleDone(id, today, now))
        assertFalse(dao.toggleDone(id, today, now))
        assertNull(dao.get(id, today))

        dao.setStatus(id, today, LogStatus.SKIPPED, now)
        assertTrue(dao.toggleDone(id, today, now))
        assertEquals(LogStatus.DONE, dao.get(id, today)?.status)
    }

    @Test
    fun saveNote_crea_registro_cumplido_si_no_existe() = runTest {
        val id = insertHabit()
        db.habitLogDao().saveNote(id, today, "30 páginas", now)
        val log = db.habitLogDao().get(id, today)
        assertEquals(LogStatus.DONE, log?.status)
        assertEquals("30 páginas", log?.note)
    }

    @Test
    fun countSkipped_por_rango() = runTest {
        val id = insertHabit()
        val dao = db.habitLogDao()
        dao.setStatus(id, today.minusDays(1), LogStatus.SKIPPED, now)
        dao.setStatus(id, today.minusDays(2), LogStatus.SKIPPED, now)
        dao.setStatus(id, today.minusDays(3), LogStatus.DONE, now)
        assertEquals(2, dao.countSkippedInRange(id, today.withDayOfMonth(1), today))
    }

    @Test
    fun observeScheduledOn_filtra_por_dia_de_la_semana() = runTest {
        insertHabit(FrequencyType.DAILY)
        insertHabit(FrequencyType.SPECIFIC_DAYS, setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY))
        insertHabit(FrequencyType.SPECIFIC_DAYS, setOf(DayOfWeek.FRIDAY))

        val thursday = db.habitDao().observeScheduledOn(today, DayOfWeekMask.bitOf(today.dayOfWeek)).first()
        assertEquals(2, thursday.size)
    }

    @Test
    fun rollOver_mueve_vencidas_y_conserva_fecha_original() = runTest {
        val dao = db.taskDao()
        val overdue = dao.insertTask(
            TaskEntity(title = "Vencida", dueDate = today.minusDays(2), createdAt = now, updatedAt = now),
        )
        dao.insertTask(
            TaskEntity(
                title = "Sin auto", dueDate = today.minusDays(1), autoReschedule = false,
                createdAt = now, updatedAt = now,
            ),
        )

        assertEquals(1, dao.rollOverOverdue(today, now))
        val moved = dao.observeWithSubtasks(overdue).first()!!.task
        assertEquals(today, moved.dueDate)
        assertEquals(today.minusDays(2), moved.originalDueDate)
        assertEquals(1, moved.rescheduleCount)
    }

    @Test
    fun insertWithSubtasks_y_borrado_en_cascada() = runTest {
        val dao = db.taskDao()
        val id = dao.insertWithSubtasks(
            TaskEntity(title = "Mudanza", dueDate = today, createdAt = now, updatedAt = now),
            listOf("Cajas", "Llamar a la agencia"),
        )
        assertEquals(listOf("Cajas", "Llamar a la agencia"), dao.observeWithSubtasks(id).first()!!.subtasks.map { it.title })
        dao.deleteTask(id)
        assertNull(dao.observeWithSubtasks(id).first())
    }
}
