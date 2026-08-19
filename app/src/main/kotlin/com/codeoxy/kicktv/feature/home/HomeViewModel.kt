package com.codeoxy.kicktv.feature.home

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.channels.LiveChannel
import com.codeoxy.kicktv.data.favorites.FavoriteChannel
import com.codeoxy.kicktv.data.favorites.FavoritesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: ChannelsRepository,
    private val favoritesRepository: FavoritesRepository,
) : ViewModel() {

    val liveChannels: Flow<PagingData<LiveChannel>> = Pager(
        config = PagingConfig(pageSize = 20, enablePlaceholders = false),
        pagingSourceFactory = { LiveChannelsPagingSource(repository) },
    ).flow.cachedIn(viewModelScope)


    /** Slugs already favourited, so a card can show its mark. */
    val favoriteSlugs: StateFlow<Set<String>> = favoritesRepository.favoriteSlugs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /**
     * Adds or drops a favourite from the grid. The snapshot comes from the
     * card in hand, so no extra request is needed to save one.
     */
    fun toggleFavorite(channel: LiveChannel) {
        viewModelScope.launch {
            runCatching {
                favoritesRepository.toggle(
                    FavoriteChannel(
                        slug = channel.slug,
                        username = channel.broadcasterName,
                        avatarUrl = channel.broadcasterAvatarUrl,
                    ),
                )
            }.onFailure { Log.w(TAG, "Failed to toggle favourite for ${channel.slug}", it) }
        }
    }

    /**
     * Called before the grid reloads on an explicit refresh: the cached feed
     * pages would otherwise answer the reload and the user would see exactly
     * what was already on screen.
     */
    suspend fun dropCachedPages() {
        repository.dropFeaturedCache()
    }

    private companion object {
        const val TAG = "HomeViewModel"
    }
}
