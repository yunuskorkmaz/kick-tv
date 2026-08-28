package com.codeoxy.kicktv.feature.favorites

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.codeoxy.kicktv.core.ui.UiState
import com.codeoxy.kicktv.data.channels.ChannelLookup
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.favorites.FavoriteChannel
import com.codeoxy.kicktv.data.favorites.FavoritesRepository
import com.codeoxy.kicktv.data.settings.FavoritesSortOrder
import com.codeoxy.kicktv.data.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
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
    /**
     * The slug no longer resolves — the channel was renamed or the account is
     * gone. Kept apart from "offline" because there is nothing to wait for
     * and the entry can only be removed from here.
     */
    val isMissing: Boolean = false,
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

    // The one refresh in flight. Every trigger (the favorites flow, the screen
    // timer, a re-tap, retry) cancels the previous one and replaces it, so a
    // slow older fan-out can't finish last and overwrite _state with stale
    // live status. Only ever touched from viewModelScope (Main), so the plain
    // var needs no extra synchronisation.
    private var refreshJob: Job? = null

    init {
        // Sort order first: it decides how the first fetched list is ordered,
        // and collecting it after would order that list twice.
        settingsRepository.settings
            .map { it.favoritesSortOrder }
            .distinctUntilChanged()
            .onEach { sortOrder ->
                lastSortOrder = sortOrder
                // Sorting is a local rearrangement of what is already on
                // screen. Re-fetching every channel's live status because the
                // user picked "alphabetical" would be a screenful of requests
                // for a decision the network has no say in.
                resort(sortOrder)
            }
            .launchIn(viewModelScope)

        // Re-fetches live status whenever the favorites list changes — a
        // toggle elsewhere is reflected without leaving and coming back.
        favoritesRepository.favorites
            .onEach { favorites -> launchRefresh(favorites, lastSortOrder) }
            .launchIn(viewModelScope)
    }

    /**
     * Re-fetch every favourite's live status now. Drives both the timed
     * background refresh and the "press Favoriler while already on it"
     * refresh (the screen owns the timer so it only ticks while visible);
     * [retry] is the same call from the error state.
     *
     * Reads the current favourites from the repository rather than the cached
     * [lastFavorites]: on a cold arrival the timer can fire before the
     * favourites flow has emitted, and refreshing an empty cached list would
     * flash the "no favourites" empty state.
     */
    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            refresh(favoritesRepository.favorites.first(), lastSortOrder)
        }
    }

    private fun launchRefresh(favorites: List<FavoriteChannel>, sortOrder: FavoritesSortOrder) {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch { refresh(favorites, sortOrder) }
    }

    /**
     * Drops a favourite from this screen, without going through its profile.
     * For a channel that no longer exists this is the only way: its profile
     * cannot be opened, so the button that normally unfavourites is out of
     * reach.
     */
    fun removeFavorite(slug: String) {
        viewModelScope.launch {
            runCatching { favoritesRepository.remove(slug) }
                .onFailure { Log.w("FavoritesViewModel", "Failed to remove $slug", it) }
        }
    }

    fun retry() {
        launchRefresh(lastFavorites, lastSortOrder)
    }

    private fun resort(sortOrder: FavoritesSortOrder) {
        val current = _state.value as? UiState.Success ?: return
        _state.value = UiState.Success(sortFavorites(current.data, sortOrder))
    }

    private suspend fun refresh(favorites: List<FavoriteChannel>, sortOrder: FavoritesSortOrder) {
        lastFavorites = favorites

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
                    // The whole channel payload, because the lightweight
                    // livestream endpoint answers 401 to this app (measured
                    // 2026-08-19) — asking it turned every favourite into a
                    // failure and the screen into an error.
                    //
                    // getChannelDetail is fail-soft (returns null on error) —
                    // a channel we can't refresh still shows using its cached
                    // snapshot, just as not-live, rather than disappearing.
                    val lookup = channelsRepository.lookupChannel(favorite.slug)
                    val detail = (lookup as? ChannelLookup.Found)?.detail
                    lookup to FavoriteChannelStatus(
                        slug = favorite.slug,
                        username = detail?.username ?: favorite.username,
                        avatarUrl = detail?.avatarUrl ?: favorite.avatarUrl,
                        isLive = detail?.isLive ?: false,
                        liveViewerCount = detail?.liveViewerCount ?: 0,
                        liveTitle = detail?.liveTitle,
                        isMissing = lookup is ChannelLookup.NotFound,
                    )
                }
            }.awaitAll()
        }
        // Every single channel was unreachable (e.g. no network) — showing
        // them all as "offline" would be a silently wrong result, not a
        // fail-soft one. Surface it as a real error with retry instead. A 404
        // does not count: that is an answer, and the row says so.
        if (statuses.all { (lookup, _) -> lookup is ChannelLookup.Unavailable }) {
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
