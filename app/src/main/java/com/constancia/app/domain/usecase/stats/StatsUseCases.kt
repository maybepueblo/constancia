package com.constancia.app.domain.usecase.stats

import com.constancia.app.core.time.TimeProvider
import com.constancia.app.core.time.observeToday
import com.constancia.app.domain.model.Milestone
import com.constancia.app.domain.model.MilestoneCelebration
import com.constancia.app.domain.repository.HabitRepository
import com.constancia.app.domain.repository.MilestoneRepository
import com.constancia.app.domain.stats.GlobalStreak
import com.constancia.app.domain.stats.GlobalStreakCalculator
import com.constancia.app.domain.stats.HabitHistory
import com.constancia.app.domain.stats.HabitStats
import com.constancia.app.domain.stats.HabitStatsCalculator
import com.constancia.app.domain.stats.HeatCell
import com.constancia.app.domain.stats.MilestoneRules
import com.constancia.app.domain.stats.ProgressCalculator
import com.constancia.app.domain.stats.ProgressSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

data class HabitDetail(
    val today: LocalDate,
    val history: HabitHistory,
    val stats: HabitStats,
    /** Últimas 26 semanas del hábito. */
    val heatmap: List<HeatCell>,
    val milestones: List<Milestone>,
)

data class ProgressData(
    val summary: ProgressSummary,
    val milestones: List<Milestone>,
)

class ObserveHabitDetailUseCase @Inject constructor(
    private val habits: HabitRepository,
    private val milestones: MilestoneRepository,
    private val time: TimeProvider,
) {
    operator fun invoke(habitId: Long): Flow<HabitDetail?> =
        combine(
            habits.observeHistory(habitId),
            milestones.observeForHabit(habitId),
            time.observeToday(),
        ) { history, unlocked, today ->
            history ?: return@combine null
            val heatFrom = HabitStatsCalculator.weekStart(today).minusWeeks(25)
            HabitDetail(
                today = today,
                history = history,
                stats = HabitStatsCalculator.compute(history, today),
                heatmap = ProgressCalculator.habitHeatmap(history, heatFrom, today),
                milestones = unlocked,
            )
        }.flowOn(Dispatchers.Default)
}

class ObserveProgressUseCase @Inject constructor(
    private val habits: HabitRepository,
    private val milestones: MilestoneRepository,
    private val time: TimeProvider,
) {
    operator fun invoke(): Flow<ProgressData> =
        combine(
            habits.observeActiveHistories(),
            milestones.observeAll(),
            time.observeToday(),
        ) { histories, unlocked, today ->
            val activeIds = histories.map { it.habit.id }.toSet()
            ProgressData(
                summary = ProgressCalculator.summary(histories, today),
                milestones = unlocked.filter { it.habitId in activeIds },
            )
        }.flowOn(Dispatchers.Default)
}

/** Racha global: días seguidos cumpliendo todo lo programado. La misma que enseña el widget. */
class ObserveGlobalStreakUseCase @Inject constructor(private val habits: HabitRepository) {
    operator fun invoke(today: LocalDate): Flow<GlobalStreak> =
        habits.observeActiveHistories()
            .map { GlobalStreakCalculator.compute(it, today) }
            .distinctUntilChanged()
            .flowOn(Dispatchers.Default)
}

/**
 * Desbloquea los hitos alcanzados por la racha actual. Se llama tras cada registro, al abrir la app
 * y desde el mantenimiento diario. Idempotente (índice único por hábito y tipo).
 * @return nº de hitos nuevos.
 */
class EvaluateMilestonesUseCase @Inject constructor(
    private val habits: HabitRepository,
    private val milestones: MilestoneRepository,
    private val time: TimeProvider,
) {
    suspend operator fun invoke(habitId: Long): Int {
        val history = habits.getHistory(habitId) ?: return 0
        if (history.habit.archived) return 0
        return evaluate(history)
    }

    suspend fun all(): Int = habits.getActiveHistories().sumOf { evaluate(it) }

    private suspend fun evaluate(history: HabitHistory): Int {
        val today = time.today()
        val byDate = history.statuses(today)
        val streakDays = HabitStatsCalculator.streak(history.habit, byDate, today, history.schedule).currentDays
        return MilestoneRules.reached(streakDays).count { type ->
            milestones.unlock(history.habit.id, type, today)
        }
    }
}

/** Celebraciones pendientes: un elemento por hábito con su hito más alto. */
class ObservePendingCelebrationsUseCase @Inject constructor(
    private val habits: HabitRepository,
    private val milestones: MilestoneRepository,
) {
    operator fun invoke(): Flow<List<MilestoneCelebration>> =
        combine(milestones.observeUncelebrated(), habits.observeActiveHabits()) { pending, active ->
            val byId = active.associateBy { it.id }
            pending.groupBy { it.habitId }.mapNotNull { (habitId, list) ->
                val habit = byId[habitId] ?: return@mapNotNull null
                MilestoneCelebration(
                    habit = habit,
                    milestone = list.maxBy { it.type.thresholdDays },
                    pendingIds = list.map { it.id },
                )
            }
        }
}

class MarkMilestonesCelebratedUseCase @Inject constructor(private val milestones: MilestoneRepository) {
    suspend operator fun invoke(ids: List<Long>) = milestones.markCelebrated(ids)
}
