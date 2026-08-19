package com.codeoxy.kicktv.feature.categories

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.paging.LoadState
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.codeoxy.kicktv.core.theme.KickColors
import com.codeoxy.kicktv.core.ui.EmptyState
import com.codeoxy.kicktv.core.ui.AppendErrorRow
import com.codeoxy.kicktv.core.ui.AppendLoadingRow
import com.codeoxy.kicktv.core.ui.ErrorState
import com.codeoxy.kicktv.core.ui.LoadingState

@Composable
fun CategoriesScreen(
    onCategoryClick: (slug: String, name: String) -> Unit,
    viewModel: CategoriesViewModel = hiltViewModel(),
) {
    val categories = viewModel.categories.collectAsLazyPagingItems()
    val refreshState = categories.loadState.refresh

    // Without this the remote lands on the rail with nothing selected in the
    // grid, so arrow keys have nowhere to travel and the app feels frozen.
    val firstCardFocusRequester = remember { FocusRequester() }
    val hasItems = categories.itemCount > 0
    val showsError = refreshState is LoadState.Error
    LaunchedEffect(hasItems, showsError) {
        if (hasItems && !showsError) {
            runCatching { firstCardFocusRequester.requestFocus() }
        }
    }

    Box(Modifier.fillMaxSize().background(KickColors.Background)) {
        when {
            refreshState is LoadState.Error -> {
                ErrorState(
                    message = "Kategoriler yüklenemedi",
                    onRetry = { categories.retry() },
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            refreshState is LoadState.Loading && categories.itemCount == 0 -> {
                LoadingState(
                    "Kategoriler yükleniyor",
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            refreshState is LoadState.NotLoading && categories.itemCount == 0 -> {
                EmptyState(
                    "Kategori bulunamadı",
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            else -> {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(count = categories.itemCount, key = categories.itemKey { it.slug }) { index ->
                        val category = categories[index]
                        if (category != null) {
                            CategoryCard(
                                category = category,
                                onClick = { onCategoryClick(category.slug, category.name) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .then(
                                        if (index == 0) Modifier.focusRequester(firstCardFocusRequester)
                                        else Modifier,
                                    ),
                            )
                        }
                    }

                    // The next page's state, as a row at the end of the grid.
                    // Without it a failed append just stops the grid growing
                    // with nothing said and no way to ask again.
                    when (categories.loadState.append) {
                        is LoadState.Loading -> item(
                            key = "append_loading",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            AppendLoadingRow()
                        }
                        is LoadState.Error -> item(
                            key = "append_error",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            AppendErrorRow(onRetry = { categories.retry() })
                        }
                        else -> Unit
                    }
                }
            }
        }
    }
}
