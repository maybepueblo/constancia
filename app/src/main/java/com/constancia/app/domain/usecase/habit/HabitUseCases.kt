package com.constancia.app.domain.usecase.habit

import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.JustificationPolicy
import com.constancia.app.domain.model.LogStatus
import com.constancia.app.domain.repository.HabitRepository
import com.constancia.app.domain.repository.ReminderScheduler
import com.constancia.app.domain.usecase.stats.EvaluateMilestonesUseCase
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

class ObserveActiveHabitsUseCase @Inject constructor(private val repo: HabitRepository) {
    operator fun invoke(): Flow<List<Habit>> = repo.observeActiveHabits()
}

class ObserveHabitCategoriesUseCase @Inject constructor(private val repo: HabitRepository) {
    operator fun invoke(): Flow<List<String>> = repo.observeCategories()
}

class GetHabitUseCase @Inject constructor(private val repo: HabitRepository) {
    suspend operator fun invoke(id: Long): Habit? = repo.getHabit(id)
}

class ArchiveHabitUseCase @Inject constructor(
    private val repo: HabitRepository,
    private val reminders: ReminderScheduler,
) {
    suspend operator fun invoke(id: Long) {
        repo.archiveHabit(id)
        reminders.cancelHabit(id)
    }
}

class RestoreHabitUseCase @Inject constructor(
    private val repo: HabitRepository,
    private val reminders: ReminderScheduler,
) {
    suspend operator fun invoke(id: Long) {
        repo.restoreHabit(id)
        reminders.scheduleHabit(id)
    }
}

class ObserveArchivedHabitsUseCase @Inject constructor(private val repo: HabitRepository) {
    operator fun invoke(): Flow<List<Habit>> = repo.observeArchivedHabits()
}

sealed interface SaveHabitResult {
    data class Success(val habitId: Long) : SaveHabitResult
    data class Invalid(val error: HabitValidationError) : SaveHabitResult
}

enum class HabitValidationError { NAME_REQUIRED, DAYS_REQUIRED, INVALID_TIMES_PER_WEEK }

/** Crea (id == 0) o actualiza un hábito tras validarlo. */
class SaveHabitUseCase @Inject constructor(private val repo: HabitRepository) {
    suspend operator fun invoke(habit: Habit): SaveHabitResult {
        validate(habit)?.let { return SaveHabitResult.Invalid(it) }
        return if (habit.id == 0L) {
            SaveHabitResult.Success(repo.createHabit(habit))
        } else {
            repo.updateHabit(habit)
            SaveHabitResult.Success(habit.id)
        }
    }

    private fun validate(habit: Habit): HabitValidationError? = when {
        habit.name.isBlank() -> HabitValidationError.NAME_REQUIRED
        habit.frequency is HabitFrequency.SpecificDays && habit.frequency.days.isEmpty() ->
            HabitValidationError.DAYS_REQUIRED
        habit.frequency is HabitFrequency.TimesPerWeek &&
            habit.frequency.times !in 1..HabitFrequency.MAX_TIMES_PER_WEEK ->
            HabitValidationError.INVALID_TIMES_PER_WEEK
        else -> null
    }
}

/**
 * Marca/desmarca en un toque. Devuelve null si la fecha es futura (no permitido).
 * Tras marcar: evalúa hitos y retira la notificación pendiente de hoy, si la hay.
 */
class ToggleHabitUseCase @Inject constructor(
    private val repo: HabitRepository,
    private val time: TimeProvider,
    private val evaluateMilestones: EvaluateMilestonesUseCase,
    private val reminders: ReminderScheduler,
) {
    suspend operator fun invoke(habitId: Long, date: LocalDate): Boolean? {
        if (date.isAfter(time.today())) return null
        val done = repo.toggleDone(habitId, date)
        evaluateMilestones(habitId)
        if (done && date == time.today()) reminders.dismissHabitNotification(habitId)
        return done
    }
}

/** "Completar" desde la notificación: idempotente, nunca desmarca. */
class CompleteHabitTodayUseCase @Inject constructor(
    private val repo: HabitRepository,
    private val time: TimeProvider,
    private val evaluateMilestones: EvaluateMilestonesUseCase,
    private val reminders: ReminderScheduler,
) {
    suspend operator fun invoke(habitId: Long) {
        val today = time.today()
        if (repo.getLog(habitId, today)?.status != LogStatus.DONE) {
            repo.setStatus(habitId, today, LogStatus.DONE)
            evaluateMilestones(habitId)
        }
        reminders.dismissHabitNotification(habitId)
    }
}

/** Completar con nota o editar la nota de un día ya cumplido. */
class SaveHabitNoteUseCase @Inject constructor(
    private val repo: HabitRepository,
    private val time: TimeProvider,
    private val evaluateMilestones: EvaluateMilestonesUseCase,
) {
    suspend operator fun invoke(habitId: Long, date: LocalDate, note: String?): Boolean {
        if (date.isAfter(time.today())) return false
        repo.saveNote(habitId, date, note)
        evaluateMilestones(habitId)
        return true
    }
}

class GetRemainingJustificationsUseCase @Inject constructor(private val repo: HabitRepository) {
    suspend operator fun invoke(habitId: Long, date: LocalDate): Int {
        val used = repo.countJustifiedInMonth(habitId, YearMonth.from(date))
        return (JustificationPolicy.MAX_PER_MONTH - used).coerceAtLeast(0)
    }
}

sealed interface JustifyResult {
    data class Justified(val remainingThisMonth: Int) : JustifyResult
    data object LimitReached : JustifyResult
    data object FutureDate : JustifyResult
}

/**
 * Justifica un día (LogStatus.SKIPPED): no rompe la racha ni cuenta como fallo.
 * Límite: JustificationPolicy.MAX_PER_MONTH por hábito y mes natural del día justificado.
 */
class JustifyDayUseCase @Inject constructor(
    private val repo: HabitRepository,
    private val time: TimeProvider,
    private val remaining: GetRemainingJustificationsUseCase,
) {
    suspend operator fun invoke(habitId: Long, date: LocalDate): JustifyResult {
        if (date.isAfter(time.today())) return JustifyResult.FutureDate
        val current = repo.getLog(habitId, date)
        if (current?.status == LogStatus.SKIPPED) {
            return JustifyResult.Justified(remaining(habitId, date))
        }
        val left = remaining(habitId, date)
        if (left <= 0) return JustifyResult.LimitReached
        repo.setStatus(habitId, date, LogStatus.SKIPPED)
        return JustifyResult.Justified(left - 1)
    }
}

/** Quita la justificación: el día vuelve a "no cumplido" y se recupera el cupo. */
class RemoveJustificationUseCase @Inject constructor(private val repo: HabitRepository) {
    suspend operator fun invoke(habitId: Long, date: LocalDate) {
        if (repo.getLog(habitId, date)?.status == LogStatus.SKIPPED) {
            repo.clearLog(habitId, date)
        }
    }
}
