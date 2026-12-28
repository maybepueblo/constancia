package com.constancia.app.data.local.datastore

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.constancia.app.domain.model.ColorZone
import com.constancia.app.domain.model.ThemeColors
import com.constancia.app.domain.model.ThemeMode
import com.constancia.app.domain.model.ThemePreset
import com.constancia.app.domain.model.UserPreferences
import com.constancia.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UserPreferencesRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : UserPreferencesRepository {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val THEME_COLORS = stringPreferencesKey("theme_colors")
        val AUTO_RESCHEDULE = booleanPreferencesKey("auto_reschedule_default")
        val LAST_BACKUP = longPreferencesKey("last_backup_epoch_day")
        val WEEKLY_SUMMARY = booleanPreferencesKey("weekly_summary")
        val APP_LOCK = booleanPreferencesKey("app_lock")
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
    }

    override val preferences: Flow<UserPreferences> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            val defaults = UserPreferences()
            UserPreferences(
                themeMode = prefs[Keys.THEME_MODE]
                    ?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
                    ?: defaults.themeMode,
                themePreset = prefs[Keys.THEME_PRESET]
                    ?.let { name -> ThemePreset.entries.firstOrNull { it.name == name } }
                    ?: defaults.themePreset,
                customColors = prefs[Keys.THEME_COLORS]?.let(::decodeColors) ?: defaults.customColors,
                autoRescheduleByDefault = prefs[Keys.AUTO_RESCHEDULE] ?: defaults.autoRescheduleByDefault,
                lastBackupOn = prefs[Keys.LAST_BACKUP]?.let(LocalDate::ofEpochDay),
                weeklySummary = prefs[Keys.WEEKLY_SUMMARY] ?: defaults.weeklySummary,
                appLock = prefs[Keys.APP_LOCK] ?: defaults.appLock,
                onboardingDone = prefs[Keys.ONBOARDING_DONE] ?: defaults.onboardingDone,
            )
        }
        .distinctUntilChanged()

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun setThemePreset(preset: ThemePreset) {
        dataStore.edit { it[Keys.THEME_PRESET] = preset.name }
    }

    override suspend fun setZoneColor(zone: ColorZone, argb: Int) {
        val current = preferences.first()
        setCustomTheme(current.editableColors.with(zone, argb))
    }

    override suspend fun setCustomTheme(colors: ThemeColors) {
        dataStore.edit {
            it[Keys.THEME_COLORS] = encodeColors(colors)
            it[Keys.THEME_PRESET] = ThemePreset.CUSTOM.name
        }
    }

    override suspend fun resetTheme() {
        dataStore.edit {
            it[Keys.THEME_PRESET] = ThemePreset.DEFAULT.name
            it.remove(Keys.THEME_COLORS)
        }
    }

    private fun encodeColors(colors: ThemeColors): String = colors.toList().joinToString(",") { it.toString() }

    private fun decodeColors(raw: String): ThemeColors? =
        raw.split(",").mapNotNull { it.trim().toIntOrNull() }.let(ThemeColors::fromList)

    override suspend fun setAutoRescheduleByDefault(enabled: Boolean) {
        dataStore.edit { it[Keys.AUTO_RESCHEDULE] = enabled }
    }

    override suspend fun setLastBackupOn(date: LocalDate) {
        dataStore.edit { it[Keys.LAST_BACKUP] = date.toEpochDay() }
    }

    override suspend fun setWeeklySummary(enabled: Boolean) {
        dataStore.edit { it[Keys.WEEKLY_SUMMARY] = enabled }
    }

    override suspend fun setAppLock(enabled: Boolean) {
        dataStore.edit { it[Keys.APP_LOCK] = enabled }
    }

    override suspend fun setOnboardingDone() {
        dataStore.edit { it[Keys.ONBOARDING_DONE] = true }
    }
}
