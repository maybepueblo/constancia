package com.constancia.app.domain.usecase.settings

import com.constancia.app.domain.model.ColorZone
import com.constancia.app.domain.model.ThemeMode
import com.constancia.app.domain.model.ThemePreset
import com.constancia.app.domain.model.UserPreferences
import com.constancia.app.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObservePreferencesUseCase @Inject constructor(private val repo: UserPreferencesRepository) {
    operator fun invoke(): Flow<UserPreferences> = repo.preferences
}

class UpdatePreferencesUseCase @Inject constructor(private val repo: UserPreferencesRepository) {
    suspend fun themeMode(mode: ThemeMode) = repo.setThemeMode(mode)
    suspend fun themePreset(preset: ThemePreset) = repo.setThemePreset(preset)
    suspend fun zoneColor(zone: ColorZone, argb: Int) = repo.setZoneColor(zone, argb)
    suspend fun resetTheme() = repo.resetTheme()
    suspend fun autoRescheduleByDefault(enabled: Boolean) = repo.setAutoRescheduleByDefault(enabled)
}
