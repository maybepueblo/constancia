package com.constancia.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.constancia.app.data.local.entity.HabitEntity
import com.constancia.app.data.local.relation.HabitWithLogs
import com.constancia.app.data.local.relation.HabitWithMilestones
import com.constancia.app.data.local.relation.HabitWithReminders
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

@Dao
interface HabitDao {

    @Insert
    suspend fun insert(habit: HabitEntity): Long

    @Update
    suspend fun update(habit: HabitEntity)

    @Query("DELETE FROM habits WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun getById(id: Long): HabitEntity?

    @Query("SELECT * FROM habits WHERE id = :id")
    fun observeById(id: Long): Flow<HabitEntity?>

    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY sort_order, created_at")
    fun observeActive(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE archived = 1 ORDER BY archived_at DESC")
    fun observeArchived(): Flow<List<HabitEntity>>

    /**
     * Hábitos programados para un día (pantalla Hoy).
     * - DAILY y TIMES_PER_WEEK aparecen siempre (los semanales muestran "2/3 esta semana").
     * - SPECIFIC_DAYS solo si el bit del día está activo: dayBit = DayOfWeekMask.bitOf(date.dayOfWeek).
     */
    @Query(
        """
        SELECT * FROM habits
        WHERE archived = 0
          AND start_date <= :date
          AND (
                frequency_type IN ('DAILY', 'TIMES_PER_WEEK')
             OR (frequency_type = 'SPECIFIC_DAYS' AND (days_of_week & :dayBit) != 0)
          )
        ORDER BY sort_order, created_at
        """,
    )
    fun observeScheduledOn(date: LocalDate, dayBit: Int): Flow<List<HabitEntity>>

    @Query(
        """
        UPDATE habits
        SET archived = :archived, archived_at = :archivedAt, updated_at = :updatedAt
        WHERE id = :id
        """,
    )
    suspend fun setArchived(id: Long, archived: Boolean, archivedAt: Instant?, updatedAt: Instant)

    @Query("UPDATE habits SET sort_order = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    @Query("SELECT DISTINCT category FROM habits WHERE category IS NOT NULL AND archived = 0 ORDER BY category")
    fun observeCategories(): Flow<List<String>>

    @Transaction
    @Query("SELECT * FROM habits WHERE id = :id")
    fun observeWithLogs(id: Long): Flow<HabitWithLogs?>

    @Transaction
    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY sort_order, created_at")
    fun observeActiveWithLogs(): Flow<List<HabitWithLogs>>

    @Transaction
    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun getWithReminders(id: Long): HabitWithReminders?

    @Transaction
    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun getWithLogs(id: Long): HabitWithLogs?

    @Transaction
    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY sort_order, created_at")
    suspend fun getActiveWithLogs(): List<HabitWithLogs>

    @Transaction
    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY sort_order, created_at")
    fun observeActiveWithMilestones(): Flow<List<HabitWithMilestones>>
}
