package com.constancia.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.constancia.app.data.local.entity.MilestoneEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MilestoneDao {

    /** IGNORE sobre (habit_id, type): devuelve -1 si el hito ya estaba desbloqueado. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(milestone: MilestoneEntity): Long

    @Query("SELECT * FROM milestones WHERE habit_id = :habitId ORDER BY achieved_on")
    fun observeForHabit(habitId: Long): Flow<List<MilestoneEntity>>

    @Query("SELECT * FROM milestones ORDER BY achieved_on DESC")
    fun observeAll(): Flow<List<MilestoneEntity>>

    /** Hitos pendientes de celebrar (animación + háptica la próxima vez que se abra Hoy/Progreso). */
    @Query("SELECT * FROM milestones WHERE celebrated = 0 ORDER BY achieved_on")
    fun observeUncelebrated(): Flow<List<MilestoneEntity>>

    @Query("UPDATE milestones SET celebrated = 1 WHERE id = :id")
    suspend fun markCelebrated(id: Long)

    @Query("UPDATE milestones SET celebrated = 1 WHERE id IN (:ids)")
    suspend fun markCelebratedAll(ids: List<Long>)
}
