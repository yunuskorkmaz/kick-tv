package com.codeoxy.kicktv.feature.profile

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.channels.ChannelDetail
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.clips.Clip
import com.codeoxy.kicktv.data.clips.ClipsRepository
import com.codeoxy.kicktv.data.favorites.FavoriteChannel
import com.codeoxy.kicktv.data.favorites.FavoritesRepository
import com.codeoxy.kicktv.data.videos.Video
import com.codeoxy.kicktv.data.videos.VideosRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ProfileViewModel @Inject constructor(
    private val repository: ChannelsRepository,
    private val favoritesRepository: FavoritesRepository,
    private val clipsRepository: ClipsRepository,
    private val videosRepository: VideosRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<UiState<ChannelDetail>>(UiState.Loading)
    val state: StateFlow<UiState<ChannelDetail>> = _state

    // Player overlay reads this so the count stays current without tearing
    // down the playing stream the way a full load() would.
    private val _liveViewerCount = MutableStateFlow<Int?>(null)
    val liveViewerCount: StateFlow<Int?> = _liveViewerCount

    private val _isFavorite = MutableStateFlow(false)
    val isFavorite: StateFlow<Boolean> = _isFavorite

    // null while loading; a tab is hidden by staying null forever when the
    // underlying (undocumented) endpoint fails, per the design spec's
    // fail-soft contract for optional profile content — never an error UI.
    private val _clips = MutableStateFlow<List<Clip>?>(null)
    val clips: StateFlow<List<Clip>?> = _clips

    private val _videos = MutableStateFlow<List<Video>?>(null)
    val videos: StateFlow<List<Video>?> = _videos

    fun load(slug: String) {
        viewModelScope.launch {
            _state.value = UiState.Loading
            _clips.value = null
            _videos.value = null

            val detail = repository.getChannelDetail(slug)
            _state.value = if (detail != null) {
                UiState.Success(detail)
            } else {
                UiState.Error("Kanal bilgisi yüklenemedi")
            }

            _isFavorite.value = favoritesRepository.favoriteSlugs.first().contains(slug)
            _clips.value = clipsRepository.getChannelClips(slug)?.clips
            _videos.value = videosRepository.getLatestVideos(slug)
        }
    }

    fun refreshViewerCount(slug: String) {
        viewModelScope.launch {
            repository.getChannelDetail(slug)?.let {
                _liveViewerCount.value = it.liveViewerCount
            }
        }
    }

    fun toggleFavorite(detail: ChannelDetail) {
        viewModelScope.launch {
            try {
                favoritesRepository.toggle(
                    FavoriteChannel(slug = detail.slug, username = detail.username, avatarUrl = detail.avatarUrl),
                )
                _isFavorite.value = !_isFavorite.value
            } catch (e: Exception) {
                // DataStore write failed (disk full, corruption, ...) — leave
                // isFavorite as-is rather than crashing on a local-only write.
                Log.w("ProfileViewModel", "Failed to toggle favorite for ${detail.slug}", e)
            }
        }
    }
}
