package com.constancia.app.data.backup

import com.constancia.app.core.time.TimeProvider
import com.constancia.app.data.local.dao.BackupDao
import com.constancia.app.data.mapper.toDomain
import com.constancia.app.domain.model.ThemeColors
import com.constancia.app.domain.model.ThemeMode
import com.constancia.app.domain.model.ThemePreset
import com.constancia.app.domain.repository.BackupInspection
import com.constancia.app.domain.repository.BackupRepository
import com.constancia.app.domain.repository.BackupSummary
import com.constancia.app.domain.repository.ImportResult
import com.constancia.app.domain.repository.UserPreferencesRepository
import com.constancia.app.domain.stats.HabitHistory
import com.constancia.app.domain.stats.HabitStatsCalculator
import com.constancia.app.domain.stats.ProgressCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupRepositoryImpl @Inject constructor(
    private val dao: BackupDao,
    private val preferences: UserPreferencesRepository,
    private val time: TimeProvider,
) : BackupRepository {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true // copias de versiones futuras con campos nuevos
        encodeDefaults = true
    }

    private suspend fun snapshot(): BackupFile {
        val prefs = preferences.preferences.first()
        return BackupFile(
            exportedAt = time.now().toString(),
            habits = dao.habits().map { it.toDto() },
            logs = dao.logs().map { it.toDto() },
            schedules = dao.schedules().map { it.toDto() },
            tasks = dao.tasks().map { it.toDto() },
            subtasks = dao.subtasks().map { it.toDto() },
            reminders = dao.reminders().map { it.toDto() },
            milestones = dao.milestones().map { it.toDto() },
            preferences = PreferencesDto(
                themeMode = prefs.themeMode.name,
                dynamicColor = prefs.dynamicColor,
                autoRescheduleByDefault = prefs.autoRescheduleByDefault,
                themePreset = prefs.themePreset.name,
                themeColors = prefs.customColors.toList(),
                weeklySummary = prefs.weeklySummary,
            ),
        )
    }

    // Cifrar, descifrar y leer JSON es trabajo pesado: nunca en el hilo de la interfaz.
    override suspend fun exportBackup(password: String?): ByteArray = withContext(Dispatchers.Default) {
        val bytes = json.encodeToString(BackupFile.serializer(), snapshot()).toByteArray(Charsets.UTF_8)
        if (password.isNullOrEmpty()) bytes else BackupCrypto.encrypt(bytes, password.toCharArray())
    }

    private sealed interface Parsed {
        data class Ok(val file: BackupFile) : Parsed
        data object NeedsPassword : Parsed
        data object WrongPassword : Parsed
        data object Invalid : Parsed
        data object Newer : Parsed
    }

    private suspend fun parse(bytes: ByteArray, password: String?): Parsed =
        withContext(Dispatchers.Default) { parseBlocking(bytes, password) }

    private fun parseBlocking(bytes: ByteArray, password: String?): Parsed {
        val plain = if (BackupCrypto.isEncrypted(bytes)) {
            if (password.isNullOrEmpty()) return Parsed.NeedsPassword
            try {
                BackupCrypto.decrypt(bytes, password.toCharArray())
            } catch (_: WrongPasswordException) {
                return Parsed.WrongPassword
            }
        } else {
            bytes
        }
        val file = try {
            json.decodeFromString(BackupFile.serializer(), plain.toString(Charsets.UTF_8))
        } catch (_: Exception) {
            return Parsed.Invalid
        }
        if (file.format != BackupFile.FORMAT) return Parsed.Invalid
        if (file.version > BackupFile.VERSION) return Parsed.Newer
        return Parsed.Ok(file)
    }

    private fun BackupFile.summary() = BackupSummary(habits.size, logs.size, tasks.size, exportedAt)

    override suspend fun inspect(bytes: ByteArray, password: String?): BackupInspection =
        when (val parsed = parse(bytes, password)) {
            is Parsed.Ok -> BackupInspection.Valid(parsed.file.summary())
            Parsed.NeedsPassword, Parsed.WrongPassword -> BackupInspection.NeedsPassword
            Parsed.Invalid -> BackupInspection.Invalid
            Parsed.Newer -> BackupInspection.NewerVersion
        }

    override suspend fun importBackup(bytes: ByteArray, password: String?): ImportResult {
        val file = when (val parsed = parse(bytes, password)) {
            is Parsed.Ok -> parsed.file
            Parsed.NeedsPassword, Parsed.WrongPassword -> return ImportResult.WrongPassword
            Parsed.Invalid -> return ImportResult.InvalidFile
            Parsed.Newer -> return ImportResult.NewerVersion
        }
        try {
            // Se valida todo ANTES de tocar la base de datos.
            val habits = file.habits.map { it.toEntity() }
            val habitIds = habits.map { it.id }.toSet()
            val tasks = file.tasks.map { it.toEntity() }
            val taskIds = tasks.map { it.id }.toSet()
            dao.replaceAll(
                habits = habits,
                logs = file.logs.filter { it.habitId in habitIds }.map { it.toEntity() },
                schedules = file.schedules.filter { it.habitId in habitIds }.map { it.toEntity() },
                tasks = tasks,
                subtasks = file.subtasks.filter { it.taskId in taskIds }.map { it.toEntity() },
                reminders = file.reminders
                    .filter { r ->
                        val ownedByHabit = r.habitId?.let { it in habitIds } ?: false
                        val ownedByTask = r.taskId?.let { it in taskIds } ?: false
                        ownedByHabit != ownedByTask
                    }
                    .map { it.toEntity() },
                milestones = file.milestones.filter { it.habitId in habitIds }.map { it.toEntity() },
            )
        } catch (_: Exception) {
            return ImportResult.InvalidFile
        }
        file.preferences?.let { p ->
            ThemeMode.entries.firstOrNull { it.name == p.themeMode }?.let { preferences.setThemeMode(it) }
            preferences.setAutoRescheduleByDefault(p.autoRescheduleByDefault)
            preferences.setWeeklySummary(p.weeklySummary)
            val preset = p.themePreset?.let { name -> ThemePreset.entries.firstOrNull { it.name == name } }
            val colors = p.themeColors?.let(ThemeColors::fromList)
            when {
                preset == ThemePreset.CUSTOM && colors != null -> preferences.setCustomTheme(colors)
                preset != null && preset != ThemePreset.CUSTOM -> {
                    if (colors != null) preferences.setCustomTheme(colors) // conserva su personalizado
                    preferences.setThemePreset(preset)
                }
                p.dynamicColor -> preferences.setThemePreset(ThemePreset.MATERIAL_YOU) // copia antigua
            }
        }
        return ImportResult.Success(file.summary())
    }

    override suspend fun currentSummary(): BackupSummary =
        BackupSummary(dao.countHabits(), dao.countLogs(), dao.countTasks(), null)

    override suspend fun exportCsvZip(): ByteArray = withContext(Dispatchers.Default) {
        val data = snapshot()
        val today = time.today()
        val habitEntities = dao.habits()
        val schedules = dao.schedules().groupBy { it.habitId }
        val logsByHabit = dao.logs().groupBy { it.habitId }
        val histories = habitEntities.map { h ->
            HabitHistory(
                habit = h.toDomain(),
                logs = logsByHabit[h.id].orEmpty().map { it.toDomain() },
                schedule = schedules[h.id].orEmpty().map { it.toDomain() },
            )
        }
        val stats = histories.associate { it.habit.id to HabitStatsCalculator.compute(it, today) }
        val monthly = ProgressCalculator.monthlyEvolution(histories.filter { !it.habit.archived }, today, 12)
        CsvExporter.export(data, stats, monthly)
    }
}
