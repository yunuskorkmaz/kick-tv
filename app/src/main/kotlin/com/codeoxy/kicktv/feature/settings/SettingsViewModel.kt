package com.codeoxy.kicktv.feature.settings

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codeoxy.kicktv.data.settings.ChatDisplayMode
import com.codeoxy.kicktv.data.settings.FavoritesSortOrder
import com.codeoxy.kicktv.data.settings.MaxVideoQuality
import com.codeoxy.kicktv.data.settings.Settings
import com.codeoxy.kicktv.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
) : ViewModel() {

    val settings: StateFlow<Settings> = repository.settings
        .stateIn(viewModelScope, SharingStarted.Eagerly, Settings())

    fun toggleChatEnabledByDefault() {
        viewModelScope.launch {
            // Local-only write; a failure must not take the screen down.
            runCatching { repository.toggleChatEnabledByDefault() }
                .onFailure { Log.w("SettingsViewModel", "Failed to save chat default", it) }
        }
    }

    fun setChatDisplayMode(mode: ChatDisplayMode) {
        viewModelScope.launch {
            runCatching { repository.setChatDisplayMode(mode) }
                .onFailure { Log.w("SettingsViewModel", "Failed to save chat display mode", it) }
        }
    }

    fun setMaxVideoQuality(quality: MaxVideoQuality) {
        viewModelScope.launch {
            runCatching { repository.setMaxVideoQuality(quality) }
                .onFailure { Log.w("SettingsViewModel", "Failed to save max video quality", it) }
        }
    }

    fun setUpdateServerUrl(url: String) {
        viewModelScope.launch {
            runCatching { repository.setUpdateServerUrl(url) }
                .onFailure { Log.w("SettingsViewModel", "Failed to save update server url", it) }
        }
    }

    fun setFavoritesSortOrder(order: FavoritesSortOrder) {
        viewModelScope.launch {
            runCatching { repository.setFavoritesSortOrder(order) }
                .onFailure { Log.w("SettingsViewModel", "Failed to save favorites sort order", it) }
        }
    }
}
