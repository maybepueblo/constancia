package com.constancia.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.constancia.app.data.local.entity.HabitLogEntity
import com.constancia.app.domain.model.JournalEntry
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
     * - DONE                  -> se elimina (desmarcar)
     * - Sin registro u otro   -> DONE (conserva la nota)
     * @param doneAmount cantidad que se anota al cumplirlo (objetivo del hábito); null si no lleva.
     */
    @Transaction
    open suspend fun toggleDone(habitId: Long, date: LocalDate, now: Instant, doneAmount: Int?): Boolean {
        if (get(habitId, date)?.status == LogStatus.DONE) {
            delete(habitId, date)
            return false
        }
        markDone(habitId, date, now, doneAmount)
        return true
    }

    @Transaction
    open suspend fun markDone(habitId: Long, date: LocalDate, now: Instant, doneAmount: Int?) {
        val existing = get(habitId, date)
        upsert(
            HabitLogEntity(
                habitId = habitId,
                date = date,
                status = LogStatus.DONE,
                note = existing?.note,
                loggedAt = now,
                amount = doneAmount?.let { maxOf(it, existing?.amount ?: 0) },
            ),
        )
    }

    /** Anota o quita una recaída. Devuelve true si el día queda limpio. */
    @Transaction
    open suspend fun toggleRelapse(habitId: Long, date: LocalDate, now: Instant): Boolean {
        val existing = get(habitId, date)
        if (existing?.status != LogStatus.RELAPSED) {
            setStatus(habitId, date, LogStatus.RELAPSED, now)
            return false
        }
        // Con nota se conserva el registro, ya como día limpio.
        if (existing.note == null) delete(habitId, date) else updateStatus(habitId, date, LogStatus.DONE, now)
        return true
    }

    /**
     * Suma (o resta) a la cantidad del día y ajusta el estado: DONE al llegar al objetivo, PARTIAL si
     * no. En una transacción, para que varios toques seguidos no se pisen. Devuelve si queda cumplido.
     */
    @Transaction
    open suspend fun addAmount(habitId: Long, date: LocalDate, delta: Int, target: Int, now: Instant): Boolean {
        val current = get(habitId, date)
        val before = current?.amount ?: if (current?.status == LogStatus.DONE) target else 0
        return setAmount(habitId, date, before + delta, target, now)
    }

    @Transaction
    open suspend fun setAmount(habitId: Long, date: LocalDate, amount: Int, target: Int, now: Instant): Boolean {
        val existing = get(habitId, date)
        val value = amount.coerceIn(0, MAX_AMOUNT)
        if (value == 0 && existing?.note == null) {
            if (existing != null && existing.status != LogStatus.SKIPPED) delete(habitId, date)
            return false
        }
        val status = when {
            value >= target -> LogStatus.DONE
            value == 0 && existing?.status == LogStatus.SKIPPED -> LogStatus.SKIPPED
            else -> LogStatus.PARTIAL
        }
        upsert(
            HabitLogEntity(
                habitId = habitId, date = date, status = status, note = existing?.note, loggedAt = now, amount = value,
            ),
        )
        return status == LogStatus.DONE
    }

    /** Fija el estado del día conservando la nota si ya existía registro. */
    @Transaction
    open suspend fun setStatus(habitId: Long, date: LocalDate, status: LogStatus, now: Instant) {
        if (updateStatus(habitId, date, status, now) == 0) {
            upsert(HabitLogEntity(habitId = habitId, date = date, status = status, loggedAt = now))
        }
    }

    /** Guarda la nota; si no había registro lo crea con [statusIfNew] ("completar con nota"). */
    @Transaction
    open suspend fun saveNote(habitId: Long, date: LocalDate, note: String?, now: Instant, statusIfNew: LogStatus) {
        if (updateNote(habitId, date, note) == 0) {
            upsert(HabitLogEntity(habitId = habitId, date = date, status = statusIfNew, note = note, loggedAt = now))
        }
    }

    /** Diario: todas las notas, también las de hábitos archivados, de más nueva a más antigua. */
    @Query(
        """
        SELECT l.habit_id AS habitId, h.name AS habitName, h.icon_key AS iconKey, h.color_argb AS colorArgb,
               l.date AS date, l.status AS status, l.note AS note
        FROM habit_logs l INNER JOIN habits h ON h.id = l.habit_id
        WHERE l.note IS NOT NULL AND l.note != ''
        ORDER BY l.date DESC, h.sort_order, h.id
        """,
    )
    abstract fun observeNotes(): Flow<List<JournalEntry>>

    /** Días justificados de un hábito en un rango (límite mensual). */
    @Query("SELECT COUNT(*) FROM habit_logs WHERE habit_id = :habitId AND status = 'SKIPPED' AND date BETWEEN :from AND :to")
    abstract suspend fun countSkippedInRange(habitId: Long, from: LocalDate, to: LocalDate): Int

    private companion object {
        const val MAX_AMOUNT = 1_000_000
    }
}
