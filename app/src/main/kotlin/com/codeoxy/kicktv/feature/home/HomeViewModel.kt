package com.codeoxy.kicktv.feature.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.codeoxy.kicktv.data.channels.ChannelsRepository
import com.codeoxy.kicktv.data.channels.LiveChannel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: ChannelsRepository,
) : ViewModel() {

    val liveChannels: Flow<PagingData<LiveChannel>> = Pager(
        config = PagingConfig(pageSize = 20, enablePlaceholders = false),
        pagingSourceFactory = { LiveChannelsPagingSource(repository) },
    ).flow.cachedIn(viewModelScope)

    /**
     * Called before the grid reloads on an explicit refresh: the cached feed
     * pages would otherwise answer the reload and the user would see exactly
     * what was already on screen.
     */
    suspend fun dropCachedPages() {
        repository.dropFeaturedCache()
    }
}
