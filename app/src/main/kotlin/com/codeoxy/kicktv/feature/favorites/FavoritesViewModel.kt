package com.codeoxy.kicktv.feature.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.favorites.FavoriteChannel
import com.codeoxy.kicktv.data.favorites.FavoritesRepository
import com.codeoxy.kicktv.data.settings.FavoritesSortOrder
import com.codeoxy.kicktv.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import javax.inject.Inject

data class FavoriteChannelStatus(
    val slug: String,
    val username: String,
    val avatarUrl: String?,
    val isLive: Boolean,
    val liveViewerCount: Int,
    val liveTitle: String?,
)

@HiltViewModel
class FavoritesViewModel @Inject constructor(
    private val favoritesRepository: FavoritesRepository,
    private val settingsRepository: SettingsRepository,
    private val channelsRepository: ChannelsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<UiState<List<FavoriteChannelStatus>>>(UiState.Loading)
    val state: StateFlow<UiState<List<FavoriteChannelStatus>>> = _state

    private var lastFavorites: List<FavoriteChannel> = emptyList()
    private var lastSortOrder: FavoritesSortOrder = FavoritesSortOrder.LIVE_FIRST

    init {
        // Re-fetches live status whenever the favorites list or sort
        // preference changes — a toggle elsewhere or a settings change is
        // reflected without the user having to leave and come back.
        combine(favoritesRepository.favorites, settingsRepository.settings) { favorites, settings ->
            favorites to settings.favoritesSortOrder
        }.onEach { (favorites, sortOrder) -> refresh(favorites, sortOrder) }
            .launchIn(viewModelScope)
    }

    fun retry() {
        viewModelScope.launch { refresh(lastFavorites, lastSortOrder) }
    }

    private suspend fun refresh(favorites: List<FavoriteChannel>, sortOrder: FavoritesSortOrder) {
        lastFavorites = favorites
        lastSortOrder = sortOrder

        if (favorites.isEmpty()) {
            _state.value = UiState.Success(emptyList())
            return
        }
        // Only show the Loading spinner when there's nothing on screen yet —
        // once a list is showing, a background refresh (favorites/settings
        // change) updates it in place instead of blanking the screen and
        // yanking D-pad focus back to the rail.
        if (_state.value !is UiState.Success) {
            _state.value = UiState.Loading
        }
        val statuses = coroutineScope {
            favorites.map { favorite ->
                async {
                    // getChannelDetail is fail-soft (returns null on error) —
                    // a channel we can't refresh still shows using its cached
                    // snapshot, just as not-live, rather than disappearing.
                    val detail = channelsRepository.getChannelDetail(favorite.slug)
                    detail to FavoriteChannelStatus(
                        slug = favorite.slug,
                        username = detail?.username ?: favorite.username,
                        avatarUrl = detail?.avatarUrl ?: favorite.avatarUrl,
                        isLive = detail?.isLive ?: false,
                        liveViewerCount = detail?.liveViewerCount ?: 0,
                        liveTitle = detail?.liveTitle,
                    )
                }
            }.awaitAll()
        }
        // Every single channel failed to refresh (e.g. no network) — showing
        // them all as "offline" would be a silently wrong result, not a
        // fail-soft one. Surface it as a real error with retry instead.
        if (statuses.all { (detail, _) -> detail == null }) {
            _state.value = UiState.Error("Favoriler yüklenemedi")
            return
        }
        _state.value = UiState.Success(sortFavorites(statuses.map { it.second }, sortOrder))
    }

    private fun sortFavorites(
        statuses: List<FavoriteChannelStatus>,
        sortOrder: FavoritesSortOrder,
    ): List<FavoriteChannelStatus> = when (sortOrder) {
        FavoritesSortOrder.LIVE_FIRST ->
            statuses.sortedWith(compareByDescending<FavoriteChannelStatus> { it.isLive }.thenBy { it.username.lowercase() })
        FavoritesSortOrder.ALPHABETICAL ->
            statuses.sortedBy { it.username.lowercase() }
    }
}
