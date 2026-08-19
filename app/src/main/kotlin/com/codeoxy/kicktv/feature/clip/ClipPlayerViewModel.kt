package com.codeoxy.kicktv.feature.clip

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.datasource.HttpDataSource
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.settings.SettingsRepository
import com.codeoxy.kicktv.data.clips.Clip
import com.codeoxy.kicktv.data.clips.ClipsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ClipPlayerViewModel @Inject constructor(
    private val repository: ClipsRepository,
    // Handed to the player so video goes through the same CDN client as
    // everything else — see buildKickPlayer.
    val httpDataSourceFactory: HttpDataSource.Factory,
    settingsRepository: SettingsRepository,
) : ViewModel() {

    /** Resolution ceiling from Ayarlar; null means "let the player choose". */
    val maxVideoHeight: StateFlow<Int?> = settingsRepository.settings
        .map { it.maxVideoQuality.maxHeight }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)


    private val _state = MutableStateFlow<UiState<Clip>>(UiState.Loading)
    val state: StateFlow<UiState<Clip>> = _state

    fun load(clipId: String) {
        viewModelScope.launch {
            _state.value = UiState.Loading
            val clip = repository.getClip(clipId)
            _state.value = if (clip?.videoUrl != null) {
                UiState.Success(clip)
            } else {
                UiState.Error("Clip yüklenemedi")
            }
        }
    }
}
