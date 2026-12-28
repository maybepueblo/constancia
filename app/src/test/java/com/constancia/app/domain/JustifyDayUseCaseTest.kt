package com.constancia.app.domain

import com.constancia.app.domain.model.JustificationPolicy
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.usecase.habit.GetRemainingJustificationsUseCase
import com.constancia.app.domain.usecase.habit.JustifyDayUseCase
import com.constancia.app.domain.usecase.habit.JustifyResult
import com.constancia.app.domain.usecase.habit.RemoveJustificationUseCase
import com.constancia.app.domain.usecase.stats.EvaluateMilestonesUseCase
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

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
        justify = JustifyDayUseCase(
            repo,
            time,
            GetRemainingJustificationsUseCase(repo),
            EvaluateMilestonesUseCase(repo, FakeMilestones(), time),
            FakeScheduler(),
        )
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
    fun `se puede anotar el motivo`() = runTest {
        justify(habitId, today, "gripe")
        val log = repo.getLog(habitId, today)
        assertEquals(LogStatus.SKIPPED, log?.status)
        assertEquals("gripe", log?.note)
    }

    @Test
    fun `quitar justificacion no borra un dia cumplido`() = runTest {
        repo.setStatus(habitId, today, LogStatus.DONE)
        remove(habitId, today)
        assertEquals(LogStatus.DONE, repo.getLog(habitId, today)?.status)
    }
}
