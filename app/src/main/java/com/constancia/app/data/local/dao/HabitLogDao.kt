package com.constancia.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.constancia.app.data.local.entity.HabitLogEntity
import com.constancia.app.data.local.relation.DailyCompletionCount
import com.constancia.app.domain.model.LogStatus
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

@Dao
abstract class HabitLogDao {

    /** REPLACE sobre el índice único (habit_id, date): un único registro por día. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun upsert(log: HabitLogEntity): Long

    @Query("SELECT * FROM habit_logs WHERE habit_id = :habitId AND date = :date")
    abstract suspend fun get(habitId: Long, date: LocalDate): HabitLogEntity?

    @Query("DELETE FROM habit_logs WHERE habit_id = :habitId AND date = :date")
    abstract suspend fun delete(habitId: Long, date: LocalDate): Int

    @Query("UPDATE habit_logs SET note = :note WHERE habit_id = :habitId AND date = :date")
    abstract suspend fun updateNote(habitId: Long, date: LocalDate, note: String?): Int

    @Query("UPDATE habit_logs SET status = :status, logged_at = :now WHERE habit_id = :habitId AND date = :date")
    abstract suspend fun updateStatus(habitId: Long, date: LocalDate, status: LogStatus, now: Instant): Int

    /**
     * Registro en un toque. Devuelve true si el hábito queda cumplido.
     * - Sin registro      -> DONE
     * - DONE              -> se elimina (desmarcar)
     * - SKIPPED (justif.) -> DONE (al final sí se hizo; conserva la nota)
     */
    @Transaction
    open suspend fun toggleDone(habitId: Long, date: LocalDate, now: Instant): Boolean {
        val existing = get(habitId, date)
        return when (existing?.status) {
            null -> {
                upsert(HabitLogEntity(habitId = habitId, date = date, status = LogStatus.DONE, loggedAt = now))
                true
            }
            LogStatus.DONE -> {
                delete(habitId, date)
                false
            }
            LogStatus.SKIPPED -> {
                updateStatus(habitId, date, LogStatus.DONE, now)
                true
            }
        }
    }

    /** Fija el estado del día conservando la nota si ya existía registro. */
    @Transaction
    open suspend fun setStatus(habitId: Long, date: LocalDate, status: LogStatus, now: Instant) {
        if (updateStatus(habitId, date, status, now) == 0) {
            upsert(HabitLogEntity(habitId = habitId, date = date, status = status, loggedAt = now))
        }
    }

    /** Guarda la nota; si no había registro lo crea como DONE ("completar con nota"). */
    @Transaction
    open suspend fun saveNote(habitId: Long, date: LocalDate, note: String?, now: Instant) {
        if (updateNote(habitId, date, note) == 0) {
            upsert(HabitLogEntity(habitId = habitId, date = date, status = LogStatus.DONE, note = note, loggedAt = now))
        }
    }

    /** Días justificados de un hábito en un rango (límite mensual). */
    @Query("SELECT COUNT(*) FROM habit_logs WHERE habit_id = :habitId AND status = 'SKIPPED' AND date BETWEEN :from AND :to")
    abstract suspend fun countSkippedInRange(habitId: Long, from: LocalDate, to: LocalDate): Int

    /** Logs de todos los hábitos para un día. */
    @Query("SELECT * FROM habit_logs WHERE date = :date")
    abstract fun observeForDate(date: LocalDate): Flow<List<HabitLogEntity>>

    /** Logs globales en rango: progreso semanal (TIMES_PER_WEEK), evolución mensual. */
    @Query("SELECT * FROM habit_logs WHERE date BETWEEN :from AND :to")
    abstract fun observeInRange(from: LocalDate, to: LocalDate): Flow<List<HabitLogEntity>>

    /** Calendario mensual de un hábito. */
    @Query("SELECT * FROM habit_logs WHERE habit_id = :habitId AND date BETWEEN :from AND :to ORDER BY date")
    abstract fun observeForHabitInRange(habitId: Long, from: LocalDate, to: LocalDate): Flow<List<HabitLogEntity>>

    /** Historial completo de un hábito, para rachas y consistencia (Fase 2). */
    @Query("SELECT * FROM habit_logs WHERE habit_id = :habitId ORDER BY date")
    abstract suspend fun getAllForHabit(habitId: Long): List<HabitLogEntity>

    /** Heatmap global: nº de hábitos cumplidos por día. */
    @Query(
        """
        SELECT date, COUNT(*) AS count
        FROM habit_logs
        WHERE status = 'DONE' AND date BETWEEN :from AND :to
        GROUP BY date
        ORDER BY date
        """,
    )
    abstract fun observeDailyCompletionCounts(from: LocalDate, to: LocalDate): Flow<List<DailyCompletionCount>>
}
