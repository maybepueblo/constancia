package com.constancia.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.constancia.app.domain.model.ColorZone
import com.constancia.app.domain.model.ThemeMode
import com.constancia.app.domain.model.ThemePreset
import com.constancia.app.domain.model.UserPreferences
import com.constancia.app.domain.usecase.settings.ObservePreferencesUseCase
import com.constancia.app.domain.usecase.settings.UpdatePreferencesUseCase
import com.constancia.app.ui.lock.AppLock
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    observePreferences: ObservePreferencesUseCase,
    private val updatePreferences: UpdatePreferencesUseCase,
) : ViewModel() {

    /** null hasta la primera lectura de DataStore (evita parpadeo de tema al arrancar). */
    val preferences: StateFlow<UserPreferences?> =
        observePreferences().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { updatePreferences.themeMode(mode) }
    }

    fun setThemePreset(preset: ThemePreset) {
        viewModelScope.launch { updatePreferences.themePreset(preset) }
    }

    fun setZoneColor(zone: ColorZone, argb: Int) {
        viewModelScope.launch { updatePreferences.zoneColor(zone, argb) }
    }

    fun resetTheme() {
        viewModelScope.launch { updatePreferences.resetTheme() }
    }

    fun setWeeklySummary(enabled: Boolean) {
        viewModelScope.launch { updatePreferences.weeklySummary(enabled) }
    }

    fun setAppLock(enabled: Boolean) {
        if (enabled) AppLock.unlock() // ya está dentro: no se le echa al activarlo
        viewModelScope.launch { updatePreferences.appLock(enabled) }
    }

    fun setAutoReschedule(enabled: Boolean) {
        viewModelScope.launch { updatePreferences.autoRescheduleByDefault(enabled) }
    }
}
