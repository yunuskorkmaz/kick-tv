package com.codeoxy.kicktv.feature.player

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codeoxy.kicktv.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class PlayerViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
) : ViewModel() {

    // Chat overlay defaults to whatever the user set in Ayarlar; null while
    // the DataStore read is still in flight so the screen doesn't flash
    // "closed" before the real preference loads.
    val chatEnabledByDefault: StateFlow<Boolean?> = settingsRepository.settings
        .map { it.chatEnabledByDefault }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
