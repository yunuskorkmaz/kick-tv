package com.codeoxy.kicktv.feature.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.channels.ChannelDetail
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val repository: ChannelsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<UiState<ChannelDetail>>(UiState.Loading)
    val state: StateFlow<UiState<ChannelDetail>> = _state

    // Player overlay reads this so the count stays current without tearing
    // down the playing stream the way a full load() would.
    private val _liveViewerCount = MutableStateFlow<Int?>(null)
    val liveViewerCount: StateFlow<Int?> = _liveViewerCount

    fun load(slug: String) {
        viewModelScope.launch {
            _state.value = UiState.Loading
            val detail = repository.getChannelDetail(slug)
            _state.value = if (detail != null) {
                UiState.Success(detail)
            } else {
                UiState.Error("Kanal bilgisi yüklenemedi")
            }
        }
    }

    fun refreshViewerCount(slug: String) {
        viewModelScope.launch {
            repository.getChannelDetail(slug)?.let {
                _liveViewerCount.value = it.liveViewerCount
            }
        }
    }
}
