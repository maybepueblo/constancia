package com.constancia.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.constancia.app.domain.model.ThemeMode
import com.constancia.app.domain.model.UserPreferences
import com.constancia.app.domain.usecase.settings.ObservePreferencesUseCase
import com.constancia.app.domain.usecase.settings.UpdatePreferencesUseCase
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

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { updatePreferences.dynamicColor(enabled) }
    }

    fun setAutoReschedule(enabled: Boolean) {
        viewModelScope.launch { updatePreferences.autoRescheduleByDefault(enabled) }
    }
}
