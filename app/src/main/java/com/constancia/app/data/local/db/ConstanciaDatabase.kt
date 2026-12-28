package com.constancia.app.data.local.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.constancia.app.data.local.dao.BackupDao
import com.constancia.app.data.local.dao.HabitDao
import com.constancia.app.data.local.dao.HabitLogDao
import com.constancia.app.data.local.dao.MilestoneDao
import com.constancia.app.data.local.dao.ReminderDao
import com.constancia.app.data.local.dao.TaskDao
import com.constancia.app.data.local.entity.HabitEntity
import com.constancia.app.data.local.entity.HabitLogEntity
import com.constancia.app.data.local.entity.HabitScheduleEntity
import com.constancia.app.data.local.entity.MilestoneEntity
import com.constancia.app.data.local.entity.ReminderEntity
import com.constancia.app.data.local.entity.SubtaskEntity
import com.constancia.app.data.local.entity.TaskEntity

/**
 * exportSchema = true: el JSON de cada versión se guarda en app/schemas (ksp arg room.schemaLocation)
 * para poder escribir y testear migraciones. El historial es el activo más valioso de la app:
 * nunca se usará fallbackToDestructiveMigration en release.
 */
@Database(
    entities = [
        HabitEntity::class,
        HabitLogEntity::class,
        HabitScheduleEntity::class,
        TaskEntity::class,
        SubtaskEntity::class,
        ReminderEntity::class,
        MilestoneEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class ConstanciaDatabase : RoomDatabase() {
    abstract fun habitDao(): HabitDao
    abstract fun habitLogDao(): HabitLogDao
    abstract fun taskDao(): TaskDao
    abstract fun reminderDao(): ReminderDao
    abstract fun milestoneDao(): MilestoneDao
    abstract fun backupDao(): BackupDao

    companion object {
        const val NAME = "constancia.db"
    }
}
