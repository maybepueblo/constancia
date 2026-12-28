package com.constancia.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.constancia.app.data.local.entity.HabitEntity
import com.constancia.app.data.local.entity.HabitScheduleEntity
import com.constancia.app.data.local.relation.HabitWithLogs
import com.constancia.app.domain.model.FrequencyType
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek

@Dao
abstract class HabitDao {

    @Insert
    abstract suspend fun insert(habit: HabitEntity): Long

    @Update
    abstract suspend fun update(habit: HabitEntity)

    @Query("DELETE FROM habits WHERE id = :id")
    abstract suspend fun deleteById(id: Long)

    @Query("SELECT * FROM habits WHERE id = :id")
    abstract suspend fun getById(id: Long): HabitEntity?

    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY sort_order, created_at")
    abstract fun observeActive(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits WHERE archived = 1 ORDER BY archived_at DESC")
    abstract fun observeArchived(): Flow<List<HabitEntity>>

    @Query("UPDATE habits SET sort_order = :sortOrder WHERE id = :id")
    abstract suspend fun updateSortOrder(id: Long, sortOrder: Int)

    @Query("SELECT DISTINCT category FROM habits WHERE category IS NOT NULL AND archived = 0 ORDER BY category")
    abstract fun observeCategories(): Flow<List<String>>

    @Transaction
    @Query("SELECT * FROM habits WHERE id = :id")
    abstract fun observeWithLogs(id: Long): Flow<HabitWithLogs?>

    @Transaction
    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY sort_order, created_at")
    abstract fun observeActiveWithLogs(): Flow<List<HabitWithLogs>>

    @Transaction
    @Query("SELECT * FROM habits WHERE id = :id")
    abstract suspend fun getWithLogs(id: Long): HabitWithLogs?

    @Transaction
    @Query("SELECT * FROM habits WHERE archived = 0 ORDER BY sort_order, created_at")
    abstract suspend fun getActiveWithLogs(): List<HabitWithLogs>

    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM habits WHERE archived = 0")
    abstract suspend fun nextSortOrder(): Int

    /** Guarda el orden de la lista en una sola transacción. */
    @Transaction
    open suspend fun reorder(idsInOrder: List<Long>) {
        idsInOrder.forEachIndexed { index, id -> updateSortOrder(id, index) }
    }

    // ------------------------------------------------------------ Historial de frecuencias

    @Query("SELECT * FROM habit_schedules WHERE habit_id = :habitId ORDER BY effective_from")
    abstract suspend fun getSchedules(habitId: Long): List<HabitScheduleEntity>

    /** REPLACE sobre (habit_id, effective_from): el último cambio del día es el que vale. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun putSchedules(items: List<HabitScheduleEntity>)

    @Query(
        """
        UPDATE habit_schedules
        SET frequency_type = :type, days_of_week = :days, times_per_week = :times
        WHERE habit_id = :habitId AND paused = 0
        """,
    )
    abstract suspend fun rewriteSchedules(habitId: Long, type: FrequencyType, days: Set<DayOfWeek>, times: Int?)

    @Transaction
    open suspend fun updateWithSchedules(habit: HabitEntity, schedules: List<HabitScheduleEntity>) {
        update(habit)
        if (schedules.isNotEmpty()) putSchedules(schedules)
    }

    @Transaction
    open suspend fun updateRewritingPast(habit: HabitEntity) {
        update(habit)
        rewriteSchedules(habit.id, habit.frequencyType, habit.daysOfWeek, habit.timesPerWeek)
    }
}
