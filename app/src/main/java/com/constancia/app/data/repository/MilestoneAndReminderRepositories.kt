package com.constancia.app.data.repository

import com.constancia.app.core.time.TimeProvider
import com.constancia.app.data.local.dao.MilestoneDao
import com.constancia.app.data.local.dao.ReminderDao
import com.constancia.app.data.local.entity.MilestoneEntity
import com.constancia.app.data.local.entity.ReminderEntity
import com.constancia.app.domain.model.Milestone
import com.constancia.app.domain.model.MilestoneType
import com.constancia.app.domain.model.Reminder
import com.constancia.app.domain.model.ReminderDraft
import com.constancia.app.domain.repository.MilestoneRepository
import com.constancia.app.domain.repository.ReminderRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject
import javax.inject.Singleton

private fun MilestoneEntity.toDomain() = Milestone(id, habitId, type, achievedOn, celebrated)

@Singleton
class MilestoneRepositoryImpl @Inject constructor(
    private val dao: MilestoneDao,
) : MilestoneRepository {

    override fun observeForHabit(habitId: Long): Flow<List<Milestone>> =
        dao.observeForHabit(habitId).map { list -> list.map { it.toDomain() } }

    override fun observeAll(): Flow<List<Milestone>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeUncelebrated(): Flow<List<Milestone>> =
        dao.observeUncelebrated().map { list -> list.map { it.toDomain() } }

    override suspend fun unlock(habitId: Long, type: MilestoneType, on: LocalDate): Boolean =
        dao.insertIfAbsent(MilestoneEntity(habitId = habitId, type = type, achievedOn = on)) != -1L

    override suspend fun markCelebrated(ids: List<Long>) {
        if (ids.isNotEmpty()) dao.markCelebratedAll(ids)
    }
}

private fun ReminderEntity.toDomain() = Reminder(
    id = id,
    habitId = habitId,
    taskId = taskId,
    time = time,
    days = daysOfWeek,
    enabled = enabled,
    snoozedUntil = snoozedUntil,
)

@Singleton
class ReminderRepositoryImpl @Inject constructor(
    private val dao: ReminderDao,
    private val time: TimeProvider,
) : ReminderRepository {

    override fun observeForHabit(habitId: Long): Flow<List<Reminder>> =
        dao.observeForHabit(habitId).map { list -> list.map { it.toDomain() } }

    override fun observeForTask(taskId: Long): Flow<List<Reminder>> =
        dao.observeForTask(taskId).map { list -> list.map { it.toDomain() } }

    override suspend fun getForHabit(habitId: Long): List<Reminder> = dao.getForHabit(habitId).map { it.toDomain() }
    override suspend fun getForTask(taskId: Long): List<Reminder> = dao.getForTask(taskId).map { it.toDomain() }
    override suspend fun getById(id: Long): Reminder? = dao.getById(id)?.toDomain()
    override suspend fun getAllEnabled(): List<Reminder> = dao.getAllEnabled().map { it.toDomain() }

    override suspend fun replaceForHabit(habitId: Long, drafts: List<ReminderDraft>): List<Long> {
        val old = dao.getForHabit(habitId).map { it.id }
        val now = time.now()
        dao.replaceForHabit(habitId, drafts.map { ReminderEntity.forHabit(habitId, it.time, it.days, now) })
        return old
    }

    override suspend fun replaceForTask(taskId: Long, times: List<LocalTime>): List<Long> {
        val old = dao.getForTask(taskId).map { it.id }
        val now = time.now()
        dao.replaceForTask(taskId, times.map { ReminderEntity.forTask(taskId, it, now) })
        return old
    }

    override suspend fun setSnoozedUntil(id: Long, until: Instant?) = dao.setSnoozedUntil(id, until)
}
