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
}
