package com.codeoxy.kicktv.feature.categories

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.codeoxy.kicktv.data.categories.CategoriesRepository
import com.codeoxy.kicktv.data.channels.LiveChannel
import com.codeoxy.kicktv.data.favorites.FavoriteChannel
import com.codeoxy.kicktv.data.favorites.FavoritesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CategoryDetailViewModel @Inject constructor(
    private val repository: CategoriesRepository,
    private val favoritesRepository: FavoritesRepository,
) : ViewModel() {

    /** Slugs already favourited, so a card can show its mark. */
    val favoriteSlugs: StateFlow<Set<String>> = favoritesRepository.favoriteSlugs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** Same gesture as the home grid: hold select to favourite or drop. */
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
            }.onFailure { Log.w("CategoryDetailViewModel", "Failed to toggle ${channel.slug}", it) }
        }
    }

    private val categorySlug = MutableStateFlow<String?>(null)

    val liveChannels: Flow<PagingData<LiveChannel>> = categorySlug
        .flatMapLatest { slug ->
            if (slug == null) {
                flowOf(PagingData.empty())
            } else {
                Pager(
                    config = PagingConfig(pageSize = 20, enablePlaceholders = false),
                    pagingSourceFactory = { CategoryLivestreamsPagingSource(repository, slug) },
                ).flow
            }
        }
        .cachedIn(viewModelScope)

    fun load(slug: String) {
        if (categorySlug.value != slug) {
            categorySlug.value = slug
        }
    }
}
