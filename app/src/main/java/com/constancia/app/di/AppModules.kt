package com.constancia.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import com.constancia.app.core.time.SystemTimeProvider
import com.constancia.app.data.backup.BackupRepositoryImpl
import com.constancia.app.data.local.dao.BackupDao
import com.constancia.app.domain.repository.BackupRepository
import com.constancia.app.core.time.TimeProvider
import com.constancia.app.data.local.dao.HabitDao
import com.constancia.app.data.local.dao.HabitLogDao
import com.constancia.app.data.local.dao.MilestoneDao
import com.constancia.app.data.local.dao.ReminderDao
import com.constancia.app.data.local.dao.TaskDao
import com.constancia.app.data.local.datastore.UserPreferencesRepositoryImpl
import com.constancia.app.data.local.db.ConstanciaDatabase
import com.constancia.app.data.local.db.MIGRATION_1_2
import com.constancia.app.data.local.db.MIGRATION_2_3
import com.constancia.app.data.repository.HabitRepositoryImpl
import com.constancia.app.data.repository.MilestoneRepositoryImpl
import com.constancia.app.data.repository.ReminderRepositoryImpl
import com.constancia.app.data.repository.TaskRepositoryImpl
import com.constancia.app.domain.repository.HabitRepository
import com.constancia.app.domain.repository.MilestoneRepository
import com.constancia.app.domain.repository.ReminderRepository
import com.constancia.app.domain.repository.ReminderScheduler
import com.constancia.app.domain.repository.TaskRepository
import com.constancia.app.domain.repository.UserPreferencesRepository
import com.constancia.app.notification.AlarmReminderScheduler
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): ConstanciaDatabase =
        Room.databaseBuilder(context, ConstanciaDatabase::class.java, ConstanciaDatabase.NAME)
            // Sin fallbackToDestructiveMigration: el historial del usuario nunca se borra.
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()

    @Provides fun provideHabitDao(db: ConstanciaDatabase): HabitDao = db.habitDao()
    @Provides fun provideHabitLogDao(db: ConstanciaDatabase): HabitLogDao = db.habitLogDao()
    @Provides fun provideTaskDao(db: ConstanciaDatabase): TaskDao = db.taskDao()
    @Provides fun provideReminderDao(db: ConstanciaDatabase): ReminderDao = db.reminderDao()
    @Provides fun provideMilestoneDao(db: ConstanciaDatabase): MilestoneDao = db.milestoneDao()
    @Provides fun provideBackupDao(db: ConstanciaDatabase): BackupDao = db.backupDao()
}

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(name = "user_preferences")

@Module
@InstallIn(SingletonComponent::class)
object DataStoreModule {
    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        context.userPreferencesDataStore
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BindingsModule {
    @Binds @Singleton abstract fun bindTimeProvider(impl: SystemTimeProvider): TimeProvider
    @Binds abstract fun bindHabitRepository(impl: HabitRepositoryImpl): HabitRepository
    @Binds abstract fun bindTaskRepository(impl: TaskRepositoryImpl): TaskRepository
    @Binds abstract fun bindUserPreferencesRepository(impl: UserPreferencesRepositoryImpl): UserPreferencesRepository
    @Binds abstract fun bindMilestoneRepository(impl: MilestoneRepositoryImpl): MilestoneRepository
    @Binds abstract fun bindReminderRepository(impl: ReminderRepositoryImpl): ReminderRepository
    @Binds abstract fun bindReminderScheduler(impl: AlarmReminderScheduler): ReminderScheduler
    @Binds abstract fun bindBackupRepository(impl: BackupRepositoryImpl): BackupRepository
}
