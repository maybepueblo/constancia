package com.constancia.app.domain.usecase.habit

import com.constancia.app.core.time.TimeProvider
import com.constancia.app.domain.model.Habit
import com.constancia.app.domain.model.HabitFrequency
import com.constancia.app.domain.model.HabitKind
import com.constancia.app.domain.model.HabitLog
import com.constancia.app.domain.model.JournalEntry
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

/** Borrado definitivo de un hábito archivado, con sus registros, notas e hitos. */
class DeleteHabitUseCase @Inject constructor(
    private val repo: HabitRepository,
    private val reminders: ReminderScheduler,
) {
    suspend operator fun invoke(id: Long) {
        reminders.cancelHabit(id)
        repo.deleteHabit(id)
    }
}

/** Mueve un hábito una posición arriba (-1) o abajo (+1) en la lista. */
class MoveHabitUseCase @Inject constructor(private val repo: HabitRepository) {
    suspend operator fun invoke(idsInOrder: List<Long>, id: Long, delta: Int) {
        val from = idsInOrder.indexOf(id)
        val to = from + delta
        if (from < 0 || to !in idsInOrder.indices) return
        repo.reorderHabits(idsInOrder.toMutableList().apply { add(to, removeAt(from)) })
    }
}

class ObserveArchivedHabitsUseCase @Inject constructor(private val repo: HabitRepository) {
    operator fun invoke(): Flow<List<Habit>> = repo.observeArchivedHabits()
}

sealed interface SaveHabitResult {
    data class Success(val habitId: Long) : SaveHabitResult
    data class Invalid(val error: HabitValidationError) : SaveHabitResult
}

enum class HabitValidationError { NAME_REQUIRED, DAYS_REQUIRED, INVALID_TIMES_PER_WEEK, TARGET_REQUIRED }

/** Crea (id == 0) o actualiza un hábito tras validarlo. */
class SaveHabitUseCase @Inject constructor(private val repo: HabitRepository) {
    /** @param applyToPast si cambia la frecuencia, aplicarla también al historial anterior. */
    suspend operator fun invoke(habit: Habit, applyToPast: Boolean = false): SaveHabitResult {
        validate(habit)?.let { return SaveHabitResult.Invalid(it) }
        // Lo que se evita, se evita todos los días.
        val clean = if (habit.kind == HabitKind.AVOID) habit.copy(frequency = HabitFrequency.Daily) else habit
        return if (clean.id == 0L) {
            SaveHabitResult.Success(repo.createHabit(clean))
        } else {
            repo.updateHabit(clean, applyToPast)
            SaveHabitResult.Success(clean.id)
        }
    }

    private fun validate(habit: Habit): HabitValidationError? = when {
        habit.name.isBlank() -> HabitValidationError.NAME_REQUIRED
        habit.frequency is HabitFrequency.SpecificDays && habit.frequency.days.isEmpty() ->
            HabitValidationError.DAYS_REQUIRED
        habit.frequency is HabitFrequency.TimesPerWeek &&
            habit.frequency.times !in 1..HabitFrequency.MAX_TIMES_PER_WEEK ->
            HabitValidationError.INVALID_TIMES_PER_WEEK
        habit.kind == HabitKind.COUNT && (habit.target ?: 0) !in 1..Habit.MAX_TARGET -> HabitValidationError.TARGET_REQUIRED
        habit.kind == HabitKind.TIME && (habit.target ?: 0) !in 1..Habit.MAX_MINUTES -> HabitValidationError.TARGET_REQUIRED
        else -> null
    }
}

/** @param lost registro con nota que se ha borrado al desmarcar, para poder deshacer; null si no hay. */
data class ToggleResult(val done: Boolean, val lost: HabitLog?)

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
    suspend operator fun invoke(habitId: Long, date: LocalDate): ToggleResult? {
        if (date.isAfter(time.today())) return null
        val previous = repo.getLog(habitId, date)
        val done = repo.toggleDone(habitId, date)
        evaluateMilestones(habitId)
        if (done && date == time.today()) reminders.dismissHabitNotification(habitId)
        val lost = previous?.takeIf { !it.note.isNullOrBlank() && repo.getLog(habitId, date) == null }
        return ToggleResult(done, lost)
    }
}

