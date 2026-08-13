package com.codeoxy.kicktv.feature.vod

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.videos.VideoSource
import com.codeoxy.kicktv.data.videos.VideosRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class VodPlayerViewModel @Inject constructor(
    private val repository: VideosRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<UiState<VideoSource>>(UiState.Loading)
    val state: StateFlow<UiState<VideoSource>> = _state

    fun load(uuid: String) {
        viewModelScope.launch {
            _state.value = UiState.Loading
            val source = repository.getVideoSource(uuid)
            _state.value = if (source != null) {
                UiState.Success(source)
            } else {
                UiState.Error("Yayın kaydı yüklenemedi")
            }
        }
    }
}
