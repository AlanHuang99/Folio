package com.folio.reader.ui.theme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.folio.reader.data.SettingsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ThemePrefs(
    val appearance: Appearance = Appearance.CHARCOAL,
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
)

@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val settings: SettingsStore,
    private val nightModeController: NightModeController,
) : ViewModel() {

    val prefs: StateFlow<ThemePrefs> =
        combine(settings.appearance, settings.themeMode, settings.dynamicColor) { appearance, mode, dynamic ->
            ThemePrefs(
                appearance = Appearance.fromName(appearance),
                mode = ThemeMode.fromName(mode),
                dynamicColor = dynamic,
            )
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ThemePrefs())

    fun setAppearance(appearance: Appearance) {
        // Persist the look; the in-app theme applies live. The matching launcher icon is
        // switched when the app next backgrounds (MainActivity.onStop) — switching it while
        // foreground finishes the task on some OEM launchers.
        viewModelScope.launch { settings.setAppearance(appearance.name) }
    }

    fun setMode(mode: ThemeMode) {
        viewModelScope.launch {
            settings.setThemeMode(mode.name)
            nightModeController.apply(mode)
        }
    }

    fun setDynamicColor(enabled: Boolean) {
        viewModelScope.launch { settings.setDynamicColor(enabled) }
    }
}