/** Deshace un desmarcado: repone el registro con su nota. */
class RestoreLogUseCase @Inject constructor(private val repo: HabitRepository) {
    suspend operator fun invoke(log: HabitLog) = repo.putLog(log)
}

/** "Completar" desde la notificación: idempotente, nunca desmarca. */
class CompleteHabitTodayUseCase @Inject constructor(
    private val repo: HabitRepository,
    private val time: TimeProvider,
    private val evaluateMilestones: EvaluateMilestonesUseCase,
    private val reminders: ReminderScheduler,
) {
    suspend operator fun invoke(habitId: Long) {
        if (repo.markDone(habitId, time.today())) evaluateMilestones(habitId)
        reminders.dismissHabitNotification(habitId)
    }
}

/** Suma o fija la cantidad de un día (vasos, páginas, minutos). */
class LogAmountUseCase @Inject constructor(
    private val repo: HabitRepository,
    private val time: TimeProvider,
    private val evaluateMilestones: EvaluateMilestonesUseCase,
    private val reminders: ReminderScheduler,
) {
    /** Devuelve true si el día queda cumplido. */
    suspend fun add(habitId: Long, date: LocalDate, delta: Int): Boolean =
        apply(habitId, date) { repo.addAmount(habitId, date, delta) }

    suspend fun set(habitId: Long, date: LocalDate, amount: Int): Boolean =
        apply(habitId, date) { repo.setAmount(habitId, date, amount) }

    private suspend fun apply(habitId: Long, date: LocalDate, change: suspend () -> Boolean): Boolean {
        if (date.isAfter(time.today())) return false
        val done = change()
        if (done) {
            evaluateMilestones(habitId)
            if (date == time.today()) reminders.dismissHabitNotification(habitId)
        }
        return done
    }
}

class ObserveJournalUseCase @Inject constructor(private val repo: HabitRepository) {
    operator fun invoke(): Flow<List<JournalEntry>> = repo.observeJournal()
}

/** Completar con nota, o editar la nota de un día ya cumplido o justificado (conserva su estado). */
class SaveHabitNoteUseCase @Inject constructor(
    private val repo: HabitRepository,
    private val time: TimeProvider,
    private val evaluateMilestones: EvaluateMilestonesUseCase,
    private val reminders: ReminderScheduler,
) {
    suspend operator fun invoke(habitId: Long, date: LocalDate, note: String?): Boolean {
        if (date.isAfter(time.today())) return false
        repo.saveNote(habitId, date, note)
        evaluateMilestones(habitId)
        val done = repo.getLog(habitId, date)?.status == LogStatus.DONE
        if (done && date == time.today()) reminders.dismissHabitNotification(habitId)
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
    private val evaluateMilestones: EvaluateMilestonesUseCase,
    private val reminders: ReminderScheduler,
) {
    /** @param note motivo opcional (p. ej. "gripe"). */
    suspend operator fun invoke(habitId: Long, date: LocalDate, note: String? = null): JustifyResult {
        if (date.isAfter(time.today())) return JustifyResult.FutureDate
        val current = repo.getLog(habitId, date)
        if (current?.status == LogStatus.SKIPPED) {
            return JustifyResult.Justified(remaining(habitId, date))
        }
        val left = remaining(habitId, date)
        if (left <= 0) return JustifyResult.LimitReached
        repo.setStatus(habitId, date, LogStatus.SKIPPED)
        if (!note.isNullOrBlank()) repo.saveNote(habitId, date, note)
        // Justificar un día pasado puede unir dos rachas y alcanzar un hito.
        evaluateMilestones(habitId)
        if (date == time.today()) reminders.dismissHabitNotification(habitId)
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
