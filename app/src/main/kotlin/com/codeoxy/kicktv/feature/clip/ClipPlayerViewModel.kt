package com.codeoxy.kicktv.feature.clip

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.clips.Clip
import com.codeoxy.kicktv.data.clips.ClipsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ClipPlayerViewModel @Inject constructor(
    private val repository: ClipsRepository,
) : ViewModel() {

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
