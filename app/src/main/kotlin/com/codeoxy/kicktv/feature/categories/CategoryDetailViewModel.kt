package com.codeoxy.kicktv.feature.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.codeoxy.kicktv.data.categories.CategoriesRepository
import com.codeoxy.kicktv.data.channels.LiveChannel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CategoryDetailViewModel @Inject constructor(
    private val repository: CategoriesRepository,
) : ViewModel() {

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
